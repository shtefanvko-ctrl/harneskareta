<?php
declare(strict_types=1);
require __DIR__.'/../lib/WhatsAppOtpPolicy.php';
require __DIR__.'/../lib/WhatsAppOtpStore.php';
require __DIR__.'/../lib/OtpExpirySweep.php';
require __DIR__.'/../lib/MetaOtpAttemptStore.php';
use Kareta\Api\Auth\{OtpPolicy,OtpStore,OtpExpirySweep,MetaOtpAttemptStore};
if(getenv('GITHUB_ACTIONS')!=='true'||getenv('RUNNER_ENVIRONMENT')!=='github-hosted'||$argc!==2)throw new RuntimeException('hosted fixture only');
$cfg=json_decode(file_get_contents($argv[1]),true,8,JSON_THROW_ON_ERROR);
function conn(string $user,string $secret):PDO{return new PDO('mysql:unix_socket=/run/mysqld/mysqld.sock;dbname=kareta_microcore_api;charset=utf8mb4',$user,$secret,[PDO::ATTR_ERRMODE=>PDO::ERRMODE_EXCEPTION,PDO::ATTR_EMULATE_PREPARES=>false]);}
function ck(bool $v):void{if(!$v)throw new RuntimeException('assertion failed');}
function rejects(callable $f):void{try{$f();}catch(PDOException|RuntimeException){return;}throw new RuntimeException('expected rejection');}
$db=conn('otp_expiry_writer_fixture',$cfg['writer']);$maintenance=conn('otp_expiry_maint_fixture',$cfg['maint']);
$p=new OtpPolicy(str_repeat('w',32));$otp=new OtpStore($db,$p);$sweep=new OtpExpirySweep($maintenance);$n=str_repeat('n',24);
$now=20000;$new=[];
for($i=0;$i<4;$i++){$phone='+7700000800'.$i;$t=$i===3?$now+100:$now;$r=$otp->request($phone,$n,'expiry-fixture-req-'.$i,'expiry-device','expiry-peer',$t);
    ck(isset($r['transport_code']));$new[]=$r;if($i===1)ck($otp->delivery($r['id'],true,$t+1));if($i===2)ck($otp->delivery($r['id'],false,$t+1));}
