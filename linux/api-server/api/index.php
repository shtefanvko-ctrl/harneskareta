<?php
declare(strict_types=1);
header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: no-store');
header('X-Content-Type-Options: nosniff');
if(($_SERVER['REQUEST_METHOD']??'')!=='GET'){http_response_code(405);echo '{"ok":false,"error":"method_not_allowed"}';exit;}
// Version is informational, not a health or connectivity assertion.
echo '{"ok":true,"api":"kareta-microcore","version":1,"whatsapp":"not_configured"}';
