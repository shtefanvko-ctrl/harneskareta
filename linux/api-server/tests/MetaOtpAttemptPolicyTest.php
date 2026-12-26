<?php
declare(strict_types=1);
require __DIR__.'/../lib/WhatsAppOtpPolicy.php';
require __DIR__.'/../lib/MetaOtpAttemptStore.php';
use Kareta\Api\Auth\OtpPolicy;
function ck(bool $v):void{if(!$v)throw new RuntimeException('assertion failed');}
$p=new OtpPolicy(str_repeat('s',32));$phone='+77000000001';$nonce=str_repeat('n',24);$req=str_repeat('i',24);
$x=$p->issue($phone,$nonce,$req,1000);$r=$x['record'];$code=$x['transport_code'];$bad=$code==='000000'?'111111':'000000';
ck($p->matchesPendingDelivery($r,$phone,$nonce,$code,1000));
ck(!$p->matchesPendingDelivery($r,'+77000000002',$nonce,$code,1000));
ck(!$p->matchesPendingDelivery($r,$phone,str_repeat('h',24),$code,1000));
ck(!$p->matchesPendingDelivery($r,$phone,$nonce,$bad,1000));
ck(!$p->matchesPendingDelivery($r,$phone,$nonce,$code,999));
ck(!$p->matchesPendingDelivery($r,$phone,$nonce,$code,1300));
ck(!$p->matchesPendingDelivery($p->deliveryResult($r,true,1001),$phone,$nonce,$code,1001));
ck(!$p->matchesPendingDelivery($p->deliveryResult($r,false,1001),$phone,$nonce,$code,1001));
echo "PASS pending delivery binds recipient, nonce, code, expiry and state; real SQL claim/finish fixture pending\n";
