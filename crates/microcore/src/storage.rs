//! Durable, node-local signed event journal.
use crate::{AppendError, Event, Journal, MAX_PAYLOAD};
use ed25519_dalek::{Signature, VerifyingKey};
use rusqlite::{params, Connection, OptionalExtension, Row, TransactionBehavior};
use std::{error::Error, fmt, path::Path, time::Duration};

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
}

impl fmt::Display for StorageError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            Self::Database(err) => write!(f, "SQLite: {err}"),
            Self::Rejected(err) => write!(f, "event rejected: {err:?}"),
            Self::Corrupt(reason) => write!(f, "journal integrity failure: {reason}"),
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
        Self::scan(&tx, |_| {})?;
        tx.commit()?;
        Ok(Self { conn })
    }

    /// Validate and restore events in original insertion order.
    /// No partial result is returned if SQLite or a signed stream fails verification.
    pub fn replay(&mut self) -> Result<Vec<Event>, StorageError> {
        let tx = self.conn.transaction()?;
        let mut events = Vec::new();
        Self::scan(&tx, |event| events.push(event))?;
        tx.commit()?;
        Ok(events)
    }

    fn scan(conn: &Connection, mut visit: impl FnMut(Event)) -> Result<(), StorageError> {
        let check: String = conn.query_row("PRAGMA integrity_check", [], |row| row.get(0))?;
        if check != "ok" {
            return Err(StorageError::Corrupt(check));
        }
        let mut stmt = conn.prepare(
            "SELECT id, author, scope, sequence, previous, payload, signature
             FROM events ORDER BY position",
        )?;
        let mut rows = stmt.query([])?;
        let mut journal = Journal::default();
        while let Some(row) = rows.next()? {
            let (id, event) = decode(row)?;
            journal
                .append(&event)
                .map_err(|err| StorageError::Corrupt(format!("invalid signed stream: {err:?}")))?;
            if event.id() != id {
                return Err(StorageError::Corrupt(
                    "stored event ID does not match".into(),
                ));
            }
            visit(event);
        }
        Ok(())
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

    pub fn append(&mut self, event: &Event) -> Result<(), StorageError> {
        self.append_batch(std::slice::from_ref(event))
    }

    /// Append all events in one transaction, or leave the journal unchanged.
    pub fn append_batch(&mut self, events: &[Event]) -> Result<(), StorageError> {
        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)?;
        for event in events {
            if !event.verify() {
                return Err(StorageError::Rejected(AppendError::InvalidSignature));
            }
            let id = event.id();
            let seen: bool = tx.query_row(
                "SELECT EXISTS(SELECT 1 FROM events WHERE id = ?1)",
                [id.as_slice()],
                |row| row.get(0),
            )?;
            if seen {
                return Err(StorageError::Rejected(AppendError::Duplicate));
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
        }
        tx.commit()?;
        Ok(())
    }
}
