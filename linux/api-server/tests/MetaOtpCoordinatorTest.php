<?php
declare(strict_types=1);
require __DIR__.'/../lib/MetaOtpTemplateContract.php';
require __DIR__.'/../lib/MetaOtpTransport.php';
require __DIR__.'/../lib/MetaOtpAttemptStore.php';
require __DIR__.'/../lib/MetaOtpCoordinator.php';
use Kareta\Api\Auth\{MetaOtpTemplateContract,MetaOtpTransport,MetaOtpDeliveryAttempt,OtpDeliveryClaimStore,MetaOtpCoordinator};
function ck(bool $v):void{if(!$v)throw new RuntimeException('assertion failed');}
$state=new class implements OtpDeliveryClaimStore {
    public array $claims=[];public int $calls=0;public int $finishes=0;public bool $failFinish=false;
    public function claim(string $id,string $phone,string $nonce,string $code,string $consentKey,int $now):?string{
        ++$this->calls;if(isset($this->claims[$id]))return null;return $this->claims[$id]=str_repeat('b',64);
    }
    public function finish(string $id,string $lease,array $receipt,int $now):bool{
        ++$this->finishes;ck($lease===$this->claims[$id]);if($this->failFinish)throw new RuntimeException('fixture commit failure');return true;
    }
};
$transport=new class implements MetaOtpTransport{
    public int $calls=0;public bool $fail=false;
    public function post(string $endpoint,string $body):array{
        ++$this->calls;if($this->fail)throw new RuntimeException('fixture timeout');
        return ['status'=>200,'content_type'=>'application/json','body'=>json_encode(['messaging_product'=>'whatsapp','contacts'=>[['input'=>'77000000001','wa_id'=>'77000000001']],'messages'=>[['id'=>'wamid.fixture']]])];
    }
};
$contract=new MetaOtpTemplateContract('v27.0','12345','67890','fixture','ru',str_repeat('k',32));$attempt=new MetaOtpDeliveryAttempt($contract,$transport);
$now=1000;$clock=fn()=>1000;
$disabled=new MetaOtpCoordinator($state,$attempt,$clock,false);$enabled=new MetaOtpCoordinator($state,$attempt,$clock,true);
$invoke=fn($c,$i)=>$c->dispatchReserved(str_repeat($i,48),'+77000000001',str_repeat('n',24),'000123',str_repeat('c',64));
ck($invoke($disabled,'a')===['state'=>'disabled']&&$state->calls===0&&$transport->calls===0);
ck($invoke($enabled,'a')===['state'=>'submitted']&&$transport->calls===1&&$state->finishes===1);
ck($invoke($enabled,'a')===['state'=>'not_claimed']&&$transport->calls===1);
$transport->fail=true;ck($invoke($enabled,'b')===['state'=>'uncertain']&&$transport->calls===2&&$state->finishes===2);
ck($invoke($enabled,'b')===['state'=>'not_claimed']&&$transport->calls===2);
$transport->fail=false;$state->failFinish=true;ck($invoke($enabled,'c')===['state'=>'uncertain']&&$transport->calls===3);
ck($invoke($enabled,'c')===['state'=>'not_claimed']&&$transport->calls===3);
$times=[1000,1002];$delayed=new MetaOtpCoordinator($state,$attempt,function()use(&$times){return array_shift($times);},true);
ck($invoke($delayed,'d')===['state'=>'uncertain']&&$transport->calls===3);
ck($invoke($enabled,'d')===['state'=>'not_claimed']&&$transport->calls===3);
echo "PASS coordinator one durable claim per challenge, no resend on timeout/write failure/delay, disabled sends nothing; no network\n";
