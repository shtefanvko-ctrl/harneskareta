//! Durable, node-local signed event journal.
use crate::{AppendError, Event, MAX_PAYLOAD};
use ed25519_dalek::{Signature, VerifyingKey};
use rusqlite::{params, Connection, OpenFlags, OptionalExtension, Row, TransactionBehavior};
use std::{error::Error, fmt, path::Path, time::Duration};

pub const MAX_PAGE_EVENTS: usize = 64;
pub const MAX_DELIVERY_EVENTS: usize = 64;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Delivery {
    Inserted,
    AlreadyStored,
}

// Bounded lab audit only. Both checkpoints must come from independent trusted
// state, never from the SQLite snapshot itself. No key rotation or storage of
// the trusted checkpoint is established by this read-only API.
pub const MAX_AUTHORITY_LAB_EVENTS: usize = 256;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct AuthorityLabCheckpoint {
    pub count: usize,
    pub event_id: [u8; 32],
}

impl AuthorityLabCheckpoint {
    pub const EMPTY: Self = Self { count: 0, event_id: [0; 32] };

    fn valid(self) -> bool {
        self.count <= MAX_AUTHORITY_LAB_EVENTS
            && ((self.count == 0) == (self.event_id == [0; 32]))
    }
}

const SCHEMA_VERSION: i64 = 1;
const SCHEMA: &str = "
CREATE TABLE events (
    position INTEGER PRIMARY KEY CHECK(position > 0),
    id       BLOB NOT NULL UNIQUE CHECK(length(id) = 32),
    author   BLOB NOT NULL CHECK(length(author) = 32),
    scope    BLOB NOT NULL CHECK(length(scope) = 32),
    sequence BLOB NOT NULL CHECK(length(sequence) = 8),
    previous BLOB NOT NULL CHECK(length(previous) = 32),
    payload  BLOB NOT NULL CHECK(length(payload) <= 65536),
    signature BLOB NOT NULL CHECK(length(signature) = 64),
    UNIQUE(author, scope, sequence)
) STRICT;";

#[derive(Debug)]
pub enum StorageError {
    Database(rusqlite::Error),
    Rejected(AppendError),
    Corrupt(String),
    UnsupportedSchema(i64),
    InvalidLimit,
    Fork {
        sequence: u64,
        stored: [u8; 32],
        received: [u8; 32],
    },
}

impl fmt::Display for StorageError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            Self::Database(err) => write!(f, "SQLite: {err}"),
            Self::Rejected(err) => write!(f, "event rejected: {err:?}"),
            Self::Corrupt(reason) => write!(f, "journal integrity failure: {reason}"),
            Self::InvalidLimit => write!(f, "invalid journal page or delivery size"),
            Self::Fork { sequence, .. } => write!(f, "conflicting event at sequence {sequence}"),
            Self::UnsupportedSchema(version) => write!(f, "unsupported journal schema: {version}"),
        }
    }
}

impl Error for StorageError {
    fn source(&self) -> Option<&(dyn Error + 'static)> {
        match self {
            Self::Database(err) => Some(err),
            _ => None,
        }
    }
}

impl From<rusqlite::Error> for StorageError {
    fn from(value: rusqlite::Error) -> Self {
        Self::Database(value)
    }
}

pub struct SqliteJournal {
    conn: Connection,
}

type Head = (u64, [u8; 32]);
type StoredHead = (Vec<u8>, Vec<u8>);

fn fixed<const N: usize>(bytes: Vec<u8>, field: &str) -> Result<[u8; N], StorageError> {
    bytes
        .try_into()
        .map_err(|_| StorageError::Corrupt(format!("invalid {field} length")))
}

