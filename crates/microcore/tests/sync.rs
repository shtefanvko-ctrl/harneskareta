#![cfg(target_os = "linux")]

use iroh::{EndpointAddr, EndpointId};
use microcore::{
    device::DeviceIdentity,
    model::{EntityId, EntityRef, NamespaceId, SchemaVersion},
    protocol::{entity_scope, EntityEvent, EventKind, WritePolicy},
    storage::{Delivery, SqliteJournal},
    sync::{Lane, ReadPolicy, SyncError, SyncNode, PAGE_EVENTS},
};
use std::path::Path;

fn event(value: u8) -> EntityEvent {
    EntityEvent {
        actor: EntityId::from_bytes([1; 32]).unwrap(),
        subject: EntityRef {
            namespace: NamespaceId::from_bytes([2; 32]).unwrap(),
            entity: EntityId::from_bytes([3; 32]).unwrap(),
        },
        schema: SchemaVersion::new(1).unwrap(),
        kind: EventKind::Change,
        causes: vec![],
        body: vec![value; 8192],
    }
}

struct Fixture {
    temp: tempfile::TempDir,
    a: DeviceIdentity,
    b: DeviceIdentity,
    lane: Lane,
    writes: WritePolicy,
}

impl Fixture {
    fn new() -> Self {
        let temp = tempfile::tempdir().unwrap();
        let a = DeviceIdentity::load_or_create(temp.path().join("a")).unwrap();
        let b = DeviceIdentity::load_or_create(temp.path().join("b")).unwrap();
        let e = event(0);
        let lane = Lane {
            author: a.public_key(),
            scope: entity_scope(e.subject),
        };
        let mut writes = WritePolicy::default();
        writes.allow(e.subject, e.actor, a.public_key(), e.kind);
        Self {
            temp,
            a,
            b,
            lane,
            writes,
        }
    }

    fn open(&self, name: &str) -> SqliteJournal {
        SqliteJournal::open(self.temp.path().join(Path::new(name))).unwrap()
    }

    async fn nodes(&self) -> (SyncNode, SyncNode, EndpointAddr) {
        let a_id = EndpointId::from_bytes(self.a.public_key().as_bytes()).unwrap();
        let b_id = EndpointId::from_bytes(self.b.public_key().as_bytes()).unwrap();
        let bind = "127.0.0.1:0".parse().unwrap();
        let server = SyncNode::bind(&self.a, bind, vec![b_id], None)
            .await
            .unwrap();
        let client = SyncNode::bind(&self.b, bind, vec![a_id], None)
            .await
            .unwrap();
        let route = EndpointAddr::new(server.id()).with_ip_addr(server.sockets()[0]);
        (server, client, route)
    }

    fn append(&self, db: &mut SqliteJournal, value: u8) {
        let (seq, previous) = db
            .head(&self.lane.author, &self.lane.scope)
            .unwrap()
            .map_or((0, [0; 32]), |(seq, id)| (seq + 1, id));
        let e = self.a.sign_entity(&event(value), seq, previous).unwrap();
        self.writes.ingest(db, &e).unwrap();
    }
}

#[tokio::test]
async fn bounded_delivery_restarts_and_catches_up_without_duplicates() {
    let f = Fixture::new();
    let mut source = f.open("a.sqlite");
    let mut dest = f.open("b.sqlite");
    for i in 0..PAGE_EVENTS + 1 {
        f.append(&mut source, i as u8);
    }
    let (mut server, mut client, route) = f.nodes().await;
    let mut reads = ReadPolicy::default();
    reads.allow(client.id(), f.lane);
    let (sent, pulled) = tokio::join!(
        server.serve_once(&source, &reads),
        client.pull_once(route, &mut dest, &f.writes, f.lane),
    );
    assert_eq!(sent.unwrap(), PAGE_EVENTS);
    let report = pulled.unwrap();
    assert!(report.more);
    assert_eq!(report.committed, vec![Delivery::Inserted; PAGE_EVENTS]);
    client.close().await;
    server.close().await;
    drop(dest);

    f.append(&mut source, 99);
    let mut dest = f.open("b.sqlite");
    let (mut server, mut client, route) = f.nodes().await;
    for expected in [2, 0] {
        let (sent, pulled) = tokio::join!(
            server.serve_once(&source, &reads),
            client.pull_once(route.clone(), &mut dest, &f.writes, f.lane),
        );
        assert_eq!(sent.unwrap(), expected);
        let report = pulled.unwrap();
        assert!(!report.more);
        assert_eq!(report.committed, vec![Delivery::Inserted; expected]);
    }
    let ids = |db: &mut SqliteJournal| {
        db.replay()
            .unwrap()
            .iter()
            .map(|e| e.id())
            .collect::<Vec<_>>()
    };
    assert_eq!(ids(&mut dest), ids(&mut source));
    client.close().await;
    server.close().await;
}

#[tokio::test]
async fn unauthorized_read_or_write_and_a_conflicting_head_do_not_commit() {
    let f = Fixture::new();
    let mut source = f.open("a.sqlite");
    let mut dest = f.open("b.sqlite");
    f.append(&mut source, 1);
    let (mut server, mut client, route) = f.nodes().await;
    let mut grants = ReadPolicy::default();
    let no_writes = WritePolicy::default();

    let (served, pulled) = tokio::join!(
        server.serve_once(&source, &grants),
        client.pull_once(route.clone(), &mut dest, &f.writes, f.lane),
    );
    assert!(matches!(served, Err(SyncError::Forbidden)));
    assert!(matches!(pulled, Err(SyncError::Forbidden)));
    grants.allow(client.id(), f.lane);
    let (served, pulled) = tokio::join!(
        server.serve_once(&source, &grants),
        client.pull_once(route.clone(), &mut dest, &no_writes, f.lane),
    );
    assert!(served.is_err()); // The sender never receives a successful commit ACK.
    assert!(matches!(pulled, Err(SyncError::Ingest(_))));
    assert!(dest.replay().unwrap().is_empty());

    f.append(&mut dest, 2);
    let original = dest.head(&f.lane.author, &f.lane.scope).unwrap();
    let (served, pulled) = tokio::join!(
        server.serve_once(&source, &grants),
        client.pull_once(route, &mut dest, &f.writes, f.lane),
    );
    assert!(matches!(served, Err(SyncError::Diverged)));
    assert!(matches!(pulled, Err(SyncError::Diverged)));
    assert_eq!(dest.head(&f.lane.author, &f.lane.scope).unwrap(), original);
    client.close().await;
    server.close().await;
}
