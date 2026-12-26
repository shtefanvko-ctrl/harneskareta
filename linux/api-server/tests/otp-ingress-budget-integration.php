<?php
declare(strict_types=1);
require __DIR__.'/../lib/OtpPeerScope.php';
require __DIR__.'/../lib/WhatsAppOtpPolicy.php';
require __DIR__.'/../lib/OtpIngressBudget.php';
require __DIR__.'/../lib/OtpIngressBudgetStore.php';
use Kareta\Api\Auth\{OtpIngressBudget as B,OtpIngressBudgetStore as S};
if(getenv('GITHUB_ACTIONS')!=='true'||getenv('RUNNER_ENVIRONMENT')!=='github-hosted'||$argc!==3)throw new RuntimeException('hosted fixture only');
$password=file_get_contents($argv[1]);$mode=$argv[2];
function conn(#[\SensitiveParameter] string $password):PDO{return new PDO('mysql:unix_socket=/run/mysqld/mysqld.sock;dbname=kareta_microcore_api;charset=utf8mb4','otp_ingress_budget_fixture',$password,[PDO::ATTR_ERRMODE=>PDO::ERRMODE_EXCEPTION,PDO::ATTR_EMULATE_PREPARES=>false]);}
function ck(bool $ok):void{if(!$ok)throw new RuntimeException('fixture assertion failed');}
function rejects(callable $f):void{try{$f();}catch(InvalidArgumentException|RuntimeException|PDOException){return;}throw new RuntimeException('expected denial');}
function snapshot(PDO $db,int $id):array{$q=$db->prepare('SELECT history_json,last_seen,binding_id FROM otp_ingress_budget WHERE bucket_id=?');$q->execute([$id]);$r=$q->fetch(PDO::FETCH_ASSOC);ck(is_array($r));return $r;}
$policy=new B(str_repeat('x',32));$db=conn($password);$store=new S($db,$policy);
$peer='192.0.2.1';$slot=$policy->directBucket($peer,true);ck($slot===3361);
if($mode==='unbound'){
 ck(snapshot($db,S::GLOBAL)['binding_id']===null);
 rejects(fn()=>$store->admitDirect($peer,1000,true));
 ck(snapshot($db,S::GLOBAL)['history_json']==='[]');
 echo "PASS unbound configuration denies requests without writing\n";exit;
}
if($mode==='rollback'){
 $g=snapshot($db,S::GLOBAL);$b=snapshot($db,$slot);
 rejects(fn()=>$store->admitDirect($peer,3000,true));
 ck(snapshot($db,S::GLOBAL)===$g&&snapshot($db,$slot)===$b);
 echo "PASS forced second-row update failure rolled back global debit\n";exit;
}
ck($mode==='bound');
ck(snapshot($db,S::GLOBAL)['binding_id']===$policy->bindingId());
rejects(fn()=>$store->admitDirect($peer,1000));
rejects(fn()=>(new S($db,new B(str_repeat('y',32))))->admitDirect($peer,1000,true));
rejects(fn()=>$db->exec("UPDATE otp_ingress_budget SET binding_id=NULL WHERE bucket_id=4096"));
rejects(fn()=>$db->exec("DELETE FROM otp_ingress_budget WHERE bucket_id=1"));
rejects(fn()=>$db->exec("INSERT INTO otp_ingress_budget VALUES (0,'[]',0,NULL) ON DUPLICATE KEY UPDATE last_seen=last_seen"));
rejects(fn()=>$db->query('SELECT * FROM otp_challenge'));
for($i=0;$i<11;$i++)ck($store->admitDirect($peer,1000,true));
unset($db,$store);$children=[];$start=microtime(true)+0.5;
for($i=0;$i<2;$i++){
 $pid=pcntl_fork();if($pid===-1)throw new RuntimeException('fork');
 if($pid===0){try{$s=new S(conn($password),$policy);while(microtime(true)<$start)usleep(1000);exit($s->admitDirect($peer,1000,true)?0:2);}catch(Throwable){exit(9);}}
 $children[]=$pid;
}
$codes=[];foreach($children as $pid){pcntl_waitpid($pid,$status);ck(pcntl_wifexited($status));$codes[]=pcntl_wexitstatus($status);}sort($codes);ck($codes===[0,2]);
$db=conn($password);$store=new S($db,$policy);$g=snapshot($db,S::GLOBAL);$b=snapshot($db,$slot);
ck(count(json_decode($g['history_json'],true,4,JSON_THROW_ON_ERROR))===12&&count(json_decode($b['history_json'],true,4,JSON_THROW_ON_ERROR))===12);
ck(!$store->admitDirect($peer,1899,true));ck(!$store->admitDirect($peer,999,true));
ck(snapshot($db,S::GLOBAL)===$g&&snapshot($db,$slot)===$b);
// Fill nine distinct buckets to the exact global maximum. Duplicate bucket
// identifiers are excluded; addresses are synthetic documentation addresses.
$peers=[];$seen=[$slot=>true];
for($i=2;$i<=250&&count($peers)<10;$i++){
 $p='192.0.2.'.$i;$s=$policy->directBucket($p,true);if(isset($seen[$s]))continue;$seen[$s]=true;$peers[]=$p;
}
ck(count($peers)===10);
for($i=0;$i<9;$i++)for($j=0;$j<12;$j++)ck($store->admitDirect($peers[$i],1000,true));
$g=snapshot($db,S::GLOBAL);$unused=$policy->directBucket($peers[9],true);$b=snapshot($db,$unused);
ck(count(json_decode($g['history_json'],true,4,JSON_THROW_ON_ERROR))===120);
ck(!$store->admitDirect($peers[9],1899,true));ck(snapshot($db,S::GLOBAL)===$g&&snapshot($db,$unused)===$b);
// Corrupt existing history using checker fixture role; ensure no reset/write.
$q=$db->prepare('UPDATE otp_ingress_budget SET history_json=? WHERE bucket_id=?');
$q->execute(['{}',$unused]);$bad=snapshot($db,$unused);
rejects(fn()=>$store->admitDirect($peers[9],1900,true));
ck(snapshot($db,S::GLOBAL)===$g&&snapshot($db,$unused)===$bad);
$q->execute([$b['history_json'],$unused]);
ck($store->admitDirect($peers[9],1900,true));
ck(json_decode(snapshot($db,S::GLOBAL)['history_json'],true,4,JSON_THROW_ON_ERROR)===[1900]);
ck(json_decode(snapshot($db,$unused)['history_json'],true,4,JSON_THROW_ON_ERROR)===[1900]);
ck((int)$db->query('SELECT COUNT(*) FROM otp_ingress_budget')->fetchColumn()===4097);
echo "PASS real fixed admission rows, explicit binding, exact dual caps, atomic race, corrupt history denial, clock rollback and least privilege; no actual route\n";