fn decode(row: &Row<'_>) -> Result<([u8; 32], Event), StorageError> {
    let author = VerifyingKey::from_bytes(&fixed(row.get(1)?, "author")?)
        .map_err(|_| StorageError::Corrupt("invalid author".into()))?;
    let payload: Vec<u8> = row.get(5)?;
    if payload.len() > MAX_PAYLOAD {
        return Err(StorageError::Corrupt("oversize payload".into()));
    }
    Ok((
        fixed(row.get(0)?, "event id")?,
        Event {
            author,
            scope: fixed(row.get(2)?, "scope")?,
            sequence: u64::from_be_bytes(fixed(row.get(3)?, "sequence")?),
            previous: fixed(row.get(4)?, "previous")?,
            payload,
            signature: Signature::from_bytes(&fixed(row.get(6)?, "signature")?),
        },
    ))
}

impl SqliteJournal {
    /// Open an existing journal or create a new one; refuse to start on corrupt data.
    pub fn open(path: impl AsRef<Path>) -> Result<Self, StorageError> {
        let mut conn = Connection::open(path)?;
        conn.busy_timeout(Duration::from_secs(5))?;
        conn.pragma_update(None, "synchronous", "FULL")?;
        let tx = conn.transaction_with_behavior(TransactionBehavior::Immediate)?;
        let version: i64 = tx.pragma_query_value(None, "user_version", |row| row.get(0))?;
        match version {
            0 => {
                tx.execute_batch(SCHEMA)?;
                tx.pragma_update(None, "user_version", SCHEMA_VERSION)?;
            }
            SCHEMA_VERSION => {}
            other => return Err(StorageError::UnsupportedSchema(other)),
        }
        Self::validate(&tx)?;
        tx.commit()?;
        Ok(Self { conn })
    }

    /// Only for bounded indexed reads which validate the returned events.
    /// Does not initialize, migrate, or replay the journal.
    pub(crate) fn open_read_only(path: &Path) -> Result<Self, StorageError> {
        let conn = Connection::open_with_flags(path, OpenFlags::SQLITE_OPEN_READ_ONLY)?;
        conn.busy_timeout(Duration::from_millis(250))?;
        let version = conn.pragma_query_value(None, "user_version", |row| row.get::<_, i64>(0))?;
        if version != SCHEMA_VERSION {
            return Err(StorageError::UnsupportedSchema(version));
        }
        Ok(Self { conn })
    }

