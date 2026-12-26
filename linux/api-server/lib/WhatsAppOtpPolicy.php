<?php
declare(strict_types=1);
namespace Kareta\Api\Auth;
use InvalidArgumentException;
use RuntimeException;

final class OtpPolicy {
    public const TTL=300;
    public const ATTEMPTS=5;
    public const RESEND_COOLDOWN=60;
    // Terminal challenges preserve idempotency/audit metadata, not the OTP verifier.
    public const ERASED_HASH='0000000000000000000000000000000000000000000000000000000000000000';
    public function __construct(private readonly string $secret) {
        if(strlen($secret)<32)throw new InvalidArgumentException('invalid_configuration');
    }
    private function digest(string $domain,array $fields):string {
        return hash_hmac('sha256',json_encode([$domain,...$fields],JSON_THROW_ON_ERROR),$this->secret);
    }
    public function phoneKey(string $phone):string {
        if(!preg_match('/^\+[1-9][0-9]{7,14}$/D',$phone))throw new InvalidArgumentException('invalid_phone');
        return $this->digest('phone',[$phone]);
    }
    public function nonceKey(string $nonce):string {
        if(strlen($nonce)<16||strlen($nonce)>128||!preg_match('/^[A-Za-z0-9._~-]+$/D',$nonce))throw new InvalidArgumentException('invalid_nonce');
        return $this->digest('client_nonce',[$nonce]);
    }
    public function idempotencyKey(string $id):string {
        if(strlen($id)<16||strlen($id)>128||!preg_match('/^[A-Za-z0-9._~-]+$/D',$id))throw new InvalidArgumentException('invalid_idempotency_key');
        return $this->digest('request',[$id]);
    }
    /** Caller supplies trusted server-observed device/fingerprint or peer IP, never arbitrary client headers. */
    public function rateKey(string $scope,string $value):string {
        if(!in_array($scope,['device','peer','verify_device','verify_peer'],true)||$value===''||strlen($value)>256||preg_match('/[\x00-\x1f\x7f]/',$value))
            throw new InvalidArgumentException('invalid_rate_scope');
        return $this->digest('rate',[$scope,$value]);
    }
    /** Exact rolling 15-minute cap, bounded history; caller holds the scope row lock. */
    public static function rollingIssueTimes(string $encoded,int $lastSeen,int $now,int $limit):?array {
        if($lastSeen<0||$now<0||$limit<1||$limit>120||strlen($encoded)>4096)
            throw new RuntimeException('invalid_rate_history');
        // Decode JSON arrays, not objects that happen to have numeric property names.
        try{$times=json_decode($encoded,false,4,JSON_THROW_ON_ERROR);}
        catch(\JsonException $e){throw new RuntimeException('invalid_rate_history',0,$e);}
        if(!is_array($times)||!array_is_list($times)||count($times)>$limit||($times===[]&&$lastSeen!==0))
            throw new RuntimeException('invalid_rate_history');
        $prev=-1;
        foreach($times as $t){
            if(!is_int($t)||$t<0||$t<$prev||$t>$lastSeen)throw new RuntimeException('invalid_rate_history');
            $prev=$t;
        }
        if($times!==[]&&$prev!==$lastSeen)throw new RuntimeException('invalid_rate_history');
        if($now<$lastSeen)return null;
        $times=array_values(array_filter($times,static fn(int $t):bool=>$now-$t<900));
        if(count($times)>=$limit)return null;
        $times[]=$now;return $times;
    }
    private function codeHash(string $id,string $phoneKey,string $nonceKey,string $code):string {
        return $this->digest('otp_code',[$id,$phoneKey,$nonceKey,$code]);
    }
    /**
     * Caller must atomically enforce per-subject/device/IP rate and idempotency, and persist only record.
     * Clear code is returned to the authorized delivery transport ONLY, never Hermes or public API.
     */
    public function issue(string $phone,string $nonce,string $requestId,int $now):array {
        if($now<0||$now>PHP_INT_MAX-self::TTL)throw new InvalidArgumentException('invalid_time');
        $phoneKey=$this->phoneKey($phone);$nonceKey=$this->nonceKey($nonce);$requestKey=$this->idempotencyKey($requestId);
        do{$id=bin2hex(random_bytes(24));$code=str_pad((string)random_int(0,999999),6,'0',STR_PAD_LEFT);
            $hash=$this->codeHash($id,$phoneKey,$nonceKey,$code);
        }while($hash===self::ERASED_HASH);
        $record=['id'=>$id,'phone_key'=>$phoneKey,'nonce_key'=>$nonceKey,'request_key'=>$requestKey,
            'code_hash'=>$hash,'created_at'=>$now,'expires_at'=>$now+self::TTL,
            'attempts'=>0,'state'=>'pending_delivery'];
        return ['record'=>$record,'transport_code'=>$code];
    }
    /** Internal send claim binds the transient code and confirmed recipient to the existing pending row. */
    public function matchesPendingDelivery(array $row,#[\SensitiveParameter] string $phone,
                                           #[\SensitiveParameter] string $nonce,#[\SensitiveParameter] string $code,int $now):bool {
        self::validate($row);
        if($row['state']!=='pending_delivery'||$now<$row['created_at']||$now>=$row['expires_at']||
           !preg_match('/^[0-9]{6}$/D',$code))return false;
        try{$p=$this->phoneKey($phone);$n=$this->nonceKey($nonce);}catch(InvalidArgumentException){return false;}
        return hash_equals($row['phone_key'],$p)&&hash_equals($row['nonce_key'],$n)&&
            hash_equals($row['code_hash'],$this->codeHash($row['id'],$p,$n,$code));
    }
    /** State transition only after verified transport acceptance; no invented provider result. */
    public function deliveryResult(array $row,bool $accepted,int $now):array {
        self::validate($row);
        if($row['state']!=='pending_delivery')throw new RuntimeException('invalid_transition');
        if($now<$row['created_at']||$now>=$row['expires_at'])$accepted=false;
        $row['state']=$accepted?'active':'delivery_failed';
        if(!$accepted)$row['code_hash']=self::ERASED_HASH;return $row;
    }
    private static function validate(array $r):void {
        foreach(['id'=>48,'phone_key'=>64,'nonce_key'=>64,'request_key'=>64,'code_hash'=>64] as $k=>$len)
            if(!isset($r[$k])||!is_string($r[$k])||strlen($r[$k])!==$len||!ctype_xdigit($r[$k]))throw new RuntimeException('invalid_challenge');
        if(!is_int($r['created_at']??null)||!is_int($r['expires_at']??null)||!is_int($r['attempts']??null)||
            $r['created_at']<0||$r['expires_at']-$r['created_at']!==self::TTL||$r['attempts']<0||$r['attempts']>self::ATTEMPTS||
            !in_array($r['state']??null,['pending_delivery','delivery_failed','active','consumed','expired','locked','superseded'],true))
            throw new RuntimeException('invalid_challenge');
        $live=in_array($r['state'],['pending_delivery','active'],true);
        if($live===($r['code_hash']===self::ERASED_HASH))throw new RuntimeException('invalid_challenge_verifier');
    }
    /** Pure transition. DB must lock row and atomically persist returned record and session issuance; never issue session here. */
    public function verify(array $row,string $nonce,string $code,int $now):array {
        self::validate($row);$reject=['record'=>$row,'verified'=>false];
        if($now<$row['created_at']||!in_array($row['state'],['active','pending_delivery'],true))return $reject;
        if($now>=$row['expires_at']) {$row['state']='expired';$row['code_hash']=self::ERASED_HASH;return ['record'=>$row,'verified'=>false];}
        if($row['state']!=='active')return $reject;
        if($row['attempts']>=self::ATTEMPTS){$row['state']='locked';$row['code_hash']=self::ERASED_HASH;return ['record'=>$row,'verified'=>false];}
        try{$nonceKey=$this->nonceKey($nonce);}catch(InvalidArgumentException){$nonceKey='';}
        // Wrong nonce cannot consume genuine user's attempts; outer subject/IP rate limiting is mandatory.
        if(!hash_equals($row['nonce_key'],$nonceKey))return $reject;
        ++$row['attempts'];
        $valid=preg_match('/^[0-9]{6}$/D',$code)===1&&hash_equals($row['code_hash'],$this->codeHash($row['id'],$row['phone_key'],$row['nonce_key'],$code));
        $row['state']=$valid?'consumed':($row['attempts']>=self::ATTEMPTS?'locked':'active');
        if($row['state']!=='active')$row['code_hash']=self::ERASED_HASH;
        return ['record'=>$row,'verified'=>$valid];
    }
}
