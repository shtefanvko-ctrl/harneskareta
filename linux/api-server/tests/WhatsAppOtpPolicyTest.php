<?php
declare(strict_types=1);require __DIR__.'/../lib/WhatsAppOtpPolicy.php';
use Kareta\Api\Auth\OtpPolicy;
function ck(bool $b):void{if(!$b)throw new RuntimeException('assertion failed');}
function rejects(callable $f):void{try{$f();}catch(InvalidArgumentException|RuntimeException){return;}throw new RuntimeException('expected exception');}
$p=new OtpPolicy(str_repeat('q',32));$n=str_repeat('n',24);$req=str_repeat('i',24);$now=1000;
$x=$p->issue('+77000000001',$n,$req,$now);$r=$x['record'];$code=$x['transport_code'];
ck(preg_match('/^[0-9]{6}$/D',$code)===1);ck($r['expires_at']===1300);ck(!array_key_exists('code',$r)&&!str_contains(json_encode($r),'+77000000001'));
ck(!$p->verify($r,$n,$code,1001)['verified']);$fail=$p->deliveryResult($r,false,1001);ck(!$p->verify($fail,$n,$code,1002)['verified']);ck($fail['code_hash']===OtpPolicy::ERASED_HASH);
$r=$p->deliveryResult($r,true,1001);rejects(fn()=>$p->deliveryResult($r,true,1001));
ck(!$p->verify($r,'wrong',$code,1002)['verified']);ck($p->verify($r,'wrong',$code,1002)['record']['attempts']===0);
$wrong=$code==='000000'?'111111':'000000';$v=$p->verify($r,$n,$wrong,1002);ck(!$v['verified']&&$v['record']['attempts']===1);
$good=$p->verify($v['record'],$n,$code,1003);ck($good['verified']&&$good['record']['state']==='consumed'&&$good['record']['code_hash']===OtpPolicy::ERASED_HASH);ck(!$p->verify($good['record'],$n,$code,1004)['verified']);
ck($p->verify($r,$n,$code,1300)['record']['state']==='expired'&&$p->verify($r,$n,$code,1300)['record']['code_hash']===OtpPolicy::ERASED_HASH);ck(!$p->verify($r,$n,$code,999)['verified']);
for($i=1;$i<=5;$i++){$v=$p->verify($r,$n,$wrong,1002);$r=$v['record'];ck(!$v['verified']&&$r['attempts']===$i);}ck($r['state']==='locked'&&$r['code_hash']===OtpPolicy::ERASED_HASH&&!$p->verify($r,$n,$code,1003)['verified']);
$y=$p->issue('+77000000001',$n,$req,$now);ck($y['record']['id']!==$x['record']['id']);ck($y['record']['phone_key']===$x['record']['phone_key']);ck($y['record']['code_hash']!==$x['record']['code_hash']);
rejects(fn()=>$p->issue('garbage',$n,$req,$now));rejects(fn()=>$p->issue('+77000000001','short',$req,$now));rejects(fn()=>$p->issue('+77000000001',$n,'short',$now));
echo "PASS OTP challenge HMAC-only record, delivery gate, TTL, nonce binding, 5 attempts, single consumption, no provider/session\n";
ck(OtpPolicy::rollingIssueTimes('[]',0,2580,3)===[2580]);
ck(OtpPolicy::rollingIssueTimes('[2580,2640]',2640,2700,3)===[2580,2640,2700]);
ck(OtpPolicy::rollingIssueTimes('[2580,2640,2700]',2700,2760,3)===null);
ck(OtpPolicy::rollingIssueTimes('[2580,2640,2700]',2700,3480,3)===[2640,2700,3480]);
ck(OtpPolicy::rollingIssueTimes('[2580,2640,2700]',2700,2699,3)===null);
rejects(fn()=>OtpPolicy::rollingIssueTimes('[2700,2640]',2700,2760,3));
rejects(fn()=>OtpPolicy::rollingIssueTimes('[2701]',2700,2760,3));
rejects(fn()=>OtpPolicy::rollingIssueTimes('[2580,2640,2700,2700]',2700,2760,3));
echo "PASS exact rolling cap across wall-clock boundary, clock rollback, corrupt history rejected\n";
$times=array_fill(0,120,5000);
ck(OtpPolicy::rollingIssueTimes(json_encode($times),5000,5899,120)===null);
ck(OtpPolicy::rollingIssueTimes(json_encode($times),5000,5900,120)===[5900]);
ck($p->rateKey('verify_device','fixture')!==$p->rateKey('device','fixture'));
ck($p->rateKey('verify_peer','fixture')!==$p->rateKey('peer','fixture'));
echo "PASS separate verification scope and bounded 120-attempt rolling history\n";
// A seeded independent rolling-window reference across dense bursts and wall-clock boundaries.
mt_srand(81472);
foreach([3,10,20,30,120] as $limit){
  $history=[];$last=0;$now=1000;$accepted=[];
  for($i=0;$i<2500;$i++){
    $now+=mt_rand(0,35);
    $within=array_values(array_filter($accepted,static fn(int $t):bool=>$t>$now-900));
    $expected=count($within)<$limit?[...$within,$now]:null;
    $actual=OtpPolicy::rollingIssueTimes(json_encode($history),$last,$now,$limit);
    ck($actual===$expected);
    if($actual!==null){$accepted[]=$now;$history=$actual;$last=$now;}
  }
}
foreach(['{"0":5000}','[5000.0]','["5000"]','[true]','[{}]','null','[','[5001]','[]'] as $malformed)
  rejects(fn()=>OtpPolicy::rollingIssueTimes($malformed,5000,5001,3));
echo "PASS 12500 independent reference transitions and malformed JSON/corrupt history rejection\n";

$corrupt=$x['record'];$corrupt['code_hash']=OtpPolicy::ERASED_HASH;rejects(fn()=>$p->deliveryResult($corrupt,true,1001));
$corrupt=$good['record'];$corrupt['code_hash']=$x['record']['code_hash'];rejects(fn()=>$p->verify($corrupt,$n,$code,1004));
echo "PASS terminal digest erasure, impossible state/hash combinations fail closed\n";

$stale=$p->verify($x['record'],$n,$code,1300);ck(!$stale['verified']&&$stale['record']['state']==='expired'&&$stale['record']['code_hash']===OtpPolicy::ERASED_HASH);
