//! Synthetic order between an explicitly paired phone and a Linux operator.
use crate::{
    device::DeviceIdentity,
    digest,
    lab_discovery::{self, ORDER_SERVICE},
    lab_orders::{ensure_event, validate, OrderLab},
    lan_trial::{ipv4, peer_id},
    model::{EntityId, EntityRef, NamespaceId, SchemaVersion},
    protocol::{entity_scope, EntityEvent, EventKind, WritePolicy},
    storage::SqliteJournal,
    sync::{Lane, ReadPolicy, SyncNode},
    Event,
};
use ed25519_dalek::VerifyingKey;
use iroh::{EndpointAddr, EndpointId};
#[cfg(target_os = "linux")]
use std::time::Duration;
use std::{io, net::SocketAddr, path::Path};

type Result<T> = std::result::Result<T, Box<dyn std::error::Error>>;

fn failure<E: std::fmt::Debug>(e: E) -> io::Error {
    io::Error::other(format!("{e:?}"))
}

#[derive(Clone, Copy, PartialEq, Eq)]
enum Decision {
    Accepted,
    Declined,
}

impl Decision {
    fn status(self) -> &'static str {
        match self {
            Self::Accepted => "accepted",
            Self::Declined => "declined",
        }
    }

    #[cfg(target_os = "linux")]
    fn parse_operator_input(answer: &str) -> Option<Self> {
        match answer.trim() {
            "yes" => Some(Self::Accepted),
            "decline" => Some(Self::Declined),
            _ => None,
        }
    }
}

struct PairOrder {
    subject: EntityRef,
    client: EndpointId,
    master: EndpointId,
}

impl PairOrder {
    fn new(client: EndpointId, master: EndpointId) -> Result<Self> {
        if client == master {
            return Err(io::Error::other("separate identities required").into());
        }
        let mut identity = b"microcore:lan-order-lab:v1\0".to_vec();
        identity.extend_from_slice(client.as_bytes());
        identity.extend_from_slice(master.as_bytes());
        Ok(Self {
            subject: EntityRef {
                namespace: NamespaceId::from_bytes([0xb5; 32]).unwrap(),
                entity: EntityId::from_bytes(digest(&identity))
                    .ok_or_else(|| io::Error::other("invalid demo scope"))?,
            },
            client,
            master,
        })
    }

    fn payload(&self, accepted: Option<[u8; 32]>) -> EntityEvent {
        EntityEvent {
            actor: EntityId::from_bytes([if accepted.is_some() { 0xb7 } else { 0xb6 }; 32])
                .unwrap(),
            subject: self.subject,
            schema: SchemaVersion::new(1).unwrap(),
            kind: if accepted.is_some() {
                EventKind::Link
            } else {
                EventKind::Change
            },
            causes: accepted.into_iter().collect(),
            body: if accepted.is_some() {
                b"lan-lab/v1:accepted".to_vec()
            } else {
                b"lan-lab/v1:diagnostic".to_vec()
            },
        }
    }

    fn decision_payload(&self, request: [u8; 32], decision: Decision) -> EntityEvent {
        let mut event = self.payload(Some(request));
        if decision == Decision::Declined {
            event.schema = SchemaVersion::new(2).unwrap();
            event.body = b"lan-lab/v2:declined".to_vec();
        }
        event
    }

    fn classify_decision(&self, request: [u8; 32], event: &Event) -> Option<Decision> {
        [Decision::Accepted, Decision::Declined]
            .into_iter()
            .find(|&decision| validate(event, &self.decision_payload(request, decision)))
    }

    fn lane(&self, accepted: bool) -> Result<Lane> {
        let id = if accepted { self.master } else { self.client };
        Ok(Lane {
            author: VerifyingKey::from_bytes(id.as_bytes())?,
            scope: entity_scope(self.subject),
        })
    }

    fn writes(&self, accepted: Option<[u8; 32]>) -> Result<WritePolicy> {
        let event = self.payload(accepted);
        let mut policy = WritePolicy::default();
        policy.allow(
            self.subject,
            event.actor,
            self.lane(accepted.is_some())?.author,
            event.kind,
        );
        Ok(policy)
    }

