//! One authorized, bounded journal page per Iroh connection.
use crate::{
    device::DeviceIdentity,
    protocol::{EntityEvent, IngestError, WritePolicy},
    storage::{Delivery, SqliteJournal, StorageError},
    transport::{failure, ProbeNode, RelayUrl, EXCHANGE_TIMEOUT},
    Event, MAX_PAYLOAD,
};
use ed25519_dalek::{Signature, VerifyingKey};
use iroh::{
    endpoint::{Connection, ConnectionError},
    EndpointAddr, EndpointId,
};
use std::{collections::HashSet, io, net::SocketAddr};
use tokio::time::timeout;

const ALPN: &[u8] = b"microcore/sync/1";
const REVERSE_LAB_ALPN: &[u8] = b"microcore/lab-reverse/1";
const REQUEST_LEN: usize = 32 + 32 + 1 + 8 + 32;
const ACK_LEN: usize = 1 + 32;
const EVENT_FIXED_LEN: usize = 32 + 32 + 8 + 32 + 64 + 4;
pub const PAGE_EVENTS: usize = 8;
const RESPONSE_MAX: usize = 1 + 1 + 8 + 32 + 1 + PAGE_EVENTS * (EVENT_FIXED_LEN + MAX_PAYLOAD);

type Head = (u64, [u8; 32]);
type Page = (Option<Head>, Vec<Event>);

#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash)]
pub struct Lane {
    pub author: VerifyingKey,
    pub scope: [u8; 32],
}

/// Evidence from a completed authenticated exchange, not independently
/// verifiable evidence about the remote host's storage.
pub(crate) struct OfferedPage {
    lane: Lane,
    anchor: Option<Head>,
    tail: Option<[u8; 32]>,
    pub(crate) count: usize,
}

impl OfferedPage {
    pub(crate) fn confirms(&self, lane: Lane, event_id: [u8; 32]) -> bool {
        self.lane == lane
            && (self.tail == Some(event_id)
                || (self.count == 0 && self.anchor.is_some_and(|(_, id)| id == event_id)))
    }
}

#[derive(Default)]
pub struct ReadPolicy(HashSet<(EndpointId, Lane)>);

impl ReadPolicy {
    /// Grant an exact lane to an exact authenticated endpoint.
    pub fn allow(&mut self, peer: EndpointId, lane: Lane) {
        self.0.insert((peer, lane));
    }
}

#[derive(Debug)]
pub enum SyncError {
    Io(io::Error),
    Storage(StorageError),
    Ingest(IngestError),
    Malformed,
    Forbidden,
    Diverged,
    InvalidAck,
}

impl From<io::Error> for SyncError {
    fn from(e: io::Error) -> Self {
        Self::Io(e)
    }
}

impl From<StorageError> for SyncError {
    fn from(e: StorageError) -> Self {
        Self::Storage(e)
    }
}

#[derive(Debug, PartialEq, Eq)]
pub struct PullResult {
    pub committed: Vec<Delivery>,
    pub more: bool,
}

pub struct SyncNode(ProbeNode);
impl SyncNode {
    pub async fn bind(
        device: &DeviceIdentity,
        bind: SocketAddr,
        allowed: Vec<EndpointId>,
        relay: Option<RelayUrl>,
    ) -> io::Result<Self> {
        Ok(Self(
            ProbeNode::bind_for(device, bind, allowed, relay, ALPN).await?,
        ))
    }

    pub(crate) async fn bind_reverse(
        device: &DeviceIdentity,
        address: SocketAddr,
        peer: EndpointId,
    ) -> io::Result<Self> {
        Ok(Self(
            ProbeNode::bind_for(device, address, vec![peer], None, REVERSE_LAB_ALPN).await?,
        ))
    }

    pub(crate) async fn offer_outbound(
        &mut self,
        route: EndpointAddr,
        journal: &SqliteJournal,
        reads: &ReadPolicy,
    ) -> Result<OfferedPage, SyncError> {
        let conn = self.0.connect_authorized(route, REVERSE_LAB_ALPN).await?;
        Self::send_page(conn, journal, reads).await
    }