    /// Local, lab-only metadata. A receipt is derived from a scoped
    /// authenticated exchange; it is not itself a remotely signed event.
    pub(crate) fn save_lab_delivery(&mut self, id: &[u8; 32]) -> Result<(), StorageError> {
        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        tx.execute_batch(
            "CREATE TABLE IF NOT EXISTS lab_delivery (
                 id BLOB PRIMARY KEY CHECK(length(id) = 32) REFERENCES events(id)
             ) STRICT;",
        )?;
        let changed = tx.execute(
            "INSERT OR IGNORE INTO lab_delivery(id) SELECT id FROM events WHERE id = ?1",
            [id.as_slice()],
        )?;
        if changed == 0 && !Self::has_lab_delivery(&tx, id)? {
            return Err(StorageError::Corrupt(
                "delivery without a local event".into(),
            ));
        }
        tx.commit()?;
        Ok(())
    }

    pub(crate) fn lab_delivery(&self, id: &[u8; 32]) -> Result<bool, StorageError> {
        Self::lab_delivery_in(&self.conn, id)
    }

    fn has_lab_delivery(conn: &Connection, id: &[u8; 32]) -> Result<bool, StorageError> {
        Ok(conn.query_row(
            "SELECT EXISTS(SELECT 1 FROM lab_delivery WHERE id = ?1)",
            [id.as_slice()],
            |row| row.get(0),
        )?)
    }

    pub(crate) fn append_prepared(&mut self, event: &Event) -> Result<(), StorageError> {
        self.write(std::slice::from_ref(event), false, true)
            .map(|_| ())
    }

    pub(crate) fn lab_prepared(&self, id: &[u8; 32]) -> Result<bool, StorageError> {
        Ok(self.has_prepared_table()?
            && self.conn.query_row(
                "SELECT EXISTS(SELECT 1 FROM lab_prepared WHERE id = ?1)",
                [id.as_slice()],
                |row| row.get(0),
            )?)
    }

    /// Claim the existing request before attempting any network transfer.
    /// A stale Android send must not recreate a discarded event.
    pub(crate) fn claim_lab_send(
        &mut self,
        id: &[u8; 32],
        attempted_at_ms: Option<i64>,
    ) -> Result<bool, StorageError> {
        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        let exists: bool = tx.query_row(
            "SELECT EXISTS(SELECT 1 FROM events WHERE id = ?1)",
            [id.as_slice()],
            |row| row.get(0),
        )?;
        if exists && Self::has_prepared_table_in(&tx)? {
            tx.execute("DELETE FROM lab_prepared WHERE id = ?1", [id.as_slice()])?;
        }
        if exists {
            tx.execute_batch(
                "CREATE TABLE IF NOT EXISTS lab_send_attempt (
                    id BLOB PRIMARY KEY CHECK(length(id) = 32) REFERENCES events(id),
                    attempted_at_ms INTEGER CHECK(attempted_at_ms > 0)
                 ) STRICT;",
            )?;
            tx.execute(
                "INSERT INTO lab_send_attempt(id, attempted_at_ms) VALUES (?1, ?2)
                 ON CONFLICT(id) DO UPDATE SET attempted_at_ms = excluded.attempted_at_ms",
                params![id.as_slice(), attempted_at_ms],
            )?;
        }
        tx.commit()?;
        Ok(exists)
    }

    pub(crate) fn lab_attempt_ms(&self, id: &[u8; 32]) -> Result<Option<i64>, StorageError> {
        let exists: bool = self.conn.query_row(
            "SELECT EXISTS(SELECT 1 FROM sqlite_schema WHERE type = 'table' AND name = 'lab_send_attempt')",
            [], |row| row.get(0),
        )?;
        if !exists {
            return Ok(None);
        }
        Ok(self
            .conn
            .query_row(
                "SELECT attempted_at_ms FROM lab_send_attempt WHERE id = ?1",
                [id.as_slice()],
                |row| row.get::<_, Option<i64>>(0),
            )
            .optional()?
            .flatten())
    }

    /// Delete only the unshared initial event of this dedicated lab scope.
    /// The immediate write lock serializes this decision with claim_lab_send.
    pub(crate) fn discard_lab_prepared(&mut self, event: &Event) -> Result<bool, StorageError> {
        let id = event.id();
        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        if event.sequence != 0
            || !Self::has_prepared_table_in(&tx)?
            || Self::lab_delivery_in(&tx, &id)?
        {
            return Ok(false);
        }
        let discardable: bool = tx.query_row(
            "SELECT EXISTS(
                 SELECT 1 FROM events e JOIN lab_prepared p ON p.id = e.id
                 WHERE e.id = ?1 AND e.scope = ?2
                   AND NOT EXISTS(SELECT 1 FROM events x WHERE x.scope = e.scope AND x.id <> e.id)
             )",
            params![id.as_slice(), event.scope.as_slice()],
            |row| row.get(0),
        )?;
        if !discardable {
            return Ok(false);
        }
        tx.execute("DELETE FROM lab_prepared WHERE id = ?1", [id.as_slice()])?;
        tx.execute("DELETE FROM events WHERE id = ?1", [id.as_slice()])?;
        tx.commit()?;
        Ok(true)
    }

    fn has_prepared_table(&self) -> Result<bool, StorageError> {
        Self::has_prepared_table_in(&self.conn)
    }

    fn has_prepared_table_in(conn: &Connection) -> Result<bool, StorageError> {
        Ok(conn.query_row(
            "SELECT EXISTS(SELECT 1 FROM sqlite_schema WHERE type = 'table' AND name = 'lab_prepared')",
            [],
            |row| row.get(0),
        )?)
    }

    fn lab_delivery_in(conn: &Connection, id: &[u8; 32]) -> Result<bool, StorageError> {
        let exists: bool = conn.query_row(
            "SELECT EXISTS(SELECT 1 FROM sqlite_schema WHERE type = 'table' AND name = 'lab_delivery')",
            [],
            |row| row.get(0),
        )?;
        Ok(exists && Self::has_lab_delivery(conn, id)?)
    }

    /// Validate and restore events in original insertion order.
    /// No partial result is returned if SQLite or a signed stream fails verification.
    pub fn replay(&mut self) -> Result<Vec<Event>, StorageError> {
        let tx = self.conn.transaction()?;
        Self::validate(&tx)?;
        let events = {
            let mut stmt = tx.prepare(
                "SELECT id, author, scope, sequence, previous, payload, signature
                 FROM events ORDER BY position",
            )?;
            let mut rows = stmt.query([])?;
            let mut events = Vec::new();
            while let Some(row) = rows.next()? {
                events.push(decode(row)?.1);
            }
            events
        };
        tx.commit()?;
        Ok(events)
    }

    fn validate(conn: &Connection) -> Result<(), StorageError> {
        let check: String = conn.query_row("PRAGMA integrity_check", [], |row| row.get(0))?;
        if check != "ok" {
            return Err(StorageError::Corrupt(check));
        }
        // Reuse the unique lane index to check one stream at a time. Retain
        // only the current event and one predecessor, not a set of all IDs.
        let mut stmt = conn.prepare(
            "SELECT id, author, scope, sequence, previous, payload, signature, position
             FROM events ORDER BY author, scope, sequence",
        )?;
        let mut rows = stmt.query([])?;
        let mut previous: Option<(VerifyingKey, [u8; 32], i64, Head)> = None;
        while let Some(row) = rows.next()? {
            let (id, event) = Self::checked(row)?;
            let position: i64 = row.get(7)?;
            let head = match previous {
                Some((author, scope, old_position, head))
                    if author == event.author && scope == event.scope =>
                {
                    if position <= old_position {
                        return Err(StorageError::Corrupt("reordered stream".into()));
                    }
                    Some(head)
                }
                _ => None,
            };
            crate::validate_successor(head, &event)
                .map_err(|err| StorageError::Corrupt(format!("invalid signed stream: {err:?}")))?;
            previous = Some((event.author, event.scope, position, (event.sequence, id)));
        }
        Ok(())
    }

    fn checked(row: &Row<'_>) -> Result<([u8; 32], Event), StorageError> {
        let (id, event) = decode(row)?;
        if !event.verify() || event.id() != id {
            return Err(StorageError::Corrupt(
                "stored signature or ID does not match".into(),
            ));
        }
        Ok((id, event))
    }

    /// One indexed page of a specific lane, starting strictly after `after`.
    /// Continue with the last event's sequence until an empty page. This is
    /// a storage operation; the caller must check the recipient's read rights.
    pub fn page(
        &self,
        author: &VerifyingKey,
        scope: &[u8; 32],
        after: Option<u64>,
        limit: usize,
    ) -> Result<Vec<Event>, StorageError> {
        if !(1..=MAX_PAGE_EVENTS).contains(&limit) {
            return Err(StorageError::InvalidLimit);
        }
        let start = match after {
            None => 0,
            Some(n) => match n.checked_add(1) {
                Some(n) => n,
                None => return Ok(Vec::new()),
            },
        };
        let mut stmt = self.conn.prepare(
            "SELECT id, author, scope, sequence, previous, payload, signature
             FROM events WHERE author = ?1 AND scope = ?2 AND sequence >= ?3
             ORDER BY sequence LIMIT ?4",
        )?;
        let mut rows = stmt.query(params![
            author.as_bytes().as_slice(),
            scope.as_slice(),
            start.to_be_bytes().as_slice(),
            limit as u32
        ])?;
        let mut events = Vec::with_capacity(limit);
        while let Some(row) = rows.next()? {
            events.push(Self::checked(row)?.1);
        }
        Ok(events)
    }

    /// Return the latest committed position of one author's stream.
    pub fn head(
        &self,
        author: &VerifyingKey,
        scope: &[u8; 32],
    ) -> Result<Option<Head>, StorageError> {
        Self::query_head(&self.conn, author, scope)
    }

    fn query_head(
        conn: &Connection,
        author: &VerifyingKey,
        scope: &[u8; 32],
    ) -> Result<Option<Head>, StorageError> {
        // Fixed-width big-endian blobs sort by full unsigned sequence value.
        let row: Option<StoredHead> = conn
            .query_row(
                "SELECT sequence, id FROM events WHERE author = ?1 AND scope = ?2
             ORDER BY sequence DESC LIMIT 1",
                params![author.as_bytes().as_slice(), scope.as_slice()],
                |row| Ok((row.get(0)?, row.get(1)?)),
            )
            .optional()?;
        row.map(|(seq, id)| {
            Ok((
                u64::from_be_bytes(fixed(seq, "sequence")?),
                fixed(id, "event id")?,
            ))
        })
        .transpose()
    }

    /// Read one fixed authority lane and verify the exact old and new external
    /// checkpoints in a single SQLite read snapshot. Returns canonical events,
    /// not a business authorization or review rating. A caller must establish
    /// the trusted authority device/actor/subject and both pins independently;
    /// validate business payloads and store verified progress atomically.
    /// This bounded lab path is not a replacement for incremental production
    /// replay, key rotation, or a trusted rollback-resistant pin store.
    pub fn verify_authority_lab_extension(
        &mut self,
        author: &VerifyingKey,
        subject: crate::model::EntityRef,
        actor: crate::model::EntityId,
        old: AuthorityLabCheckpoint,
        new: AuthorityLabCheckpoint,
    ) -> Result<Vec<Event>, StorageError> {
        if !old.valid() || !new.valid() || old.count > new.count {
            return Err(StorageError::InvalidLimit);
        }
        let scope = crate::protocol::entity_scope(subject);
        let tx = self.conn.transaction()?;
        let events = {
            let mut statement = tx.prepare(
                "SELECT id, author, scope, sequence, previous, payload, signature
                 FROM events WHERE author = ?1 AND scope = ?2
                 ORDER BY sequence LIMIT ?3",
            )?;
            let mut rows = statement.query(params![
                author.as_bytes().as_slice(),
                scope.as_slice(),
                (MAX_AUTHORITY_LAB_EVENTS + 1) as u32
            ])?;
            let mut events = Vec::with_capacity(new.count);
            let mut head = None;
            while let Some(row) = rows.next()? {
                if events.len() >= new.count {
                    return Err(StorageError::Corrupt("authority history exceeds trusted pin".into()));
                }
                let (id, event) = Self::checked(row)?;
                crate::validate_successor(head, &event).map_err(StorageError::Rejected)?;
                let decoded = crate::protocol::EntityEvent::from_scoped_payload(&event)
                    .map_err(|_| StorageError::Corrupt("invalid authority entity event".into()))?;
                if decoded.subject != subject || decoded.actor != actor || decoded.schema.get() != 1
                    || &event.author() != author {
                    return Err(StorageError::Corrupt("authority scope or identity mismatch".into()));
                }
                head = Some((event.sequence(), id));
                events.push(event);
            }
            if events.len() != new.count {
                return Err(StorageError::Corrupt("authority history shorter than trusted pin".into()));
            }
            for pin in [old, new] {
                let actual = if pin.count == 0 { [0; 32] } else { events[pin.count - 1].id() };
                if actual != pin.event_id {
                    return Err(StorageError::Corrupt("authority checkpoint divergence".into()));
                }
            }
            events
        };
        tx.commit()?;
        Ok(events)
    }

    pub fn append(&mut self, event: &Event) -> Result<(), StorageError> {
        self.append_batch(std::slice::from_ref(event))
    }

    /// Append all events in one transaction, or leave the journal unchanged.
    pub fn append_batch(&mut self, events: &[Event]) -> Result<(), StorageError> {
        self.write(events, false, false).map(|_| ())
    }

    /// Persist a bounded delivery atomically. An exact repeat is acknowledged
    /// without insertion; any fork or invalid event aborts the whole batch.
    pub fn append_delivered(&mut self, events: &[Event]) -> Result<Vec<Delivery>, StorageError> {
        if events.len() > MAX_DELIVERY_EVENTS {
            return Err(StorageError::InvalidLimit);
        }
        self.write(events, true, false)
    }

    fn write(
        &mut self,
        events: &[Event],
        idempotent: bool,
        prepared: bool,
    ) -> Result<Vec<Delivery>, StorageError> {
        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        let mut result = Vec::with_capacity(if idempotent { events.len() } else { 0 });
        for event in events {
            if !event.verify() {
                return Err(StorageError::Rejected(AppendError::InvalidSignature));
            }
            let id = event.id();
            let occupied: Option<Vec<u8>> = tx
                .query_row(
                    "SELECT id FROM events WHERE author = ?1 AND scope = ?2 AND sequence = ?3",
                    params![
                        event.author.as_bytes().as_slice(),
                        event.scope.as_slice(),
                        event.sequence.to_be_bytes().as_slice()
                    ],
                    |row| row.get(0),
                )
                .optional()?;
            if let Some(stored) = occupied {
                let stored = fixed(stored, "event id")?;
                if stored == id {
                    if !idempotent {
                        return Err(StorageError::Rejected(AppendError::Duplicate));
                    }
                    result.push(Delivery::AlreadyStored);
                    continue;
                }
                return Err(StorageError::Fork {
                    sequence: event.sequence,
                    stored,
                    received: id,
                });
            }
            let head = Self::query_head(&tx, &event.author, &event.scope)?;
            crate::validate_successor(head, event).map_err(StorageError::Rejected)?;
            tx.execute(
                "INSERT INTO events(id, author, scope, sequence, previous, payload, signature)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)",
                params![
                    id.as_slice(),
                    event.author.as_bytes().as_slice(),
                    event.scope.as_slice(),
                    event.sequence.to_be_bytes().as_slice(),
                    event.previous.as_slice(),
                    event.payload.as_slice(),
                    event.signature.to_bytes().as_slice(),
                ],
            )?;
            if prepared {
                tx.execute_batch(
                    "CREATE TABLE IF NOT EXISTS lab_prepared (
                         id BLOB PRIMARY KEY CHECK(length(id) = 32) REFERENCES events(id)
                     ) STRICT;",
                )?;
                tx.execute("INSERT INTO lab_prepared(id) VALUES (?1)", [id.as_slice()])?;
            }
            if idempotent {
                result.push(Delivery::Inserted);
            }
        }
        tx.commit()?;
        Ok(result)
    }
}