// Exercise both orders of delivery completion and the expiry sweep at the exact deadline.
$provider=new MetaOtpAttemptStore($db,$p);$consent=str_repeat('d',64);
$late=$otp->request('+77000008004',$n,'expiry-fixture-late','expiry-provider-device','expiry-provider-peer',$now);
$early=$otp->request('+77000008005',$n,'expiry-fixture-early','expiry-provider-device','expiry-provider-peer',$now);
ck(isset($late['transport_code'],$early['transport_code']));
$lateLease=$provider->claim($late['id'],'+77000008004',$n,$late['transport_code'],$consent,$now+1);
$earlyLease=$provider->claim($early['id'],'+77000008005',$n,$early['transport_code'],$consent,$now+1);
ck(is_string($lateLease)&&is_string($earlyLease));
ck($provider->finish($early['id'],$earlyLease,['state'=>'accepted','receipt_key'=>str_repeat('d',64)],$now+2));
$receiptBefore=$db->query("SELECT * FROM otp_provider_attempt ORDER BY challenge_id")->fetchAll(PDO::FETCH_ASSOC);
$before=$db->query("SELECT * FROM otp_challenge ORDER BY id")->fetchAll(PDO::FETCH_ASSOC);$prior=[];foreach($before as $r)$prior[$r['id']]=$r;
$cut=$now+300;$expected=0;foreach($prior as $r)if(in_array($r['state'],['pending_delivery','active'],true)&&(int)$r['expires_at']<=$cut)++$expected;
ck($expected>=2);
rejects(fn()=>$sweep->scrubExpired($cut,0));rejects(fn()=>$sweep->scrubExpired($cut,101));rejects(fn()=>$sweep->scrubExpired(-1,10));
$maintenance->beginTransaction();rejects(fn()=>$sweep->scrubExpired($cut,5));$maintenance->rollBack();
$total=0;$batches=0;do{$k=$sweep->scrubExpired($cut,2);ck($k<=2);$total+=$k;ck(++$batches<=100);}while($k!==0);
ck($total===$expected&&$sweep->scrubExpired($cut,2)===0);
$after=$db->query("SELECT * FROM otp_challenge ORDER BY id")->fetchAll(PDO::FETCH_ASSOC);ck(count($after)===count($before));
foreach($after as $r){$old=$prior[$r['id']];if(in_array($old['state'],['pending_delivery','active'],true)&&(int)$old['expires_at']<=$cut){$old['state']='expired';$old['code_hash']=OtpPolicy::ERASED_HASH;}ck($old===$r);}
ck($prior[$new[3]['id']]['state']==='pending_delivery'); // future challenge preserved in exact after comparison.
// Sweep preserves provider attempts byte-for-byte, and a late accepted receipt cannot restore an expired verifier.
ck($receiptBefore===$db->query("SELECT * FROM otp_provider_attempt ORDER BY challenge_id")->fetchAll(PDO::FETCH_ASSOC));
ck($provider->finish($late['id'],$lateLease,['state'=>'accepted','receipt_key'=>str_repeat('e',64)],$cut));
ck($after===$db->query("SELECT * FROM otp_challenge ORDER BY id")->fetchAll(PDO::FETCH_ASSOC));
ck(!$provider->finish($late['id'],$lateLease,['state'=>'accepted','receipt_key'=>str_repeat('e',64)],$cut+1));
ck($provider->claim($late['id'],'+77000008004',$n,$late['transport_code'],$consent,$cut)===null);
// Actual separate SQL connections race expiry and provider completion at the next deadline.
$t=$now+1000;$race=$otp->request('+77000008006',$n,'expiry-fixture-race','expiry-provider-device','expiry-provider-peer',$t);
ck(isset($race['transport_code']));$lease=$provider->claim($race['id'],'+77000008006',$n,$race['transport_code'],$consent,$t+1);ck(is_string($lease));
unset($provider,$otp,$sweep,$maintenance,$db);$children=[];
for($i=0;$i<2;$i++){
    $pid=pcntl_fork();if($pid===-1)throw new RuntimeException('fork');
    if($pid===0){try{
        if($i===0){$m=conn('otp_expiry_maint_fixture',$cfg['maint']);$s=new OtpExpirySweep($m);$s->scrubExpired($t+300,100);}
        else{$w=conn('otp_expiry_writer_fixture',$cfg['writer']);$a=new MetaOtpAttemptStore($w,$p);ck($a->finish($race['id'],$lease,['state'=>'accepted','receipt_key'=>str_repeat('f',64)],$t+300));}
        exit(0);
    }catch(Throwable){exit(9);}}
    $children[]=$pid;
}
foreach($children as $pid){pcntl_waitpid($pid,$status);ck(pcntl_wifexited($status)&&pcntl_wexitstatus($status)===0);}
$db=conn('otp_expiry_writer_fixture',$cfg['writer']);$maintenance=conn('otp_expiry_maint_fixture',$cfg['maint']);
$q=$db->prepare('SELECT state,code_hash FROM otp_challenge WHERE id=?');$q->execute([$race['id']]);$terminal=$q->fetch(PDO::FETCH_ASSOC);ck(in_array($terminal['state'],['expired','delivery_failed'],true)&&$terminal['code_hash']===OtpPolicy::ERASED_HASH); // whichever transaction commits first: both terminal and erased.
$q=$db->prepare('SELECT state,receipt_key FROM otp_provider_attempt WHERE challenge_id=?');$q->execute([$race['id']]);ck($q->fetch(PDO::FETCH_ASSOC)===['state'=>'accepted','receipt_key'=>str_repeat('f',64)]);
echo "PASS exact deadline before/after/racing provider completion; receipt preserved and code never reactivated\n";
rejects(fn()=>$maintenance->query('SELECT phone_key FROM otp_challenge'));
rejects(fn()=>$maintenance->query('SELECT code_hash FROM otp_challenge'));
rejects(fn()=>$maintenance->exec("UPDATE otp_challenge SET attempts=0 WHERE id='missing'"));
rejects(fn()=>$maintenance->exec("DELETE FROM otp_challenge WHERE id='missing'"));
rejects(fn()=>$maintenance->query('SELECT * FROM otp_provider_attempt'));
rejects(fn()=>$maintenance->query('SELECT * FROM otp_ci_sessions'));
echo "PASS actual bounded expiry sweep, edge/deadline, idempotent batches, exact row/identity preservation and isolated grants; no delete or live database\n";
