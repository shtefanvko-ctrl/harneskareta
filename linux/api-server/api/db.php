<?php
declare(strict_types=1);
use Kareta\Api\{Api,SqlCatalogReader};
require __DIR__.'/../lib/Api.php';
header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: no-store');
header('X-Content-Type-Options: nosniff');
header('Referrer-Policy: no-referrer');
$api=new Api(static function():SqlCatalogReader {
    // Dedicated config file outside the document root, restricted to the FPM user.
    if(!is_readable('/etc/kareta-microcore/api-db.php'))throw new RuntimeException('config unavailable');
    $cfg=require '/etc/kareta-microcore/api-db.php';
    if(!is_array($cfg)||!isset($cfg['user'],$cfg['password'])||!is_string($cfg['user'])||!is_string($cfg['password'])||$cfg['password']==='')throw new RuntimeException('config');
    $db=new PDO('mysql:unix_socket=/run/mysqld/mysqld.sock;dbname=kareta_microcore_api;charset=utf8mb4',$cfg['user'],$cfg['password'],[PDO::ATTR_ERRMODE=>PDO::ERRMODE_EXCEPTION,PDO::ATTR_EMULATE_PREPARES=>false,PDO::ATTR_TIMEOUT=>3]);
    return new SqlCatalogReader($db);
});
$raw=file_get_contents('php://input',false,null,0,4097);
$r=$api->handle($_SERVER['REQUEST_METHOD']??'',$_SERVER['QUERY_STRING']??'',$_SERVER['CONTENT_TYPE']??'',is_string($raw)?$raw:'');
http_response_code($r->status);echo $r->json();
