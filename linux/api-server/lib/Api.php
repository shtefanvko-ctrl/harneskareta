<?php
declare(strict_types=1);
namespace Kareta\Api;
interface CatalogReader { public function services(): array; public function providers(string $kind): array; }
final class SqlCatalogReader implements CatalogReader {
    public function __construct(private \PDO $db) {}
    public function services(): array {
        $q=$this->db->query('SELECT id,name,short_desc AS shortDesc FROM public_service WHERE published=1 AND active=1 ORDER BY id LIMIT 32');
        return array_map(static fn(array $r):array=>['id'=>$r['id'],'name'=>$r['name'],'shortDesc'=>$r['shortDesc'],'active'=>true],$q->fetchAll(\PDO::FETCH_ASSOC));
    }
    public function providers(string $kind): array {
        if(!in_array($kind,['masters','stations'],true)) throw new \InvalidArgumentException('kind');
        $q=$this->db->prepare('SELECT id,name,spec,city FROM public_provider WHERE kind=? AND published=1 ORDER BY id LIMIT 32');$q->execute([$kind]);
        return $q->fetchAll(\PDO::FETCH_ASSOC);
    }
}
final class Response {
    public function __construct(public readonly int $status,public readonly array $body){}
    public function json():string {return json_encode($this->body,JSON_UNESCAPED_UNICODE|JSON_THROW_ON_ERROR);}
}
final class Api {
    private const ACTIONS=['services.catalog'=>'GET','masters.catalog'=>'GET','auth.whatsapp.capabilities'=>'GET','auth.whatsapp.request'=>'POST','auth.whatsapp.verify'=>'POST'];
    /** For now no delivery channel is configured. No challenge/session can be issued. */
    public function __construct(private readonly \Closure $reader){}
    private static function failure(int $code,string $error): Response { return new Response($code,['version'=>1,'ok'=>false,'error'=>$error]); }
    public function handle(string $method,string $query,string $media,string $raw):Response {
        // Parse raw query to reject duplicate/action-array queries; no PHP query coercion.
        if(strlen($query)>256 || strlen($raw)>4096)return self::failure(413,'request_too_large');
        $params=[];
        foreach(explode('&',$query) as $part){
            if(!preg_match('/\A(action|type)=([A-Za-z0-9.]+)\z/D',$part,$m)||isset($params[$m[1]]))return self::failure(400,'invalid_query');
            $params[$m[1]]=$m[2];
        }
        $action=$params['action']??'';
        if(!isset(self::ACTIONS[$action]))return self::failure(404,'unknown_action');
        if($action==='masters.catalog'){if(($params['type']??'')!=='all')return self::failure(400,'invalid_type');}
        elseif(isset($params['type']))return self::failure(400,'invalid_query');
        if($method!==self::ACTIONS[$action])return self::failure(405,'method_not_allowed');
        if($method==='GET' && $raw!=='')return self::failure(400,'unexpected_body');
        if($action==='auth.whatsapp.capabilities')return new Response(200,['version'=>1,'enabled'=>false,'reason'=>'provider_not_configured']);
        if($method==='POST'){
            if(strtolower(trim(explode(';',$media,2)[0]))!=='application/json')return self::failure(415,'json_required');
            try{$body=json_decode($raw,true,8,JSON_THROW_ON_ERROR);}catch(\JsonException){return self::failure(400,'invalid_json');}
            $fields=$action==='auth.whatsapp.request'?['client_nonce','idempotency_key','phone']:['challenge_id','client_nonce','code'];
            if(!is_array($body)||array_is_list($body))return self::failure(400,'invalid_body');
            $keys=array_keys($body);sort($keys);if($keys!==$fields)return self::failure(400,'invalid_fields');
            foreach($body as $v)if(!is_string($v)||strlen($v)>160||$v==='')return self::failure(400,'invalid_field');
            // Nothing is persisted, sent or accepted until real delivery and verification are installed.
            return self::failure(503,'provider_not_configured');
        }
        try{
            $read=($this->reader)();if(!$read instanceof CatalogReader)throw new \RuntimeException('reader');
            $data=$action==='services.catalog'?['services'=>$read->services()]:['masters'=>$read->providers('masters'),'stations'=>$read->providers('stations')];
            return new Response(200,['ok'=>true,'data'=>$data]);
        }catch(\Throwable){return self::failure(503,'catalog_unavailable');}
    }
}
