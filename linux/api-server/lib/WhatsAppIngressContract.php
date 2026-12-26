<?php
declare(strict_types=1);
namespace Kareta\Api\Auth;
use InvalidArgumentException;

/**
 * Pure internal v1 request validation, not a public HTTP route or proof of consent.
 * The Android client emits a flat ASCII JSON object; reject escaped strings, duplicates,
 * extra keys, nested data, numeric coercion and any noncanonical credential shape.
 * A future trusted ingress must bound reads before invoking this parser, verify the
 * device/peer and consent separately, and never expose its return value or raw input.
 */
final class WhatsAppIngressContract {
    public const MAX_BODY=2048;
    private const REQUEST='auth.whatsapp.request';
    private const VERIFY='auth.whatsapp.verify';
    private const WS='[ \t\r\n]*';
    // Three exact string fields; no client authority fields, backslashes or Unicode aliases.
    private const FIELD='"([a-z_]{1,32})"'.self::WS.':'.self::WS.'"([A-Za-z0-9+._~-]{1,160})"';
    private static function bad():never {throw new InvalidArgumentException('invalid_otp_request');}
    public static function parse(string $action,string $method,string $contentType,
        #[\SensitiveParameter] string $body):array {
        if($method!=='POST'||!in_array($action,[self::REQUEST,self::VERIFY],true)||
           strlen($body)>self::MAX_BODY||strlen($body)===0||
           strlen($contentType)>64||!preg_match('~\Aapplication/json(?:[ \t]*;[ \t]*charset[ \t]*=[ \t]*UTF-8)?\z~iD',$contentType))
            self::bad();
        $w=self::WS;$f=self::FIELD;
        if(!preg_match('/\A'.$w.'\{'.$w.$f.$w.','.$w.$f.$w.','.$w.$f.$w.'\}'.$w.'\z/D',$body,$m))
            self::bad();
        $out=[];
        for($i=1;$i<=5;$i+=2){
            if(array_key_exists($m[$i],$out))self::bad();
            $out[$m[$i]]=$m[$i+1];
        }
        $keys=array_keys($out);sort($keys,SORT_STRING);
        $expected=$action===self::REQUEST?['client_nonce','idempotency_key','phone']:['challenge_id','client_nonce','code'];
        if($keys!==$expected||!self::opaque($out['client_nonce']))self::bad();
        if($action===self::REQUEST){
            if(!self::opaque($out['idempotency_key'])||!preg_match('/\A\+[1-9][0-9]{7,14}\z/D',$out['phone']))self::bad();
        }elseif(!preg_match('/\A[a-f0-9]{48}\z/D',$out['challenge_id'])||!preg_match('/\A[0-9]{6}\z/D',$out['code']))self::bad();
        // Canonical result keys only; no unchecked values may reach the OTP store.
        ksort($out,SORT_STRING);return $out;
    }
    private static function opaque(string $v):bool {
        return (bool)preg_match('/\A[A-Za-z0-9._~-]{16,128}\z/D',$v);
    }
    /** Current public capability stays disabled. No request or session is implied. */
    public static function disabledCapability():array {return ['version'=>1,'enabled'=>false];}
}
