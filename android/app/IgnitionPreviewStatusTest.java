package org.microcore.genesis.lab;
import java.io.IOException;import java.nio.charset.StandardCharsets;
final class IgnitionPreviewStatusTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 static void reject(String s)throws Exception{try{IgnitionPreviewStatus.validate(s.getBytes(StandardCharsets.UTF_8));throw new AssertionError();}catch(IOException expected){}}
 public static void main(String[] args)throws Exception{
  check(IgnitionPreviewStatus.local("192.168.4.2",24)&&IgnitionPreviewStatus.local("192.168.4.254",24)&&!IgnitionPreviewStatus.local("192.168.4.1",24)&&!IgnitionPreviewStatus.local("192.168.4.255",24)&&!IgnitionPreviewStatus.local("192.168.5.2",24)&&!IgnitionPreviewStatus.local("192.168.4.2",16));
  IgnitionPreviewStatus.validate("{\"device\":\"KARETA-ESP32\",\"api\":1,\"outputsEnabled\":false}".getBytes(StandardCharsets.UTF_8));
  reject("{\"device\":\"KARETA-ESP32\",\"api\":1,\"outputsEnabled\":true}");
  reject("{\"device\":\"x\",\"api\":1,\"outputsEnabled\":false}");
  reject("{\"device\":\"KARETA-ESP32\",\"api\":\"1\",\"outputsEnabled\":false}");
  reject("{\"device\":\"KARETA-ESP32\",\"api\":1,\"outputsEnabled\":\"false\"}");
  reject("{\"device\":\"KARETA-ESP32\",\"api\":1,\"outputsEnabled\":false,\"extra\":1}");
  IgnitionPreviewStatus.validate(" \t{ \"outputsEnabled\" : false,\n\"api\":1, \"device\":\"KARETA-ESP32\" }\r\n".getBytes(StandardCharsets.UTF_8));
  reject("{\"device\":\"KARETA-ESP32\",\"api\":1,\"outputsEnabled\":false} unexpected");
  reject("{\"device\":\"KARETA-ESP32\",\"api\":1,\"outputsEnabled\":false} {\"outputsEnabled\":true}");
  reject("{\"device\":\"KARETA-ESP32\",\"api\":1,\"outputsEnabled\":true,\"outputsEnabled\":false}");
  reject("{\"device\":\"KARETA-ESP32\",\"device\":\"KARETA-ESP32\",\"outputsEnabled\":false}");
  reject("{\"device\":\"KARETA-ESP32\",\"api\":1,\"outputsEnabled\":false,}");
  reject("{'device':'KARETA-ESP32','api':1,'outputsEnabled':false}");
  reject("{\"device\":\"KARETA-ESP32\",\"api\":1.0,\"outputsEnabled\":false}");
  check(IgnitionPreviewStatus.jsonMediaType("application/json; charset=UTF-8"));
  check(!IgnitionPreviewStatus.jsonMediaType("application/jsonp")&&!IgnitionPreviewStatus.jsonMediaType("text/json")&&!IgnitionPreviewStatus.jsonMediaType(null));
  reject("not json");System.out.println("PASS exact read-only ESP32 preview status, local Wi-Fi subnet, malformed/live output refused");
 }
}
