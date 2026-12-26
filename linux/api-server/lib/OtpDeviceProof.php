<?php
declare(strict_types=1);
namespace Kareta\Api\Auth;
use InvalidArgumentException;
use SodiumException;

/**
 * Pure detached Ed25519 proof-of-possession contract. The key and one-time
 * challenge MUST be retrieved from a verified server-owned registry, not
 * trusted from client input. This does not establish enrollment, consent,
 * account authority, app attestation, or one-time consumption. No route.
 */
final class OtpDeviceProof {
    public const TTL=60;

    /** Internal canonical bytes for a reserved, single-use server challenge. */
    public static function message(string $registeredPublicKey,string $serverChallenge,
        string $action,#[\SensitiveParameter] string $requestBodyDigest,int $issuedAt):string {
        if(!preg_match('/\A[a-f0-9]{64}\z/D',$registeredPublicKey)||
           $registeredPublicKey===str_repeat('0',64)||
           !preg_match('/\A[a-f0-9]{64}\z/D',$serverChallenge)||
           $serverChallenge===str_repeat('0',64)||
           !in_array($action,['auth.whatsapp.request','auth.whatsapp.verify'],true)||
           !preg_match('/\A[a-f0-9]{64}\z/D',$requestBodyDigest)||
           $issuedAt<0||$issuedAt>PHP_INT_MAX-self::TTL)self::bad();
        // All fields have a strict ASCII alphabet that cannot contain LF.
        return implode("\n",['kareta-otp-device-proof-v1',$registeredPublicKey,$serverChallenge,$action,$requestBodyDigest,(string)$issuedAt])."\n";
    }
    /**
     * Nonce freshness only; caller must atomically consume the server-reserved
     * challenge before any OTP operation. Never accept a public key or timestamp
     * declared by the request in place of registered server state.
     */
    public static function verify(string $registeredPublicKey,string $serverChallenge,string $action,
        #[\SensitiveParameter] string $requestBodyDigest,int $issuedAt,int $now,
        #[\SensitiveParameter] string $signatureHex):bool {
        if($now<$issuedAt||$now<0||$issuedAt<0||$now-$issuedAt>=self::TTL||
           !preg_match('/\A[a-f0-9]{128}\z/D',$signatureHex))return false;
        try {
            $message=self::message($registeredPublicKey,$serverChallenge,$action,$requestBodyDigest,$issuedAt);
            return sodium_crypto_sign_verify_detached(hex2bin($signatureHex),$message,hex2bin($registeredPublicKey));
        }catch(InvalidArgumentException|SodiumException){return false;}
    }
    private static function bad():never{throw new InvalidArgumentException('invalid_otp_device_proof');}
}
