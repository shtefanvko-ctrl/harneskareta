//! Linux loopback acceptance runner. Synthetic data and explicit grants only.
use ed25519_dalek::VerifyingKey;
use iroh::{EndpointAddr, EndpointId};
use microcore::{
    device::DeviceIdentity,
    model::{EntityId, EntityRef, NamespaceId, SchemaVersion},
    protocol::{entity_scope, EntityEvent, EventKind, WritePolicy},
    storage::SqliteJournal,
    sync::{Lane, ReadPolicy, SyncNode},
};
use std::{io::Write, net::SocketAddr, path::Path};

type Result<T> = std::result::Result<T, String>;
const BIND: &str = "127.0.0.1:0";
const ZERO: [u8; 32] = [0; 32];
const USAGE: &str = "Linux test commands (loopback except explicit LAN trial):\n  lab-append STATE NAMESPACE SUBJECT ACTOR MESSAGE [CAUSE]\n  lab-history STATE NAMESPACE SUBJECT AUTHOR\n  lab-serve STATE PEER [NAMESPACE SUBJECT AUTHOR]\n  lab-pull STATE PEER SOCKET NAMESPACE SUBJECT AUTHOR ACTOR\n  lab-offer-lan STATE PRIVATE_IPV4:PORT PHONE_PUBLIC_ID\n  lab-offer-lan-window STATE PRIVATE_IPV4:PORT PHONE_PUBLIC_ID\n  lab-receive-lan STATE PRIVATE_IPV4:PORT PHONE_PUBLIC_ID\n  lab-pair-window STATE PRIVATE_IPV4:PORT\n  lab-order-master STATE PRIVATE_IPV4:PORT\n  lab-order-receipt STATE PRIVATE_IPV4:PORT";

fn err(e: impl std::fmt::Debug) -> String {
    format!("{e:?}")
}

fn hex(bytes: &[u8]) -> String {
    use std::fmt::Write;
    let mut out = String::with_capacity(bytes.len() * 2);
    for byte in bytes {
        write!(out, "{byte:02x}").expect("formatting into String");
    }
    out
}

fn decode(text: &str) -> Result<[u8; 32]> {
    if text.len() != 64 || !text.as_bytes().iter().all(u8::is_ascii_hexdigit) {
        return Err("expected a 64-digit hexadecimal identifier".into());
    }
    let mut out = [0; 32];
    for (index, byte) in out.iter_mut().enumerate() {
        *byte = u8::from_str_radix(&text[index * 2..index * 2 + 2], 16).map_err(err)?;
    }
    Ok(out)
}

fn entity(text: &str) -> Result<EntityId> {
    EntityId::from_bytes(decode(text)?).ok_or_else(|| "zero entity ID".into())
}

fn subject(namespace: &str, target: &str) -> Result<EntityRef> {
    Ok(EntityRef {
        namespace: NamespaceId::from_bytes(decode(namespace)?).ok_or("zero namespace ID")?,
        entity: entity(target)?,
    })
}

fn lane(subject: EntityRef, author: &str) -> Result<Lane> {
    let author = VerifyingKey::from_bytes(&decode(author)?).map_err(err)?;
    Ok(Lane {
        scope: entity_scope(subject),
        author,
    })
}

fn open(state: &str) -> Result<(DeviceIdentity, SqliteJournal)> {
    // The device loader validates private directory permissions before SQLite opens.
    let device = DeviceIdentity::load_or_create(state).map_err(err)?;
    let path = Path::new(state).join("lab-journal.sqlite");
    match std::fs::symlink_metadata(&path) {
        Ok(meta) if !meta.is_file() => return Err("lab journal must be a regular file".into()),
        Ok(_) => {}
        Err(e) if e.kind() == std::io::ErrorKind::NotFound => {}
        Err(e) => return Err(err(e)),
    }
    let db = SqliteJournal::open(path).map_err(err)?;
    Ok((device, db))
}

pub fn run(args: Vec<std::ffi::OsString>) -> Result<()> {
    let args: Vec<String> = args
        .into_iter()
        .map(|arg| {
            arg.into_string()
                .map_err(|_| "test commands require UTF-8 arguments".to_string())
        })
        .collect::<Result<_>>()?;
    let args: Vec<&str> = args.iter().map(String::as_str).collect();
    tokio::runtime::Builder::new_current_thread()
        .enable_all()
        .build()
        .map_err(err)?
        .block_on(execute(&args))
}

