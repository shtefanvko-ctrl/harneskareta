//! Explicit, one-shot LAN test. Only one compiled-in synthetic fact is served.
use crate::{
    device::DeviceIdentity,
    model::{EntityId, EntityRef, NamespaceId},
    protocol::{entity_scope, EventKind, WritePolicy},
    storage::SqliteJournal,
    sync::{Lane, SyncNode},
    transport::failure,
};
use crate::{model::SchemaVersion, protocol::EntityEvent, sync::ReadPolicy};
use iroh::{EndpointAddr, EndpointId};
use std::{
    io,
    net::{Ipv4Addr, SocketAddrV4},
    path::Path,
};

fn invalid(reason: &'static str) -> io::Error {
    io::Error::new(io::ErrorKind::InvalidInput, reason)
}

fn subject() -> EntityRef {
    EntityRef {
        namespace: NamespaceId::from_bytes([0xb1; 32]).expect("lab namespace"),
        entity: EntityId::from_bytes([0xb2; 32]).expect("lab entity"),
    }
}

fn actor() -> EntityId {
    EntityId::from_bytes([0xb3; 32]).expect("lab actor")
}

pub(crate) fn peer_id(text: &str) -> io::Result<EndpointId> {
    if text.len() != 64 || !text.bytes().all(|b| b.is_ascii_hexdigit()) {
        return Err(invalid("expected 64 hex characters for peer ID"));
    }
    let mut bytes = [0; 32];
    for (i, byte) in bytes.iter_mut().enumerate() {
        *byte = u8::from_str_radix(&text[2 * i..2 * i + 2], 16).map_err(failure)?;
    }
    EndpointId::from_bytes(&bytes).map_err(failure)
}

pub(crate) fn ipv4(text: &str) -> io::Result<SocketAddrV4> {
    let addr: SocketAddrV4 = text
        .parse()
        .map_err(|_| invalid("expected an IPv4 address and UDP port"))?;
    if !addr.ip().is_private() || addr.ip().octets()[3] == 255 || addr.port() == 0 {
        return Err(invalid("use a private LAN IPv4 address and nonzero port"));
    }
    Ok(addr)
}

/// Pull one allowed page after a deliberate UI action. Does not start a
/// background listener, relay, discovery, port-forwarding or retry loop.
pub fn pull(state: &Path, peer: &str, address: &str) -> io::Result<u128> {
    let peer = peer_id(peer)?;
    let address = ipv4(address)?;
    let device = DeviceIdentity::load_or_create(state)?;
    let mut journal = SqliteJournal::open(state.join("lan-trial-in.sqlite")).map_err(failure)?;
    tokio::runtime::Builder::new_current_thread()
        .enable_all()
        .build()?
        .block_on(pull_from(&device, &mut journal, peer, address))
}

/// Find a new LAN hint, then confirm it with the original authenticated peer and its allowed journal.
pub fn recover_route(state: &Path, peer: &str, old: &str) -> io::Result<String> {
    let peer = peer_id(peer)?;
    let old = ipv4(old)?;
    let device = DeviceIdentity::load_or_create(state)?;
    let local = EndpointId::from_bytes(device.public_key().as_bytes()).map_err(failure)?;
    let mut journal = SqliteJournal::open(state.join("lan-trial-in.sqlite")).map_err(failure)?;
    tokio::runtime::Builder::new_current_thread()
        .enable_all()
        .build()?
        .block_on(async {
            let candidate = crate::lab_discovery::resolve(local, peer, old).await?;
            let count = pull_from(&device, &mut journal, peer, candidate).await?;
            Ok(format!("{candidate}\n{count}"))
        })
}

