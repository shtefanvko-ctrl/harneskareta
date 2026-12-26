<?php
declare(strict_types=1);
namespace Kareta\Api\Auth;

use InvalidArgumentException;
use RuntimeException;

/** Internal transport with no default activation. Never call from a public route before the OTP/consent gates. */
interface MetaOtpTransport {
    /** @return array{status:int,content_type:string,body:string} or throw on uncertain transport. */
    public function post(string $endpoint,#[\SensitiveParameter] string $body):array;
}

final class MetaOtpTransportPolicy {
    public const MAX_REQUEST=4096;
    public const MAX_RESPONSE=32768;
    public static function validate(string $url,#[\SensitiveParameter] string $body,#[\SensitiveParameter] string $token):void {
        if(!preg_match('~^https://graph\.facebook\.com/v[1-9][0-9]\.0/[0-9]{5,32}/messages$~D',$url)||
           strlen($body)<2||strlen($body)>self::MAX_REQUEST||
           !preg_match('/^[A-Za-z0-9._~-]{16,2048}$/D',$token))
            throw new InvalidArgumentException('invalid_transport_configuration');
    }
    /** Bound received bytes even when Content-Length is absent or deceptive. */
    public static function append(string &$target,#[\SensitiveParameter] string $chunk):int {
        if(strlen($target)>self::MAX_RESPONSE||strlen($chunk)>self::MAX_RESPONSE-strlen($target))return 0;
        $target.=$chunk;return strlen($chunk);
    }
}

final class MetaOtpCurlTransport implements MetaOtpTransport {
    public function __construct(#[\SensitiveParameter] private readonly string $token,
                                private readonly bool $ownerProviderEnabled=false){}
    public function post(string $endpoint,#[\SensitiveParameter] string $body):array {
        if(!$this->ownerProviderEnabled)throw new RuntimeException('provider_disabled');
        MetaOtpTransportPolicy::validate($endpoint,$body,$this->token);
        if(!extension_loaded('curl'))throw new RuntimeException('provider_transport_unavailable');
        $handle=curl_init($endpoint);if($handle===false)throw new RuntimeException('provider_transport_unavailable');
        $data='';$headers=0;
        try {
            $opts=[
                CURLOPT_POST=>true,CURLOPT_POSTFIELDS=>$body,
                CURLOPT_HTTPHEADER=>['Content-Type: application/json','Accept: application/json','Authorization: Bearer '.$this->token],
                CURLOPT_FOLLOWLOCATION=>false,CURLOPT_MAXREDIRS=>0,CURLOPT_PROTOCOLS=>CURLPROTO_HTTPS,
                CURLOPT_SSL_VERIFYPEER=>true,CURLOPT_SSL_VERIFYHOST=>2,CURLOPT_PROXY=>'',
                CURLOPT_CONNECTTIMEOUT_MS=>3000,CURLOPT_TIMEOUT_MS=>8000,CURLOPT_NOSIGNAL=>true,
                CURLOPT_VERBOSE=>false,CURLOPT_HEADER=>false,CURLOPT_RETURNTRANSFER=>false,
                CURLOPT_HEADERFUNCTION=>static function($unused,string $line)use(&$headers):int{
                    $headers+=strlen($line);return $headers<=32768?strlen($line):0;
                },
                CURLOPT_WRITEFUNCTION=>static function($unused,string $chunk)use(&$data):int{
                    return MetaOtpTransportPolicy::append($data,$chunk);
                }
            ];
            if(!curl_setopt_array($handle,$opts)||curl_exec($handle)!==true)
                throw new RuntimeException('provider_transport_uncertain');
            $status=curl_getinfo($handle,CURLINFO_RESPONSE_CODE);$type=curl_getinfo($handle,CURLINFO_CONTENT_TYPE);
            // Never expose curl_error(), headers, Authorization or raw body in an error.
            if(!is_int($status)||!is_string($type))throw new RuntimeException('provider_transport_uncertain');
            return ['status'=>$status,'content_type'=>$type,'body'=>$data];
        } finally {curl_close($handle);}
    }
    public function __debugInfo():array{return ['provider'=>'WhatsApp Business Cloud API','enabled'=>$this->ownerProviderEnabled];}
}

/** A one-attempt transport primitive. Persistence/consent gates must issue a fresh internal authorization before calling it. */
final class MetaOtpDeliveryAttempt {
    public function __construct(private readonly MetaOtpTemplateContract $contract,private readonly MetaOtpTransport $transport){}
    public function dispatch(#[\SensitiveParameter] string $phone,#[\SensitiveParameter] string $code,bool $trustedFreshConsent):array {
        if(!$trustedFreshConsent)return ['state'=>'disabled'];
        // Build/validate before handing clear data to the only outbound transport.
        $body=$this->contract->body($phone,$code);
        try {
            $r=$this->transport->post($this->contract->endpoint(),$body);
            if(!is_int($r['status']??null)||!is_string($r['content_type']??null)||!is_string($r['body']??null))
                return ['state'=>'uncertain'];
            return $this->contract->receipt($r['status'],$r['content_type'],$r['body'],$phone);
        } catch(\Throwable) {
            return ['state'=>'uncertain']; // no auto-retry even if response is lost
        }
    }
}