async fn execute(args: &[&str]) -> Result<()> {
    match args {
        ["lab-help"] => println!("{USAGE}"),
        ["lab-pair-window", state, address] => {
            microcore::lab_pair::pair_window(Path::new(state), address)
                .await
                .map_err(err)?;
        }
        ["lab-route-check", state, peer, old] => {
            let (state, peer, old) = (state.to_string(), peer.to_string(), old.to_string());
            let result = tokio::task::spawn_blocking(move || {
                microcore::lan_trial::recover_route(Path::new(&state), &peer, &old).map_err(err)
            })
            .await
            .map_err(err)??;
            let (route, stored) = result.split_once('\n').ok_or("unexpected route output")?;
            println!("ROUTE {route} STORED {stored}");
        }
        ["lab-order-client", state, master, address, action] => {
            let action = match *action {
                "status" => 0,
                "send" => 1,
                "check" => 2,
                _ => return Err("expected status, send or check".to_string()),
            };
            let (state, master, address) =
                (state.to_string(), master.to_string(), address.to_string());
            let result = tokio::task::spawn_blocking(move || {
                microcore::lan_order::client(Path::new(&state), &master, &address, "", action)
                    .map_err(err)
            })
            .await
            .map_err(err)??;
            println!("ORDER STATUS {result}");
        }
        ["lab-order-recover", state, master, old, local] => {
            let (state, master, old, local) = (
                state.to_string(),
                master.to_string(),
                old.to_string(),
                local.to_string(),
            );
            let (route, status) = tokio::task::spawn_blocking(move || {
                microcore::lan_order::recover_ack_route(Path::new(&state), &master, &old, &local)
                    .map_err(err)
            })
            .await
            .map_err(err)??;
            println!("ORDER ROUTE {route} {}", status.to_ascii_uppercase());
        }
        [mode @ ("lab-order-master" | "lab-order-receipt"), state, address] => {
            microcore::lan_order::master_window(
                Path::new(state),
                address,
                *mode == "lab-order-receipt",
            )
            .await
            .map_err(err)?;
        }
        ["lab-offer-lan", state, address, phone] => {
            microcore::lan_trial::offer_once(Path::new(state), address, phone)
                .await
                .map_err(err)?;
        }
        ["lab-offer-lan-window", state, address, phone] => {
            microcore::lan_trial::offer_window(Path::new(state), address, phone)
                .await
                .map_err(err)?;
        }
        ["lab-receive-lan", state, address, phone] => {
            microcore::lan_trial::receive_once(Path::new(state), address, phone)
                .await
                .map_err(err)?;
        }
        ["lab-append", state, ns, target, actor, message, tail @ ..] if tail.len() <= 1 => {
            let subject = subject(ns, target)?;
            let actor = entity(actor)?;
            let causes = tail
                .first()
                .map(|cause| decode(cause))
                .transpose()?
                .into_iter()
                .collect();
            let kind = if tail.is_empty() {
                EventKind::Change
            } else {
                EventKind::Link
            };
            let (device, mut db) = open(state)?;
            let author = device.public_key();
            let (seq, prev) = match db.head(&author, &entity_scope(subject)).map_err(err)? {
                None => (0, ZERO),
                Some((position, id)) => (position.checked_add(1).ok_or("sequence exhausted")?, id),
            };
            let body = EntityEvent {
                subject,
                actor,
                schema: SchemaVersion::new(1).expect("known version"),
                kind,
                causes,
                body: message.as_bytes().to_vec(),
            };
            let event = device.sign_entity(&body, seq, prev).map_err(err)?;
            let mut writes = WritePolicy::default();
            writes.allow(subject, actor, author, kind);
            writes.ingest(&mut db, &event).map_err(err)?;
            println!("{}", hex(&event.id()));
        }
        ["lab-history", state, ns, target, author] => {
            let lane = lane(subject(ns, target)?, author)?;
            let (_, db) = open(state)?;
            let mut cursor = None;
            loop {
                let page = db
                    .page(&lane.author, &lane.scope, cursor, 64)
                    .map_err(err)?;
                let Some(last) = page.last() else {
                    break;
                };
                cursor = Some(last.sequence());
                for event in page {
                    println!("{}", hex(&event.id()));
                }
            }
        }
        ["lab-serve", state, peer, tail @ ..] if tail.is_empty() || tail.len() == 3 => {
            let peer = EndpointId::from_bytes(&decode(peer)?).map_err(err)?;
            let mut reads = ReadPolicy::default();
            if let [ns, target, author] = tail {
                reads.allow(peer, lane(subject(ns, target)?, author)?);
            }
            let (device, db) = open(state)?;
            let mut node = SyncNode::bind(&device, BIND.parse().map_err(err)?, vec![peer], None)
                .await
                .map_err(err)?;
            let socket = node.sockets().first().copied().ok_or("no local socket")?;
            println!("READY {} {socket}", node.id());
            std::io::stdout().flush().map_err(err)?;
            let sent = node.serve_once(&db, &reads).await;
            node.close().await;
            println!("ACK {}", sent.map_err(err)?);
        }
        ["lab-pull", state, peer, addr, ns, target, author, actor] => {
            let peer = EndpointId::from_bytes(&decode(peer)?).map_err(err)?;
            let addr: SocketAddr = addr.parse().map_err(err)?;
            if !addr.ip().is_loopback() {
                return Err("test peer address must be loopback".into());
            }
            let subject = subject(ns, target)?;
            let lane = lane(subject, author)?;
            let actor = entity(actor)?;
            let mut writes = WritePolicy::default();
            for kind in [EventKind::Change, EventKind::Link] {
                writes.allow(subject, actor, lane.author, kind);
            }
            let (device, mut db) = open(state)?;
            let mut node = SyncNode::bind(&device, BIND.parse().map_err(err)?, vec![peer], None)
                .await
                .map_err(err)?;
            let result = node
                .pull_once(
                    EndpointAddr::new(peer).with_ip_addr(addr),
                    &mut db,
                    &writes,
                    lane,
                )
                .await;
            node.close().await;
            let result = result.map_err(err)?;
            println!("COMMITTED {} MORE {}", result.committed.len(), result.more);
        }
        _ => return Err(USAGE.into()),
    }
    Ok(())
}