async fn pull_from(
    device: &DeviceIdentity,
    journal: &mut SqliteJournal,
    peer: EndpointId,
    address: SocketAddrV4,
) -> io::Result<u128> {
    let author = ed25519_dalek::VerifyingKey::from_bytes(peer.as_bytes()).map_err(failure)?;
    let lane = Lane {
        author,
        scope: entity_scope(subject()),
    };
    let mut writes = WritePolicy::default();
    writes.allow(subject(), actor(), author, EventKind::Change);
    let mut node = SyncNode::bind(
        device,
        SocketAddrV4::new(Ipv4Addr::UNSPECIFIED, 0).into(),
        vec![peer],
        None,
    )
    .await?;
    let result = node
        .pull_once(
            EndpointAddr::new(peer).with_ip_addr(address.into()),
            journal,
            &writes,
            lane,
        )
        .await;
    node.close().await;
    result.map_err(|e| io::Error::other(format!("sync: {e:?}")))?;
    Ok(journal
        .head(&author, &lane.scope)
        .map_err(failure)?
        .map_or(0, |(last, _)| u128::from(last) + 1))
}

fn trial_source(device: &DeviceIdentity) -> io::Result<(SqliteJournal, Lane)> {
    let lane = Lane {
        author: device.public_key(),
        scope: entity_scope(subject()),
    };
    // A new in-memory source contains only the fixed synthetic event.
    let mut journal = SqliteJournal::open(":memory:").map_err(failure)?;
    let mut writes = WritePolicy::default();
    writes.allow(subject(), actor(), lane.author, EventKind::Change);
    let event = device
        .sign_entity(
            &EntityEvent {
                subject: subject(),
                actor: actor(),
                schema: SchemaVersion::new(1).expect("lab schema"),
                kind: EventKind::Change,
                causes: vec![],
                body: b"MicroCore LAN test only".to_vec(),
            },
            0,
            [0; 32],
        )
        .map_err(|e| io::Error::other(format!("lab sign: {e:?}")))?;
    writes
        .ingest(&mut journal, &event)
        .map_err(|e| io::Error::other(format!("lab write: {e:?}")))?;
    Ok((journal, lane))
}

#[cfg(target_os = "linux")]
pub async fn offer_once(state: &Path, address: &str, phone_id: &str) -> io::Result<()> {
    use std::io::Write;
    let address = ipv4(address)?;
    let phone = peer_id(phone_id)?;
    let device = DeviceIdentity::load_or_create(state)?;
    let (journal, lane) = trial_source(&device)?;
    let mut reads = ReadPolicy::default();
    reads.allow(phone, lane);
    let mut node = SyncNode::bind(&device, address.into(), vec![phone], None).await?;
    println!("READY {} {address}", node.id());
    io::stdout().flush()?;
    let sent = node.serve_once(&journal, &reads).await;
    node.close().await;
    println!(
        "ACK {}",
        sent.map_err(|e| io::Error::other(format!("lab serve: {e:?}")))?
    );
    Ok(())
}

/// Offer one fixed, signed lab event to the explicitly selected Linux receiver.
pub fn send(state: &Path, peer: &str, address: &str) -> io::Result<usize> {
    let peer = peer_id(peer)?;
    let address = ipv4(address)?;
    let device = DeviceIdentity::load_or_create(state)?;
    tokio::runtime::Builder::new_current_thread()
        .enable_all()
        .build()?
        .block_on(send_to(&device, peer, address))
}

async fn send_to(
    device: &DeviceIdentity,
    peer: EndpointId,
    address: SocketAddrV4,
) -> io::Result<usize> {
    let (journal, lane) = trial_source(device)?;
    let mut reads = ReadPolicy::default();
    reads.allow(peer, lane);
    let mut node = SyncNode::bind_reverse(
        device,
        SocketAddrV4::new(Ipv4Addr::UNSPECIFIED, 0).into(),
        peer,
    )
    .await?;
    let result = node
        .offer_outbound(
            EndpointAddr::new(peer).with_ip_addr(address.into()),
            &journal,
            &reads,
        )
        .await;
    node.close().await;
    result
        .map(|page| page.count)
        .map_err(|e| io::Error::other(format!("lab send: {e:?}")))
}