    fn request(&self, db: &SqliteJournal) -> Result<Option<Event>> {
        let event = OrderLab::first(db, self.lane(false)?)?;
        if event
            .as_ref()
            .is_some_and(|e| !validate(e, &self.payload(None)))
        {
            return Err(io::Error::other("not a valid paired lab request").into());
        }
        Ok(event)
    }

    fn prepare(&self, device: &DeviceIdentity, db: &mut SqliteJournal) -> Result<()> {
        if self.request(db)?.is_some() {
            return Ok(());
        }
        let event = device
            .sign_entity(&self.payload(None), 0, [0; 32])
            .map_err(failure)?;
        self.writes(None)?.check(&event).map_err(failure)?;
        db.append_prepared(&event)?;
        Ok(())
    }

    fn client_status(&self, db: &SqliteJournal) -> Result<&'static str> {
        match self.status(db)? {
            "waiting" => {
                let id = self
                    .request(db)?
                    .ok_or_else(|| io::Error::other("request missing"))?
                    .id();
                Ok(if db.lab_delivery(&id)? {
                    "delivered"
                } else if db.lab_prepared(&id)? {
                    "prepared"
                } else {
                    "local"
                })
            }
            state => Ok(state),
        }
    }

    fn status(&self, db: &SqliteJournal) -> Result<&'static str> {
        let Some(request) = self.request(db)? else {
            return Ok("empty");
        };
        let Some(event) = OrderLab::first(db, self.lane(true)?)? else {
            return Ok("waiting");
        };
        self.classify_decision(request.id(), &event)
            .map(Decision::status)
            .ok_or_else(|| io::Error::other("invalid paired lab decision").into())
    }
}

const CLIENT_JOURNAL: &str = "lan-order-client.sqlite";

fn endpoint(device: &DeviceIdentity) -> Result<EndpointId> {
    Ok(EndpointId::from_bytes(device.public_key().as_bytes())?)
}

/// Read the existing receipt for the currently trusted pair. No SQLite
/// creation, identity creation, transport, or use of the peer's address.
pub fn saved_status(state: &Path, master: &str, expected_local: &str) -> Result<&'static str> {
    with_saved_pair(state, master, expected_local, "empty", |order, db| {
        order.client_status(db)
    })
}

/// Local diagnostic metadata, never included in the signed event or sent over LAN.
pub fn saved_attempt_ms(state: &Path, master: &str, expected_local: &str) -> Result<Option<i64>> {
    with_saved_pair(
        state,
        master,
        expected_local,
        None,
        |order, db| match order.request(db)? {
            Some(request) => Ok(db.lab_attempt_ms(&request.id())?),
            None => Ok(None),
        },
    )
}

/// Local evidence from the same trusted pair; a signed decision does not
/// imply that a separate delivery receipt was persisted.
pub fn saved_transfer(state: &Path, master: &str, expected_local: &str) -> Result<String> {
    with_saved_pair(state, master, expected_local, "empty|0|0".into(), |order, db| {
        let status = order.client_status(db)?;
        let Some(request) = order.request(db)? else {
            return Ok("empty|0|0".into());
        };
        let id = request.id();
        let attempt = db.lab_attempt_ms(&id)?.unwrap_or(0);
        let receipt = if db.lab_delivery(&id)? { 1 } else { 0 };
        Ok(format!("{status}|{attempt}|{receipt}"))
    })
}

fn with_saved_pair<T>(
    state: &Path,
    master: &str,
    expected_local: &str,
    missing: T,
    read: impl FnOnce(&PairOrder, &SqliteJournal) -> Result<T>,
) -> Result<T> {
    let local = endpoint(&DeviceIdentity::load_existing(state)?)?;
    if local != peer_id(expected_local)? {
        return Err(io::Error::other("saved trust belongs to another identity").into());
    }
    let order = PairOrder::new(local, peer_id(master)?)?;
    let path = state.join(CLIENT_JOURNAL);
    if !path.try_exists()? {
        return Ok(missing);
    }
    read(&order, &SqliteJournal::open_read_only(&path)?)
}

fn now_unix_ms() -> Option<i64> {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .ok()
        .and_then(|elapsed| i64::try_from(elapsed.as_millis()).ok())
        .filter(|ms| *ms > 0)
}

