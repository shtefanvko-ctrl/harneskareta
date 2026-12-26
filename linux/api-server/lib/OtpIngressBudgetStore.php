<?php
declare(strict_types=1);
namespace Kareta\Api\Auth;
use PDO;
use RuntimeException;
use Throwable;

/** Internal durable budget only. All gateway actions share it before any account lookup.
 * No public route, no provider, no authorization, no raw peer or arbitrary row creation.
 * Migration must have seeded all rows, and the operator must explicitly bind the
 * stable configuration. Caller-provided forwarding headers are never trusted.
 */
final class OtpIngressBudgetStore {
    public const GLOBAL=4096;
    public function __construct(private readonly PDO $db,private readonly OtpIngressBudget $policy){}
    private function lock(int $id):array{
        $q=$this->db->prepare('SELECT history_json,last_seen,binding_id FROM otp_ingress_budget WHERE bucket_id=? FOR UPDATE');
        $q->execute([$id]);$row=$q->fetch(PDO::FETCH_ASSOC);
        if(!$row||!is_string($row['history_json'])||
            !(is_int($row['last_seen'])||(is_string($row['last_seen'])&&preg_match('/\A(?:0|[1-9][0-9]{0,18})\z/D',$row['last_seen'])&&(string)(int)$row['last_seen']===$row['last_seen'])))
            throw new RuntimeException('invalid_ingress_budget_row');
        return $row;
    }
    private function save(int $id,array $times,int $now):void{
        $q=$this->db->prepare('UPDATE otp_ingress_budget SET history_json=?,last_seen=? WHERE bucket_id=?');
        $q->execute([json_encode($times,JSON_THROW_ON_ERROR),$now,$id]);
        if($q->rowCount()!==1)throw new RuntimeException('ingress_budget_conflict');
    }
    /** Invalid/unproven input and missing/config-mismatched storage fail closed. */
    public function admitDirect(#[\SensitiveParameter] string $serverObservedPeer,int $now,bool $directPeerProven=false):bool{
        $id=$this->policy->directBucket($serverObservedPeer,$directPeerProven);
        if($id<0||$id>=self::GLOBAL||$now<0||$this->db->inTransaction())throw new RuntimeException('invalid_ingress_budget_context');
        $this->db->beginTransaction();
        try{
            // Strict single lock order for every request, serializes global cap.
            $g=$this->lock(self::GLOBAL);
            if(!is_string($g['binding_id'])||!hash_equals($this->policy->bindingId(),$g['binding_id']))
                throw new RuntimeException('unbound_ingress_budget');
            $b=$this->lock($id);
            if($b['binding_id']!==null)throw new RuntimeException('invalid_ingress_budget_bucket');
            $result=OtpIngressBudget::admit($g['history_json'],(int)$g['last_seen'],$b['history_json'],(int)$b['last_seen'],$now);
            if($result===null){$this->db->commit();return false;}
            $this->save(self::GLOBAL,$result['global'],$now);
            $this->save($id,$result['bucket'],$now);
            $this->db->commit();
            return true;
        }catch(Throwable $e){if($this->db->inTransaction())$this->db->rollBack();throw $e;}
    }
}
