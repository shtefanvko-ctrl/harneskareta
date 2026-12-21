use microcore::{
    storage::{Delivery, SqliteJournal, StorageError, MAX_DELIVERY_EVENTS, MAX_PAGE_EVENTS},
    AppendError, Event, Identity,
};
const ZERO: [u8; 32] = [0; 32];
const SCOPE: [u8; 32] = [7; 32];

fn event(author: &Identity, scope: [u8; 32], seq: u64, previous: [u8; 32], value: u8) -> Event {
    Event::new(author, scope, seq, previous, vec![value]).unwrap()
}

#[test]
fn pages_resume_without_crossing_author_or_scope() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("db.sqlite");
    let author = Identity::generate();
    let other = Identity::generate();
    let mut db = SqliteJournal::open(&path).unwrap();
    let mut previous = ZERO;
    for seq in 0..(MAX_PAGE_EVENTS as u64 + 3) {
        let next = event(&author, SCOPE, seq, previous, 1);
        db.append(&next).unwrap();
        previous = next.id();
    }
    db.append(&event(&other, SCOPE, 0, ZERO, 9)).unwrap();
    db.append(&event(&author, [8; 32], 0, ZERO, 9)).unwrap();

    drop(db);
    let db = SqliteJournal::open(&path).unwrap();
    let key = author.public_key();
    let first = db.page(&key, &SCOPE, None, MAX_PAGE_EVENTS).unwrap();
    assert_eq!(first.len(), MAX_PAGE_EVENTS);
    let second = db
        .page(
            &key,
            &SCOPE,
            first.last().map(Event::sequence),
            MAX_PAGE_EVENTS,
        )
        .unwrap();
    assert_eq!(second.len(), 3);
    for (seq, event) in first.iter().chain(&second).enumerate() {
        assert_eq!(event.sequence(), seq as u64);
        assert_eq!(event.author(), key);
        assert_eq!(event.scope(), SCOPE);
        assert_eq!(event.payload(), &[1]);
    }
    assert!(db
        .page(&key, &SCOPE, second.last().map(Event::sequence), 1)
        .unwrap()
        .is_empty());
    assert!(db.page(&key, &SCOPE, Some(u64::MAX), 1).unwrap().is_empty());
    for limit in [0, MAX_PAGE_EVENTS + 1] {
        assert!(matches!(
            db.page(&key, &SCOPE, None, limit),
            Err(StorageError::InvalidLimit)
        ));
    }
}

#[test]
fn delivery_distinguishes_duplicate_fork_and_missing_with_atomic_rollback() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("db.sqlite");
    let author = Identity::generate();
    let first = event(&author, SCOPE, 0, ZERO, 1);
    let next = event(&author, SCOPE, 1, first.id(), 2);
    let fork = event(&author, SCOPE, 0, ZERO, 3);

    let mut db = SqliteJournal::open(&path).unwrap();
    assert_eq!(
        db.append_delivered(&[first.clone(), first.clone()])
            .unwrap(),
        [Delivery::Inserted, Delivery::AlreadyStored]
    );
    assert!(matches!(
        db.append_delivered(&[next.clone(), fork.clone()]),
        Err(StorageError::Fork { sequence: 0, stored, received }) if stored == first.id() && received == fork.id()
    ));
    assert_eq!(
        db.head(&author.public_key(), &SCOPE).unwrap(),
        Some((0, first.id()))
    );
    let gap = event(&author, SCOPE, 3, next.id(), 4);
    assert!(matches!(
        db.append_delivered(&[gap]),
        Err(StorageError::Rejected(AppendError::InvalidSequence))
    ));
    assert!(matches!(
        db.append_delivered(&vec![first.clone(); MAX_DELIVERY_EVENTS + 1]),
        Err(StorageError::InvalidLimit)
    ));

    drop(db);
    let mut db = SqliteJournal::open(&path).unwrap();
    assert_eq!(
        db.append_delivered(&[first, next]).unwrap(),
        [Delivery::AlreadyStored, Delivery::Inserted]
    );
    assert_eq!(db.replay().unwrap().len(), 2);
}