pub fn client(
    state: &Path,
    master: &str,
    address: &str,
    expected_local: &str,
    action: i32,
) -> Result<&'static str> {
    let device = if action == 4 {
        DeviceIdentity::load_existing(state)?
    } else {
        DeviceIdentity::load_or_create(state)?
    };
    let local = endpoint(&device)?;
    if !expected_local.is_empty() && local != peer_id(expected_local)? {
        return Err(io::Error::other("saved trust belongs to another identity").into());
    }
    let master = peer_id(master)?;
    let order = PairOrder::new(local, master)?;
    let path = state.join(CLIENT_JOURNAL);
    if action == 4 && (expected_local.is_empty() || !path.try_exists()?) {
        return Err(io::Error::other("no paired lab preparation to discard").into());
    }
    let mut db = SqliteJournal::open(path)?;
    if action == 4 {
        let request = order
            .request(&db)?
            .ok_or_else(|| io::Error::other("no paired lab preparation to discard"))?;
        if !db.discard_lab_prepared(&request)? {
            return Err(
                io::Error::other("only an unshared lab preparation may be discarded").into(),
            );
        }
        return order.client_status(&db);
    }
    if action == 3 {
        order.prepare(&device, &mut db)?;
        return order.client_status(&db);
    }
    let route: SocketAddr = ipv4(address)?.into();
    // Retain the stand-alone Linux diagnostic command; paired app sends require
    // an explicitly saved event and cannot implicitly recreate one.
    if action == 1 && expected_local.is_empty() {
        ensure_event(&device, &mut db, &order.payload(None))?;
    }
    tokio::runtime::Builder::new_current_thread()
        .enable_all()
        .build()?
        .block_on(client_action(&order, &device, &mut db, route, action))
}

/// Recover only an outstanding acknowledgment, never create or resend a request.
pub fn recover_ack_route(
    state: &Path,
    master: &str,
    old: &str,
    expected_local: &str,
) -> Result<(String, &'static str)> {
    let device = DeviceIdentity::load_or_create(state)?;
    let local = endpoint(&device)?;
    if local != peer_id(expected_local)? {
        return Err(io::Error::other("saved trust belongs to another identity").into());
    }
    let master = peer_id(master)?;
    let old = ipv4(old)?;
    let order = PairOrder::new(local, master)?;
    let mut db = SqliteJournal::open(state.join(CLIENT_JOURNAL))?;
    if !matches!(order.client_status(&db)?, "local" | "delivered") {
        return Err(io::Error::other("no pending paired request").into());
    }
    tokio::runtime::Builder::new_current_thread()
        .enable_all()
        .build()?
        .block_on(async {
            let next = lab_discovery::resolve_for(ORDER_SERVICE, local, master, old).await?;
            let status = client_action(&order, &device, &mut db, next.into(), 2).await?;
            if !matches!(status, "accepted" | "declined") {
                return Err(io::Error::other("decision not saved").into());
            }
            Ok((next.to_string(), status))
        })
}

async fn client_action(
    order: &PairOrder,
    device: &DeviceIdentity,
    db: &mut SqliteJournal,
    route: SocketAddr,
    action: i32,
) -> Result<&'static str> {
    let bind = "0.0.0.0:0".parse().unwrap();
    let remote = EndpointAddr::new(order.master).with_ip_addr(route);
    match action {
        0 => {}
        1 => {
            let mut reads = ReadPolicy::default();
            let lane = order.lane(false)?;
            let request_id = order
                .request(db)?
                .ok_or_else(|| io::Error::other("request missing"))?
                .id();
            // Only the explicit send action opens network activity for a prepared request.
            if !db.claim_lab_send(&request_id, now_unix_ms())? {
                return Err(io::Error::other("lab request no longer exists").into());
            }
            reads.allow(order.master, lane);
            let mut node = SyncNode::bind_reverse(device, bind, order.master).await?;
            let result = node.offer_outbound(remote, db, &reads).await;
            node.close().await;
            if !result.map_err(failure)?.confirms(lane, request_id) {
                return Err(io::Error::other("no delivery receipt for this request").into());
            }
            db.save_lab_delivery(&request_id)?;
        }
        2 => {
            let request = order
                .request(db)?
                .ok_or_else(|| io::Error::other("send a lab request first"))?;
            if db.lab_prepared(&request.id())? {
                return Err(io::Error::other("submit the prepared test request first").into());
            }
            let request_id = request.id();
            let mut node = SyncNode::bind(device, bind, vec![order.master], None).await?;
            let result = node
                .pull_once_checked(
                    remote,
                    db,
                    &order.writes(Some(request_id))?,
                    order.lane(true)?,
                    |events| match events {
                        [] => true, // already caught up or no decision yet
                        [event] => order.classify_decision(request_id, event).is_some(),
                        _ => false,
                    },
                )
                .await;
            node.close().await;
            result.map_err(failure)?;
        }
        _ => return Err(io::Error::other("invalid order command").into()),
    }
    order.client_status(db)
}