#[cfg(test)]
mod authority_lab_checkpoint_tests {
    use super::*;
    use crate::{Identity, model::{EntityId, EntityRef, NamespaceId, SchemaVersion}, protocol::{EntityEvent, EventKind, WritePolicy}};

    fn make_event(key: &Identity, subject: EntityRef, actor: EntityId, sequence: u64,
                  previous: [u8; 32], body: &[u8]) -> Event {
        EntityEvent { actor, subject, schema: SchemaVersion::new(1).unwrap(),
            kind: EventKind::Change, causes: vec![], body: body.to_vec() }
            .sign(key, sequence, previous).unwrap()
    }

    #[test]
    fn fixed_authority_lane_exact_extension() {
        let dir = tempfile::tempdir().unwrap();
        let mut db = SqliteJournal::open(dir.path().join("events.sqlite")).unwrap();
        let key = Identity::generate();
        let author = key.public_key();
        let subject = EntityRef { namespace: NamespaceId::from_bytes([1;32]).unwrap(), entity: EntityId::from_bytes([2;32]).unwrap() };
        let actor = EntityId::from_bytes([3;32]).unwrap();
        let other_actor = EntityId::from_bytes([4;32]).unwrap();
        let first=make_event(&key,subject,actor,0,[0;32],b"synthetic grant");
        let second=make_event(&key,subject,actor,1,first.id(),b"synthetic completion");
        let old=AuthorityLabCheckpoint { count:1,event_id:first.id() };
        let new=AuthorityLabCheckpoint { count:2,event_id:second.id() };
        let mut policy=WritePolicy::default(); policy.allow(subject,actor,author.clone(),EventKind::Change);
        policy.ingest(&mut db,&first).unwrap();
        policy.ingest(&mut db,&second).unwrap();
        assert_eq!(db.verify_authority_lab_extension(&author,subject,actor,old,new).unwrap().len(),2);
        assert!(db.verify_authority_lab_extension(&author,subject,actor,new,old).is_err());
        assert!(db.verify_authority_lab_extension(&author,subject,actor,old,old).is_err());
        assert!(db.verify_authority_lab_extension(&author,subject,other_actor,old,new).is_err());
        let fork=AuthorityLabCheckpoint {count:1,event_id:[9;32]};
        assert!(db.verify_authority_lab_extension(&author,subject,actor,fork,new).is_err());
        let third=make_event(&key,subject,other_actor,2,second.id(),b"not the pinned actor");
        db.append(&third).unwrap(); // Valid signature alone is insufficient.
        assert!(db.verify_authority_lab_extension(&author,subject,actor,new,AuthorityLabCheckpoint{count:3,event_id:third.id()}).is_err());
    }

