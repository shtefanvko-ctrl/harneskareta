<?php
declare(strict_types=1);
require __DIR__.'/../lib/WhatsAppIngressContract.php';
require __DIR__.'/../lib/WhatsAppOtpPolicy.php';
use Kareta\Api\Auth\{WhatsAppIngressContract as C,OtpPolicy};
function ck(bool $ok):void{if(!$ok)throw new RuntimeException('test failed');}
function reject(string $a,#[\SensitiveParameter] string $body,string $method='POST',string $type='application/json'):void{
    try{C::parse($a,$method,$type,$body);}catch(InvalidArgumentException $e){ck($e->getMessage()==='invalid_otp_request');return;}throw new RuntimeException('unexpected acceptance');
}
function perm(array $a):array{
    if(count($a)<=1)return [$a];$out=[];
    foreach($a as $k=>$v){$rest=$a;unset($rest[$k]);foreach(perm($rest) as $p)$out[]=[$k=>$v]+$p;}
    return $out;
}
$req='auth.whatsapp.request';$verify='auth.whatsapp.verify';
$n='11111111-2222-4333-8444-555555555555';$id='aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee';
$phone='+77000000000';$body=['phone'=>$phone,'idempotency_key'=>$id,'client_nonce'=>$n];
$policy=new OtpPolicy(str_repeat('t',32));$now=10000;
$check=$body;ksort($check,SORT_STRING);
foreach(perm($body) as $p){foreach(['application/json','application/json; charset=UTF-8','Application/JSON; charset = utf-8'] as $type){
    $raw=json_encode($p,JSON_THROW_ON_ERROR|JSON_PRETTY_PRINT);
    $value=C::parse($req,'POST',$type,$raw);ck($value===$check);
    $res=$policy->issue($value['phone'],$value['client_nonce'],$value['idempotency_key'],$now);
    ck(isset($res['transport_code'])&&strlen($res['transport_code'])===6);
}}
$v=['challenge_id'=>str_repeat('a',48),'code'=>'000001','client_nonce'=>$n];$canonical=$v;ksort($canonical,SORT_STRING);
foreach(perm($v) as $p){ck(C::parse($verify,'POST','application/json',json_encode($p,JSON_THROW_ON_ERROR))===$canonical);}
$raw=json_encode($body,JSON_THROW_ON_ERROR);
reject($req,$raw,'GET');reject($req,$raw,'PUT');reject($req,$raw,'post');reject('auth.session.me',$raw);
foreach(['text/plain','multipart/form-data','application/json; charset=UTF-16','application/json; charset=UTF-8; x=y','application/json, text/plain',"application/json\r\nX-Header: x",''] as $type)reject($req,$raw,'POST',$type);
foreach(['','{}','[]','null','true',str_repeat(' ',2049),$raw."\0",$raw.'{}',substr($raw,0,-1).',}',substr($raw,0,-1).',"consent":true}','{"phone":"+77000000000","phone":"+77000000000","client_nonce":"'.$n.'"}','{"phone":"+77000000000","client_nonce":"'.$n.'","client_nonce":"'.$n.'"}',str_replace('"phone"','"ph\\u006fne"',$raw),str_replace($phone,'\\u002b77000000000',$raw),str_replace($phone,'+07700000000',$raw),str_replace($phone,'+7',$raw),str_replace($phone,'+77000000000 ',$raw),str_replace($n,'short',$raw),str_replace($n,str_repeat('a',129),$raw),str_replace('"'.$phone.'"','77000000000',$raw),str_replace('"'.$phone.'"','null',$raw),str_replace('"'.$phone.'"','["'.$phone.'"]',$raw),str_replace('"'.$phone.'"','{"x":"'.$phone.'"}',$raw),str_replace('"'.$phone.'"','true',$raw)] as $bad)reject($req,$bad);
foreach(['00001','0000000','１２３４５６','12345a','+12345'] as $code){$bad=$v;$bad['code']=$code;reject($verify,json_encode($bad,JSON_THROW_ON_ERROR));}
foreach([str_repeat('b',47),str_repeat('B',48),str_repeat('g',48),str_repeat('a',49)] as $challenge){$bad=$v;$bad['challenge_id']=$challenge;reject($verify,json_encode($bad,JSON_THROW_ON_ERROR));}
$bad=$v;$bad['code']=123456;reject($verify,json_encode($bad,JSON_THROW_ON_ERROR));
reject($req,json_encode($v,JSON_THROW_ON_ERROR));reject($verify,$raw);
// Ensure no accidental threshold bypass; exact valid bytes accepted only within body cap.
$max=$raw.str_repeat(' ',C::MAX_BODY-strlen($raw));ck(C::parse($req,'POST','application/json',$max)===$check);reject($req,$max.' ');
// Independently generate invalid over-budget fields and extra keys; all must reject.
for($i=0;$i<128;$i++){
    $bad=$body;$bad['client_nonce']=str_repeat('a',129+$i);reject($req,json_encode($bad,JSON_THROW_ON_ERROR));
    $bad=$v;$bad['device_id']='client-assertion-'.$i;reject($verify,json_encode($bad,JSON_THROW_ON_ERROR));
}
ck(C::disabledCapability()===['version'=>1,'enabled'=>false]);
echo "PASS strict fixed v1 ingress, all key permutations, 40+ invalid shapes, leading-zero OTP and disabled capability; no network or authority\n";