#[cfg(target_os = "linux")]
pub async fn master_window(state: &Path, address: &str, receipt_only: bool) -> Result<()> {
    use std::io::{BufRead, Read, Write};
    let address = ipv4(address)?;
    let bind = address.into();
    let device = DeviceIdentity::load_or_create(state)?;
    let client = crate::lab_pair::saved_peer(state)?
        .ok_or_else(|| io::Error::other("pair the test phone first"))?;
    let order = PairOrder::new(client, endpoint(&device)?)?;
    let mut db = SqliteJournal::open(state.join("lan-order-master.sqlite"))?;
    let existing = order.request(&db)?;
    if receipt_only && existing.is_none() {
        return Err(io::Error::other(
            "no saved request to confirm; use --orders for first delivery",
        )
        .into());
    }
    if existing.is_none() || receipt_only {
        let mut node = SyncNode::bind_reverse(&device, bind, client).await?;
        println!("ORDER RECEIVING {address} (180 seconds)");
        io::stdout().flush()?;
        let writes = if receipt_only {
            WritePolicy::default()
        } else {
            order.writes(None)?
        };
        let result = node
            .receive_until_ack(
                &mut db,
                &writes,
                order.lane(false)?,
                Duration::from_secs(180),
                |events| match events {
                    [] => true, // the same request may already be committed
                    [event] if !receipt_only => validate(event, &order.payload(None)),
                    _ => false,
                },
            )
            .await;
        node.close().await;
        let pulled = result.map_err(failure)?;
        if receipt_only {
            if !pulled.committed.is_empty() {
                return Err(io::Error::other("unexpected new event in receipt-only mode").into());
            }
            println!("ORDER DELIVERY ALREADY SAVED");
            return Ok(());
        }
    }
    let request = order
        .request(&db)?
        .ok_or_else(|| io::Error::other("request not saved"))?;
    if order.status(&db)? == "waiting" {
        println!("Тестовая заявка получена: yes — принять, decline — отклонить, Enter — оставить без решения.");
        io::stdout().flush()?;
        let mut answer = String::new();
        io::stdin().lock().take(16).read_line(&mut answer)?;
        let Some(decision) = Decision::parse_operator_input(&answer) else {
            println!("Решение не выбрано; заявка сохранена.");
            return Ok(());
        };
        ensure_event(
            &device,
            &mut db,
            &order.decision_payload(request.id(), decision),
        )?;
    }
    println!("ORDER DECISION {}", order.status(&db)?);
    let mut node = SyncNode::bind(&device, bind, vec![client], None).await?;
    let mut reads = ReadPolicy::default();
    reads.allow(client, order.lane(true)?);
    // Only advertise the bounded acknowledgement window, not the request intake.
    // Direct retrieval still works if multicast cannot be initialized.
    let _advertisement = match lab_discovery::advertise_for(ORDER_SERVICE, order.master, address) {
        Ok(lookup) => Some(lookup),
        Err(error) => {
            eprintln!("Order discovery unavailable: {error}");
            None
        }
    };
    println!("ORDER READY {address} (180 seconds)");
    io::stdout().flush()?;
    let result = node.serve_until_ack(&db, &reads, Duration::from_secs(180)).await;
    node.close().await;
    let count = result.map_err(failure)?;
    println!("ORDER ACK {count}");
    Ok(())
}

