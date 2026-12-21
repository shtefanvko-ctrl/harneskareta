use microcore::{
    storage::{SqliteJournal, StorageError},
    AppendError, Event, Identity,
};
use rusqlite::Connection;
use std::{env, process::Command};

const SCOPE: [u8; 32] = [1; 32];
const ZERO: [u8; 32] = [0; 32];

fn event(author: &Identity, sequence: u64, previous: [u8; 32], payload: u8) -> Event {
    Event::new(author, SCOPE, sequence, previous, vec![payload]).unwrap()
}

#[test]
fn persist_then_reopen_in_another_process() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("journal.sqlite");
    let status = Command::new(env::current_exe().unwrap())
        .args(["--exact", "restart_worker"])
        .env("MICROCORE_TEST_JOURNAL_PATH", &path)
        .status()
        .unwrap();
    assert!(status.success());
    assert!(path.is_file());

    let mut store = SqliteJournal::open(&path).unwrap();
    let events = store.replay().unwrap();
    assert_eq!(events.len(), 2);
    let first = &events[0];
    let second = &events[1];
    assert!(first.verify());
    assert!(second.verify());
    assert_eq!(first.author(), second.author());
    assert_eq!(second.scope(), SCOPE);
    assert_eq!(second.sequence(), 1);
    assert_eq!(second.previous(), first.id());
    assert_eq!(second.payload(), &[42]);
    assert_eq!(
        store.head(&second.author(), &SCOPE).unwrap(),
        Some((1, second.id()))
    );
    assert!(matches!(
        store.append(second),
        Err(StorageError::Rejected(AppendError::Duplicate))
    ));

    let fresh_author = Identity::generate();
    let third = event(&fresh_author, 0, ZERO, 43);
    store.append(&third).unwrap();
    drop(store);
    let mut reopened = SqliteJournal::open(&path).unwrap();
    assert_eq!(reopened.replay().unwrap()[2].id(), third.id());
}

#[test]
fn continues_existing_stream_after_reopen() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("journal.sqlite");
    let author = Identity::generate();
    let first = event(&author, 0, ZERO, 1);
    SqliteJournal::open(&path).unwrap().append(&first).unwrap();
    let mut reopened = SqliteJournal::open(&path).unwrap();
    let (sequence, previous) = reopened
        .head(&author.public_key(), &SCOPE)
        .unwrap()
        .unwrap();
    let next = event(&author, sequence + 1, previous, 2);
    reopened.append(&next).unwrap();
    assert_eq!(reopened.replay().unwrap()[1].id(), next.id());
}

#[test]
fn restart_worker() {
    let Some(path) = env::var_os("MICROCORE_TEST_JOURNAL_PATH") else {
        return;
    };
    let author = Identity::generate();
    let first = event(&author, 0, ZERO, 41);
    let second = event(&author, 1, first.id(), 42);
    SqliteJournal::open(path)
        .unwrap()
        .append_batch(&[first, second])
        .unwrap();
}

#[test]
fn atomic_batch_and_stream_isolation() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("journal.sqlite");
    let mut store = SqliteJournal::open(&path).unwrap();
    let author = Identity::generate();
    let first = event(&author, 0, ZERO, 1);
    let bad = event(&author, 1, ZERO, 2);
    assert!(matches!(
        store.append_batch(&[first.clone(), bad]),
        Err(StorageError::Rejected(AppendError::InvalidPrevious))
    ));
    assert!(SqliteJournal::open(&path)
        .unwrap()
        .replay()
        .unwrap()
        .is_empty());

    let mut other_handle = SqliteJournal::open(&path).unwrap();
    store.append(&first).unwrap();
    let next = event(&author, 1, first.id(), 3);
    other_handle.append(&next).unwrap();
    assert!(matches!(
        store.append(&next),
        Err(StorageError::Rejected(AppendError::Duplicate))
    ));
    let fork = event(&author, 1, first.id(), 4);
    assert!(matches!(
        store.append(&fork),
        Err(StorageError::Fork { sequence: 1, stored, received }) if stored == next.id() && received == fork.id()
    ));

    let other_author = Identity::generate();
    let separate_author = event(&other_author, 0, ZERO, 5);
    let separate_scope = Event::new(&author, [9; 32], 0, ZERO, vec![6]).unwrap();
    store
        .append_batch(&[separate_author, separate_scope])
        .unwrap();
    assert_eq!(other_handle.replay().unwrap().len(), 4);
}

#[test]
fn refuses_changed_signed_payload_and_bad_file() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("journal.sqlite");
    let first = event(&Identity::generate(), 0, ZERO, 1);
    SqliteJournal::open(&path).unwrap().append(&first).unwrap();
    let conn = Connection::open(&path).unwrap();
    conn.execute("UPDATE events SET payload = X'02'", [])
        .unwrap();
    drop(conn);
    assert!(matches!(
        SqliteJournal::open(&path),
        Err(StorageError::Corrupt(_))
    ));

    let broken = dir.path().join("broken.sqlite");
    std::fs::write(&broken, b"not a SQLite file").unwrap();
    assert!(SqliteJournal::open(&broken).is_err());
}

#[test]
fn refuses_unknown_schema() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("future.sqlite");
    let conn = Connection::open(&path).unwrap();
    conn.pragma_update(None, "user_version", 99).unwrap();
    drop(conn);
    assert!(matches!(
        SqliteJournal::open(path),
        Err(StorageError::UnsupportedSchema(99))
    ));
}