#[cfg(target_os = "linux")]
pub async fn offer_window(state: &Path, address: &str, phone_id: &str) -> io::Result<()> {
    use std::{io::Write, time::Duration};
    let address = ipv4(address)?;
    let phone = peer_id(phone_id)?;
    let device = DeviceIdentity::load_or_create(state)?;
    let (journal, lane) = trial_source(&device)?;
    let mut reads = ReadPolicy::default();
    reads.allow(phone, lane);
    let mut node = SyncNode::bind(&device, address.into(), vec![phone], None).await?;
    let _announcement = crate::lab_discovery::advertise(node.id(), address).ok();
    println!("READY {} {address}", node.id());
    if _announcement.is_none() {
        eprintln!("mDNS unavailable; use the explicit address");
    }
    io::stdout().flush()?;
    let _ = tokio::time::timeout(Duration::from_secs(300), async {
        for _ in 0..64 {
            if let Ok(sent) = node.serve_once(&journal, &reads).await {
                println!("ACK {sent}");
            }
        }
    })
    .await;
    node.close().await;
    println!("WINDOW CLOSED");
    Ok(())
}

#[cfg(target_os = "linux")]
fn receiver_policy(phone: EndpointId) -> io::Result<(Lane, WritePolicy)> {
    let author = ed25519_dalek::VerifyingKey::from_bytes(phone.as_bytes()).map_err(failure)?;
    let lane = Lane {
        author,
        scope: entity_scope(subject()),
    };
    let mut writes = WritePolicy::default();
    writes.allow(subject(), actor(), author, EventKind::Change);
    Ok((lane, writes))
}

#[cfg(target_os = "linux")]
pub async fn receive_once(state: &Path, address: &str, phone_id: &str) -> io::Result<()> {
    use std::io::Write;
    let address = ipv4(address)?;
    let phone = peer_id(phone_id)?;
    let device = DeviceIdentity::load_or_create(state)?;
    let path = state.join("lan-trial-received.sqlite");
    match std::fs::symlink_metadata(&path) {
        Ok(meta) if !meta.is_file() => return Err(invalid("lab journal must be a regular file")),
        Ok(_) => {}
        Err(e) if e.kind() == io::ErrorKind::NotFound => {}
        Err(e) => return Err(e),
    }
    let mut journal = SqliteJournal::open(path).map_err(failure)?;
    let (lane, writes) = receiver_policy(phone)?;
    let mut node = SyncNode::bind_reverse(&device, address.into(), phone).await?;
    println!("READY {} {address}", node.id());
    io::stdout().flush()?;
    let result = node.receive_inbound(&mut journal, &writes, lane).await;
    node.close().await;
    println!(
        "COMMITTED {}",
        result
            .map_err(|e| io::Error::other(format!("lab receive: {e:?}")))?
            .committed
            .len()
    );
    Ok(())
}

#[cfg(all(test, target_os = "linux"))]
mod tests {
    use super::*;

    #[test]
    fn accepts_only_private_ipv4_and_nonzero_port() {
        for banned in [
            "example.test:443",
            "8.8.8.8:443",
            "0.0.0.0:50",
            "[::1]:55",
            "192.168.0.2:0",
            "192.168.0.255:42",
        ] {
            assert!(ipv4(banned).is_err(), "{banned}");
        }
        assert!(ipv4("192.168.0.2:9933").is_ok());
        assert!(peer_id("☀").is_err());
    }

