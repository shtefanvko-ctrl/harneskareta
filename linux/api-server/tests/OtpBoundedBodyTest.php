<?php
declare(strict_types=1);
require __DIR__.'/../lib/WhatsAppIngressContract.php';
require __DIR__.'/../lib/OtpBoundedBody.php';
use Kareta\Api\Auth\{OtpBoundedBody as B,WhatsAppIngressContract as C};
function ck(bool $v):void{if(!$v)throw new RuntimeException('test failed');}
function memory(#[\SensitiveParameter] string $input){
    $f=fopen('php://memory','w+b');fwrite($f,$input);rewind($f);return $f;
}
function fails(#[\SensitiveParameter] mixed $f,?string $size=null,?string $encoding=null,string $method='POST',string $action='auth.whatsapp.request',string $type='application/json'):void{
    try{B::parse($action,$method,$type,$size,$encoding,$f);}catch(InvalidArgumentException $e){ck($e->getMessage()==='invalid_otp_request');return;}throw new RuntimeException('unexpected acceptance');
}
$a='auth.whatsapp.request';$v=['phone'=>'+77000000000','client_nonce'=>'aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee','idempotency_key'=>'11111111-2222-4333-8444-555555555555'];$raw=json_encode($v,JSON_THROW_ON_ERROR);ksort($v,SORT_STRING);
foreach([null,(string)strlen($raw)] as $size){foreach([null,'identity'] as $encoding){
 $f=memory($raw);ck(B::parse($a,'POST','application/json; charset=UTF-8',$size,$encoding,$f)===$v);ck(ftell($f)===strlen($raw));fclose($f);
}}
foreach(['0','-1','1.5','01','+1','2049','9999','999999','123,123',"123\r\n"] as $size){
 $f=memory($raw);fails($f,$size);ck(ftell($f)===0);fclose($f);
}
foreach(['gzip','br','identity,identity',''] as $encoding){$f=memory($raw);fails($f,null,$encoding);ck(ftell($f)===0);fclose($f);}
foreach(['GET','PUT'] as $method){$f=memory($raw);fails($f,null,null,$method);ck(ftell($f)===0);fclose($f);}
$f=memory($raw);fails($f,null,null,'POST','auth.session.me');ck(ftell($f)===0);fclose($f);
$f=memory($raw);fails($f,(string)(strlen($raw)+1));fclose($f);
$f=memory($raw);fails($f,(string)(strlen($raw)-1));fclose($f);
$f=memory($raw);fails($f,null,null,'POST',$a,'text/html');fclose($f);
$max=$raw.str_repeat(' ',C::MAX_BODY-strlen($raw));
$f=memory($max);ck(B::parse($a,'POST','application/json','2048',null,$f)===$v);fclose($f);
$f=memory($max.str_repeat(' ',65536));fails($f);ck(ftell($f)===2049);fclose($f);
$f=memory($max.' ');fails($f,'2048');ck(ftell($f)===2049);fclose($f);
$f=memory('');fails($f);fclose($f);
$f=memory($raw);fclose($f);fails($f);fails('php://input');fails(null);
echo "PASS bounded stream exact length, chunked/unknown length, 2048 accepted, oversize reads only 2049, no compression or path injection\n";
