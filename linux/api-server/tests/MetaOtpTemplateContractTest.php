<?php
declare(strict_types=1);
require __DIR__.'/../lib/MetaOtpTemplateContract.php';
use Kareta\Api\Auth\MetaOtpTemplateContract;
function ck(bool $v):void{if(!$v)throw new RuntimeException('assertion failed');}
function rejects(callable $f):void{try{$f();}catch(InvalidArgumentException){return;}throw new RuntimeException('expected rejection');}
$p=new MetaOtpTemplateContract('v27.0','12345','67890','kareta_auth_fixture','ru',str_repeat('k',32));
$phone='+77000000001';$code='000123';$mid='wamid.fixture_A+BC==';
ck($p->endpoint()==='https://graph.facebook.com/v27.0/67890/messages');
$req=json_decode($p->body($phone,$code),true,16,JSON_THROW_ON_ERROR);
ck($req['to']==='77000000001'&&$req['template']['name']==='kareta_auth_fixture'&&$req['template']['language']['code']==='ru');
ck($req['messaging_product']==='whatsapp'&&$req['recipient_type']==='individual'&&$req['type']==='template');
ck($req['template']['components']===[['type'=>'body','parameters'=>[['type'=>'text','text'=>$code]]],['type'=>'button','sub_type'=>'url','index'=>'0','parameters'=>[['type'=>'text','text'=>$code]]]]);
$valid=['messaging_product'=>'whatsapp','contacts'=>[['input'=>'77000000001','wa_id'=>'77000000002']],'messages'=>[['id'=>$mid]]];
$receipt=fn(array $r,int $status=200,string $ct='application/json')=>$p->receipt($status,$ct,json_encode($r),$phone);
$r=$receipt($valid);ck($r['state']==='accepted'&&$r['receipt_key']===$p->correlation($mid)&&!str_contains(json_encode($r),$mid)&&!str_contains(json_encode($r),'77000000001'));
$accepted=$valid;$accepted['messages'][0]['message_status']='accepted';ck($receipt($accepted)===$r);
foreach(['held_for_quality_assessment','delivered','',null] as $status){$bad=$valid;$bad['messages'][0]['message_status']=$status;ck($receipt($bad)===['state'=>'uncertain']);}
foreach([301,302,307,429,500,502,503,202,204] as $status)ck($receipt($valid,$status)===['state'=>'uncertain']);
foreach([400,401,403,404,422] as $status)ck($receipt(['error'=>['message'=>'private details']],$status)===['state'=>'rejected']);
ck($receipt($valid,200,'text/html')===['state'=>'uncertain']);
$bad=$valid;$bad['contacts'][0]['input']='77000000003';ck($receipt($bad)===['state'=>'uncertain']);
$bad=$valid;$bad['messages'][]=['id'=>$mid];ck($receipt($bad)===['state'=>'uncertain']);
$bad=$valid;$bad['messages']=(object)['0'=>['id'=>$mid]];ck($receipt($bad)===['state'=>'uncertain']);
$bad=$valid;$bad['messages'][0]['id']='https://evil.example/';ck($receipt($bad)===['state'=>'uncertain']);
$bad=$valid;$bad['contacts'][0]['wa_id']='invalid';ck($receipt($bad)===['state'=>'uncertain']);
ck($p->receipt(200,'application/json',str_repeat('x',32769),$phone)===['state'=>'uncertain']);
ck($p->receipt(200,'application/json','{',$phone)===['state'=>'uncertain']);
ck($p->receipt(200,'application/json; charset=utf-8',json_encode($valid),$phone)===$r);
foreach(['123456','+0123456789','+77000000001?x=y','+77000000001 ' ] as $bad)rejects(fn()=>$p->body($bad,$code));
foreach(['12345','1234567','ab0001','12345\n','１２３４５６'] as $bad)rejects(fn()=>$p->body($phone,$bad));
rejects(fn()=>new MetaOtpTemplateContract('v27.0/../../','12345','67890','a','ru',str_repeat('x',32)));
rejects(fn()=>new MetaOtpTemplateContract('v27.0','12345','67890/','a','ru',str_repeat('x',32)));
rejects(fn()=>new MetaOtpTemplateContract('v27.0','12345','67890','inject"','ru',str_repeat('x',32)));
$other=new MetaOtpTemplateContract('v27.0','12345','67891','kareta_auth_fixture','ru',str_repeat('k',32));ck($other->correlation($mid)!==$r['receipt_key']);
echo "PASS pure Meta authentication template contract, recipient/body+button, exact host, receipt isolation, uncertain/rejected distinction; no network calls\n";
