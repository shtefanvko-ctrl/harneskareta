<?php
declare(strict_types=1);
namespace Kareta\Api\Auth;
use PDO;
use RuntimeException;

/**
 * Internal bounded verifier minimization. No row deletion, new timer, public route or session access.
 * Invoke only with a maintenance-owned restricted connection and a trusted server clock.
 */
final class OtpExpirySweep {
    public const MAX_BATCH=100;
    public function __construct(private readonly PDO $db){}
    public function scrubExpired(int $now,int $limit=100):int {
        if($now<0||$now>PHP_INT_MAX-300||$limit<1||$limit>self::MAX_BATCH)
            throw new RuntimeException('invalid_expiry_batch');
        if($this->db->inTransaction())throw new RuntimeException('nested_transaction');
        // Atomic single-table update; doesn't lock the subject gate or modify any identity/idempotency metadata.
        // The validated integer LIMIT is bounded and never provided by a public request.
        $s=$this->db->prepare("UPDATE otp_challenge SET state='expired',code_hash=? WHERE state IN ('pending_delivery','active') AND expires_at<=? ORDER BY expires_at,id LIMIT ".$limit);
        $s->bindValue(1,OtpPolicy::ERASED_HASH,PDO::PARAM_STR);
        $s->bindValue(2,$now,PDO::PARAM_INT);
        $s->execute();
        $n=$s->rowCount();
        if($n<0||$n>$limit)throw new RuntimeException('invalid_expiry_result');
        return $n;
    }
}
