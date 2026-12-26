<?php
declare(strict_types=1);
namespace Kareta\Api\Auth;
use PDO;
use RuntimeException;
use InvalidArgumentException;
use Throwable;

/**
 * Internal reservation/consumption for a server-approved device registry.
 * One current challenge per device; cannot accumulate outstanding rows.
 * No registry enrollment, account grants, consent or public route. Future
 * ingress must enforce an independent trusted peer/global budget before reserve.
 */
final class OtpDeviceProofStore {
    public const RESERVATIONS_PER_15_MIN=10;
    public function __construct(private readonly PDO $db,#[\SensitiveParameter] private readonly string $bindingSecret){
        if(strlen($bindingSecret)<32)throw new InvalidArgumentException('invalid_proof_configuration');
    }
    private function q(string $sql,array $args=[]):\PDOStatement{
        $s=$this->db->prepare($sql);$s->execute($args);return $s;
    }
    private function tx(callable $f):mixed{
        if($this->db->inTransaction())throw new RuntimeException('nested_transaction');
        $this->db->beginTransaction();try{$r=$f();$this->db->commit();return $r;}
        catch(Throwable $e){if($this->db->inTransaction())$this->db->rollBack();throw $e;}
    }
    private static function valid(string $device,string $action,string $digest,int $now):bool {
        return preg_match('/\A[a-f0-9]{64}\z/D',$device)&&
            in_array($action,['auth.whatsapp.request','auth.whatsapp.verify'],true)&&
            preg_match('/\A[a-f0-9]{64}\z/D',$digest)&&$now>=0&&$now<=PHP_INT_MAX-OtpDeviceProof::TTL;
    }
    /** Shared authority lock prevents revocation/rotation during proof; checker needs no UPDATE on authority. */
    private function authority(string $device,int $now):?string {
        $r=$this->q('SELECT public_key,state,approved_at,revoked_at FROM otp_device_authority WHERE device_key=? LOCK IN SHARE MODE',[$device])->fetch(PDO::FETCH_ASSOC);
        if(!$r||$r['state']!=='approved'||$r['revoked_at']!==null||$now<(int)$r['approved_at']||
            !preg_match('/\A[a-f0-9]{64}\z/D',$r['public_key'])||$r['public_key']===str_repeat('0',64))return null;
        return $r['public_key'];
    }
    private function window(string $device):array|false {
        return $this->q('SELECT nonce_hash,action,body_binding,issued_at,expires_at,consumed_at,reserve_times_json FROM otp_device_proof_window WHERE device_key=? FOR UPDATE',[$device])->fetch(PDO::FETCH_ASSOC);
    }
    private function binding(string $device,string $publicKey,string $nonceHash,string $action,
        #[\SensitiveParameter] string $bodyDigest,int $issued):string{
        return hash_hmac('sha256',json_encode(['kareta-otp-device-window-v1',$device,$publicKey,$nonceHash,$action,$bodyDigest,$issued],JSON_THROW_ON_ERROR),$this->bindingSecret);
    }
    /** Returns the transient challenge only to a future bounded trusted ingress. */
    public function reserve(string $device,string $action,#[\SensitiveParameter] string $bodyDigest,int $now):?array{
        if(!self::valid($device,$action,$bodyDigest,$now))return null;
        return $this->tx(function()use($device,$action,$bodyDigest,$now){
            if(($publicKey=$this->authority($device,$now))===null)return null;
            $r=$this->window($device);
            if($r&&($now<(int)$r['issued_at']||($r['consumed_at']!==null&&$now<(int)$r['consumed_at'])||
                ($r['consumed_at']===null&&$now<(int)$r['expires_at'])))return null;
            // Keep the budget attached to the durable device window, not the
            // rotating key/nonce or action. The existing window row is locked.
            $times=OtpPolicy::rollingIssueTimes($r?$r['reserve_times_json']:'[]',$r?(int)$r['issued_at']:0,$now,self::RESERVATIONS_PER_15_MIN);
            if($times===null)return null;
            $history=json_encode($times,JSON_THROW_ON_ERROR);
            $nonce=bin2hex(random_bytes(32));$hash=hash('sha256',$nonce);
            $binding=$this->binding($device,$publicKey,$hash,$action,$bodyDigest,$now);
            $expiry=$now+OtpDeviceProof::TTL;
            if(!$r)$this->q('INSERT INTO otp_device_proof_window(device_key,nonce_hash,action,body_binding,issued_at,expires_at,consumed_at,reserve_times_json) VALUES (?,?,?,?,?,?,NULL,?)',[$device,$hash,$action,$binding,$now,$expiry,$history]);
            else $this->q('UPDATE otp_device_proof_window SET nonce_hash=?,action=?,body_binding=?,issued_at=?,expires_at=?,consumed_at=NULL,reserve_times_json=? WHERE device_key=?',[$hash,$action,$binding,$now,$expiry,$history,$device]);
            return ['challenge'=>$nonce,'issued_at'=>$now,'expires_at'=>$expiry];
        });
    }
    /** Consume successful signature once before OTP handling. Failed operations never refund it. */
    public function consume(string $device,string $action,#[\SensitiveParameter] string $bodyDigest,
        #[\SensitiveParameter] string $nonce,#[\SensitiveParameter] string $signature,int $now):bool{
        if(!self::valid($device,$action,$bodyDigest,$now)||!preg_match('/\A[a-f0-9]{64}\z/D',$nonce)||
            !preg_match('/\A[a-f0-9]{128}\z/D',$signature))return false;
        return $this->tx(function()use($device,$action,$bodyDigest,$nonce,$signature,$now){
            if(($publicKey=$this->authority($device,$now))===null)return false;
            $r=$this->window($device);$hash=hash('sha256',$nonce);
            if(!$r||$r['consumed_at']!==null||$r['action']!==$action||!hash_equals($r['nonce_hash'],$hash)||
                $now<(int)$r['issued_at']||$now>=(int)$r['expires_at'])return false;
            $issued=(int)$r['issued_at'];
            if(!hash_equals($r['body_binding'],$this->binding($device,$publicKey,$hash,$action,$bodyDigest,$issued))||
                !OtpDeviceProof::verify($publicKey,$nonce,$action,$bodyDigest,$issued,$now,$signature))return false;
            $s=$this->q('UPDATE otp_device_proof_window SET consumed_at=? WHERE device_key=? AND consumed_at IS NULL',[$now,$device]);
            if($s->rowCount()!==1)throw new RuntimeException('proof_consume_conflict');
            return true;
        });
    }
}