#[cfg(all(test, target_os = "linux"))]
mod tests {
    use super::*;
    #[test]
    fn discard_is_pair_local_durable_and_excludes_any_started_send() {
        let dir = tempfile::tempdir().unwrap();
        let state = dir.path().join("phone");
        let phone = DeviceIdentity::load_or_create(&state).unwrap();
        let master = DeviceIdentity::load_or_create(dir.path().join("master")).unwrap();
        let other = DeviceIdentity::load_or_create(dir.path().join("other")).unwrap();
        let local = endpoint(&phone).unwrap();
        let peer = endpoint(&master).unwrap();
        let second_peer = endpoint(&other).unwrap();
        let hex = |id: EndpointId| -> String {
            id.as_bytes().iter().map(|b| format!("{b:02x}")).collect()
        };
        let local_id = hex(local);
        let peer_id = hex(peer);
        let other_id = hex(second_peer);
        let act = |peer: &str, command| client(&state, peer, "", &local_id, command);
        assert!(act(&peer_id, 4).is_err());
        assert!(!state.join(CLIENT_JOURNAL).exists());
        assert_eq!(act(&peer_id, 3).unwrap(), "prepared");
        assert!(act(&other_id, 4).is_err());
        assert!(client(&state, &peer_id, "", &other_id, 4).is_err());
        assert_eq!(act(&other_id, 3).unwrap(), "prepared");

        let order = PairOrder::new(local, peer).unwrap();
        let path = state.join(CLIENT_JOURNAL);
        let mut writer = SqliteJournal::open(&path).unwrap();
        let old = order.request(&writer).unwrap().unwrap();
        assert_eq!(act(&peer_id, 4).unwrap(), "empty");
        // A writer that already read the event cannot claim it after deletion.
        assert!(!writer.claim_lab_send(&old.id(), Some(1000)).unwrap());
        assert_eq!(saved_status(&state, &peer_id, &local_id).unwrap(), "empty");
        assert_eq!(
            saved_status(&state, &other_id, &local_id).unwrap(),
            "prepared"
        );
        assert!(act(&peer_id, 4).is_err());
        assert_eq!(writer.replay().unwrap().len(), 1);

        assert_eq!(act(&peer_id, 3).unwrap(), "prepared");
        let request = order.request(&writer).unwrap().unwrap();
        assert_eq!(saved_attempt_ms(&state, &peer_id, &local_id).unwrap(), None);
        assert!(writer.claim_lab_send(&request.id(), Some(2000)).unwrap());
        assert_eq!(
            saved_attempt_ms(&state, &peer_id, &local_id).unwrap(),
            Some(2000)
        );
        assert_eq!(
            saved_attempt_ms(&state, &other_id, &local_id).unwrap(),
            None
        );
        assert!(saved_attempt_ms(&state, &peer_id, &other_id).is_err());
        assert!(writer.claim_lab_send(&request.id(), Some(3000)).unwrap());
        assert_eq!(
            saved_attempt_ms(&state, &peer_id, &local_id).unwrap(),
            Some(3000)
        );
        // Simulate an interrupted send before a receipt was recorded.
        assert!(!writer.lab_delivery(&request.id()).unwrap());
        assert!(act(&peer_id, 4).is_err());
        assert_eq!(saved_status(&state, &peer_id, &local_id).unwrap(), "local");
        writer.save_lab_delivery(&request.id()).unwrap();
        assert!(act(&peer_id, 4).is_err());
        assert_eq!(
            saved_status(&state, &peer_id, &local_id).unwrap(),
            "delivered"
        );
        assert_eq!(writer.replay().unwrap().len(), 2);
        assert_eq!(saved_transfer(&state, &peer_id, &local_id).unwrap(), "delivered|3000|1");
        assert_eq!(saved_transfer(&state, &other_id, &local_id).unwrap(), "prepared|0|0");
        assert!(saved_transfer(&state, &peer_id, &other_id).is_err());
    }

