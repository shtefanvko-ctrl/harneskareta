//! One isolated, synthetic order on two local nodes. No connection to real services.
use crate::{
    device::DeviceIdentity,
    model::{EntityId, EntityRef, NamespaceId, SchemaVersion},
    protocol::{entity_scope, EntityEvent, EventKind, WritePolicy},
    storage::SqliteJournal,
    sync::{Lane, ReadPolicy, SyncNode},
    Event,
};
use iroh::EndpointAddr;
use std::{io, path::Path};

const REQUEST: &[u8] = b"lab-order/v1:synthetic-diagnostic";
const ACCEPT: &[u8] = b"lab-order/v1:accepted";
const DECLINE: &[u8] = b"lab-order/v1:declined";

#[derive(Clone, Copy)]
enum Decision {
    Accept,
    Decline,
}

impl Decision {
    fn status(self) -> &'static str {
        match self {
            Self::Accept => "accepted",
            Self::Decline => "declined",
        }
    }

    fn pending_status(self) -> &'static str {
        match self {
            Self::Accept => "master_local_accepted",
            Self::Decline => "master_local_declined",
        }
    }

    fn payload(self) -> &'static [u8] {
        match self {
            Self::Accept => ACCEPT,
            Self::Decline => DECLINE,
        }
    }
}
type Result<T> = std::result::Result<T, Box<dyn std::error::Error>>;

pub(crate) fn validate(event: &Event, expected: &EntityEvent) -> bool {
    event.verify()
        && event.sequence() == 0
        && event.previous() == [0; 32]
        && EntityEvent::from_scoped_payload(event).as_ref() == Ok(expected)
}

pub(crate) struct OrderLab {
    subject: EntityRef,
    client: DeviceIdentity,
    master: DeviceIdentity,
    client_db: SqliteJournal,
    master_db: SqliteJournal,
}

impl OrderLab {
    fn open(root: &Path) -> Result<Self> {
        let client = root.join("client");
        let master = root.join("master");
        Ok(Self {
            subject: EntityRef {
                namespace: NamespaceId::from_bytes([0xb1; 32]).unwrap(),
                entity: EntityId::from_bytes([0xb2; 32]).unwrap(),
            },
            client: DeviceIdentity::load_or_create(&client)?,
            master: DeviceIdentity::load_or_create(&master)?,
            client_db: SqliteJournal::open(client.join("order-lab.sqlite"))?,
            master_db: SqliteJournal::open(master.join("order-lab.sqlite"))?,
        })
    }

    fn event(&self, outcome: Option<([u8; 32], Decision)>) -> EntityEvent {
        let master = outcome.is_some();
        EntityEvent {
            subject: self.subject,
            actor: EntityId::from_bytes([if master { 0xb4 } else { 0xb3 }; 32]).unwrap(),
            kind: if master {
                EventKind::Link
            } else {
                EventKind::Change
            },
            schema: SchemaVersion::new(1).unwrap(),
            causes: outcome.map(|(id, _)| id).into_iter().collect(),
            body: outcome
                .map_or(REQUEST, |(_, decision)| decision.payload())
                .to_vec(),
        }
    }

    fn lane(&self, master: bool) -> Lane {
        Lane {
            scope: entity_scope(self.subject),
            author: if master {
                self.master.public_key()
            } else {
                self.client.public_key()
            },
        }
    }

    pub(crate) fn first(db: &SqliteJournal, lane: Lane) -> Result<Option<Event>> {
        let page = db.page(&lane.author, &lane.scope, None, 2)?;
        if page.len() > 1 {
            return Err(io::Error::other("unexpected order history").into());
        }
        Ok(page.into_iter().next())
    }

    fn read_decision(&self, event: &Event, request: [u8; 32]) -> Result<Decision> {
        [Decision::Accept, Decision::Decline]
            .into_iter()
            .find(|decision| validate(event, &self.event(Some((request, *decision)))))
            .ok_or_else(|| io::Error::other("invalid master decision").into())
    }

