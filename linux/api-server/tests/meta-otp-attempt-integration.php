<?php
declare(strict_types=1);
require __DIR__.'/../lib/WhatsAppOtpPolicy.php';
require __DIR__.'/../lib/WhatsAppOtpStore.php';
require __DIR__.'/../lib/MetaOtpAttemptStore.php';
use Kareta\Api\Auth\{OtpPolicy,OtpStore,MetaOtpAttemptStore};
if(getenv('GITHUB_ACTIONS')!=='true'||getenv('RUNNER_ENVIRONMENT')!=='github-hosted'||$argc!==2)throw new RuntimeException('hosted fixture only');
$cfg=json_decode(file_get_contents($argv[1]),true,8,JSON_THROW_ON_ERROR);$p=new OtpPolicy(str_repeat('v',32));
function conn(array $cfg):PDO{return new PDO('mysql:unix_socket=/run/mysqld/mysqld.sock;dbname=kareta_microcore_api;charset=utf8mb4','otp_provider_fixture',$cfg['password'],[PDO::ATTR_ERRMODE=>PDO::ERRMODE_EXCEPTION,PDO::ATTR_EMULATE_PREPARES=>false]);}
function ck(bool $v):void{if(!$v)throw new RuntimeException('assertion failed');}
function rejects(callable $f):void{try{$f();}catch(PDOException|RuntimeException){return;}throw new RuntimeException('expected denial');}
$db=conn($cfg);$otp=new OtpStore($db,$p);$attempt=new MetaOtpAttemptStore($db,$p);$n=str_repeat('n',24);$consent=str_repeat('c',64);$now=10000;
$issue=fn($phone,$req,$t)=>$otp->request($phone,$n,'provider-fixture-'.str_pad((string)$req,8,'0',STR_PAD_LEFT),'provider-device','provider-peer',$t);
$read=function($id)use($db){$q=$db->prepare('SELECT state,code_hash FROM otp_challenge WHERE id=?');$q->execute([$id]);return $q->fetch(PDO::FETCH_ASSOC);};
$phone='+77000009001';$x=$issue($phone,1,$now);$code=$x['transport_code'];$id=$x['id'];
ck($attempt->claim($id,'+77000009002',$n,$code,$consent,$now)===null);
ck($attempt->claim($id,$phone,$n,$code,'invalid',$now)===null);
$lease=$attempt->claim($id,$phone,$n,$code,$consent,$now+1);ck(is_string($lease)&&strlen($lease)===64);
ck($attempt->claim($id,$phone,$n,$code,$consent,$now+2)===null); // worker crash/no re-claim
$r=['state'=>'accepted','receipt_key'=>str_repeat('a',64)];
ck(!$attempt->finish($id,str_repeat('1',64),$r,$now+3));ck($read($id)['state']==='pending_delivery');
ck($attempt->finish($id,$lease,$r,$now+3));ck($read($id)['state']==='active');
ck(!$attempt->finish($id,$lease,$r,$now+4));ck($attempt->claim($id,$phone,$n,$code,$consent,$now+4)===null);
$y=$issue('+77000009002',2,$now);$lease2=$attempt->claim($y['id'],'+77000009002',$n,$y['transport_code'],$consent,$now+1);
ck(is_string($lease2));ck($attempt->finish($y['id'],$lease2,['state'=>'uncertain'],$now+2));
ck($read($y['id'])===['state'=>'delivery_failed','code_hash'=>OtpPolicy::ERASED_HASH]);ck($attempt->claim($y['id'],'+77000009002',$n,$y['transport_code'],$consent,$now+5)===null);
$z=$issue('+77000009003',3,$now);$lease3=$attempt->claim($z['id'],'+77000009003',$n,$z['transport_code'],$consent,$now+1);ck(is_string($lease3));
$z2=$issue('+77000009003',4,$now+60);ck(isset($z2['transport_code']));
ck($attempt->finish($z['id'],$lease3,['state'=>'accepted','receipt_key'=>str_repeat('b',64)],$now+61));ck($read($z['id'])===['state'=>'superseded','code_hash'=>OtpPolicy::ERASED_HASH]);ck($read($z2['id'])['state']==='pending_delivery');
// An accepted receipt identity cannot be reused for another challenge; failed transaction must leave pending state.
$lease4=$attempt->claim($z2['id'],'+77000009003',$n,$z2['transport_code'],$consent,$now+61);ck(is_string($lease4));
rejects(fn()=>$attempt->finish($z2['id'],$lease4,$r,$now+62));ck($read($z2['id'])['state']==='pending_delivery');
ck($attempt->finish($z2['id'],$lease4,['state'=>'rejected'],$now+63));ck($read($z2['id'])['state']==='delivery_failed');
$race=$issue('+77000009004',5,$now+60);unset($read,$otp,$attempt,$issue,$db);
$children=[];for($i=0;$i<2;$i++){$pid=pcntl_fork();if($pid===-1)throw new RuntimeException('fork');if($pid===0){try{$a=new MetaOtpAttemptStore(conn($cfg),$p);$v=$a->claim($race['id'],'+77000009004',$n,$race['transport_code'],$consent,$now+61);exit(is_string($v)?0:2);}catch(Throwable){exit(9);}}$children[]=$pid;}
$codes=[];foreach($children as $child){pcntl_waitpid($child,$status);ck(pcntl_wifexited($status));$codes[]=pcntl_wexitstatus($status);}sort($codes);ck($codes===[0,2]);
$db=conn($cfg);rejects(fn()=>$db->query('SELECT * FROM hermes_inbox'));rejects(fn()=>$db->exec('DELETE FROM otp_provider_attempt'));rejects(fn()=>$db->query('SELECT * FROM otp_ci_sessions'));
echo "PASS actual provider claim race, one durable lease, wrong scope/lease, uncertain failure, supersession, receipt collision rollback, no role escalation; no network calls\n";
