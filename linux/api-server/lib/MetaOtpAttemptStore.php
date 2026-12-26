<?php
declare(strict_types=1);
namespace Kareta\Api\Auth;
use PDO;
use RuntimeException;
use Throwable;

/** Internal contract, real SQL store and isolated test doubles only. */
interface OtpDeliveryClaimStore {
    public function claim(string $id,#[\SensitiveParameter] string $phone,#[\SensitiveParameter] string $nonce,
                          #[\SensitiveParameter] string $code,string $consentKey,int $now):?string;
    public function finish(string $id,#[\SensitiveParameter] string $lease,array $receipt,int $now):bool;
}
/** Internal, separate owner store; no HTTP route. All claims use the same lock order as OtpStore. */
final class MetaOtpAttemptStore implements OtpDeliveryClaimStore {
    public function __construct(private readonly PDO $db,private readonly OtpPolicy $policy){}
    private function q(string $sql,array $args=[]):\PDOStatement{
        $s=$this->db->prepare($sql);$s->execute($args);return $s;
    }
    private function tx(callable $f):mixed{
        if($this->db->inTransaction())throw new RuntimeException('nested_transaction');
        $this->db->beginTransaction();
        try{$r=$f();$this->db->commit();return $r;}
        catch(Throwable $e){if($this->db->inTransaction())$this->db->rollBack();throw $e;}
    }
    private function initial(string $id):?string{
        if(!preg_match('/^[a-f0-9]{48}$/D',$id))return null;
        $p=$this->q('SELECT phone_key FROM otp_challenge WHERE id=?',[$id])->fetchColumn();
        return is_string($p)?$p:null;
    }
    private function lock(string $phone,string $id):array{
        $g=$this->q('SELECT current_id FROM otp_subject_gate WHERE phone_key=? FOR UPDATE',[$phone])->fetch(PDO::FETCH_ASSOC);
        $r=$this->q('SELECT * FROM otp_challenge WHERE id=? FOR UPDATE',[$id])->fetch(PDO::FETCH_ASSOC);
        if(!$g||!$r||$r['phone_key']!==$phone)throw new RuntimeException('challenge_missing');
        foreach(['created_at','expires_at','attempts'] as $k)$r[$k]=(int)$r[$k];
        return [$g['current_id'],$r];
    }
    /**
     * consentKey MUST be derived by future trusted ingress from an explicit, verified recipient consent;
     * a client-supplied digest is NOT consent. No authority exists yet.
     * Commit once before calling transport. Unknown/crashed worker is never re-claimed.
     */
    public function claim(string $id,#[\SensitiveParameter] string $phone,#[\SensitiveParameter] string $nonce,
                          #[\SensitiveParameter] string $code,string $consentKey,int $now):?string{
        if(!preg_match('/^[a-f0-9]{64}$/D',$consentKey)||$now<0||($subject=$this->initial($id))===null)return null;
        return $this->tx(function()use($id,$phone,$nonce,$code,$consentKey,$now,$subject){
            [$current,$r]=$this->lock($subject,$id);
            if($current!==$id||$r['expires_at']-$now<10||!$this->policy->matchesPendingDelivery($r,$phone,$nonce,$code,$now))return null;
            $existing=$this->q('SELECT challenge_id FROM otp_provider_attempt WHERE challenge_id=? FOR UPDATE',[$id])->fetchColumn();
            if($existing!==false)return null;
            $lease=bin2hex(random_bytes(32));
            $this->q("INSERT INTO otp_provider_attempt(challenge_id,lease_hash,consent_key,claimed_at,state) VALUES(?,?,?,?,'dispatching')",
                [$id,hash('sha256',$lease),$consentKey,$now]);
            return $lease;
        });
    }
    /** Receipt state is validated by MetaOtpTemplateContract. Accepted means API acknowledgement, not handset delivery. */
    public function finish(string $id,#[\SensitiveParameter] string $lease,array $receipt,int $now):bool{
        $state=$receipt['state']??null;$key=$receipt['receipt_key']??null;
        if(!in_array($state,['accepted','rejected','uncertain'],true)||
           ($state==='accepted'?(!is_string($key)||!preg_match('/^[a-f0-9]{64}$/D',$key)):$key!==null)||
           !preg_match('/^[a-f0-9]{64}$/D',$lease)||$now<0||($subject=$this->initial($id))===null)return false;
        return $this->tx(function()use($id,$lease,$state,$key,$now,$subject){
            [$current,$r]=$this->lock($subject,$id);
            $a=$this->q('SELECT lease_hash,claimed_at,state FROM otp_provider_attempt WHERE challenge_id=? FOR UPDATE',[$id])->fetch(PDO::FETCH_ASSOC);
            if(!$a||$a['state']!=='dispatching'||$now<(int)$a['claimed_at']||!hash_equals($a['lease_hash'],hash('sha256',$lease)))return false;
            $this->q('UPDATE otp_provider_attempt SET state=?,finished_at=?,receipt_key=? WHERE challenge_id=?',[$state,$now,$key,$id]);
            // Do not activate a superseded challenge or override another terminal decision.
            if($current===$id&&$r['state']==='pending_delivery'){
                $r=$this->policy->deliveryResult($r,$state==='accepted',$now);
                $this->q('UPDATE otp_challenge SET state=?,code_hash=? WHERE id=?',[$r['state'],$r['code_hash'],$id]);
            }
            return true;
        });
    }
}