    #[cfg(target_os = "linux")]
    pub(crate) async fn receive_inbound(
        &mut self,
        journal: &mut SqliteJournal,
        writes: &WritePolicy,
        lane: Lane,
    ) -> Result<PullResult, SyncError> {
        let conn = self.0.accept_authorized().await?;
        Self::receive_page(conn, journal, writes, lane, |_| true).await
    }

    /// Keep a reverse intake window open while the permitted sender retries.
    /// Each receive reads the actual committed head again, including after a
    /// lost acknowledgement. Application validation precedes every commit.
    #[cfg(target_os = "linux")]
    pub(crate) async fn receive_until_ack(
        &mut self,
        journal: &mut SqliteJournal,
        writes: &WritePolicy,
        lane: Lane,
        window: std::time::Duration,
        validate_events: impl Fn(&[Event]) -> bool,
    ) -> Result<PullResult, SyncError> {
        timeout(window, async {
            for attempt in 0..16 {
                let result = match self.0.accept_authorized().await {
                    Ok(conn) => Self::receive_page(conn, journal, writes, lane, &validate_events).await,
                    Err(error) => Err(error.into()),
                };
                match result {
                    Ok(received) => return Ok(received),
                    Err(
                        SyncError::Io(_)
                        | SyncError::InvalidAck
                        | SyncError::Malformed
                        | SyncError::Forbidden,
                    ) if attempt < 15 => {
                        tokio::time::sleep(std::time::Duration::from_millis(100)).await;
                    }
                    Err(error) => return Err(error),
                }
            }
            Err(io::Error::other("intake retry budget exhausted").into())
        })
        .await
        .map_err(io::Error::from)?
    }

    pub fn id(&self) -> EndpointId {
        self.0.id()
    }

    pub fn sockets(&self) -> Vec<SocketAddr> {
        self.0.sockets()
    }

    pub async fn close(self) {
        self.0.close().await;
    }

    /// Share at most one page. Acknowledgement means the receiver claims it
    /// committed the page, not that the sender can independently prove it.
    pub async fn serve_once(
        &mut self,
        journal: &SqliteJournal,
        reads: &ReadPolicy,
    ) -> Result<usize, SyncError> {
        let conn = self.0.accept_authorized().await?;
        Ok(Self::send_page(conn, journal, reads).await?.count)
    }

    /// Keep the already authorized, read-only decision window available after an
    /// interrupted exchange. Each attempt is a new authenticated connection;
    /// total time and attempt count stay bounded. Never retry a journal error.
    #[cfg(any(target_os = "linux", test))]
    pub(crate) async fn serve_until_ack(
        &mut self,
        journal: &SqliteJournal,
        reads: &ReadPolicy,
        window: std::time::Duration,
    ) -> Result<usize, SyncError> {
        timeout(window, async {
            for attempt in 0..16 {
                match self.serve_once(journal, reads).await {
                    Ok(count) => return Ok(count),
                    Err(
                        SyncError::Io(_)
                        | SyncError::InvalidAck
                        | SyncError::Malformed
                        | SyncError::Forbidden,
                    ) if attempt < 15 => {
                        // Reject unsuccessful connections without changing policy or data.
                        tokio::time::sleep(std::time::Duration::from_millis(100)).await;
                    }
                    Err(error) => return Err(error),
                }
            }
            Err(io::Error::other("decision retry budget exhausted").into())
        })
        .await
        .map_err(io::Error::from)?
    }

    async fn send_page(
        conn: Connection,
        journal: &SqliteJournal,
        reads: &ReadPolicy,
    ) -> Result<OfferedPage, SyncError> {
        let result = timeout(EXCHANGE_TIMEOUT, async {
            let (mut send, mut recv) = conn.accept_bi().await.map_err(failure)?;
            let mut request = [0; REQUEST_LEN];
            recv.read_exact(&mut request).await.map_err(failure)?;
            let (lane, after) = parse_request(&request)?;
            let page = if !reads.0.contains(&(conn.remote_id(), lane)) {
                Err(SyncError::Forbidden)
            } else {
                select_page(journal, lane, after)
            };
            let bytes = pack_reply(&page);
            send.write_all(&bytes).await.map_err(failure)?;
            send.finish().map_err(failure)?;
            // Read the entire remaining request stream (the ACK) after reply.
            // This also lets a refusal reach the peer before connection close.
            let ack = recv.read_to_end(ACK_LEN).await.map_err(failure)?;
            let (_, events) = page?;
            if ack != acknowledgement(&events) {
                return Err(SyncError::InvalidAck);
            }
            Ok(OfferedPage {
                lane,
                anchor: after,
                tail: events.last().map(Event::id),
                count: events.len(),
            })
        })
        .await
        .map_err(io::Error::from)?;
        let code = if result.is_ok() { 0u32 } else { 2u32 };
        conn.close(code.into(), b"sync done");
        result
    }