    #[tokio::test]
    async fn decline_requires_explicit_choice_and_the_exact_request() {
        assert!(Decision::parse_operator_input("no").is_none());
        assert!(Decision::parse_operator_input("").is_none());
        assert!(Decision::parse_operator_input("decline extra").is_none());
        assert!(Decision::parse_operator_input("decline") == Some(Decision::Declined));
        let tmp = tempfile::tempdir().unwrap();
        let state = tmp.path().join("phone");
        let c = DeviceIdentity::load_or_create(&state).unwrap();
        let m = DeviceIdentity::load_or_create(tmp.path().join("master")).unwrap();
        let order = PairOrder::new(endpoint(&c).unwrap(), endpoint(&m).unwrap()).unwrap();
        let mut phone = SqliteJournal::open(state.join(CLIENT_JOURNAL)).unwrap();
        ensure_event(&c, &mut phone, &order.payload(None)).unwrap();
        let request = order.request(&phone).unwrap().unwrap();
        let decline = order.decision_payload(request.id(), Decision::Declined);
        let mut master = SqliteJournal::open(tmp.path().join("decision.sqlite")).unwrap();
        let mut unrelated = SqliteJournal::open(tmp.path().join("unrelated.sqlite")).unwrap();
        ensure_event(&m, &mut master, &decline).unwrap();
        ensure_event(&m, &mut master, &decline).unwrap();
        assert!(ensure_event(&m, &mut master, &order.payload(Some(request.id()))).is_err());
        ensure_event(
            &m,
            &mut unrelated,
            &order.decision_payload([7; 32], Decision::Declined),
        )
        .unwrap();
        assert_eq!(master.replay().unwrap().len(), 1);
        let bind = "127.0.0.1:0".parse().unwrap();
        let mut send = SyncNode::bind(&m, bind, vec![order.client], None)
            .await
            .unwrap();
        let route = send.sockets().into_iter().find(|s| s.is_ipv4()).unwrap();
        let mut reads = ReadPolicy::default();
        reads.allow(order.client, order.lane(true).unwrap());
        let (wrong, _) = tokio::join!(
            client_action(&order, &c, &mut phone, route, 2),
            send.serve_once(&unrelated, &reads)
        );
        assert!(wrong.is_err());
        assert_eq!(order.client_status(&phone).unwrap(), "local");
        assert_eq!(phone.replay().unwrap().len(), 1);
        for n in [1, 0] {
            let (got, sent) = tokio::join!(
                client_action(&order, &c, &mut phone, route, 2),
                send.serve_once(&master, &reads)
            );
            assert_eq!(got.unwrap(), "declined");
            assert_eq!(sent.unwrap(), n);
        }
        drop(phone);
        let hex = |id: EndpointId| -> String {
            id.as_bytes().iter().map(|b| format!("{b:02x}")).collect()
        };
        assert_eq!(
            saved_status(&state, &hex(order.master), &hex(order.client)).unwrap(),
            "declined"
        );
        send.close().await;
    }

