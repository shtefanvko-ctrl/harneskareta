//! Versioned entity-event payload carried inside an unchanged signed journal event.
use crate::{
    digest,
    model::{EntityId, EntityRef, NamespaceId, SchemaVersion},
    storage::{Delivery, SqliteJournal, StorageError, MAX_DELIVERY_EVENTS},
    Event, Identity, MAX_PAYLOAD,
};
use ed25519_dalek::VerifyingKey;
use std::collections::HashSet;

const TAG: &[u8; 4] = b"MCEN";
const VERSION: u8 = 1;
pub const MAX_CAUSES: usize = 16;
const FIXED: usize = 4 + 1 + 1 + 4 + 32 * 3 + 1 + 4;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
#[repr(u8)]
pub enum EventKind {
    Change = 1,
    Link = 2,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct EntityEvent {
    pub actor: EntityId,
    pub subject: EntityRef,
    pub schema: SchemaVersion,
    pub kind: EventKind,
    pub causes: Vec<[u8; 32]>,
    pub body: Vec<u8>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum EventError {
    Malformed,
    TooLarge,
    UnsupportedVersion,
    UnsupportedKind,
    InvalidSignature,
    ScopeMismatch,
    Forbidden,
}

#[derive(Debug)]
pub enum IngestError {
    Event(EventError),
    Storage(StorageError),
}

/// The scope is derived from the signed subject; each device retains its own lane.
pub fn entity_scope(subject: EntityRef) -> [u8; 32] {
    const DOMAIN: &[u8] = b"microcore:entity-scope:v1\0";
    let mut bytes = [0; DOMAIN.len() + 64];
    bytes[..DOMAIN.len()].copy_from_slice(DOMAIN);
    bytes[DOMAIN.len()..DOMAIN.len() + 32].copy_from_slice(subject.namespace.as_bytes());
    bytes[DOMAIN.len() + 32..].copy_from_slice(subject.entity.as_bytes());
    digest(&bytes)
}

impl EntityEvent {
    fn encode(&self) -> Result<Vec<u8>, EventError> {
        if self.causes.len() > MAX_CAUSES || self.body.len() > MAX_PAYLOAD {
            return Err(EventError::TooLarge);
        }
        let len = FIXED + self.causes.len() * 32 + self.body.len();
        if len > MAX_PAYLOAD {
            return Err(EventError::TooLarge);
        }
        let mut out = Vec::with_capacity(len);
        out.extend_from_slice(TAG);
        out.push(VERSION);
        out.push(self.kind as u8);
        out.extend_from_slice(&self.schema.get().to_be_bytes());
        out.extend_from_slice(self.actor.as_bytes());
        out.extend_from_slice(self.subject.namespace.as_bytes());
        out.extend_from_slice(self.subject.entity.as_bytes());
        out.push(self.causes.len() as u8);
        for cause in &self.causes {
            out.extend_from_slice(cause);
        }
        out.extend_from_slice(&(self.body.len() as u32).to_be_bytes());
        out.extend_from_slice(&self.body);
        Ok(out)
    }

    fn decode(mut bytes: &[u8]) -> Result<Self, EventError> {
        if bytes.len() > MAX_PAYLOAD {
            return Err(EventError::TooLarge);
        }
        if &take::<4>(&mut bytes)? != TAG {
            return Err(EventError::Malformed);
        }
        if take::<1>(&mut bytes)?[0] != VERSION {
            return Err(EventError::UnsupportedVersion);
        }
        let kind = match take::<1>(&mut bytes)?[0] {
            1 => EventKind::Change,
            2 => EventKind::Link,
            _ => return Err(EventError::UnsupportedKind),
        };
        let schema = SchemaVersion::new(u32::from_be_bytes(take(&mut bytes)?))
            .ok_or(EventError::Malformed)?;
        let actor = EntityId::from_bytes(take(&mut bytes)?).ok_or(EventError::Malformed)?;
        let namespace = NamespaceId::from_bytes(take(&mut bytes)?).ok_or(EventError::Malformed)?;
        let entity = EntityId::from_bytes(take(&mut bytes)?).ok_or(EventError::Malformed)?;
        let count = take::<1>(&mut bytes)?[0] as usize;
        if count > MAX_CAUSES {
            return Err(EventError::TooLarge);
        }
        let mut causes = Vec::with_capacity(count);
        for _ in 0..count {
            causes.push(take(&mut bytes)?);
        }
        let body_len = u32::from_be_bytes(take(&mut bytes)?) as usize;
        if body_len != bytes.len() {
            return Err(EventError::Malformed);
        }
        Ok(Self {
            actor,
            subject: EntityRef { namespace, entity },
            schema,
            kind,
            causes,
            body: bytes.to_vec(),
        })
    }

    /// Interpret the scoped payload; caller still verifies signature and rights.
    pub(crate) fn from_scoped_payload(event: &Event) -> Result<Self, EventError> {
        let decoded = Self::decode(event.payload())?;
        if entity_scope(decoded.subject) != event.scope() {
            return Err(EventError::ScopeMismatch);
        }
        Ok(decoded)
    }

    pub fn sign(
        &self,
        device: &Identity,
        sequence: u64,
        previous: [u8; 32],
    ) -> Result<Event, EventError> {
        Event::new(
            device,
            entity_scope(self.subject),
            sequence,
            previous,
            self.encode()?,
        )
        .ok_or(EventError::TooLarge)
    }
}

fn take<const N: usize>(bytes: &mut &[u8]) -> Result<[u8; N], EventError> {
    let (field, rest) = bytes.split_at_checked(N).ok_or(EventError::Malformed)?;
    *bytes = rest;
    field.try_into().map_err(|_| EventError::Malformed)
}

/// Explicit local allowlist for test nodes. Grants are not taken from inbound events.
/// This is not a replicated capability, historical revocation proof or reader policy.
#[derive(Default)]
pub struct WritePolicy(HashSet<(EntityRef, EntityId, [u8; 32], EventKind)>);

impl WritePolicy {
    pub fn allow(
        &mut self,
        subject: EntityRef,
        actor: EntityId,
        device: VerifyingKey,
        kind: EventKind,
    ) {
        self.0.insert((subject, actor, device.to_bytes(), kind));
    }

    pub fn revoke(
        &mut self,
        subject: EntityRef,
        actor: EntityId,
        device: VerifyingKey,
        kind: EventKind,
    ) {
        self.0.remove(&(subject, actor, device.to_bytes(), kind));
    }

    /// A valid signature alone never authorizes an entity write.
    pub fn check(&self, event: &Event) -> Result<EntityEvent, EventError> {
        if !event.verify() {
            return Err(EventError::InvalidSignature);
        }
        let decoded = EntityEvent::from_scoped_payload(event)?;
        let grant = (
            decoded.subject,
            decoded.actor,
            event.author().to_bytes(),
            decoded.kind,
        );
        if !self.0.contains(&grant) {
            return Err(EventError::Forbidden);
        }
        Ok(decoded)
    }

    /// Ingest one entity event after checking the trusted local write policy.
    pub fn ingest(&self, journal: &mut SqliteJournal, event: &Event) -> Result<(), IngestError> {
        self.check(event).map_err(IngestError::Event)?;
        journal.append(event).map_err(IngestError::Storage)
    }

    /// Authorize every event before calling the atomic, idempotent delivery API.
    pub fn ingest_batch(
        &self,
        journal: &mut SqliteJournal,
        events: &[Event],
    ) -> Result<Vec<Delivery>, IngestError> {
        if events.len() > MAX_DELIVERY_EVENTS {
            return Err(IngestError::Storage(StorageError::InvalidLimit));
        }
        for event in events {
            self.check(event).map_err(IngestError::Event)?;
        }
        journal
            .append_delivered(events)
            .map_err(IngestError::Storage)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn canonical_bytes_are_fixed_and_modified_signature_is_rejected() {
        let data = EntityEvent {
            actor: EntityId::from_bytes([1; 32]).unwrap(),
            subject: EntityRef {
                namespace: NamespaceId::from_bytes([2; 32]).unwrap(),
                entity: EntityId::from_bytes([3; 32]).unwrap(),
            },
            schema: SchemaVersion::new(7).unwrap(),
            kind: EventKind::Link,
            causes: vec![[4; 32]],
            body: vec![5],
        };
        let key = Identity::generate();
        let mut event = data.sign(&key, 0, [0; 32]).unwrap();
        let expected = [
            &b"MCEN\x01\x02\0\0\0\x07"[..],
            &[1; 32],
            &[2; 32],
            &[3; 32],
            &[1],
            &[4; 32],
            &[0, 0, 0, 1, 5],
        ]
        .concat();
        assert_eq!(event.payload(), expected);
        let mut policy = WritePolicy::default();
        policy.allow(data.subject, data.actor, key.public_key(), data.kind);
        assert_eq!(policy.check(&event), Ok(data));
        *event.payload.last_mut().unwrap() = 6;
        assert_eq!(policy.check(&event), Err(EventError::InvalidSignature));
    }
}
