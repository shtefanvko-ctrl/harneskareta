<?php
declare(strict_types=1);
require __DIR__.'/../lib/OtpDeviceProof.php';
require __DIR__.'/../lib/WhatsAppOtpPolicy.php';
require __DIR__.'/../lib/OtpDeviceProofStore.php';
use Kareta\Api\Auth\{OtpDeviceProof as P,OtpDeviceProofStore as S};
if(getenv('GITHUB_ACTIONS')!=='true'||getenv('RUNNER_ENVIRONMENT')!=='github-hosted'||$argc!==2)throw new RuntimeException('hosted fixture only');
$cfg=json_decode(file_get_contents($argv[1]),true,8,JSON_THROW_ON_ERROR);
function conn(array $cfg,string $which):PDO{return new PDO('mysql:unix_socket=/run/mysqld/mysqld.sock;dbname=kareta_microcore_api;charset=utf8mb4','otp_device_'.$which.'_fixture',$cfg[$which],[PDO::ATTR_ERRMODE=>PDO::ERRMODE_EXCEPTION,PDO::ATTR_EMULATE_PREPARES=>false]);}
function ck(bool $v):void{if(!$v)throw new RuntimeException('assertion failed');}
function rejects(callable $f):void{try{$f();}catch(PDOException|RuntimeException){return;}throw new RuntimeException('expected denial');}
function pair(string $seed):array{$k=sodium_crypto_sign_seed_keypair(str_repeat($seed,32));return [bin2hex(sodium_crypto_sign_publickey($k)),sodium_crypto_sign_secretkey($k)];}
function sig(array $window,string $key,#[\SensitiveParameter] string $secret,string $action,#[\SensitiveParameter] string $body):string{return bin2hex(sodium_crypto_sign_detached(P::message($key,$window['challenge'],$action,$body,$window['issued_at']),$secret));}
$reg=conn($cfg,'registry');$db=conn($cfg,'checker');$secret=str_repeat('z',32);$s=new S($db,$secret);
$d1=str_repeat('1',64);$d2=str_repeat('2',64);$d3=str_repeat('3',64);$d4=str_repeat('4',64);
[$pub1,$sk1]=pair('a');[$pub2,$sk2]=pair('b');[$pub3,$sk3]=pair('c');[$pub4,$sk4]=pair('d');[$pub5,$sk5]=pair('e');
$insert=$reg->prepare('INSERT INTO otp_device_authority(device_key,public_key,state,approved_at,revoked_at) VALUES (?,?,?,?,?)');
$insert->execute([$d1,$pub1,'approved',1000,null]);$insert->execute([$d2,$pub2,'approved',1000,null]);$insert->execute([$d3,$pub3,'revoked',1000,1001]);$insert->execute([$d4,$pub4,'approved',1000,null]);unset($insert);
$action='auth.whatsapp.request';$verify='auth.whatsapp.verify';$body=hash('sha256','synthetic request body');$other=hash('sha256','other body');$now=2000;
ck($s->reserve(str_repeat('9',64),$action,$body,$now)===null);ck($s->reserve($d3,$action,$body,$now)===null);
ck($s->reserve($d1,$action,$body,999)===null);$w=$s->reserve($d1,$action,$body,$now);ck(is_array($w)&&$w['issued_at']===$now&&$w['expires_at']===$now+60);
ck($s->reserve($d1,$action,$other,$now+1)===null);$signature=sig($w,$pub1,$sk1,$action,$body);
ck(!$s->consume($d2,$action,$body,$w['challenge'],$signature,$now+1));
ck(!$s->consume($d1,$verify,$body,$w['challenge'],$signature,$now+1));
ck(!$s->consume($d1,$action,$other,$w['challenge'],$signature,$now+1));
ck(!$s->consume($d1,$action,$body,$w['challenge'],sig($w,$pub2,$sk2,$action,$body),$now+1));
$row=$db->query('SELECT * FROM otp_device_proof_window')->fetch(PDO::FETCH_ASSOC);ck($row['nonce_hash']===hash('sha256',$w['challenge'])&&$row['body_binding']!==$body&&$row['consumed_at']===null);
ck($s->consume($d1,$action,$body,$w['challenge'],$signature,$now+1));
ck(!$s->consume($d1,$action,$body,$w['challenge'],$signature,$now+1));
ck($s->reserve($d1,$verify,$body,$now)===null); // clock rollback cannot replace consumed window.
$next=$s->reserve($d1,$verify,$other,$now+2);ck(is_array($next)&&$next['challenge']!==$w['challenge']);
ck(!$s->consume($d1,$action,$body,$w['challenge'],$signature,$now+3));
ck(!$s->consume($d1,$verify,$other,$next['challenge'],sig($next,$pub1,$sk1,$verify,$other),$now+62));
$race=$s->reserve($d1,$action,$body,$now+62);ck(is_array($race));$raceSig=sig($race,$pub1,$sk1,$action,$body);
unset($reg,$db,$s);$children=[];
for($i=0;$i<2;$i++){$pid=pcntl_fork();if($pid===-1)throw new RuntimeException('fork');if($pid===0){try{$store=new S(conn($cfg,'checker'),$secret);exit($store->consume($d1,$action,$body,$race['challenge'],$raceSig,$now+63)?0:2);}catch(Throwable){exit(9);}}$children[]=$pid;}
$codes=[];foreach($children as $pid){pcntl_waitpid($pid,$status);ck(pcntl_wifexited($status));$codes[]=pcntl_wexitstatus($status);}sort($codes);ck($codes===[0,2]);
$reg=conn($cfg,'registry');$db=conn($cfg,'checker');$s=new S($db,$secret);
$w2=$s->reserve($d2,$action,$body,$now+70);ck(is_array($w2));$sig2=sig($w2,$pub2,$sk2,$action,$body);
$q=$reg->prepare("UPDATE otp_device_authority SET state='revoked',revoked_at=? WHERE device_key=?");$q->execute([$now+71,$d2]);
ck(!$s->consume($d2,$action,$body,$w2['challenge'],$sig2,$now+72));ck($s->reserve($d2,$action,$body,$now+75)===null);
rejects(fn()=>$db->exec("UPDATE otp_device_authority SET state='approved',revoked_at=NULL WHERE device_key='$d2'"));
rejects(fn()=>$db->exec("DELETE FROM otp_device_proof_window WHERE device_key='$d2'"));
rejects(fn()=>$db->query('SELECT * FROM otp_challenge'));rejects(fn()=>$db->query('SELECT * FROM otp_ci_sessions'));
rejects(fn()=>$reg->query('SELECT * FROM otp_device_proof_window'));
// Key rotation is authority-owned. Neither the old key nor a valid new-key
// signature over the old challenge may consume the old HMAC-bound reservation.
$rotation=$s->reserve($d1,$action,$body,$now+80);ck(is_array($rotation));
$oldSig=sig($rotation,$pub1,$sk1,$action,$body);
$q=$reg->prepare("UPDATE otp_device_authority SET public_key=?,approved_at=? WHERE device_key=? AND state='approved'");
$q->execute([$pub5,$now+81,$d1]);unset($q);
ck(!$s->consume($d1,$action,$body,$rotation['challenge'],$oldSig,$now+82));
ck(!$s->consume($d1,$action,$body,$rotation['challenge'],sig($rotation,$pub5,$sk5,$action,$body),$now+82));
ck($s->reserve($d1,$action,$body,$now+82)===null);
$rotated=$s->reserve($d1,$action,$body,$now+140);ck(is_array($rotated));
ck($s->consume($d1,$action,$body,$rotated['challenge'],sig($rotated,$pub5,$sk5,$action,$body),$now+141));
// Two processes race to create a first window. A fresh concurrent insert may
// safely deadlock under InnoDB range-lock isolation; never retry automatically.
unset($reg,$db,$s);$children=[];
$start=microtime(true)+0.5;
for($i=0;$i<2;$i++){
    $pid=pcntl_fork();if($pid===-1)throw new RuntimeException('fork');
    if($pid===0){try{$store=new S(conn($cfg,'checker'),$secret);
        while(microtime(true)<$start)usleep(1000);
        exit(is_array($store->reserve($d4,$action,$body,$now+150))?0:2);
    }catch(PDOException $e){exit(in_array((int)($e->errorInfo[1]??0),[1213,1205,1062],true)?3:9);}
    catch(Throwable){exit(9);}}$children[]=$pid;
}
$codes=[];foreach($children as $pid){pcntl_waitpid($pid,$status);ck(pcntl_wifexited($status));$codes[]=pcntl_wexitstatus($status);}sort($codes);
ck($codes===[0,2]||$codes===[0,3]);
$db=conn($cfg,'checker');$q=$db->prepare('SELECT COUNT(*),MIN(issued_at),MIN(expires_at) FROM otp_device_proof_window WHERE device_key=?');$q->execute([$d4]);$r=$q->fetch(PDO::FETCH_NUM);
ck((int)$r[0]===1&&(int)$r[1]===$now+150&&(int)$r[2]===$now+210);
ck((int)$db->query('SELECT COUNT(*) FROM otp_device_proof_window')->fetchColumn()===3);
// The first successful reservation is still in the rolling history. Consume
// nine replacements (different actions allowed), then prove exact boundary,
// no bypass through successful consumption, no action split, no clock rollback.
$s=new S($db,$secret);
for($i=0;$i<9;$i++){
    $when=$now+211+$i;$a=$i%2===0?$action:$verify;
    $w4=$s->reserve($d4,$a,$body,$when);ck(is_array($w4));
    ck($s->consume($d4,$a,$body,$w4['challenge'],sig($w4,$pub4,$sk4,$a,$body),$when));
}
ck($s->reserve($d4,$action,$body,$now+1049)===null);
ck($s->reserve($d4,$verify,$body,$now+1049)===null);
ck($s->reserve($d4,$action,$body,$now+218)===null);
$w4=$s->reserve($d4,$action,$body,$now+1050);ck(is_array($w4));
ck($s->consume($d4,$action,$body,$w4['challenge'],sig($w4,$pub4,$sk4,$action,$body),$now+1050));
ck($s->reserve($d4,$verify,$body,$now+1050)===null);
$q=$db->prepare('SELECT reserve_times_json FROM otp_device_proof_window WHERE device_key=?');$q->execute([$d4]);
ck(json_decode($q->fetchColumn(),true,4,JSON_THROW_ON_ERROR)===array_merge(range($now+211,$now+219),[$now+1050]));
echo "PASS durable rolling 10/900-second budget across consumption, actions and exact boundary; no refund\n";
// Registry rotation must not create a separate budget, and malformed persisted
// history must deny reservations rather than silently reset the counter.
$reg=conn($cfg,'registry');[$pub6,$sk6]=pair('f');
$q=$reg->prepare("UPDATE otp_device_authority SET public_key=?,approved_at=? WHERE device_key=? AND state='approved'");
$q->execute([$pub6,$now+1050,$d4]);unset($q);
ck($s->reserve($d4,$verify,$body,$now+1050)===null);
$hist=$db->prepare('SELECT reserve_times_json,issued_at,nonce_hash,consumed_at FROM otp_device_proof_window WHERE device_key=?');
$hist->execute([$d4]);$before=$hist->fetch(PDO::FETCH_ASSOC);
$mut=$db->prepare('UPDATE otp_device_proof_window SET reserve_times_json=? WHERE device_key=?');
foreach(['{}','[true]','[]','[9999]'] as $malformed){
 $mut->execute([$malformed,$d4]);
 rejects(fn()=>$s->reserve($d4,$action,$body,$now+3000));
 $hist->execute([$d4]);$row=$hist->fetch(PDO::FETCH_ASSOC);
 ck($row===array_replace($before,['reserve_times_json'=>$malformed]));
}
$mut->execute([$before['reserve_times_json'],$d4]);
$restored=$s->reserve($d4,$action,$body,$now+3000);ck(is_array($restored));
ck($s->consume($d4,$action,$body,$restored['challenge'],sig($restored,$pub6,$sk6,$action,$body),$now+3000));
echo "PASS key rotation cannot reset reservation cap; corrupted history denied with unchanged window; fixture restored\n";


echo "PASS actual first-window race fail-closed and rotated-key isolation; one winner, no retry, no stale authority\n";
echo "PASS real device window cap, exact body/signature, deadline and rollback, single consume race, revoked device refusal, separate authority grants; no live network\n";
