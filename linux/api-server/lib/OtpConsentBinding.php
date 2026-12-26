<?php
declare(strict_types=1);
namespace Kareta\Api\Auth;
use InvalidArgumentException;

/**
 * Internal purpose-specific correlation of an ALREADY verified consent event.
 * This class is not a consent authority: event, subject, device and peer keys MUST
 * be independently authenticated by a future trusted ingress/service.
 * Nothing from the public JSON request can directly supply any of these values.
 * No persistence, provider call or session issuance here.
 */
final class OtpConsentBinding {
    public const POLICY='whatsapp-otp-v1';
    public const MAX_AGE=120;
    public function __construct(#[\SensitiveParameter] private readonly string $secret){
        if(strlen($secret)<32)self::bad();
    }
    /** Exact six opaque identifiers + one challenge, purpose, policy and event time. */
    public function bind(#[\SensitiveParameter] array $verified,int $now):string {
        $keys=array_keys($verified);sort($keys,SORT_STRING);
        if($keys!==['challenge_id','consent_event','device_key','nonce_key','peer_key','phone_key','policy','request_key','verified_at']||
           $now<0||$now>PHP_INT_MAX-self::MAX_AGE||
           !is_int($verified['verified_at'])||$verified['verified_at']<0||
           $now<$verified['verified_at']||$now-$verified['verified_at']>=self::MAX_AGE||
           $verified['policy']!==self::POLICY)self::bad();
        foreach(['consent_event','device_key','nonce_key','peer_key','phone_key','request_key'] as $k){
            if(!is_string($verified[$k])||!preg_match('/\A[a-f0-9]{64}\z/D',$verified[$k]))self::bad();
        }
        if(!is_string($verified['challenge_id'])||!preg_match('/\A[a-f0-9]{48}\z/D',$verified['challenge_id']))self::bad();
        $canonical=['kareta-otp-consent-binding-v1',self::POLICY,$verified['consent_event'],$verified['phone_key'],
            $verified['nonce_key'],$verified['request_key'],$verified['device_key'],$verified['peer_key'],
            $verified['challenge_id'],$verified['verified_at']];
        return hash_hmac('sha256',json_encode($canonical,JSON_THROW_ON_ERROR),$this->secret);
    }
    public function matches(#[\SensitiveParameter] array $verified,#[\SensitiveParameter] string $binding,int $now):bool{
        if(!preg_match('/\A[a-f0-9]{64}\z/D',$binding))return false;
        try{return hash_equals($this->bind($verified,$now),$binding);}catch(InvalidArgumentException){return false;}
    }
    private static function bad():never{throw new InvalidArgumentException('invalid_otp_consent_binding');}
}
