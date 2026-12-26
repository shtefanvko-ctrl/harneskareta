<?php
declare(strict_types=1);
namespace Kareta\Api\Hermes;
use RuntimeException;

final class HermesCipher {
    public function __construct(private readonly string $key) {
        if(strlen($key)!==SODIUM_CRYPTO_SECRETBOX_KEYBYTES)throw new RuntimeException('invalid_encryption_key');
    }
    public function seal(ChannelEvent $event):string {
        if($event->kind!=='message')throw new RuntimeException('not_message');
        $nonce=random_bytes(SODIUM_CRYPTO_SECRETBOX_NONCEBYTES);
        return $nonce.sodium_crypto_secretbox($event->id.$event->body,$nonce,$this->key);
    }
    public function open(string $expectedId,string $sealed):string {
        $n=SODIUM_CRYPTO_SECRETBOX_NONCEBYTES;
        if(!preg_match('/^[a-f0-9]{64}$/D',$expectedId)||strlen($sealed)<$n+SODIUM_CRYPTO_SECRETBOX_MACBYTES+64||strlen($sealed)>4200)
            throw new RuntimeException('invalid_ciphertext');
        $body=sodium_crypto_secretbox_open(substr($sealed,$n),substr($sealed,0,$n),$this->key);
        if($body===false||!hash_equals($expectedId,substr($body,0,64)))throw new RuntimeException('invalid_ciphertext');
        return substr($body,64);
    }
}
