<?php
declare(strict_types=1);
require __DIR__.'/../lib/OtpConsentBinding.php';
require __DIR__.'/../lib/WhatsAppOtpPolicy.php';
use Kareta\Api\Auth\{OtpConsentBinding as C,OtpPolicy};
function ck(bool $v):void{if(!$v)throw new RuntimeException('test failed');}
function rejects(callable $fn):void{try{$fn();}catch(InvalidArgumentException $e){ck($e->getMessage()==='invalid_otp_consent_binding');return;}throw new RuntimeException('unexpected acceptance');}
rejects(fn()=>new C('short'));
$now=10000;$p=new OtpPolicy(str_repeat('p',32));$c=new C(str_repeat('s',32));
$nonce='aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee';$request='11111111-2222-4333-8444-555555555555';$phone='+77000000000';
$row=$p->issue($phone,$nonce,$request,$now)['record'];
$e=['consent_event'=>str_repeat('c',64),'phone_key'=>$row['phone_key'],'nonce_key'=>$row['nonce_key'],'request_key'=>$row['request_key'],
 'device_key'=>$p->rateKey('device','synthetic-verified-device'),'peer_key'=>$p->rateKey('peer','ipv4:192.0.2.1'),'challenge_id'=>$row['id'],
 'policy'=>C::POLICY,'verified_at'=>$now];
$k=$c->bind($e,$now);ck(strlen($k)===64&&ctype_xdigit($k)&&$k!==$row['phone_key']&&$k!==$e['consent_event']);
ck($c->matches($e,$k,$now)&&$c->matches(array_reverse($e,true),$k,$now+119));
ck(!$c->matches($e,$k,$now+120)&&!$c->matches($e,$k,$now-1)&&!$c->matches($e,$k,-1));
ck(!$c->matches($e,str_repeat('0',64),$now));ck(!$c->matches($e,'x',$now));
ck(!(new C(str_repeat('q',32)))->matches($e,$k,$now));
foreach(['consent_event','phone_key','nonce_key','request_key','device_key','peer_key','challenge_id'] as $key){
 $bad=$e;$bad[$key]=str_repeat('a',strlen($e[$key]));ck(!$c->matches($bad,$k,$now));
 $bad=$e;$bad[$key]=$phone;rejects(fn()=>$c->bind($bad,$now));
 $bad=$e;unset($bad[$key]);rejects(fn()=>$c->bind($bad,$now));
}
$bad=$e;$bad['verified_at']=$now-1;ck(!$c->matches($bad,$k,$now));
$bad=$e;$bad['verified_at']=(string)$now;rejects(fn()=>$c->bind($bad,$now));
$bad=$e;$bad['verified_at']=$now+1;rejects(fn()=>$c->bind($bad,$now));
$bad=$e;$bad['policy']='marketing';rejects(fn()=>$c->bind($bad,$now));
$bad=$e;$bad['consent']=true;rejects(fn()=>$c->bind($bad,$now));
for($i=0;$i<128;$i++){
 $bad=$e;$bad['consent_event']=hash('sha256','other-event'.$i);ck(!$c->matches($bad,$k,$now));
}
echo "PASS purpose-specific consent correlation, phone/nonce/request/device/peer/challenge/event isolation, expiry/rotation and client assertion denial; no authority or sends\n";