    fn status(&self) -> Result<&'static str> {
        let Some(request) = Self::first(&self.client_db, self.lane(false))? else {
            return Ok("empty");
        };
        if !validate(&request, &self.event(None)) {
            return Err(io::Error::other("invalid client order").into());
        }
        if let Some(decision) = Self::first(&self.client_db, self.lane(true))? {
            return Ok(self.read_decision(&decision, request.id())?.status());
        }
        Ok("waiting")
    }

    fn master_status(&self) -> Result<&'static str> {
        let Some(request) = Self::first(&self.master_db, self.lane(false))? else {
            return Ok("empty");
        };
        if !validate(&request, &self.event(None)) {
            return Err(io::Error::other("invalid order in master journal").into());
        }
        let Some(event) = Self::first(&self.master_db, self.lane(true))? else {
            return Ok("waiting");
        };
        let decision = self.read_decision(&event, request.id())?;
        let at_client = self.status()?;
        if at_client == decision.status() {
            Ok(at_client)
        } else if at_client == "waiting" || at_client == "empty" {
            Ok(decision.pending_status())
        } else {
            Err(io::Error::other("client and master decisions disagree").into())
        }
    }

    async fn submit(&mut self) -> Result<()> {
        let request = self.event(None);
        ensure_event(&self.client, &mut self.client_db, &request)?;
        exchange(
            &self.client,
            &self.master,
            &self.client_db,
            &mut self.master_db,
            &request,
        )
        .await
    }

    async fn decide(&mut self, decision: Decision) -> Result<()> {
        let request = Self::first(&self.master_db, self.lane(false))?
            .filter(|event| validate(event, &self.event(None)))
            .ok_or_else(|| io::Error::other("no authorized client order to accept"))?;
        let approved = self.event(Some((request.id(), decision)));
        ensure_event(&self.master, &mut self.master_db, &approved)?;
        exchange(
            &self.master,
            &self.client,
            &self.master_db,
            &mut self.client_db,
            &approved,
        )
        .await
    }
}

pub(crate) fn ensure_event(
    device: &DeviceIdentity,
    db: &mut SqliteJournal,
    expected: &EntityEvent,
) -> Result<()> {
    let author = device.public_key();
    let lane = Lane {
        author,
        scope: entity_scope(expected.subject),
    };
    if let Some(old) = OrderLab::first(db, lane)? {
        if validate(&old, expected) {
            return Ok(());
        }
        return Err(io::Error::other("unexpected order content").into());
    }
    let event = device.sign_entity(expected, 0, [0; 32]).map_err(failure)?;
    let mut writes = WritePolicy::default();
    writes.allow(expected.subject, expected.actor, author, expected.kind);
    writes.ingest(db, &event).map_err(failure)?;
    Ok(())
}

fn failure<E: std::fmt::Debug>(error: E) -> io::Error {
    io::Error::other(format!("{error:?}"))
}

async fn exchange(
    from: &DeviceIdentity,
    to: &DeviceIdentity,
    source: &SqliteJournal,
    target: &mut SqliteJournal,
    expected: &EntityEvent,
) -> Result<()> {
    let local = "127.0.0.1:0".parse().unwrap();
    let author = from.public_key();
    let sender_id = iroh::PublicKey::from_bytes(author.as_bytes())?;
    let receiver_id = iroh::PublicKey::from_bytes(to.public_key().as_bytes())?;
    let mut sender = SyncNode::bind(from, local, vec![receiver_id], None).await?;
    let mut receiver = SyncNode::bind(to, local, vec![sender_id], None).await?;
    let lane = Lane {
        author,
        scope: entity_scope(expected.subject),
    };
    let route = EndpointAddr::new(sender.id()).with_ip_addr(
        sender
            .sockets()
            .into_iter()
            .find(|socket| socket.is_ipv4())
            .ok_or_else(|| io::Error::other("no loopback route"))?,
    );
    let mut read = ReadPolicy::default();
    read.allow(receiver.id(), lane);
    let mut write = WritePolicy::default();
    write.allow(expected.subject, expected.actor, author, expected.kind);
    let (served, pulled) = tokio::join!(
        sender.serve_once(source, &read),
        receiver.pull_once(route, target, &write, lane)
    );
    sender.close().await;
    receiver.close().await;
    let count = served.map_err(failure)?;
    let result = pulled.map_err(failure)?;
    if result.more
        || result.committed.len() != count
        || !OrderLab::first(target, lane)?.is_some_and(|event| validate(&event, expected))
    {
        return Err(io::Error::other("order did not replicate").into());
    }
    Ok(())
}

