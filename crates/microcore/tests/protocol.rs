use microcore::{
    model::{EntityId, EntityRef, NamespaceId, SchemaVersion},
    protocol::{
        entity_scope, EntityEvent, EventError, EventKind, IngestError, WritePolicy, MAX_CAUSES,
    },
    storage::SqliteJournal,
    Event, Identity, MAX_PAYLOAD,
};

fn data() -> EntityEvent {
    EntityEvent {
        actor: EntityId::from_bytes([1; 32]).unwrap(),
        subject: EntityRef {
            namespace: NamespaceId::from_bytes([2; 32]).unwrap(),
            entity: EntityId::from_bytes([3; 32]).unwrap(),
        },
        schema: SchemaVersion::new(7).unwrap(),
        kind: EventKind::Change,
        causes: vec![],
        body: b"test".to_vec(),
    }
}

#[test]
fn two_author_lanes_and_legacy_event_survive_sqlite_reopen() {
    let tmp = tempfile::tempdir().unwrap();
    let path = tmp.path().join("events.sqlite");
    let a = Identity::generate();
    let b = Identity::generate();
    let first = data();
    let s = first.subject;
    let first_event = first.sign(&a, 0, [0; 32]).unwrap();
    let second = EntityEvent {
        actor: EntityId::from_bytes([4; 32]).unwrap(),
        causes: vec![first_event.id()],
        kind: EventKind::Link,
        ..first.clone()
    };
    let second_event = second.sign(&b, 0, [0; 32]).unwrap();
    assert_eq!(first_event.scope(), second_event.scope());
    let legacy = Event::new(&a, [8; 32], 0, [0; 32], b"old payload".to_vec()).unwrap();

    let mut policy = WritePolicy::default();
    policy.allow(s, first.actor, a.public_key(), first.kind);
    policy.allow(s, second.actor, b.public_key(), second.kind);

    let mut db = SqliteJournal::open(&path).unwrap();
    db.append(&legacy).unwrap();
    policy.ingest(&mut db, &first_event).unwrap();
    policy.ingest(&mut db, &second_event).unwrap();
    drop(db);

    let mut db = SqliteJournal::open(&path).unwrap();
    let restored = db.replay().unwrap();
    assert_eq!(
        restored.iter().map(Event::id).collect::<Vec<_>>(),
        vec![legacy.id(), first_event.id(), second_event.id()]
    );
    assert!(restored.iter().all(Event::verify));
    assert_eq!(policy.check(&restored[0]), Err(EventError::Malformed));
    assert_eq!(policy.check(&restored[1]), Ok(first));
    assert_eq!(policy.check(&restored[2]), Ok(second));
}

#[test]
fn signature_alone_does_not_grant_rights_or_permit_scope_or_actor_substitution() {
    let tmp = tempfile::tempdir().unwrap();
    let mut db = SqliteJournal::open(tmp.path().join("events.sqlite")).unwrap();
    let author = Identity::generate();
    let outsider = Identity::generate();
    let data = data();
    let mut policy = WritePolicy::default();
    let event = data.sign(&author, 0, [0; 32]).unwrap();
    assert!(event.verify());
    assert!(matches!(
        policy.ingest(&mut db, &event),
        Err(IngestError::Event(EventError::Forbidden))
    ));
    policy.allow(data.subject, data.actor, author.public_key(), data.kind);
    assert_eq!(policy.check(&event), Ok(data.clone()));
    let wrong_data = [
        EntityEvent {
            actor: EntityId::from_bytes([10; 32]).unwrap(),
            ..data.clone()
        },
        EntityEvent {
            subject: EntityRef {
                namespace: NamespaceId::from_bytes([10; 32]).unwrap(),
                ..data.subject
            },
            ..data.clone()
        },
        EntityEvent {
            subject: EntityRef {
                entity: EntityId::from_bytes([10; 32]).unwrap(),
                ..data.subject
            },
            ..data.clone()
        },
        EntityEvent {
            kind: EventKind::Link,
            ..data.clone()
        },
    ];
    for denied in wrong_data {
        assert_eq!(
            policy.check(&denied.sign(&author, 0, [0; 32]).unwrap()),
            Err(EventError::Forbidden)
        );
    }
    assert_eq!(
        policy.check(&data.sign(&outsider, 0, [0; 32]).unwrap()),
        Err(EventError::Forbidden)
    );
    let substituted = Event::new(&author, [0; 32], 0, [0; 32], event.payload().to_vec()).unwrap();
    assert_eq!(policy.check(&substituted), Err(EventError::ScopeMismatch));
    policy.ingest(&mut db, &event).unwrap();
    policy.revoke(data.subject, data.actor, author.public_key(), data.kind);
    let later = data.sign(&author, 1, event.id()).unwrap();
    assert!(matches!(
        policy.ingest(&mut db, &later),
        Err(IngestError::Event(EventError::Forbidden))
    ));
    assert_eq!(db.replay().unwrap().len(), 1);
}

#[test]
fn malformed_signed_payloads_are_rejected_without_legacy_fallback() {
    let author = Identity::generate();
    let data = data();
    let mut policy = WritePolicy::default();
    policy.allow(data.subject, data.actor, author.public_key(), data.kind);
    let event = data.sign(&author, 0, [0; 32]).unwrap();
    let encode =
        |bytes| Event::new(&author, entity_scope(data.subject), 0, [0; 32], bytes).unwrap();
    for i in 0..event.payload().len() {
        assert_eq!(
            policy.check(&encode(event.payload()[..i].to_vec())),
            Err(EventError::Malformed)
        );
    }
    let mut trailing = event.payload().to_vec();
    trailing.push(0);
    assert_eq!(policy.check(&encode(trailing)), Err(EventError::Malformed));
    let mut version = event.payload().to_vec();
    version[4] = 9;
    assert_eq!(
        policy.check(&encode(version)),
        Err(EventError::UnsupportedVersion)
    );
    let mut kind = event.payload().to_vec();
    kind[5] = 9;
    assert_eq!(
        policy.check(&encode(kind)),
        Err(EventError::UnsupportedKind)
    );
    let oversized = EntityEvent {
        body: vec![0; MAX_PAYLOAD],
        ..data.clone()
    };
    assert!(matches!(
        oversized.sign(&author, 0, [0; 32]),
        Err(EventError::TooLarge)
    ));
    let oversized = EntityEvent {
        causes: vec![[1; 32]; MAX_CAUSES + 1],
        ..data
    };
    assert!(matches!(
        oversized.sign(&author, 0, [0; 32]),
        Err(EventError::TooLarge)
    ));
}

#[test]
fn denied_member_aborts_entire_delivery_before_storage() {
    use microcore::storage::Delivery;
    let tmp = tempfile::tempdir().unwrap();
    let mut db = SqliteJournal::open(tmp.path().join("events.sqlite")).unwrap();
    let allowed = Identity::generate();
    let denied = Identity::generate();
    let data = data();
    let yes = data.sign(&allowed, 0, [0; 32]).unwrap();
    let no = data.sign(&denied, 0, [0; 32]).unwrap();
    let mut policy = WritePolicy::default();
    policy.allow(data.subject, data.actor, allowed.public_key(), data.kind);
    assert!(matches!(
        policy.ingest_batch(&mut db, &[yes.clone(), no]),
        Err(IngestError::Event(EventError::Forbidden))
    ));
    assert!(db.replay().unwrap().is_empty());
    assert_eq!(
        policy.ingest_batch(&mut db, &[yes.clone(), yes]).unwrap(),
        [Delivery::Inserted, Delivery::AlreadyStored]
    );
}
