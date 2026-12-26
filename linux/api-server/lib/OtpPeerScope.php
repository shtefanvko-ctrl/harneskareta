<?php
declare(strict_types=1);
namespace Kareta\Api\Auth;
use InvalidArgumentException;

/**
 * Internal normalization of a server-observed direct connection, not an IP extractor
 * for arbitrary headers. Disabled unless the deployment has proven direct-peer
 * semantics. A proxied/tunnel route needs its own authenticated ingress configuration.
 * Result is transient input to OtpPolicy::rateKey; it is not an account/device proof.
 */
final class OtpPeerScope {
    public static function direct(#[\SensitiveParameter] string $remoteAddress,bool $directPeerProven=false):string {
        if(!$directPeerProven||strlen($remoteAddress)>45||!preg_match('/\A[0-9A-Fa-f:.]{2,45}\z/D',$remoteAddress))
            self::bad();
        $packed=inet_pton($remoteAddress);
        if($packed===false)self::bad();
        if(strlen($packed)===16&&substr($packed,0,12)===str_repeat("\0",10)."\xff\xff")$packed=substr($packed,12,4);
        if(strlen($packed)===4){
            $a=ord($packed[0]);$b=ord($packed[1]);
            if($a===0||$a===127||$a>=224||($a===169&&$b===254))self::bad();
            return 'ipv4:'.inet_ntop($packed);
        }
        if(strlen($packed)!==16)self::bad();
        $a=ord($packed[0]);$b=ord($packed[1]);
        // Reject non-routable loopback/unspecified, deprecated IPv4-compatible forms,
        // multicast and link-local peers; private direct LAN still permitted.
        if(substr($packed,0,12)===str_repeat("\0",12)||$a===255||($a===254&&($b&192)===128))self::bad();
        // Aggregate IPv6 privacy-address rotation within a /64, bounded peer-rate gate.
        return 'ipv6-prefix64:'.bin2hex(substr($packed,0,8));
    }
    private static function bad():never {throw new InvalidArgumentException('unverified_otp_peer');}
}
