<?php
declare(strict_types=1);
require __DIR__.'/../lib/OtpDeviceProof.php';
use Kareta\Api\Auth\OtpDeviceProof as P;
function ck(bool $v):void{if(!$v)throw new RuntimeException('test failed');}
$pair=sodium_crypto_sign_seed_keypair(str_repeat("\x11",32));
$secret=sodium_crypto_sign_secretkey($pair);$pub=bin2hex(sodium_crypto_sign_publickey($pair));
$other=sodium_crypto_sign_seed_keypair(str_repeat("\x22",32));$otherPub=bin2hex(sodium_crypto_sign_publickey($other));
$nonce=hash('sha256','synthetic-server-reservation');$action='auth.whatsapp.request';
$body=hash('sha256','{"phone":"+77000000000","idempotency_key":"synthetic","client_nonce":"synthetic"}');$at=10000;
$msg=P::message($pub,$nonce,$action,$body,$at);ck($msg==="kareta-otp-device-proof-v1\n$pub\n$nonce\n$action\n$body\n10000\n");
$sig=bin2hex(sodium_crypto_sign_detached($msg,$secret));
// Independent Python cryptography Ed25519 fixture for the exact canonical bytes.
ck($pub==='d04ab232742bb4ab3a1368bd4615e4e6d0224ab71a016baf8520a332c9778737');
ck(hash('sha256',$msg)==='dc03c76e0b0e680689bad1ec42c54bf65e3a3b99094521b886b5fba48c532529');
ck($sig==='06f5d8902e8eba382fe92d0ec26699a6c38316d31aae940042e0a4a5798e8f7bab80a87bbd1b2a016068e4e5c9f11d7ecb293ba975e191322396776c6a910800');
ck(P::verify($pub,$nonce,$action,$body,$at,$at,$sig));
ck(P::verify($pub,$nonce,$action,$body,$at,$at+59,$sig));
ck(!P::verify($pub,$nonce,$action,$body,$at,$at+60,$sig));
ck(!P::verify($pub,$nonce,$action,$body,$at,$at-1,$sig));
ck(!P::verify($otherPub,$nonce,$action,$body,$at,$at,$sig));
ck(!P::verify($pub,$nonce,'auth.whatsapp.verify',$body,$at,$at,$sig));
ck(!P::verify($pub,$nonce,$action,hash('sha256','other body'),$at,$at,$sig));
ck(!P::verify($pub,$nonce,$action,$body,$at+1,$at+1,$sig));
ck(!P::verify($pub,str_repeat('b',64),$action,$body,$at,$at,$sig));
ck(!P::verify(str_repeat('0',64),$nonce,$action,$body,$at,$at,$sig));
ck(!P::verify($pub,str_repeat('0',64),$action,$body,$at,$at,$sig));
ck(!P::verify($pub,$nonce,'auth.whatsapp.request'."\nother",$body,$at,$at,$sig));
foreach(['0',str_repeat('0',128),str_repeat('g',128),str_repeat('a',127),str_repeat('a',129),strtoupper($sig)] as $bad)ck(!P::verify($pub,$nonce,$action,$body,$at,$at,$bad));
for($i=0;$i<128;$i++){$altered=$sig;$altered[$i]=$sig[$i]==='a'?'b':'a';ck(!P::verify($pub,$nonce,$action,$body,$at,$at,$altered));}
ck(!P::verify($pub,$nonce,$action,$body,-1,0,$sig));
ck(!P::verify($pub,$nonce,$action,$body,PHP_INT_MAX,PHP_INT_MAX,$sig));
sodium_memzero($secret);sodium_memzero($pair);sodium_memzero($other);
echo "PASS signed registered-key scope, action/body/challenge isolation, deadline, 128 signature hex alterations; no enrollment or replay claim\n";
