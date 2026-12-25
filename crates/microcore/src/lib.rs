#![forbid(unsafe_code)]
pub mod catalog_manifest;
pub mod catalog_verify_wire;
#[cfg(any(target_os = "linux", target_os = "android"))]
pub mod catalog_file_verify;
pub mod catalog_chunk;
#[cfg(any(target_os = "linux", target_os = "android"))]
pub mod catalog_transport;
#[cfg(any(target_os = "linux", target_os = "android"))]
pub mod catalog_route_authority;
#[cfg(any(target_os = "linux", target_os = "android"))]
pub mod catalog_client_registry;
#[cfg(target_os = "linux")]
pub mod catalog_operator;
#[cfg(target_os = "linux")]
pub mod catalog_snapshot;
#[cfg(target_os = "linux")]
pub mod catalog_source;
#[cfg(any(target_os = "linux", target_os = "android"))]
pub mod device;
#[cfg(any(target_os = "linux", target_os = "android"))]
mod lab_discovery;
#[cfg(any(target_os = "linux", target_os = "android"))]
pub mod lab_orders;
#[cfg(any(target_os = "linux", target_os = "android"))]
pub mod lab_pair;
#[cfg(any(target_os = "linux", target_os = "android"))]
pub mod lan_order;
#[cfg(any(target_os = "linux", target_os = "android"))]
pub mod lan_trial;
pub mod model;
pub mod protocol;
pub mod storage;
#[cfg(any(target_os = "linux", target_os = "android"))]
pub mod sync;
#[cfg(any(target_os = "linux", target_os = "android"))]
pub mod transport;
use ed25519_dalek::{Signature, Signer, SigningKey, VerifyingKey};
use rand_core::OsRng;

pub struct Identity(SigningKey);
impl Identity {
    pub fn generate() -> Self {
        Self(SigningKey::generate(&mut OsRng))
    }
    pub fn public_key(&self) -> VerifyingKey {
        self.0.verifying_key()
    }
    pub fn sign(&self, payload: &[u8]) -> Signature {
        self.0.sign(&message(payload))
    }
}
fn message(payload: &[u8]) -> Vec<u8> {
    let mut bytes = b"microcore:event:v1\0".to_vec();
    bytes.extend_from_slice(payload);
    bytes
}
pub fn verify(key: &VerifyingKey, payload: &[u8], signature: &Signature) -> bool {
    key.verify_strict(&message(payload), signature).is_ok()
}
pub fn digest(payload: &[u8]) -> [u8; 32] {
    *blake3::hash(payload).as_bytes()
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn rejects_tampering_and_wrong_key() {
        let id = Identity::generate();
        let sig = id.sign(b"event");
        assert!(verify(&id.public_key(), b"event", &sig));
        assert!(!verify(&id.public_key(), b"changed", &sig));
        assert!(!verify(&Identity::generate().public_key(), b"event", &sig));
    }
}

pub const MAX_PAYLOAD: usize = 65536;
#[derive(Clone, Debug)]
pub struct Event {
    author: VerifyingKey,
    scope: [u8; 32],
    sequence: u64,
    previous: [u8; 32],
    payload: Vec<u8>,
    signature: Signature,
}
impl Event {
    pub fn new(
        id: &Identity,
        scope: [u8; 32],
        sequence: u64,
        previous: [u8; 32],
        payload: Vec<u8>,
    ) -> Option<Self> {
        if payload.len() > MAX_PAYLOAD {
            return None;
        }
        let author = id.public_key();
        let bytes = Self::encode(&author, &scope, sequence, &previous, &payload);
        let signature = id.sign(&bytes);
        Some(Self {
            author,
            scope,
            sequence,
            previous,
            payload,
            signature,
        })
    }
    fn encode(
        author: &VerifyingKey,
        scope: &[u8; 32],
        sequence: u64,
        previous: &[u8; 32],
        payload: &[u8],
    ) -> Vec<u8> {
        let mut out = b"microcore:structured:v1\0".to_vec();
        out.extend_from_slice(author.as_bytes());
        out.extend_from_slice(scope);
        out.extend_from_slice(&sequence.to_be_bytes());
        out.extend_from_slice(previous);
        out.extend_from_slice(&(payload.len() as u64).to_be_bytes());
        out.extend_from_slice(payload);
        out
    }
    pub fn author(&self) -> VerifyingKey {
        self.author
    }
    pub fn scope(&self) -> [u8; 32] {
        self.scope
    }
    pub fn sequence(&self) -> u64 {
        self.sequence
    }
    pub fn previous(&self) -> [u8; 32] {
        self.previous
    }
    pub fn payload(&self) -> &[u8] {
        &self.payload
    }
    pub fn signature(&self) -> Signature {
        self.signature
    }

