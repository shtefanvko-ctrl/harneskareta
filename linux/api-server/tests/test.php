<?php
declare(strict_types=1);
require __DIR__.'/../lib/Api.php';
use Kareta\Api\{Api,CatalogReader};
final class FixtureReader implements CatalogReader {
    function services():array{return [['id'=>'fixture-svc','name'=>'Тестовая услуга','shortDesc'=>'Лаборатория','active'=>true]];}
    function providers(string $kind):array{return $kind==='masters'?[]:[['id'=>'fixture-sto','name'=>'Тестовая станция','spec'=>'Ремонт','city'=>'Тестовый город']];}
}
function check(bool $ok,string $context):void{if(!$ok)throw new RuntimeException($context);}
$a=new Api(fn()=>new FixtureReader());
$actions=[['GET','services.catalog','',200,''],['GET','masters.catalog&type=all','',200,''],['GET','auth.whatsapp.capabilities','',200,''],['POST','auth.whatsapp.request','{"phone":"+77000000001","idempotency_key":"fixture","client_nonce":"nonce"}',503,'application/json'],['POST','auth.whatsapp.verify','{"challenge_id":"fixture","code":"123456","client_nonce":"nonce"}',503,'application/json']];
$receipts=[];
foreach($actions as [$method,$action,$payload,$status,$media]){
 $r=$a->handle($method,'action='.$action,$media,$payload);check($status===$r->status,$action);
 $x=['action'=>$action,'url'=>'https://s.kareta.kz/api/db.php?action='.$action,'method'=>$method,'media'=>'application/json; charset=utf-8','redirected'=>false,'status'=>$r->status,'body'=>$r->json()];if($method==='POST')$x['payload']=json_decode($payload,true);$receipts[]=$x;
}
check($a->handle('GET','action=auth.whatsapp.capabilities','','')->body['enabled']===false,'disabled');
foreach([['GET','action=services.catalog&action=masters.catalog','','',400],['GET','action[]=services.catalog','','',400],['GET','action=masters.catalog','','',400],['GET','action=services.catalog&type=all','','',400],['POST','action=services.catalog','application/json','{}',405],['GET','action=unknown','','',404],['GET','action=services.catalog','','{}',400],['POST','action=auth.whatsapp.request','text/plain','{}',415],['POST','action=auth.whatsapp.request','application/json','{}',400],['POST','action=auth.whatsapp.request','application/json',str_repeat('x',4097),413],['POST','action=auth.whatsapp.verify','application/json','{"action":"auth.whatsapp.verify","challenge_id":"x","code":"123456","client_nonce":"n"}',400]] as [$m,$q,$t,$b,$s])check($a->handle($m,$q,$t,$b)->status===$s,$q);
$failed=new Api(fn()=>throw new RuntimeException('secret must not leak'));$r=$failed->handle('GET','action=services.catalog','','');check($r->status===503&&!str_contains($r->json(),'secret'),'db failure');
file_put_contents($argv[1],json_encode(['isolated_fixture'=>true,'mode'=>'disabled','routes'=>$receipts],JSON_UNESCAPED_UNICODE|JSON_THROW_ON_ERROR));
echo "PASS actual PHP API dispatch: five contract routes + 12 negative checks; fixture reader only, disabled provider\n";