    #[tokio::test]
    async fn paired_nodes_send_then_approve_then_pull_with_durable_status() {
        let tmp = tempfile::tempdir().unwrap();
        let c = DeviceIdentity::load_or_create(tmp.path().join("phone")).unwrap();
        let m = DeviceIdentity::load_or_create(tmp.path().join("master")).unwrap();
        let other = DeviceIdentity::load_or_create(tmp.path().join("other")).unwrap();
        let order = PairOrder::new(endpoint(&c).unwrap(), endpoint(&m).unwrap()).unwrap();
        assert_ne!(
            order.subject,
            PairOrder::new(endpoint(&c).unwrap(), endpoint(&other).unwrap())
                .unwrap()
                .subject
        );
        let state = tmp.path().join("phone");
        let db_c = state.join(CLIENT_JOURNAL);
        let hex = |id: EndpointId| -> String {
            id.as_bytes().iter().map(|b| format!("{b:02x}")).collect()
        };
        let client_id = hex(order.client);
        let master_id = hex(order.master);
        assert_eq!(
            saved_status(&state, &master_id, &client_id).unwrap(),
            "empty"
        );
        assert!(!db_c.exists());
        let missing = tmp.path().join("missing");
        assert!(saved_status(&missing, &master_id, &client_id).is_err());
        assert!(!missing.exists());
        for _ in 0..2 {
            assert_eq!(
                client(&state, &master_id, "", &client_id, 3).unwrap(),
                "prepared"
            );
        }
        assert_eq!(
            saved_status(&state, &master_id, &client_id).unwrap(),
            "prepared"
        );
        assert!(recover_ack_route(&state, &master_id, "192.168.1.1:9933", &client_id).is_err());
        let mut phone = SqliteJournal::open(&db_c).unwrap();
        let prepared_id = order.request(&phone).unwrap().unwrap().id();
        let mut master = SqliteJournal::open(tmp.path().join("master.sqlite")).unwrap();
        assert!(order.request(&master).unwrap().is_none());
        let bind = "127.0.0.1:0".parse().unwrap();
        assert!(client_action(&order, &c, &mut phone, bind, 2)
            .await
            .is_err());
        let mut receive = SyncNode::bind_reverse(&m, bind, order.client)
            .await
            .unwrap();
        let route = receive.sockets().into_iter().find(|s| s.is_ipv4()).unwrap();
        let write = order.writes(None).unwrap();
        let (sent, got) = tokio::join!(
            client_action(&order, &c, &mut phone, route, 1),
            receive.receive_inbound(&mut master, &write, order.lane(false).unwrap()),
        );
        assert_eq!(sent.unwrap(), "delivered");
        assert!(
            saved_attempt_ms(&state, &master_id, &client_id)
                .unwrap()
                .unwrap()
                > 0
        );
        assert!(client(&state, &master_id, "", &client_id, 4).is_err());
        assert_eq!(got.unwrap().committed.len(), 1);
        assert_eq!(order.request(&master).unwrap().unwrap().id(), prepared_id);
        assert!(!phone.lab_prepared(&prepared_id).unwrap());
        receive.close().await;
        assert_eq!(
            saved_status(&state, &master_id, &client_id).unwrap(),
            "delivered"
        );
        let local = order.request(&phone).unwrap().unwrap();
        drop(phone);
        rusqlite::Connection::open(&db_c)
            .unwrap()
            .execute("DELETE FROM lab_delivery", [])
            .unwrap();
        let mut phone = SqliteJournal::open(&db_c).unwrap();
        assert_eq!(
            saved_status(&state, &master_id, &client_id).unwrap(),
            "local"
        );
        let mut retry = SyncNode::bind_reverse(&m, bind, order.client)
            .await
            .unwrap();
        let retry_route = retry.sockets().into_iter().find(|s| s.is_ipv4()).unwrap();
        let (sent, got) = tokio::join!(
            client_action(&order, &c, &mut phone, retry_route, 1),
            retry.receive_inbound(&mut master, &write, order.lane(false).unwrap()),
        );
        assert_eq!(sent.unwrap(), "delivered");
        assert!(got.unwrap().committed.is_empty());
        assert_eq!(order.request(&phone).unwrap().unwrap().id(), local.id());
        retry.close().await;
        let request = order.request(&master).unwrap().unwrap();
        let accepted = order.payload(Some(request.id()));
        ensure_event(&m, &mut master, &accepted).unwrap();
        assert_eq!(
            saved_status(&state, &master_id, &client_id).unwrap(),
            "delivered"
        );

        for count in [1, 0] {
            let mut serve = SyncNode::bind(&m, bind, vec![order.client], None)
                .await
                .unwrap();
            let route = serve.sockets().into_iter().find(|s| s.is_ipv4()).unwrap();
            let mut read = ReadPolicy::default();
            read.allow(order.client, order.lane(true).unwrap());
            let (status, ack) = tokio::join!(
                client_action(&order, &c, &mut phone, route, 2),
                serve.serve_once(&master, &read),
            );
            assert_eq!(status.unwrap(), "accepted");
            assert_eq!(ack.unwrap(), count);
            serve.close().await;
        }
        drop(phone);
        let before = std::fs::read(&db_c).unwrap();
        assert_eq!(
            saved_status(&state, &master_id, &client_id).unwrap(),
            "accepted"
        );
        let other_id = hex(endpoint(&other).unwrap());
        assert_eq!(
            saved_status(&state, &other_id, &client_id).unwrap(),
            "empty"
        );
        assert!(saved_status(&state, &master_id, &other_id).is_err());
        assert_eq!(std::fs::read(&db_c).unwrap(), before);
        let details = saved_transfer(&state, &master_id, &client_id).unwrap();
        assert!(details.starts_with("accepted|"));
        assert!(details.ends_with("|1"));
        rusqlite::Connection::open(&db_c)
            .unwrap()
            .execute("DELETE FROM lab_delivery", [])
            .unwrap();
        assert_eq!(
            saved_transfer(&state, &master_id, &client_id).unwrap(),
            format!("{}|0", details.rsplit_once('|').unwrap().0)
        );
    }
}