    #[tokio::test]
    async fn phone_path_commits_once_and_reopens() {
        let root = tempfile::tempdir().unwrap();
        let source = DeviceIdentity::load_or_create(root.path().join("source")).unwrap();
        let phone = DeviceIdentity::load_or_create(root.path().join("phone")).unwrap();
        let phone_id = EndpointId::from_bytes(phone.public_key().as_bytes()).unwrap();
        let (journal, lane) = trial_source(&source).unwrap();
        let mut reads = ReadPolicy::default();
        reads.allow(phone_id, lane);
        let path = root.path().join("incoming.sqlite");
        let mut address = "127.0.0.1:0".parse().unwrap();
        let server_id = EndpointId::from_bytes(source.public_key().as_bytes()).unwrap();
        for sent in [1, 0] {
            let mut server = SyncNode::bind(&source, address, vec![phone_id], None)
                .await
                .unwrap();
            address = server.sockets()[0];
            let std::net::SocketAddr::V4(addr) = address else {
                panic!("expected IPv4")
            };
            let mut incoming = SqliteJournal::open(&path).unwrap();
            let (pushed, pulled) = tokio::join!(
                server.serve_once(&journal, &reads),
                pull_from(&phone, &mut incoming, server_id, addr)
            );
            assert_eq!(pushed.unwrap(), sent);
            assert_eq!(pulled.unwrap(), 1);
            server.close().await;
            if sent == 1 {
                // The source is unavailable; cancel the test attempt early, then
                // bind the restarted source to its previous address.
                assert!(tokio::time::timeout(
                    std::time::Duration::from_millis(100),
                    pull_from(&phone, &mut incoming, server_id, addr),
                )
                .await
                .is_err());
            }
        }
    }

    #[tokio::test]
    async fn authenticated_node_resumes_at_different_ip_without_a_duplicate() {
        let root = tempfile::tempdir().unwrap();
        let source = DeviceIdentity::load_or_create(root.path().join("source")).unwrap();
        let phone = DeviceIdentity::load_or_create(root.path().join("phone")).unwrap();
        let peer = EndpointId::from_bytes(source.public_key().as_bytes()).unwrap();
        let phone_id = EndpointId::from_bytes(phone.public_key().as_bytes()).unwrap();
        let (db, lane) = trial_source(&source).unwrap();
        let mut reads = ReadPolicy::default();
        reads.allow(phone_id, lane);
        let mut incoming = SqliteJournal::open(root.path().join("resume.sqlite")).unwrap();
        for (address, expected) in [("127.0.0.1:0", 1), ("127.0.0.2:0", 0)] {
            let mut node = SyncNode::bind(&source, address.parse().unwrap(), vec![phone_id], None)
                .await
                .unwrap();
            let std::net::SocketAddr::V4(new) = node.sockets()[0] else {
                panic!("not IPv4")
            };
            let (served, count) = tokio::join!(
                node.serve_once(&db, &reads),
                pull_from(&phone, &mut incoming, peer, new)
            );
            assert_eq!(served.unwrap(), expected);
            assert_eq!(count.unwrap(), 1);
            node.close().await;
        }
    }

    #[tokio::test]
    async fn android_sends_to_linux_and_retry_does_not_reinsert() {
        let root = tempfile::tempdir().unwrap();
        let linux = DeviceIdentity::load_or_create(root.path().join("linux")).unwrap();
        let phone = DeviceIdentity::load_or_create(root.path().join("phone")).unwrap();
        let phone_id = EndpointId::from_bytes(phone.public_key().as_bytes()).unwrap();
        let (lane, writes) = receiver_policy(phone_id).unwrap();
        let path = root.path().join("received.sqlite");
        let mut receiver = SyncNode::bind_reverse(&linux, "127.0.0.1:0".parse().unwrap(), phone_id)
            .await
            .unwrap();
        let std::net::SocketAddr::V4(route) = receiver.sockets()[0] else {
            panic!("expected IPv4")
        };
        let linux_id = receiver.id();
        for expected in [1, 0] {
            let mut journal = SqliteJournal::open(&path).unwrap();
            let (sent, stored) = tokio::join!(
                send_to(&phone, linux_id, route),
                receiver.receive_inbound(&mut journal, &writes, lane)
            );
            assert_eq!(sent.unwrap(), expected);
            assert_eq!(stored.unwrap().committed.len(), expected);
            assert!(journal.head(&lane.author, &lane.scope).unwrap().is_some());
        }
        receiver.close().await;
    }
}