    /// Fetch one page, verify it, commit atomically, then acknowledge the tail.
    /// After interruption the next call uses the actual SQLite head again.
    pub async fn pull_once(
        &mut self,
        route: EndpointAddr,
        journal: &mut SqliteJournal,
        writes: &WritePolicy,
        lane: Lane,
    ) -> Result<PullResult, SyncError> {
        self.pull_once_checked(route, journal, writes, lane, |_| true)
            .await
    }

    /// Apply a local application-level check before persisting or acknowledging.
    pub(crate) async fn pull_once_checked(
        &mut self,
        route: EndpointAddr,
        journal: &mut SqliteJournal,
        writes: &WritePolicy,
        lane: Lane,
        validate_events: impl FnOnce(&[Event]) -> bool,
    ) -> Result<PullResult, SyncError> {
        let conn = self.0.connect_authorized(route, ALPN).await?;
        Self::receive_page(conn, journal, writes, lane, validate_events).await
    }

    async fn receive_page(
        conn: Connection,
        journal: &mut SqliteJournal,
        writes: &WritePolicy,
        lane: Lane,
        validate_events: impl FnOnce(&[Event]) -> bool,
    ) -> Result<PullResult, SyncError> {
        let local = journal.head(&lane.author, &lane.scope)?;
        let result = timeout(EXCHANGE_TIMEOUT, async {
            let (mut send, mut recv) = conn.open_bi().await.map_err(failure)?;
            send.write_all(&pack_request(lane, local))
                .await
                .map_err(failure)?;
            let reply = recv.read_to_end(RESPONSE_MAX).await.map_err(failure)?;
            let (head, events) = match parse_reply(&reply) {
                Ok(page) => page,
                Err(e) => {
                    send.finish().map_err(failure)?;
                    conn.closed().await;
                    return Err(e);
                }
            };
            let more = validate_page(lane, local, head, &events)?;
            if !validate_events(&events) {
                return Err(SyncError::Forbidden);
            }
            let committed = writes
                .ingest_batch(journal, &events)
                .map_err(SyncError::Ingest)?;
            send.write_all(&acknowledgement(&events))
                .await
                .map_err(failure)?;
            send.finish().map_err(failure)?;
            match conn.closed().await {
                ConnectionError::ApplicationClosed(close) if close.error_code == 0u32.into() => {
                    Ok(PullResult { committed, more })
                }
                other => Err(failure(other).into()),
            }
        })
        .await
        .map_err(io::Error::from)?;
        if result.is_err() {
            conn.close(2u32.into(), b"sync rejected");
        }
        result
    }
}

fn select_page(
    journal: &SqliteJournal,
    lane: Lane,
    after: Option<Head>,
) -> Result<Page, SyncError> {
    let tip = journal.head(&lane.author, &lane.scope)?;
    if let Some((seq, id)) = after {
        if tip.is_none_or(|(last, _)| seq > last) {
            return Err(SyncError::Diverged);
        }
        let anchor = journal.page(&lane.author, &lane.scope, seq.checked_sub(1), 1)?;
        if !anchor
            .first()
            .is_some_and(|e| e.sequence() == seq && e.id() == id)
        {
            return Err(SyncError::Diverged);
        }
    }
    let mut events = match tip {
        None => Vec::new(),
        Some((seq, _)) if after.is_some_and(|(known, _)| known == seq) => Vec::new(),
        Some(_) => journal.page(
            &lane.author,
            &lane.scope,
            after.map(|(seq, _)| seq),
            PAGE_EVENTS,
        )?,
    };
    if let Some((max, _)) = tip {
        events.retain(|e| e.sequence() <= max);
    }
    // Do not disclose legacy raw payloads from a locally misconfigured lane.
    for event in &events {
        EntityEvent::from_scoped_payload(event).map_err(|_| SyncError::Malformed)?;
    }
    validate_page(lane, after, tip, &events)?;
    Ok((tip, events))
}

