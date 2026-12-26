<?php
declare(strict_types=1);
require __DIR__.'/../lib/HermesChannels.php';
require __DIR__.'/../lib/HermesCipher.php';
require __DIR__.'/../lib/HermesPdoInbox.php';
use Kareta\Api\Hermes\{ChannelCodec,PdoInbox,ChannelEvent};
if (getenv('GITHUB_ACTIONS')!=='true'||getenv('RUNNER_ENVIRONMENT')!=='github-hosted'||$argc!==3)
    throw new RuntimeException('hosted fixture only');
$cfg=json_decode(file_get_contents($argv[1]),true,8,JSON_THROW_ON_ERROR);
function pdo(array $cfg):PDO {return new PDO('mysql:unix_socket=/run/mysqld/mysqld.sock;dbname=kareta_microcore_api;charset=utf8mb4','hermes_fixture_writer',$cfg['password'],[PDO::ATTR_ERRMODE=>PDO::ERRMODE_EXCEPTION,PDO::ATTR_EMULATE_PREPARES=>false]);}
function check(bool $v):void {if(!$v)throw new RuntimeException('assertion failed');}
function rejects(callable $f):void {try{$f();}catch(RuntimeException|PDOException){return;}throw new RuntimeException('expected reject');}
$codec=new ChannelCodec(str_repeat('k',32));$key=hex2bin($cfg['key']);
if ($argv[2]==='rollback') {
    $e=$codec->authenticatedBot('fixture-account','rollback','fixture rollback');
    $p=pdo($cfg);$inbox=new PdoInbox($p,$key);rejects(fn()=>$inbox->accept($e));
    $s=$p->prepare('SELECT COUNT(*) FROM hermes_event_claim WHERE event_id=?');$s->execute([$e->id]);check((int)$s->fetchColumn()===0);
    echo "PASS forced child insertion failure rolls back claim\n";exit(0);
}
if($argv[2]!=='normal')throw new RuntimeException('bad phase');
$e=$codec->authenticatedBot('fixture-account','first','Закрытое тестовое сообщение');
$p=pdo($cfg);$inbox=new PdoInbox($p,$key);check($inbox->accept($e));check(!$inbox->accept($e));
rejects(fn()=>$inbox->accept($codec->authenticatedBot('fixture-account','first','другой текст')));
$s=$p->prepare('SELECT encrypted_body FROM hermes_inbox WHERE event_id=?');$s->execute([$e->id]);$sealed=$s->fetchColumn();check(is_string($sealed)&&!str_contains($sealed,$e->body)&&$inbox->decrypt($e->id,$sealed)===$e->body);
$delivery=$codec->delivery('123456','765432',['id'=>'wamid.delivery','recipient_id'=>'77000000001','status'=>'delivered']);check($inbox->accept($delivery));check(!$inbox->accept($delivery));
$s=$p->prepare('SELECT state FROM hermes_delivery WHERE event_id=?');$s->execute([$delivery->id]);check($s->fetchColumn()==='delivered');
$s=$p->prepare('SELECT COUNT(*) FROM hermes_inbox WHERE event_id=?');$s->execute([$delivery->id]);check((int)$s->fetchColumn()===0);
rejects(fn()=>$p->query('SELECT * FROM public_service'));rejects(fn()=>$p->exec('DELETE FROM hermes_event_claim'));rejects(fn()=>$p->query('SELECT * FROM mysql.user'));
unset($s,$inbox,$p);
$race=$codec->authenticatedBot('fixture-account','same-concurrent','один запрос');
$children=[];
for($i=0;$i<2;$i++){
 $pid=pcntl_fork();if($pid===-1)throw new RuntimeException('fork failed');
 if($pid===0){try{exit((new PdoInbox(pdo($cfg),$key))->accept($race)?0:2);}catch(Throwable){exit(9);}}
 $children[]=$pid;
}
$codes=[];foreach($children as $child){pcntl_waitpid($child,$status);check(pcntl_wifexited($status));$codes[]=pcntl_wexitstatus($status);}sort($codes);check($codes===[0,2]);
$p=pdo($cfg);$s=$p->prepare('SELECT COUNT(*) FROM hermes_inbox WHERE event_id=?');$s->execute([$race->id]);check((int)$s->fetchColumn()===1);
echo "PASS real SQL encrypted inbox, duplicate/conflict, separate delivery, concurrent claim, least privilege\n";