/// Returns the client's persisted state, or the master's for command 5.
/// Both roles are synthetic and local.
pub fn run(root: &Path, command: i32) -> Result<&'static str> {
    let mut lab = OrderLab::open(root)?;
    if command == 0 {
        return lab.status();
    }
    if command == 5 {
        return lab.master_status();
    }
    tokio::runtime::Builder::new_current_thread()
        .enable_all()
        .build()?
        .block_on(async {
            match command {
                1 => lab.submit().await?,
                2 => lab.decide(Decision::Accept).await?,
                6 => lab.decide(Decision::Decline).await?,
                _ => return Err(io::Error::other("unknown test order action").into()),
            }
            lab.status()
        })
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn decline_is_only_visible_after_delivery_and_cannot_be_replaced() {
        let tmp = tempfile::tempdir().unwrap();
        assert!(run(tmp.path(), 6).is_err());
        assert_eq!(run(tmp.path(), 1).unwrap(), "waiting");
        {
            let mut lab = OrderLab::open(tmp.path()).unwrap();
            let incoming = OrderLab::first(&lab.master_db, lab.lane(false))
                .unwrap()
                .unwrap();
            let declined = lab.event(Some((incoming.id(), Decision::Decline)));
            ensure_event(&lab.master, &mut lab.master_db, &declined).unwrap();
        }
        assert_eq!(run(tmp.path(), 5).unwrap(), "master_local_declined");
        assert_eq!(run(tmp.path(), 0).unwrap(), "waiting");
        assert!(run(tmp.path(), 2).is_err());
        assert_eq!(run(tmp.path(), 6).unwrap(), "declined");
        assert_eq!(run(tmp.path(), 6).unwrap(), "declined");
        assert!(run(tmp.path(), 2).is_err());
        assert_eq!(run(tmp.path(), 0).unwrap(), "declined");
        assert_eq!(run(tmp.path(), 5).unwrap(), "declined");
        let lab = OrderLab::open(tmp.path()).unwrap();
        let master = OrderLab::first(&lab.master_db, lab.lane(true))
            .unwrap()
            .unwrap();
        let client = OrderLab::first(&lab.client_db, lab.lane(true))
            .unwrap()
            .unwrap();
        assert_eq!(master.id(), client.id());
    }

    #[test]
    fn separate_nodes_replicate_order_and_acceptance_with_restart_and_no_duplicates() {
        let tmp = tempfile::tempdir().unwrap();
        assert_eq!(run(tmp.path(), 0).unwrap(), "empty");
        assert!(run(tmp.path(), 2).is_err());
        assert_eq!(run(tmp.path(), 5).unwrap(), "empty");
        {
            let mut lab = OrderLab::open(tmp.path()).unwrap();
            let request = lab.event(None);
            ensure_event(&lab.client, &mut lab.client_db, &request).unwrap();
        }
        assert_eq!(run(tmp.path(), 0).unwrap(), "waiting");
        assert_eq!(run(tmp.path(), 5).unwrap(), "empty");
        assert_eq!(run(tmp.path(), 1).unwrap(), "waiting");
        assert_eq!(run(tmp.path(), 1).unwrap(), "waiting");
        assert_eq!(run(tmp.path(), 5).unwrap(), "waiting");
        {
            let mut lab = OrderLab::open(tmp.path()).unwrap();
            let incoming = OrderLab::first(&lab.master_db, lab.lane(false))
                .unwrap()
                .unwrap();
            let accepted = lab.event(Some((incoming.id(), Decision::Accept)));
            ensure_event(&lab.master, &mut lab.master_db, &accepted).unwrap();
        }
        assert_eq!(run(tmp.path(), 5).unwrap(), "master_local_accepted");
        assert!(run(tmp.path(), 6).is_err());
        assert_eq!(run(tmp.path(), 0).unwrap(), "waiting");
        assert_eq!(run(tmp.path(), 2).unwrap(), "accepted");
        assert_eq!(run(tmp.path(), 5).unwrap(), "accepted");
        assert!(run(tmp.path(), 6).is_err());
        assert_eq!(run(tmp.path(), 2).unwrap(), "accepted");
        assert_eq!(run(tmp.path(), 0).unwrap(), "accepted");
        let lab = OrderLab::open(tmp.path()).unwrap();
        assert_ne!(lab.client.public_key(), lab.master.public_key());
        let request = OrderLab::first(&lab.client_db, lab.lane(false))
            .unwrap()
            .unwrap();
        let approval = OrderLab::first(&lab.client_db, lab.lane(true))
            .unwrap()
            .unwrap();
        assert!(!validate(
            &approval,
            &lab.event(Some(([0; 32], Decision::Accept)))
        ));
        assert!(validate(
            &approval,
            &lab.event(Some((request.id(), Decision::Accept)))
        ));
        let other = DeviceIdentity::load_or_create(&tmp.path().join("outsider")).unwrap();
        let outsider = other
            .sign_entity(
                &lab.event(Some((request.id(), Decision::Accept))),
                0,
                [0; 32],
            )
            .unwrap();
        let mut policy = WritePolicy::default();
        policy.allow(
            lab.subject,
            lab.event(Some((request.id(), Decision::Accept))).actor,
            lab.master.public_key(),
            EventKind::Link,
        );
        let mut client = lab.client_db;
        assert!(policy.ingest(&mut client, &outsider).is_err());
    }
}
