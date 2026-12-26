<?php
declare(strict_types=1);
namespace Kareta\Api\Auth;
use InvalidArgumentException;

/**
 * Internal pilot admission budget for the OTP/device-proof gateway.
 * Shared by all OTP actions, checked BEFORE account/device lookup or signature work.
 * No route, provider, account or persistence. Caller must lock global then bucket
 * rows and atomically commit both returned histories. Refusal never writes either.
 * A separate edge rate limiter is required for attempts rejected before admission.
 */
final class OtpIngressBudget {
    public const GLOBAL_LIMIT=120;
    public const BUCKET_LIMIT=12;
    public const BUCKETS=4096;
    public function __construct(#[\SensitiveParameter] private readonly string $stableBucketSecret){
        if(strlen($stableBucketSecret)<32)throw new InvalidArgumentException('invalid_ingress_budget_configuration');
    }
    /** Configuration binding, not a secret; provision explicitly in the global row. */
    public function bindingId():string {
        return hash_hmac('sha256','kareta-otp-ingress-budget-binding-v1',$this->stableBucketSecret);
    }
    /** Proven direct peer only. No proxy headers, client IP, arbitrary scope or raw IP retention. */
    public function directBucket(#[\SensitiveParameter] string $remoteAddress,bool $directPeerProven=false):int {
        $normalized=OtpPeerScope::direct($remoteAddress,$directPeerProven);
        $digest=hash_hmac('sha256',"kareta-otp-ingress-bucket-v1\0".$normalized,$this->stableBucketSecret);
        return (int)hexdec(substr($digest,0,3));
    }
    /** All caller actions share one fixed pool; collisions only tighten admission. */
    public static function admit(string $globalHistory,int $globalLast,string $bucketHistory,int $bucketLast,int $now):?array {
        // Validate both histories even if the first budget is already depleted.
        $global=OtpPolicy::rollingIssueTimes($globalHistory,$globalLast,$now,self::GLOBAL_LIMIT);
        $bucket=OtpPolicy::rollingIssueTimes($bucketHistory,$bucketLast,$now,self::BUCKET_LIMIT);
        if($global===null||$bucket===null)return null;
        return ['global'=>$global,'bucket'=>$bucket,'last_seen'=>$now];
    }
}
