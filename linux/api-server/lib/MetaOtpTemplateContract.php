<?php
declare(strict_types=1);
namespace Kareta\Api\Auth;

use InvalidArgumentException;

/** Internal pure Cloud API contract. No HTTP transport, public endpoint, credentials or send side effects. */
final class MetaOtpTemplateContract {
    // These parameters MUST be loaded from a verified owner-controlled configuration.
    public function __construct(
        private readonly string $graphVersion,
        private readonly string $waba,
        private readonly string $phoneId,
        private readonly string $template,
        private readonly string $language,
        #[\SensitiveParameter] private readonly string $correlationKey
    ) {
        if(!preg_match('/^v[1-9][0-9]\.0$/D',$graphVersion)||
           !preg_match('/^[0-9]{5,32}$/D',$waba)||!preg_match('/^[0-9]{5,32}$/D',$phoneId)||
           !preg_match('/^[a-z0-9_]{1,100}$/D',$template)||
           !preg_match('/^[a-z]{2,3}(?:_[A-Z]{2})?$/D',$language)||strlen($correlationKey)<32)
            throw new InvalidArgumentException('invalid_provider_configuration');
    }
    public function endpoint():string {
        return 'https://graph.facebook.com/'.$this->graphVersion.'/'.$this->phoneId.'/messages';
    }
    private static function digits(#[\SensitiveParameter] string $phone):?string {
        return preg_match('/^\+?[1-9][0-9]{7,14}$/D',$phone)?ltrim($phone,'+'):null;
    }
    /** Only for a newly reserved challenge and a user-confirmed recipient/delivery consent. Never log or persist this body. */
    public function body(#[\SensitiveParameter] string $phone,#[\SensitiveParameter] string $code):string {
        if(!str_starts_with($phone,'+')||($to=self::digits($phone))===null||!preg_match('/^[0-9]{6}$/D',$code))
            throw new InvalidArgumentException('invalid_recipient_or_code');
        $param=['type'=>'text','text'=>$code];
        return json_encode(['messaging_product'=>'whatsapp','recipient_type'=>'individual','to'=>$to,'type'=>'template',
            'template'=>['name'=>$this->template,'language'=>['code'=>$this->language],'components'=>[
                ['type'=>'body','parameters'=>[$param]],
                ['type'=>'button','sub_type'=>'url','index'=>'0','parameters'=>[$param]]
            ]]],JSON_THROW_ON_ERROR);
    }
    /** Raw provider ID must never become public account or OTP identity. Authenticated webhook may use this same opaque key. */
    public function correlation(#[\SensitiveParameter] string $messageId):string {
        if(!preg_match('~^wamid\.[A-Za-z0-9._=+/-]{1,500}$~D',$messageId))
            throw new InvalidArgumentException('invalid_provider_receipt');
        return hash_hmac('sha256',json_encode(['otp_delivery',$this->waba,$this->phoneId,$messageId],JSON_THROW_ON_ERROR),$this->correlationKey);
    }
    /**
     * An accepted API response is not proof of handset delivery.
     * Unknown results (timeout, 429, 5xx, malformed, redirect, held) are never automatically resent.
     * On definite rejection no session is issued; later explicit requests follow OTP rate/cooldown rules.
     * HTTP transport must pin HTTPS origin, disable redirects and enforce bounded response/time limits.
     */
    public function receipt(int $status,string $contentType,#[\SensitiveParameter] string $body,
                            #[\SensitiveParameter] string $expectedPhone):array {
        $uncertain=['state'=>'uncertain'];
        $expected=self::digits($expectedPhone);
        if($expected===null||!str_starts_with($expectedPhone,'+')||strlen($body)>32768||
           strtolower(trim(explode(';',$contentType,2)[0]))!=='application/json')return $uncertain;
        try{$v=json_decode($body,false,16,JSON_THROW_ON_ERROR);}catch(\JsonException){return $uncertain;}
        if(!is_object($v))return $uncertain;
        if(in_array($status,[400,401,403,404,422],true)&&is_object($v->error??null))return ['state'=>'rejected'];
        if($status!==200||isset($v->error)||($v->messaging_product??null)!=='whatsapp'||
           !is_array($v->contacts??null)||count($v->contacts)!==1||
           !is_array($v->messages??null)||count($v->messages)!==1||
           !is_object($v->contacts[0])||!is_object($v->messages[0]))return $uncertain;
        $contact=$v->contacts[0];$message=$v->messages[0];
        if(!is_string($contact->input??null)||!hash_equals($expected,self::digits($contact->input)??'')||
           !is_string($contact->wa_id??null)||self::digits($contact->wa_id)===null||
           !is_string($message->id??null))return $uncertain;
        // Meta may report a different wa_id from input. Do not attach that identity to an account.
        if(property_exists($message,'message_status')&&$message->message_status!=='accepted')return $uncertain;
        try{$key=$this->correlation($message->id);}catch(InvalidArgumentException){return $uncertain;}
        return ['state'=>'accepted','receipt_key'=>$key];
    }
    public function __debugInfo():array{return ['provider'=>'WhatsApp Business Cloud API','configured'=>true];}
}
