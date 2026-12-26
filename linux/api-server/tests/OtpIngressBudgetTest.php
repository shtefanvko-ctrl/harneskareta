<?php
declare(strict_types=1);
require __DIR__.'/../lib/OtpPeerScope.php';
require __DIR__.'/../lib/WhatsAppOtpPolicy.php';
require __DIR__.'/../lib/OtpIngressBudget.php';
use Kareta\Api\Auth\OtpIngressBudget as B;
function ck(bool $v):void{if(!$v)throw new RuntimeException('assertion failed');}
function rejects(callable $f):void{try{$f();}catch(InvalidArgumentException|RuntimeException){return;}throw new RuntimeException('expected denial');}
$b=new B(str_repeat('x',32));
rejects(fn()=>new B('short'));
rejects(fn()=>$b->directBucket('192.0.2.1'));
rejects(fn()=>$b->directBucket('192.0.2.1, 192.0.2.9',true));
$bin=$b->directBucket('192.0.2.1',true);
ck($bin===3361);
ck($bin===$b->directBucket('::ffff:192.0.2.1',true));
$v6=$b->directBucket('2001:db8:1:2::1',true);
for($i=1;$i<=255;$i++)ck($v6===$b->directBucket('2001:db8:1:2::'.dechex($i),true));
$slots=[];
for($i=1;$i<=10000;$i++){
 $n=$b->directBucket('10.'.intdiv($i,256).'.'.($i%256).'.1',true);
 ck($n>=0&&$n<B::BUCKETS);$slots[$n]=true;
}
ck(count($slots)<=B::BUCKETS && count($slots)>3000);
$global=[];$bucket=[];$last=0;
for($i=0;$i<B::BUCKET_LIMIT;$i++){
 $r=B::admit(json_encode($global),$last,json_encode($bucket),$last,1000);
 ck(is_array($r));$global=$r['global'];$bucket=$r['bucket'];$last=$r['last_seen'];
}
ck(B::admit(json_encode($global),$last,json_encode($bucket),$last,1899)===null);
ck(B::admit(json_encode($global),$last,json_encode($bucket),$last,999)===null);
$r=B::admit(json_encode($global),$last,json_encode($bucket),$last,1900);
ck($r===['global'=>[1900],'bucket'=>[1900],'last_seen'=>1900]);
$g=array_fill(0,B::GLOBAL_LIMIT,1000);
ck(B::admit(json_encode($g),1000,'[]',0,1899)===null);
ck(B::admit(json_encode($g),1000,'[]',0,1900)===['global'=>[1900],'bucket'=>[1900],'last_seen'=>1900]);
foreach(['{}','[true]','[1000.0]','[]','[1001]'] as $bad)
 rejects(fn()=>B::admit(json_encode($g),1000,$bad,1000,1000));
// Independent unbounded reference histories for accepted admissions only.
// The PHP gate stores at most 120 + 12 timestamps, not unique peer addresses.
mt_srand(145);
$g=[];$slots=[];$history=[];$local=[];$last=0;$now=10000;$count=0;
for($i=0;$i<15000;$i++){
 $now+=mt_rand(0,14);$slot=mt_rand(0,63);
 $gh=array_values(array_filter($history,fn(int $t):bool=>$now-$t<900));
 $bh=array_values(array_filter($local[$slot]??[],fn(int $t):bool=>$now-$t<900));
 $expected=count($gh)<120&&count($bh)<12;
 $bl=$slots[$slot]??[];$lastLocal=$bl===[]?0:$bl[count($bl)-1];
 $r=B::admit(json_encode($g),$last,json_encode($bl),$lastLocal,$now);
 ck(($r!==null)===$expected);
 if($expected){ck($r['global']===[...$gh,$now]&&$r['bucket']===[...$bh,$now]);$g=$r['global'];$slots[$slot]=$r['bucket'];$last=$now;$history[]=$now;$local[$slot][]=$now;++$count;}
}
ck($count>100);
echo "PASS 15000 independent admission decisions, fixed slot range, IPv4/IPv6 normalization, both rolling caps and corrupt-history rejection; no route or database\n";
