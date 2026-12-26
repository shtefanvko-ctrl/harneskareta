<?php
declare(strict_types=1);
namespace Kareta\Api\Hermes;

use InvalidArgumentException;
use RuntimeException;

final class ChannelEvent {
    public function __construct(
        public readonly string $id, public readonly string $subject,
        public readonly string $channel, public readonly string $kind,
        public readonly string $body, public readonly string $fingerprint
    ) {
        if (!preg_match('/^[a-f0-9]{64}$/D', $id) ||
            !preg_match('/^[a-f0-9]{64}$/D', $subject) ||
            !preg_match('/^[a-f0-9]{64}$/D', $fingerprint) ||
            !in_array($channel, ['bot','whatsapp'], true) ||
            !in_array($kind, ['message','delivery'], true))
            throw new InvalidArgumentException('invalid_event');
        if ($kind==='message' && (trim($body)==='' || strlen($body)>4096 || preg_match('//u',$body)!==1 || preg_match('/[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]/',$body)))
            throw new InvalidArgumentException('invalid_text');
        if ($kind==='delivery' && ($channel!=='whatsapp'||!in_array($body,['sent','delivered','read','failed'],true)))
            throw new InvalidArgumentException('invalid_delivery');
    }
}

final class ChannelCodec {
    public function __construct(private readonly string $key) {
        if (strlen($key) < 32) throw new InvalidArgumentException('invalid_configuration');
    }
    private function digest(string $domain, array $parts): string {
        return hash_hmac('sha256', json_encode([$domain,...$parts],JSON_THROW_ON_ERROR),$this->key);
    }
    private static function identifier(mixed $v, int $max=192): string {
        if (!is_string($v) || strlen($v)>$max || !preg_match('/^[A-Za-z0-9._:=-]+$/D',$v))
            throw new InvalidArgumentException('invalid_identifier');
        return $v;
    }
    private static function text(mixed $v): string {
        if (!is_string($v) || strlen($v)>4096 || trim($v)==='' || preg_match('//u',$v)!==1 ||
            preg_match('/[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]/',$v))
            throw new InvalidArgumentException('invalid_text');
        return $v;
    }
    private function event(string $channel,string $scope,string $rawSubject,string $rawId,string $kind,string $body): ChannelEvent {
        $subject=$this->digest('subject',[$channel,$scope,$rawSubject]);
        // Delivery status is its own event; never enters conversation or OTP logic.
        $id=$this->digest('event',[$channel,$scope,$rawId,$kind,$kind==='delivery'?$body:'']);
        return new ChannelEvent($id,$subject,$channel,$kind,$body,$this->digest('payload',[$subject,$channel,$kind,$body]));
    }
    // Caller MUST supply account ID from verified session, never from request body.
    public function authenticatedBot(string $verifiedAccountId,mixed $clientMessageId,mixed $text): ChannelEvent {
        $account=self::identifier($verifiedAccountId);
        return $this->event('bot','session',$account,$account.':'.self::identifier($clientMessageId),'message',self::text($text));
    }
    // Only callable with an authenticated and scoped provider payload.
    public function whatsapp(string $waba,string $phone,array $message): ChannelEvent {
        $id=self::identifier($message['id']??null);
        $from=self::identifier($message['from']??null,32);
        if (!preg_match('/^[0-9]{6,20}$/D',$from)) throw new InvalidArgumentException('invalid_sender');
        if (($message['type']??null)!=='text' || !is_array($message['text']??null))
            throw new InvalidArgumentException('unsupported_message');
        return $this->event('whatsapp',$waba.':'.$phone,$from,$id,'message',self::text($message['text']['body']??null));
    }
    public function delivery(string $waba,string $phone,array $status): ChannelEvent {
        $id=self::identifier($status['id']??null);$recipient=self::identifier($status['recipient_id']??null,32);
        if (!preg_match('/^[0-9]{6,20}$/D',$recipient)) throw new InvalidArgumentException('invalid_recipient');
        $value=$status['status']??null;
        if (!is_string($value)||!in_array($value,['sent','delivered','read','failed'],true))
            throw new InvalidArgumentException('unsupported_status');
        return $this->event('whatsapp',$waba.':'.$phone,$recipient,$id,'delivery',$value);
    }
}

final class MetaWebhook {
    public function __construct(private readonly string $secret,private readonly string $verifyToken,
        private readonly string $waba,private readonly string $phone,private readonly ChannelCodec $codec) {
        if (strlen($secret)<16 || strlen($verifyToken)<32 ||
            !preg_match('/^[0-9]{5,32}$/D',$waba)||!preg_match('/^[0-9]{5,32}$/D',$phone))
            throw new InvalidArgumentException('invalid_configuration');
    }
    public function challenge(string $mode,string $token,string $challenge): string {
        if ($mode!=='subscribe' || !hash_equals($this->verifyToken,$token) ||
            !preg_match('/^[0-9]{1,128}$/D',$challenge)) throw new RuntimeException('verification_rejected');
        return $challenge;
    }
    /** @return list<ChannelEvent> */
    public function parse(string $raw,string $signature): array {
        if (strlen($raw)>131072 || !preg_match('/^sha256=[a-f0-9]{64}$/D',$signature) ||
            !hash_equals('sha256='.hash_hmac('sha256',$raw,$this->secret),$signature))
            throw new RuntimeException('webhook_rejected');
        $d=json_decode($raw,true,32,JSON_THROW_ON_ERROR);
        if (!is_array($d)||($d['object']??null)!=='whatsapp_business_account'||!is_array($d['entry']??null)||!array_is_list($d['entry']))
            throw new InvalidArgumentException('invalid_payload');
        $events=[];$count=0;
        foreach ($d['entry'] as $entry) {
            if (!is_array($entry)||($entry['id']??null)!==$this->waba||!is_array($entry['changes']??null)||!array_is_list($entry['changes']))
                throw new InvalidArgumentException('wrong_waba');
            foreach ($entry['changes'] as $change) {
                $v=$change['value']??null;
                if (!is_array($change)||($change['field']??null)!=='messages'||!is_array($v)||
                    ($v['messaging_product']??null)!=='whatsapp'||($v['metadata']['phone_number_id']??null)!==$this->phone)
                    throw new InvalidArgumentException('wrong_channel');
                foreach (['messages','statuses'] as $k) {
                    $items=$v[$k]??[];if(!is_array($items)||!array_is_list($items))throw new InvalidArgumentException('invalid_entries');
                    foreach ($items as $item) {
                        if (!is_array($item)||++$count>64)throw new InvalidArgumentException('invalid_entries');
                        // Acknowledge unsupported attachments without downloading/storing their contents.
                        if($k==='messages' && ($item['type']??null)!=='text')continue;
                        $events[]=$k==='messages'?$this->codec->whatsapp($this->waba,$this->phone,$item):$this->codec->delivery($this->waba,$this->phone,$item);
                    }
                }
            }
        }
        return $events;
    }
}

interface TransactionalInbox {
    /** Atomic claim and enqueue in one transaction. Return false for exact duplicate; throw on divergent reuse. */
    public function accept(ChannelEvent $event): bool;
}
final class HermesRouter {
    public function __construct(private readonly TransactionalInbox $inbox) {}
    /** @param list<ChannelEvent> $events */
    public function ingest(array $events): array {
        $counts=['accepted'=>0,'duplicate'=>0];
        foreach ($events as $event) {
            if (!$event instanceof ChannelEvent)throw new InvalidArgumentException('invalid_event');
            $counts[$this->inbox->accept($event)?'accepted':'duplicate']++;
        }
        return $counts;
    }
}
