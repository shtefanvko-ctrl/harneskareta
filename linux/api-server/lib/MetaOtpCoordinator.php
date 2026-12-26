<?php
declare(strict_types=1);
namespace Kareta\Api\Auth;
use Closure;
use Throwable;

/** Internal orchestration only. Verified consentKey and clock MUST come from trusted server authority (not wired yet). */
final class MetaOtpCoordinator {
    public function __construct(private readonly OtpDeliveryClaimStore $store,
        private readonly MetaOtpDeliveryAttempt $attempt,private readonly Closure $clock,
        private readonly bool $providerEnabled=false){}
    private function time():?int{
        $value=($this->clock)();return is_int($value)&&$value>=0&&$value<=PHP_INT_MAX-300?$value:null;
    }
    /**
     * One durable claim → one attempt → one completion. Never retry on uncertain result or failed write.
     * 'submitted' is API acknowledgement only; not a proof of delivery or active OTP/session.
     * Lease, consent marker, receipt and private message contents never returned.
     */
    public function dispatchReserved(string $id,#[\SensitiveParameter] string $phone,
        #[\SensitiveParameter] string $nonce,#[\SensitiveParameter] string $code,string $consentKey):array{
        if(!$this->providerEnabled)return ['state'=>'disabled'];
        $unknown=['state'=>'uncertain'];
        if(!preg_match('/^[a-f0-9]{48}$/D',$id)||!preg_match('/^[a-f0-9]{64}$/D',$consentKey))return ['state'=>'not_claimed'];
        try{
            $start=$this->time();if($start===null)return $unknown;
            $lease=$this->store->claim($id,$phone,$nonce,$code,$consentKey,$start);
            if($lease===null)return ['state'=>'not_claimed'];
            // A delayed or regressed worker must not start sending a potentially expired code.
            $sendAt=$this->time();
            if($sendAt===null||$sendAt<$start)return $unknown;
            if($sendAt-$start>1){$this->store->finish($id,$lease,['state'=>'uncertain'],$sendAt);return $unknown;}
            $r=$this->attempt->dispatch($phone,$code,true);
            $finished=$this->time();if($finished===null||$finished<$sendAt)return $unknown;
            if(!$this->store->finish($id,$lease,$r,$finished))return $unknown;
            return ['state'=>match($r['state']??null){'accepted'=>'submitted','rejected'=>'rejected',default=>'uncertain'}];
        }catch(Throwable){return $unknown;}
    }
}