fn validate_page(
    lane: Lane,
    local: Option<Head>,
    tip: Option<Head>,
    events: &[Event],
) -> Result<bool, SyncError> {
    let mut cursor = local;
    for event in events {
        if event.author() != lane.author
            || event.scope() != lane.scope
            || crate::validate_successor(cursor, event).is_err()
        {
            return Err(SyncError::Diverged);
        }
        cursor = Some((event.sequence(), event.id()));
    }
    match (cursor, tip) {
        (left, right) if left == right => Ok(false),
        (Some((pos, _)), Some((tip, _))) if !events.is_empty() && pos < tip => Ok(true),
        _ => Err(SyncError::Diverged),
    }
}

fn acknowledgement(events: &[Event]) -> [u8; ACK_LEN] {
    let mut bytes = [0; ACK_LEN];
    bytes[0] = events.len() as u8;
    if let Some(last) = events.last() {
        bytes[1..].copy_from_slice(&last.id());
    }
    bytes
}

fn write_head(out: &mut Vec<u8>, head: Option<Head>) {
    let (seq, id) = head.unwrap_or((0, [0; 32]));
    out.push(head.is_some() as u8);
    out.extend_from_slice(&seq.to_be_bytes());
    out.extend_from_slice(&id);
}

fn read_head(bytes: &mut &[u8]) -> Result<Option<Head>, SyncError> {
    let flag = take::<1>(bytes)?[0];
    let seq = u64::from_be_bytes(take(bytes)?);
    let id = take(bytes)?;
    match flag {
        0 if seq == 0 && id == [0; 32] => Ok(None),
        1 => Ok(Some((seq, id))),
        _ => Err(SyncError::Malformed),
    }
}

fn pack_request(lane: Lane, head: Option<Head>) -> Vec<u8> {
    let mut out = Vec::with_capacity(REQUEST_LEN);
    out.extend_from_slice(lane.author.as_bytes());
    out.extend_from_slice(&lane.scope);
    write_head(&mut out, head);
    out
}

fn parse_request(mut bytes: &[u8]) -> Result<(Lane, Option<Head>), SyncError> {
    let author = VerifyingKey::from_bytes(&take(&mut bytes)?).map_err(|_| SyncError::Malformed)?;
    let scope = take(&mut bytes)?;
    Ok((Lane { author, scope }, read_head(&mut bytes)?))
}

fn pack_reply(page: &Result<Page, SyncError>) -> Vec<u8> {
    let (head, events) = match page {
        Ok(page) => page,
        Err(SyncError::Forbidden) => return vec![1],
        Err(SyncError::Diverged) => return vec![2],
        Err(_) => return vec![3],
    };
    let mut out = vec![0];
    write_head(&mut out, *head);
    out.push(events.len() as u8);
    for event in events {
        out.extend_from_slice(event.author().as_bytes());
        out.extend_from_slice(&event.scope());
        out.extend_from_slice(&event.sequence().to_be_bytes());
        out.extend_from_slice(&event.previous());
        out.extend_from_slice(&event.signature().to_bytes());
        out.extend_from_slice(&(event.payload().len() as u32).to_be_bytes());
        out.extend_from_slice(event.payload());
    }
    out
}

fn parse_reply(mut bytes: &[u8]) -> Result<Page, SyncError> {
    match take::<1>(&mut bytes)?[0] {
        0 => {}
        1 if bytes.is_empty() => return Err(SyncError::Forbidden),
        2 if bytes.is_empty() => return Err(SyncError::Diverged),
        3 if bytes.is_empty() => return Err(failure("remote storage failure").into()),
        _ => return Err(SyncError::Malformed),
    }
    let head = read_head(&mut bytes)?;
    let count = take::<1>(&mut bytes)?[0] as usize;
    if count > PAGE_EVENTS {
        return Err(SyncError::Malformed);
    }
    let mut events = Vec::with_capacity(count);
    for _ in 0..count {
        let author =
            VerifyingKey::from_bytes(&take(&mut bytes)?).map_err(|_| SyncError::Malformed)?;
        let scope = take(&mut bytes)?;
        let sequence = u64::from_be_bytes(take(&mut bytes)?);
        let previous = take(&mut bytes)?;
        let signature = Signature::from_bytes(&take(&mut bytes)?);
        let size = u32::from_be_bytes(take(&mut bytes)?) as usize;
        if size > MAX_PAYLOAD {
            return Err(SyncError::Malformed);
        }
        let (body, rest) = bytes.split_at_checked(size).ok_or(SyncError::Malformed)?;
        bytes = rest;
        events.push(Event {
            author,
            scope,
            sequence,
            previous,
            payload: body.to_vec(),
            signature,
        });
    }
    if !bytes.is_empty() {
        return Err(SyncError::Malformed);
    }
    Ok((head, events))
}

