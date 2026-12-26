<?php
declare(strict_types=1);
namespace Kareta\Api\Auth;
use PDO;
use RuntimeException;
use Throwable;

/** Internal persistence contract only. Public HTTP routes remain disabled. */
final class OtpStore {
    public function __construct(private readonly PDO $db,private readonly OtpPolicy $policy) {}
    private function query(string $sql,array $args=[]):\PDOStatement {
        $s=$this->db->prepare($sql);$s->execute($args);return $s;
    }
    private function tx(callable $fn,?callable $commitWhen=null):mixed {
        if($this->db->inTransaction())throw new RuntimeException('nested_transaction');
        $this->db->beginTransaction();
        try{$result=$fn();if($commitWhen!==null&&!$commitWhen($result))$this->db->rollBack();else $this->db->commit();return $result;}
        catch(Throwable $e){if($this->db->inTransaction())$this->db->rollBack();throw $e;}
    }
    private function gate(string $phone):array {
        $this->query('INSERT INTO otp_subject_gate(phone_key) VALUES(?) ON DUPLICATE KEY UPDATE phone_key=phone_key',[$phone]);
        $r=$this->query('SELECT last_issue,current_id FROM otp_subject_gate WHERE phone_key=? FOR UPDATE',[$phone])->fetch(PDO::FETCH_ASSOC);
        if(!is_array($r))throw new RuntimeException('missing_gate');return $r;
    }
    private function row(string $id,bool $lock=true):?array {
        $r=$this->query('SELECT * FROM otp_challenge WHERE id=?'.($lock?' FOR UPDATE':''),[$id])->fetch(PDO::FETCH_ASSOC);
        if(!$r)return null;
        foreach(['created_at','expires_at','attempts'] as $key)$r[$key]=(int)$r[$key];
        return $r;
    }
    private function persist(array $row):void {
        $this->query('UPDATE otp_challenge SET state=?,attempts=?,code_hash=? WHERE id=?',[$row['state'],$row['attempts'],$row['code_hash'],$row['id']]);
    }
    /** Caller holds a transaction; order scope locks deterministically. */
    private function reserveRates(array $rates,int $now):?array {
        ksort($rates,SORT_STRING);$next=[];
        foreach($rates as $scope=>$limit){
            $this->query('INSERT INTO otp_rate_scope(scope_key) VALUES(?) ON DUPLICATE KEY UPDATE scope_key=scope_key',[$scope]);
            $r=$this->query('SELECT last_seen,issued_times FROM otp_rate_scope WHERE scope_key=? FOR UPDATE',[$scope])->fetch(PDO::FETCH_ASSOC);
            if(!is_array($r))throw new RuntimeException('missing_rate');
            $times=OtpPolicy::rollingIssueTimes($r['issued_times'],(int)$r['last_seen'],$now,$limit);
            if($times===null)return null;
            $next[$scope]=json_encode($times,JSON_THROW_ON_ERROR);
        }
        return $next;
    }
    private function persistRates(array $next,int $now):void {
        foreach($next as $scope=>$times)$this->query('UPDATE otp_rate_scope SET last_seen=?,issued_times=? WHERE scope_key=?',[$now,$times,$scope]);
    }
    /** Separate committed budget, including wrong nonce/unknown ID; session rollback cannot refund it. */
    private function admitVerification(string $verifiedDevice,string $trustedPeer,int $now):bool {
        if($now<0||$now>PHP_INT_MAX-OtpPolicy::TTL)return false;
        $rates=[$this->policy->rateKey('verify_device',$verifiedDevice)=>30,$this->policy->rateKey('verify_peer',$trustedPeer)=>120];
        return $this->tx(function()use($rates,$now){
            $next=$this->reserveRates($rates,$now);
            if($next===null)return false;
            $this->persistRates($next,$now);return true;
        },static fn(bool $admitted):bool=>$admitted);
    }
    /** Return transient delivery code only to internal provider transport; never send it to the client. */
    public function request(string $phone,string $nonce,string $requestId,string $verifiedDevice,string $trustedPeer,int $now):array {
        if($now<0||$now>PHP_INT_MAX-OtpPolicy::TTL)throw new RuntimeException('invalid_time');
        $p=$this->policy->phoneKey($phone);$n=$this->policy->nonceKey($nonce);$rq=$this->policy->idempotencyKey($requestId);
        // Scope values are supplied by validated server context; no raw device/IP stored.
        $rates=[$p=>3,$this->policy->rateKey('device',$verifiedDevice)=>10,$this->policy->rateKey('peer',$trustedPeer)=>20];
        ksort($rates,SORT_STRING);
        return $this->tx(function()use($p,$n,$rq,$rates,$now,$phone,$nonce,$requestId){
            $gate=$this->gate($p);
            $existing=$this->query('SELECT id,state,expires_at FROM otp_challenge WHERE phone_key=? AND nonce_key=? AND request_key=?',[$p,$n,$rq])->fetch(PDO::FETCH_ASSOC);
            if($existing)return ['state'=>'duplicate','id'=>$existing['id'],'challenge_state'=>$existing['state'],'expires_at'=>(int)$existing['expires_at']];
            if($gate['last_issue']!==null && ($now<(int)$gate['last_issue'] || $now-(int)$gate['last_issue']<OtpPolicy::RESEND_COOLDOWN))
                return ['state'=>'rate_limited'];
            $nextRates=$this->reserveRates($rates,$now);
            if($nextRates===null)return ['state'=>'rate_limited'];
            $issue=$this->policy->issue($phone,$nonce,$requestId,$now);$row=$issue['record'];
            if($gate['current_id']!==null)$this->query("UPDATE otp_challenge SET state='superseded',code_hash=? WHERE id=? AND state IN ('pending_delivery','active')",[OtpPolicy::ERASED_HASH,$gate['current_id']]);
            $this->query('INSERT INTO otp_challenge(id,phone_key,nonce_key,request_key,code_hash,created_at,expires_at,attempts,state) VALUES(?,?,?,?,?,?,?,?,?)',array_values($row));
            $this->persistRates($nextRates,$now);
            $this->query('UPDATE otp_subject_gate SET last_issue=?,current_id=? WHERE phone_key=?',[$now,$row['id'],$p]);
            return ['state'=>'pending_delivery','id'=>$row['id'],'expires_at'=>$row['expires_at'],'transport_code'=>$issue['transport_code']];
        },static fn(array $result):bool=>$result['state']!=='rate_limited');
    }
    /** Only trusted transport layer may acknowledge delivery. Superseded or unknown IDs are ignored. */
    public function delivery(string $id,bool $accepted,int $now):bool {
        if(!preg_match('/^[a-f0-9]{48}$/D',$id))return false;
        $initial=$this->row($id,false);if(!$initial)return false;
        return $this->tx(function()use($id,$accepted,$now,$initial){
            $g=$this->gate($initial['phone_key']);$r=$this->row($id);
            if(!$r||$g['current_id']!==$id||$r['state']!=='pending_delivery')return false;
            $this->persist($this->policy->deliveryResult($r,$accepted,$now));return true;
        });
    }
    /*
     * Final successful consumption and session creation must use the same PDO transaction.
     * Callback is an internal, trusted account service; returns a real persisted session or throws.
     * Current application has no authenticated account service, so do NOT expose this method in HTTP yet.
     */
    public function consume(string $id,string $nonce,string $code,string $verifiedDevice,string $trustedPeer,int $now,callable $issueSession):array {
        // Budget before lookup, including malformed/unknown IDs; contexts must be trusted by future ingress.
        if(!$this->admitVerification($verifiedDevice,$trustedPeer,$now))return ['verified'=>false];
        if(!preg_match('/^[a-f0-9]{48}$/D',$id))return ['verified'=>false];
        $initial=$this->row($id,false);if(!$initial)return ['verified'=>false];
        return $this->tx(function()use($id,$nonce,$code,$now,$issueSession,$initial){
            $g=$this->gate($initial['phone_key']);$r=$this->row($id);
            if(!$r||$g['current_id']!==$id)return ['verified'=>false];
            $result=$this->policy->verify($r,$nonce,$code,$now);$this->persist($result['record']);
            if(!$result['verified'])return ['verified'=>false];
            $session=$issueSession($this->db,$r['phone_key'],$r['id']);
            if(!is_string($session)||strlen($session)<32||!$this->db->inTransaction())throw new RuntimeException('session_not_committed');
            return ['verified'=>true,'session'=>$session];
        });
    }
}
