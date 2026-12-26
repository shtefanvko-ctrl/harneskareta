<?php
declare(strict_types=1);
require __DIR__.'/../lib/MetaOtpTemplateContract.php';
require __DIR__.'/../lib/MetaOtpTransport.php';
use Kareta\Api\Auth\{MetaOtpTemplateContract,MetaOtpTransport,MetaOtpTransportPolicy,MetaOtpCurlTransport,MetaOtpDeliveryAttempt};
function ck(bool $v):void{if(!$v)throw new RuntimeException('assertion failed');}
function rejects(callable $f):void{try{$f();}catch(InvalidArgumentException|RuntimeException){return;}throw new RuntimeException('expected rejection');}
$contract=new MetaOtpTemplateContract('v27.0','12345','67890','fixture','ru',str_repeat('k',32));
$token=str_repeat('fixture_token_',3);$phone='+77000000001';$code='000123';$url=$contract->endpoint();$body=$contract->body($phone,$code);
MetaOtpTransportPolicy::validate($url,$body,$token);
foreach(['http://graph.facebook.com/v27.0/67890/messages','https://graph.facebook.com.evil.example/v27.0/67890/messages','https://graph.facebook.com@evil.example/v27.0/67890/messages',$url.'?x=y',$url.'/', 'https://graph.facebook.com:443/v27.0/67890/messages'] as $bad)
    rejects(fn()=>MetaOtpTransportPolicy::validate($bad,$body,$token));
foreach(["abc\r\nX-fake: x",'short','token with spaces'] as $bad)rejects(fn()=>MetaOtpTransportPolicy::validate($url,$body,$bad));
rejects(fn()=>MetaOtpTransportPolicy::validate($url,str_repeat('a',4097),$token));
$buf='';ck(MetaOtpTransportPolicy::append($buf,str_repeat('x',32767))===32767);ck(MetaOtpTransportPolicy::append($buf,'x')===1);ck(MetaOtpTransportPolicy::append($buf,'x')===0&&strlen($buf)===32768);
$disabled=new MetaOtpCurlTransport($token);rejects(fn()=>$disabled->post($url,$body)); // no socket, even if curl exists
$fake=new class implements MetaOtpTransport {
    public int $calls=0;public bool $fail=false;public int $status=200;
    public function post(string $endpoint,string $body):array{
        ++$this->calls;ck($endpoint==='https://graph.facebook.com/v27.0/67890/messages');
        $v=json_decode($body,true);ck($v['template']['components'][0]['parameters'][0]['text']==='000123');
        if($this->fail)throw new RuntimeException('synthetic timeout with sensitive details');
        return ['status'=>$this->status,'content_type'=>'application/json','body'=>json_encode(['messaging_product'=>'whatsapp','contacts'=>[['input'=>'77000000001','wa_id'=>'77000000001']],'messages'=>[['id'=>'wamid.fixture']]])];
    }
};
$attempt=new MetaOtpDeliveryAttempt($contract,$fake);
ck($attempt->dispatch($phone,$code,false)===['state'=>'disabled']&&$fake->calls===0);
ck($attempt->dispatch($phone,$code,true)['state']==='accepted'&&$fake->calls===1);
$fake->fail=true;ck($attempt->dispatch($phone,$code,true)===['state'=>'uncertain']&&$fake->calls===2);
$fake->fail=false;$fake->status=302;ck($attempt->dispatch($phone,$code,true)===['state'=>'uncertain']&&$fake->calls===3);
$fake->status=429;ck($attempt->dispatch($phone,$code,true)===['state'=>'uncertain']&&$fake->calls===4);
echo "PASS no-send default, fixed TLS origin/token policy, bounded response, fake single attempt and no retry after timeout/redirect/rate-limit; no network calls\n";
