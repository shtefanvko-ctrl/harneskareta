<?php
declare(strict_types=1);
require __DIR__.'/../lib/HermesChannels.php';
use Kareta\Api\Hermes\{ChannelCodec,MetaWebhook,ChannelEvent,HermesRouter,TransactionalInbox};
function check(bool $v):void { if(!$v)throw new RuntimeException('assertion failed'); }
function rejects(callable $f):void {try{$f();}catch(InvalidArgumentException|RuntimeException|JsonException){return;}throw new RuntimeException('expected rejection');}
final class MemoryInbox implements TransactionalInbox {
    public array $events=[]; public array $messages=[]; public array $delivery=[];public bool $fail=false;
    public function accept(ChannelEvent $e):bool {
        if(isset($this->events[$e->id])) {if($this->events[$e->id]!==$e->fingerprint)throw new RuntimeException('conflicting_reuse');return false;}
        if($this->fail)throw new RuntimeException('transaction_rolled_back');
        $this->events[$e->id]=$e->fingerprint;
        if($e->kind==='message')$this->messages[]=$e;else $this->delivery[]=$e;
        return true;
    }
}
$codec=new ChannelCodec(str_repeat('k',32));$secret=str_repeat('s',32);$verify=str_repeat('v',32);$hook=new MetaWebhook($secret,$verify,'123456','765432',$codec);
$sig=fn(string $r):string=>'sha256='.hash_hmac('sha256',$r,$secret);
$payload=['object'=>'whatsapp_business_account','entry'=>[['id'=>'123456','changes'=>[['field'=>'messages','value'=>['messaging_product'=>'whatsapp','metadata'=>['phone_number_id'=>'765432'],'messages'=>[['id'=>'wamid.fixture','from'=>'77000000001','type'=>'text','text'=>['body'=>'Добрый день']],['id'=>'wamid.media','from'=>'77000000001','type'=>'image','image'=>['id'=>'never_fetch']]],'statuses'=>[['id'=>'wamid.outgoing','recipient_id'=>'77000000001','status'=>'delivered']]]]]]]];
$raw=json_encode($payload,JSON_THROW_ON_ERROR);$events=$hook->parse($raw,$sig($raw));check(count($events)===2);check($events[0]->kind==='message'&&$events[1]->kind==='delivery');check(!str_contains(json_encode($events,JSON_THROW_ON_ERROR),'77000000001'));
$inbox=new MemoryInbox();$router=new HermesRouter($inbox);
check($router->ingest($events)===['accepted'=>2,'duplicate'=>0]);check($router->ingest($events)===['accepted'=>0,'duplicate'=>2]);check(count($inbox->messages)===1&&count($inbox->delivery)===1);
$bot=$codec->authenticatedBot('account-fixture','message.1','Вопрос');check($bot->subject!==$events[0]->subject);
$inbox->fail=true;rejects(fn()=>$router->ingest([$bot]));$inbox->fail=false;check($router->ingest([$bot])['accepted']===1);rejects(fn()=>$router->ingest([$codec->authenticatedBot('account-fixture','message.1','Другой текст')]));
check($hook->challenge('subscribe',$verify,'1234')==='1234');rejects(fn()=>$hook->challenge('subscribe','wrong','1234'));
rejects(fn()=>$hook->parse($raw.' ',$sig($raw)));rejects(fn()=>$hook->parse($raw,'sha256='.str_repeat('0',64)));
$bad=$payload;$bad['entry'][0]['id']='999999';$br=json_encode($bad);rejects(fn()=>$hook->parse($br,$sig($br)));
$bad=$payload;$bad['entry'][0]['changes'][0]['value']['metadata']['phone_number_id']='999999';$br=json_encode($bad);rejects(fn()=>$hook->parse($br,$sig($br)));
rejects(fn()=>$codec->authenticatedBot('account-fixture','bad',''));rejects(fn()=>$codec->authenticatedBot('account-fixture','bad',str_repeat('a',4097)));rejects(fn()=>$codec->authenticatedBot('account-fixture','bad',"x\x00y"));
check($codec->authenticatedBot('account-other','message.1','Вопрос')->id!==$bot->id);
echo "PASS signed webhook, WABA/phone scope, isolated delivery, opaque subject, authenticated bot contract, duplicate/conflict/rollback, no external sends\n";
require __DIR__.'/../lib/HermesCipher.php';
$cipher=new \Kareta\Api\Hermes\HermesCipher(str_repeat('c',32));
$sealed=$cipher->seal($bot);check($cipher->open($bot->id,$sealed)===$bot->body);check($cipher->seal($bot)!==$sealed);
$bad=$sealed;$bad[40]=chr(ord($bad[40])^1);rejects(fn()=>$cipher->open($bot->id,$bad));
rejects(fn()=>$cipher->open($events[0]->id,$sealed));rejects(fn()=>$cipher->open($bot->id,substr($sealed,0,-1)));
$max=$codec->authenticatedBot('a','max',str_repeat('A',4096));check(strlen($cipher->seal($max))===4200);
rejects(fn()=>new ChannelEvent($bot->id,$bot->subject,'bot','message',str_repeat('a',4097),$bot->fingerprint));
rejects(fn()=>new ChannelEvent($bot->id,$bot->subject,'bot','delivery','sent',$bot->fingerprint));
echo "PASS ciphertext tamper/truncate/swap, fresh nonce, maximum length and constructor validation\n";