    #[test]
    fn empty_and_invalid_checkpoint_bounds() {
        let dir = tempfile::tempdir().unwrap();
        let mut db = SqliteJournal::open(dir.path().join("events.sqlite")).unwrap();
        let key = Identity::generate();
        let subject = EntityRef {
            namespace: NamespaceId::from_bytes([1; 32]).unwrap(),
            entity: EntityId::from_bytes([2; 32]).unwrap(),
        };
        let actor = EntityId::from_bytes([3; 32]).unwrap();
        let empty = AuthorityLabCheckpoint::EMPTY;
        assert!(db.verify_authority_lab_extension(&key.public_key(), subject, actor, empty, empty)
            .unwrap().is_empty());
        for invalid in [
            AuthorityLabCheckpoint { count: 0, event_id: [1; 32] },
            AuthorityLabCheckpoint { count: 1, event_id: [0; 32] },
            AuthorityLabCheckpoint { count: MAX_AUTHORITY_LAB_EVENTS + 1, event_id: [1; 32] },
        ] {
            assert!(matches!(
                db.verify_authority_lab_extension(&key.public_key(), subject, actor, empty, invalid),
                Err(StorageError::InvalidLimit)
            ));
        }
        let first = make_event(&key, subject, actor, 0, [0; 32], b"synthetic");
        let pin = AuthorityLabCheckpoint { count: 1, event_id: first.id() };
        assert!(db.verify_authority_lab_extension(&key.public_key(), subject, actor, empty, pin).is_err());
        db.append(&first).unwrap();
        assert!(db.verify_authority_lab_extension(&key.public_key(), subject, actor, empty, empty).is_err());
        assert_eq!(db.verify_authority_lab_extension(&key.public_key(), subject, actor, empty, pin).unwrap()[0].id(), first.id());
        assert!(db.verify_authority_lab_extension(&Identity::generate().public_key(), subject, actor, empty, pin).is_err());
        // Unrelated valid lanes must not alter the scoped result.
        let other = Identity::generate();
        db.append(&make_event(&other, subject, actor, 0, [0; 32], b"unrelated")).unwrap();
        assert_eq!(db.verify_authority_lab_extension(&key.public_key(), subject, actor, pin, pin).unwrap().len(), 1);
        // Corruption after open: cannot rely on open-time verification.
        db.conn.execute("UPDATE events SET signature = zeroblob(64) WHERE id = ?1",
            params![first.id().as_slice()]).unwrap();
        assert!(db.verify_authority_lab_extension(&key.public_key(), subject, actor, empty, pin).is_err());
    }
}
