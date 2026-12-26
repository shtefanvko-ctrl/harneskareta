<?php
declare(strict_types=1);
require __DIR__.'/../lib/WhatsAppOtpPolicy.php';
require __DIR__.'/../lib/WhatsAppOtpStore.php';
use Kareta\Api\Auth\{OtpPolicy,OtpStore};
if(getenv('GITHUB_ACTIONS')!=='true'||getenv('RUNNER_ENVIRONMENT')!=='github-hosted'||$argc!==2)throw new RuntimeException('hosted fixture only');
$cfg=json_decode(file_get_contents($argv[1]),true,8,JSON_THROW_ON_ERROR);$policy=new OtpPolicy(str_repeat('x',32));
function conn(array $cfg):PDO{return new PDO('mysql:unix_socket=/run/mysqld/mysqld.sock;dbname=kareta_microcore_api;charset=utf8mb4','otp_fixture_writer',$cfg['password'],[PDO::ATTR_ERRMODE=>PDO::ERRMODE_EXCEPTION,PDO::ATTR_EMULATE_PREPARES=>false]);}
function check(bool $x):void{if(!$x)throw new RuntimeException('assertion failed');}
function rejects(callable $f):void{try{$f();}catch(RuntimeException|PDOException|InvalidArgumentException){return;}throw new RuntimeException('expected rejection');}
$pdo=conn($cfg);$store=new OtpStore($pdo,$policy);$n=str_repeat('n',24);$now=1800;$phone='+77000000001';
$req=fn(int $i):string=>'fixture-request-'.str_pad((string)$i,8,'0',STR_PAD_LEFT);
$x=$store->request($phone,$n,$req(1),'device-a','peer-a',$now);check($x['state']==='pending_delivery'&&isset($x['transport_code']));
$dup=$store->request($phone,$n,$req(1),'device-a','peer-a',$now+1);check($dup['state']==='duplicate'&&$dup['id']===$x['id']&&!isset($dup['transport_code']));
check($store->request($phone,$n,$req(2),'device-a','peer-a',$now+1)['state']==='rate_limited');
$issuer=function(PDO $db,string $subject,string $id):string{$token=bin2hex(random_bytes(32));$s=$db->prepare('INSERT INTO otp_ci_sessions(challenge_id,subject_id,token_digest) VALUES(?,?,?)');$s->execute([$id,$subject,hash('sha256',$token)]);return $token;};
check(!$store->consume($x['id'],$n,$x['transport_code'],'device-verify','peer-verify',$now+2,$issuer)['verified']);check($store->delivery($x['id'],true,$now+2));check(!$store->delivery($x['id'],true,$now+2));
check(!$store->consume($x['id'],'wrong',$x['transport_code'],'device-verify','peer-verify',$now+3,$issuer)['verified']);
$bad=$x['transport_code']==='000000'?'111111':'000000';check(!$store->consume($x['id'],$n,$bad,'device-verify','peer-verify',$now+4,$issuer)['verified']);
$fail=function(PDO $db,string $subject,string $id)use($issuer):string{$issuer($db,$subject,$id);throw new RuntimeException('fixture failure after insert');};
rejects(fn()=>$store->consume($x['id'],$n,$x['transport_code'],'device-verify','peer-verify',$now+5,$fail));
$st=$pdo->prepare('SELECT COUNT(*) FROM otp_ci_sessions WHERE challenge_id=?');$st->execute([$x['id']]);check((int)$st->fetchColumn()===0);
$verifier=$pdo->prepare('SELECT code_hash FROM otp_challenge WHERE id=?');$verifier->execute([$x['id']]);check($verifier->fetchColumn()!==OtpPolicy::ERASED_HASH);
$good=$store->consume($x['id'],$n,$x['transport_code'],'device-verify','peer-verify',$now+6,$issuer);check($good['verified']&&strlen($good['session'])===64);
$st->execute([$x['id']]);check((int)$st->fetchColumn()===1);$verifier->execute([$x['id']]);check($verifier->fetchColumn()===OtpPolicy::ERASED_HASH);check(!$store->consume($x['id'],$n,$x['transport_code'],'device-verify','peer-verify',$now+7,$issuer)['verified']);
$y=$store->request($phone,$n,$req(2),'device-a','peer-a',$now+60);check(isset($y['transport_code']));check($store->delivery($y['id'],true,$now+61));
$z=$store->request($phone,$n,$req(3),'device-a','peer-a',$now+120);check(isset($z['transport_code']));check(!$store->consume($y['id'],$n,$y['transport_code'],'device-verify','peer-verify',$now+121,$issuer)['verified']);check(!$store->delivery($y['id'],true,$now+121));$verifier->execute([$y['id']]);check($verifier->fetchColumn()===OtpPolicy::ERASED_HASH);
check($store->request($phone,$n,$req(4),'device-a','peer-a',$now+180)['state']==='rate_limited');
// Crossing a wall-clock quarter-hour must not reset the rolling limit.
$edgePhone='+77000000999';
foreach([2580,2640,2700] as $i=>$at)check($store->request($edgePhone,$n,$req(700+$i),'edge-device','edge-peer',$at)['state']==='pending_delivery');
check($store->request($edgePhone,$n,$req(704),'edge-device','edge-peer',2760)['state']==='rate_limited');
check($store->request($edgePhone,$n,$req(704),'edge-device','edge-peer',3480)['state']==='pending_delivery');
check($store->delivery($z['id'],true,$now+121));for($i=0;$i<5;$i++){ $wrong=$z['transport_code']==='000000'?'111111':'000000';check(!$store->consume($z['id'],$n,$wrong,'device-verify','peer-verify',$now+122+$i,$issuer)['verified']); }
check(!$store->consume($z['id'],$n,$z['transport_code'],'device-verify','peer-verify',$now+130,$issuer)['verified']);$verifier->execute([$z['id']]);check($verifier->fetchColumn()===OtpPolicy::ERASED_HASH);
$v=$store->request('+77000000002',$n,$req(5),'device-exp','peer-exp',$now);check($store->delivery($v['id'],true,$now+1));check(!$store->consume($v['id'],$n,$v['transport_code'],'device-verify','peer-verify',$now+300,$issuer)['verified']);$verifier->execute([$v['id']]);check($verifier->fetchColumn()===OtpPolicy::ERASED_HASH);unset($verifier);
// All attempts count against trusted verification contexts, even malformed IDs.
$deniedId='unknown';$budgetNow=5000;
for($i=0;$i<31;$i++)check(!$store->consume($deniedId,$n,'000000','budget-dev','budget-peer',$budgetNow,$issuer)['verified']);
$rateRead=$pdo->prepare('SELECT issued_times FROM otp_rate_scope WHERE scope_key=?');
$rateRead->execute([$policy->rateKey('verify_device','budget-dev')]);check(count(json_decode($rateRead->fetchColumn(),true))===30);
$rateRead->execute([$policy->rateKey('verify_peer','budget-peer')]);check(count(json_decode($rateRead->fetchColumn(),true))===30);
for($i=0;$i<91;$i++)check(!$store->consume($deniedId,$n,'000000','budget-other-'.$i,'budget-peer',$budgetNow,$issuer)['verified']);
$rateRead->execute([$policy->rateKey('verify_peer','budget-peer')]);check(count(json_decode($rateRead->fetchColumn(),true))===120);
$rateRead->execute([$policy->rateKey('verify_device','budget-other-90')]);check($rateRead->fetchColumn()===false);
check(!$store->consume($deniedId,$n,'000000','budget-dev','budget-peer',$budgetNow+900,$issuer)['verified']);
$rateRead->execute([$policy->rateKey('verify_device','budget-dev')]);check(json_decode($rateRead->fetchColumn(),true)===[$budgetNow+900]);
$rateRead->execute([$policy->rateKey('verify_peer','budget-peer')]);check(json_decode($rateRead->fetchColumn(),true)===[$budgetNow+900]);
// The failed session callback consumes verification budget even when session/OTP rollback.
$rateRead->execute([$policy->rateKey('verify_device','device-verify')]);
check(count(array_filter(json_decode($rateRead->fetchColumn(),true),fn($t)=>$t===$now+5))===1);
unset($rateRead);
// Independent device rate (same rolling window), phone subjects unique.
for($i=0;$i<11;$i++){$r=$store->request('+77000001'.str_pad((string)$i,3,'0',STR_PAD_LEFT),$n,$req(100+$i),'device-limit','peer-limit-a',$now);check($r['state']===($i<10?'pending_delivery':'rate_limited'));}
for($i=0;$i<21;$i++){$r=$store->request('+77000002'.str_pad((string)$i,3,'0',STR_PAD_LEFT),$n,$req(200+$i),'device-'.$i,'peer-limit-b',$now);check($r['state']===($i<20?'pending_delivery':'rate_limited'));}
$gateCheck=$pdo->prepare('SELECT COUNT(*) FROM otp_subject_gate WHERE phone_key=?');
$gateCheck->execute([$policy->phoneKey('+77000002020')]);check((int)$gateCheck->fetchColumn()===0);unset($gateCheck);
rejects(fn()=>$pdo->query('SELECT * FROM hermes_inbox'));rejects(fn()=>$pdo->exec('DELETE FROM otp_challenge'));
unset($st,$store,$pdo);
$children=[];
for($i=0;$i<2;$i++){$pid=pcntl_fork();if($pid===-1)throw new RuntimeException('fork failed');if($pid===0){try{$r=(new OtpStore(conn($cfg),$policy))->request('+77000000333',$n,$req(333),'race-device','race-peer',$now);exit(isset($r['transport_code'])?0:($r['state']==='duplicate'?2:9));}catch(Throwable){exit(9);}}$children[]=$pid;}
$codes=[];foreach($children as $child){pcntl_waitpid($child,$status);check(pcntl_wifexited($status));$codes[]=pcntl_wexitstatus($status);}sort($codes);check($codes===[0,2]);
echo "PASS actual OTP persistence: atomic idempotent requests, 3/10/20 rate, cooldown, supersession, delivery gate, five attempts, TTL, session rollback/single consumption, concurrent request, isolated grants\n";