fn take<const N: usize>(bytes: &mut &[u8]) -> Result<[u8; N], SyncError> {
    let (value, rest) = bytes.split_at_checked(N).ok_or(SyncError::Malformed)?;
    *bytes = rest;
    value.try_into().map_err(|_| SyncError::Malformed)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::{
        model::{EntityId, EntityRef, NamespaceId, SchemaVersion},
        protocol::{entity_scope, EventKind},
    };

    #[tokio::test]
    async fn lost_ack_after_commit_is_recovered_from_persisted_head() {
        let dir = tempfile::tempdir().unwrap();
        let a = DeviceIdentity::load_or_create(dir.path().join("a")).unwrap();
        let b = DeviceIdentity::load_or_create(dir.path().join("b")).unwrap();
        let a_id = EndpointId::from_bytes(a.public_key().as_bytes()).unwrap();
        let b_id = EndpointId::from_bytes(b.public_key().as_bytes()).unwrap();
        let bind = "127.0.0.1:0".parse().unwrap();
        let mut server = SyncNode::bind(&a, bind, vec![b_id], None).await.unwrap();
        let mut client = SyncNode::bind(&b, bind, vec![a_id], None).await.unwrap();
        let route = EndpointAddr::new(server.id()).with_ip_addr(server.sockets()[0]);
        let body = EntityEvent {
            actor: EntityId::from_bytes([1; 32]).unwrap(),
            subject: EntityRef {
                namespace: NamespaceId::from_bytes([2; 32]).unwrap(),
                entity: EntityId::from_bytes([3; 32]).unwrap(),
            },
            schema: SchemaVersion::new(1).unwrap(),
            kind: EventKind::Change,
            causes: vec![],
            body: b"ack test".to_vec(),
        };
        let lane = Lane {
            author: a.public_key(),
            scope: entity_scope(body.subject),
        };
        let mut reads = ReadPolicy::default();
        reads.allow(b_id, lane);
        let mut writes = WritePolicy::default();
        writes.allow(body.subject, body.actor, a.public_key(), body.kind);
        let mut source = SqliteJournal::open(dir.path().join("a.sqlite")).unwrap();
        let path = dir.path().join("b.sqlite");
        let mut dest = SqliteJournal::open(&path).unwrap();
        writes
            .ingest(&mut source, &a.sign_entity(&body, 0, [0; 32]).unwrap())
            .unwrap();

        let retry_after_restart = async {
            let connection = client
                .0
                .connect_authorized(route.clone(), ALPN)
                .await
                .unwrap();
            let (mut send, mut recv) = connection.open_bi().await.unwrap();
            send.write_all(&pack_request(lane, None)).await.unwrap();
            let answer = recv.read_to_end(RESPONSE_MAX).await.unwrap();
            let (head, events) = parse_reply(&answer).unwrap();
            assert!(!validate_page(lane, None, head, &events).unwrap());
            assert_eq!(
                writes.ingest_batch(&mut dest, &events).unwrap(),
                [Delivery::Inserted]
            );
            connection.close(4u32.into(), b"offline before ACK");
            drop(dest);
            let mut dest = SqliteJournal::open(&path).unwrap();
            let received = client.pull_once(route, &mut dest, &writes, lane).await;
            assert!(received.unwrap().committed.is_empty());
            assert_eq!(dest.replay().unwrap().len(), 1);
        };
        // One listening window recovers a lost ACK without restarting Linux,
        // serving the already committed event as an empty acknowledged page.
        let (sent, ()) = tokio::join!(
            server.serve_until_ack(&source, &reads, std::time::Duration::from_secs(45)),
            retry_after_restart,
        );
        assert_eq!(sent.unwrap(), 0);
        client.close().await;
        server.close().await;
    }

    #[cfg(target_os = "linux")]
    #[tokio::test]
    async fn reverse_intake_recovers_after_commit_without_sender_confirmation() {
        let dir = tempfile::tempdir().unwrap();
        let phone = DeviceIdentity::load_or_create(dir.path().join("phone")).unwrap();
        let master = DeviceIdentity::load_or_create(dir.path().join("master")).unwrap();
        let phone_id = EndpointId::from_bytes(phone.public_key().as_bytes()).unwrap();
        let master_id = EndpointId::from_bytes(master.public_key().as_bytes()).unwrap();
        let bind = "127.0.0.1:0".parse().unwrap();
        let mut server = SyncNode::bind_reverse(&master, bind, phone_id).await.unwrap();
        let mut client = SyncNode::bind_reverse(&phone, bind, master_id).await.unwrap();
        let route = EndpointAddr::new(server.id()).with_ip_addr(server.sockets()[0]);
        let body = EntityEvent {
            actor: EntityId::from_bytes([4; 32]).unwrap(),
            subject: EntityRef {
                namespace: NamespaceId::from_bytes([5; 32]).unwrap(),
                entity: EntityId::from_bytes([6; 32]).unwrap(),
            },
            schema: SchemaVersion::new(1).unwrap(),
            kind: EventKind::Change,
            causes: vec![],
            body: b"request test".to_vec(),
        };
        let lane = Lane { author: phone.public_key(), scope: entity_scope(body.subject) };
        let mut reads = ReadPolicy::default();
        reads.allow(master_id, lane);
        let mut writes = WritePolicy::default();
        writes.allow(body.subject, body.actor, phone.public_key(), body.kind);
        let mut source = SqliteJournal::open(dir.path().join("source.sqlite")).unwrap();
        let mut dest = SqliteJournal::open(dir.path().join("dest.sqlite")).unwrap();
        let event = phone.sign_entity(&body, 0, [0; 32]).unwrap();
        let request_id = event.id();
        writes.ingest(&mut source, &event).unwrap();
        let transfer = async {
            // An authenticated but application-invalid page may not pollute intake.
            let mut invalid_body = body.clone();
            invalid_body.body = b"wrong request".to_vec();
            let mut invalid_source = SqliteJournal::open(":memory:").unwrap();
            writes.ingest(&mut invalid_source, &phone.sign_entity(&invalid_body, 0, [0; 32]).unwrap()).unwrap();
            assert!(client.offer_outbound(route.clone(), &invalid_source, &reads).await.is_err());

            let connection = client.0.connect_authorized(route.clone(), REVERSE_LAB_ALPN).await.unwrap();
            let (mut send, mut recv) = connection.accept_bi().await.unwrap();
            let mut request = [0; REQUEST_LEN];
            recv.read_exact(&mut request).await.unwrap();
            let (requested_lane, anchor) = parse_request(&request).unwrap();
            assert_eq!(requested_lane, lane);
            assert_eq!(anchor, None);
            let page = select_page(&source, lane, anchor);
            send.write_all(&pack_reply(&page)).await.unwrap();
            send.finish().unwrap();
            // The receiver has committed and sent ACK, but the sender never
            // records delivery, and the session closes as failed.
            let (_, events) = page.unwrap();
            assert_eq!(recv.read_to_end(ACK_LEN).await.unwrap(), acknowledgement(&events));
            connection.close(4u32.into(), b"sender interrupted");
            let receipt = client.offer_outbound(route, &source, &reads).await.unwrap();
            assert_eq!(receipt.count, 0);
            assert!(receipt.confirms(lane, request_id));
        };
        let (received, ()) = tokio::join!(
            server.receive_until_ack(
                &mut dest, &writes, lane, std::time::Duration::from_secs(45),
                |events| match events {
                    [] => true,
                    [event] => crate::lab_orders::validate(event, &body),
                    _ => false,
                },
            ),
            transfer,
        );
        assert!(received.unwrap().committed.is_empty());
        let saved = dest.replay().unwrap();
        assert_eq!(saved.len(), 1);
        assert_eq!(saved[0].id(), request_id);
        client.close().await;
        server.close().await;
    }
}
