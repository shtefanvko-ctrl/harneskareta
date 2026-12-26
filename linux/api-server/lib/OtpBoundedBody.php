<?php
declare(strict_types=1);
namespace Kareta\Api\Auth;
use InvalidArgumentException;

/** Internal adapter for a server-owned request-body stream. No route or I/O to a live service.
 * The deployed web server must separately cap request size and body read duration.
 * Never read a user-supplied filename, URL or stream wrapper here.
 */
final class OtpBoundedBody {
    public static function parse(string $action,string $method,string $mediaType,
        ?string $declaredLength,?string $contentEncoding,#[\SensitiveParameter] mixed $stream):array {
        if($method!=='POST'||!in_array($action,['auth.whatsapp.request','auth.whatsapp.verify'],true)||
           ($contentEncoding!==null&&$contentEncoding!=='identity')||
           !is_resource($stream)||get_resource_type($stream)!=='stream')
            self::bad();
        if($declaredLength!==null){
            if(!preg_match('/\A[1-9][0-9]{0,3}\z/D',$declaredLength)||
                (int)$declaredLength>WhatsAppIngressContract::MAX_BODY)self::bad();
        }
        $raw='';$cap=WhatsAppIngressContract::MAX_BODY;
        try {
            while(!feof($stream)){
                $remaining=$cap+1-strlen($raw);
                if($remaining<=0)self::bad();
                // Read one sentinel byte at most beyond limit; reject stalled, truncated and oversized bodies.
                $part=@fread($stream,min(512,$remaining));
                if($part===false||($part===''&&!feof($stream)))self::bad();
                $raw.=$part;
                if(strlen($raw)>$cap)self::bad();
            }
            if($declaredLength!==null&&strlen($raw)!==(int)$declaredLength)self::bad();
            return WhatsAppIngressContract::parse($action,$method,$mediaType,$raw);
        }finally{
            // Ephemeral input; do not log/store it or claim guaranteed PHP memory erasure.
            unset($raw,$part);
        }
    }
    private static function bad():never {throw new InvalidArgumentException('invalid_otp_request');}
}
