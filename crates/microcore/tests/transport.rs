#![cfg(target_os = "linux")]

use iroh::{EndpointAddr, EndpointId};
use microcore::{device::DeviceIdentity, transport::ProbeNode};
use std::{
    io,
    io::{BufRead, BufReader},
    net::SocketAddr,
    process::{Command, Stdio},
};

fn id(key: &DeviceIdentity) -> EndpointId {
    EndpointId::from_bytes(key.public_key().as_bytes()).unwrap()
}

#[tokio::test]
async fn authenticated_probe_rejects_a_third_peer_and_can_reconnect() {
    let dir = tempfile::tempdir().unwrap();
    let a = DeviceIdentity::load_or_create(dir.path().join("a")).unwrap();
    let b = DeviceIdentity::load_or_create(dir.path().join("b")).unwrap();
    let outsider = DeviceIdentity::load_or_create(dir.path().join("outsider")).unwrap();
    let bind: SocketAddr = "127.0.0.1:0".parse().unwrap();
    let mut server = ProbeNode::bind(&a, bind, vec![id(&b)], None).await.unwrap();
    let mut client = ProbeNode::bind(&b, bind, vec![id(&a)], None).await.unwrap();
    let mut rejected = ProbeNode::bind(&outsider, bind, vec![id(&a)], None)
        .await
        .unwrap();
    assert_eq!(server.id(), id(&a));
    let route = EndpointAddr::new(server.id()).with_ip_addr(server.sockets()[0]);
    let (result, outgoing) = tokio::join!(server.serve_once(), rejected.probe(route.clone()));
    assert_eq!(result.unwrap_err().kind(), io::ErrorKind::PermissionDenied);
    assert!(outgoing.is_err());

    for _ in 0..2 {
        let (result, outgoing) = tokio::join!(server.serve_once(), client.probe(route.clone()));
        assert_eq!(result.unwrap(), id(&b));
        outgoing.unwrap();
    }
    rejected.close().await;
    client.close().await;
    server.close().await;
}

#[test]
fn separate_linux_processes_exchange_the_probe() {
    let dir = tempfile::tempdir().unwrap();
    let a = dir.path().join("a");
    let b = dir.path().join("b");
    let peer = id(&DeviceIdentity::load_or_create(&a).unwrap()).to_string();
    let allowed = id(&DeviceIdentity::load_or_create(&b).unwrap()).to_string();
    let bin = env!("CARGO_BIN_EXE_microcore-probe");
    let mut server = Command::new(bin)
        .arg("listen")
        .arg(&a)
        .args(["127.0.0.1:0", &allowed])
        .stdout(Stdio::piped())
        .spawn()
        .unwrap();
    let mut output = BufReader::new(server.stdout.take().unwrap());
    let mut ready = String::new();
    output.read_line(&mut ready).unwrap();
    let fields: Vec<_> = ready.split_whitespace().collect();
    assert_eq!(fields.get(0..2), Some(&["READY", peer.as_str()][..]));
    let pong = Command::new(bin)
        .arg("ping")
        .arg(&b)
        .args(["127.0.0.1:0", &peer, fields[2]])
        .output()
        .unwrap();
    assert!(
        pong.status.success(),
        "{}",
        String::from_utf8_lossy(&pong.stderr)
    );
    assert_eq!(
        String::from_utf8(pong.stdout).unwrap().trim(),
        format!("PONG {peer}")
    );
    let mut accepted = String::new();
    output.read_line(&mut accepted).unwrap();
    assert_eq!(accepted.trim(), format!("ACCEPTED {allowed}"));
    assert!(server.wait().unwrap().success());
}