    pub fn verify(&self) -> bool {
        self.payload.len() <= MAX_PAYLOAD
            && verify(
                &self.author,
                &Self::encode(
                    &self.author,
                    &self.scope,
                    self.sequence,
                    &self.previous,
                    &self.payload,
                ),
                &self.signature,
            )
    }
    pub fn id(&self) -> [u8; 32] {
        let mut bytes = Self::encode(
            &self.author,
            &self.scope,
            self.sequence,
            &self.previous,
            &self.payload,
        );
        bytes.extend_from_slice(&self.signature.to_bytes());
        digest(&bytes)
    }
}
type StreamKey = ([u8; 32], [u8; 32]);
type StreamHead = (u64, [u8; 32]);

#[derive(Default)]
pub struct Journal {
    heads: std::collections::HashMap<StreamKey, StreamHead>,
    events: std::collections::HashSet<[u8; 32]>,
}
#[derive(Debug, PartialEq, Eq)]
pub enum AppendError {
    InvalidSignature,
    Duplicate,
    InvalidSequence,
    InvalidPrevious,
}
fn validate_successor(head: Option<StreamHead>, event: &Event) -> Result<(), AppendError> {
    let (sequence, previous) = match head {
        Some((seq, id)) => (seq.checked_add(1).ok_or(AppendError::InvalidSequence)?, id),
        None => (0, [0; 32]),
    };
    if event.sequence != sequence {
        return Err(AppendError::InvalidSequence);
    }
    if event.previous != previous {
        return Err(AppendError::InvalidPrevious);
    }
    Ok(())
}

impl Journal {
    pub fn append(&mut self, event: &Event) -> Result<(), AppendError> {
        if !event.verify() {
            return Err(AppendError::InvalidSignature);
        }
        let id = event.id();
        if self.events.contains(&id) {
            return Err(AppendError::Duplicate);
        }
        let key = (event.author.to_bytes(), event.scope);
        validate_successor(self.heads.get(&key).copied(), event)?;
        self.heads.insert(key, (event.sequence, id));
        self.events.insert(id);
        Ok(())
    }
}
#[cfg(test)]
mod journal_tests {
    use super::*;
    #[test]
    fn chain_and_replay() {
        let author = Identity::generate();
        let first = Event::new(&author, [1; 32], 0, [0; 32], vec![1]).unwrap();
        let second = Event::new(&author, [1; 32], 1, first.id(), vec![2]).unwrap();
        let mut journal = Journal::default();
        assert_eq!(journal.append(&second), Err(AppendError::InvalidSequence));
        assert_eq!(journal.append(&first), Ok(()));
        assert_eq!(journal.append(&first), Err(AppendError::Duplicate));
        let wrong = Event::new(&author, [1; 32], 1, [0; 32], vec![2]).unwrap();
        assert_eq!(journal.append(&wrong), Err(AppendError::InvalidPrevious));
        assert_eq!(journal.append(&second), Ok(()));
    }
    #[test]
    fn rejects_tampering_and_oversize() {
        let author = Identity::generate();
        let mut event = Event::new(&author, [1; 32], 0, [0; 32], vec![1]).unwrap();
        event.payload[0] = 2;
        assert_eq!(
            Journal::default().append(&event),
            Err(AppendError::InvalidSignature)
        );
        assert!(Event::new(&author, [1; 32], 0, [0; 32], vec![0; MAX_PAYLOAD + 1]).is_none());
    }
}
