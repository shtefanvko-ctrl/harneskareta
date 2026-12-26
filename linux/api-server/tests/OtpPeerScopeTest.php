<?php
declare(strict_types=1);
require __DIR__.'/../lib/OtpPeerScope.php';
require __DIR__.'/../lib/WhatsAppOtpPolicy.php';
use Kareta\Api\Auth\{OtpPeerScope as P,OtpPolicy};
function ck(bool $ok):void{if(!$ok)throw new RuntimeException('test failed');}
function reject(#[\SensitiveParameter] string $ip,bool $proof=true):void{
    try{P::direct($ip,$proof);}catch(InvalidArgumentException $e){ck($e->getMessage()==='unverified_otp_peer');return;}throw new RuntimeException('unexpected peer acceptance');
}
reject('192.0.2.1',false);reject('2001:db8::1',false);
$v4=P::direct('192.0.2.1',true);
ck($v4==='ipv4:192.0.2.1'&&P::direct('::ffff:192.0.2.1',true)===$v4&&P::direct('0:0:0:0:0:ffff:c000:201',true)===$v4);
ck(P::direct('192.0.2.2',true)!==$v4);
ck(P::direct('10.0.0.1',true)==='ipv4:10.0.0.1');
$v6=P::direct('2001:db8:1234:abcd::1',true);ck($v6==='ipv6-prefix64:20010db81234abcd');
ck(P::direct('2001:0DB8:1234:ABCD:0000:0000:0000:0002',true)===$v6);
ck(P::direct('2001:db8:1234:abce::1',true)!==$v6);
ck(P::direct('fd00::2',true)==='ipv6-prefix64:fd00000000000000');
foreach(['',' 192.0.2.1','192.0.2.1 ','192.000.2.1','192.0.2.','256.1.1.1','192.0.2.1:443','[2001:db8::1]','192.0.2.1, 198.51.100.2',"192.0.2.1\r\nX-Forwarded-For: 198.51.100.2",'fe80::1%eth0','localhost','::','::1','0.0.0.0','0.1.2.3','127.0.0.2','::ffff:127.0.0.1','169.254.1.3','224.0.0.1','255.255.255.255','ff02::1','fe80::1','::192.0.2.1',str_repeat('a',46)] as $ip)reject($ip);
for($i=1;$i<=255;$i++)ck(P::direct('2001:db8:1234:abcd::'.dechex($i),true)===$v6);
$policy=new OtpPolicy(str_repeat('k',32));
$key=$policy->rateKey('peer',$v4);ck(strlen($key)===64&&$key!==$v4);
ck($key===$policy->rateKey('peer',P::direct('::ffff:192.0.2.1',true)));
ck($key!==$policy->rateKey('verify_peer',$v4)&&$key!==$policy->rateKey('peer',$v6));
echo "PASS disabled-default direct-peer scope, mapped IPv4 normalization, 255 IPv6 rotations, malformed/proxy header denial, separate opaque rate keys; no live network\n";
