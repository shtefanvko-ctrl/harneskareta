<?php
declare(strict_types=1);
namespace Kareta\Api\Hermes;
use PDO;
use PDOException;
use RuntimeException;
use Throwable;

final class PdoInbox implements TransactionalInbox {
    private readonly HermesCipher $cipher;
    public function __construct(private readonly PDO $pdo, string $encryptionKey) {
        $this->cipher=new HermesCipher($encryptionKey);
    }
    public function accept(ChannelEvent $e):bool {
        if ($this->pdo->inTransaction())throw new RuntimeException('nested_transaction');
        $this->pdo->beginTransaction();
        try {
            try {
                $s=$this->pdo->prepare('INSERT INTO hermes_event_claim(event_id,fingerprint,subject_id,channel,kind) VALUES (?,?,?,?,?)');
                $s->execute([$e->id,$e->fingerprint,$e->subject,$e->channel,$e->kind]);
            } catch(PDOException $ex) {
                // Only actual unique-key conflict, not foreign-key/other errors.
                if (($ex->errorInfo[0]??null)!=='23000'||(int)($ex->errorInfo[1]??0)!==1062)throw $ex;
                // Duplicate insert has already resolved the unique-key lock. Read the committed claim; no UPDATE/DELETE privilege needed.
                $s=$this->pdo->prepare('SELECT fingerprint,subject_id,channel,kind FROM hermes_event_claim WHERE event_id=?');
                $s->execute([$e->id]);$prior=$s->fetch(PDO::FETCH_ASSOC);
                if(!is_array($prior)||!hash_equals($prior['fingerprint'],$e->fingerprint)||
                    !hash_equals($prior['subject_id'],$e->subject)||$prior['channel']!==$e->channel||$prior['kind']!==$e->kind)
                    throw new RuntimeException('conflicting_event_reuse');
                $s=$this->pdo->prepare($e->kind==='message'?'SELECT event_id FROM hermes_inbox WHERE event_id=?':'SELECT event_id FROM hermes_delivery WHERE event_id=?');
                $s->execute([$e->id]);if($s->fetchColumn()!==$e->id)throw new RuntimeException('incomplete_prior_event');
                $this->pdo->commit();return false;
            }
            if ($e->kind==='message') {
                $sealed=$this->cipher->seal($e);
                $s=$this->pdo->prepare('INSERT INTO hermes_inbox(event_id,encrypted_body) VALUES (?,?)');
                $s->bindValue(1,$e->id);$s->bindValue(2,$sealed,PDO::PARAM_LOB);$s->execute();
            } else {
                $s=$this->pdo->prepare('INSERT INTO hermes_delivery(event_id,state) VALUES (?,?)');
                $s->execute([$e->id,$e->body]);
            }
            $this->pdo->commit();return true;
        } catch(Throwable $ex) {
            if($this->pdo->inTransaction())$this->pdo->rollBack();
            // Never include provider payload, phone, text, SQL or credentials in external error responses.
            throw $ex;
        }
    }
    public function decrypt(string $expectedId,string $sealed):string {
        return $this->cipher->open($expectedId,$sealed);
    }
}
