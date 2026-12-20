//! Stable references for the application model, separate from signing keys.
//! These types do not confer authority and do not change the v1 event encoding.

use rand_core::{OsRng, RngCore};
use std::num::NonZeroU32;

macro_rules! opaque_id {
    ($(#[$doc:meta])* $name:ident) => {
        $(#[$doc])*
        #[derive(Clone, Copy, Debug, PartialEq, Eq, Hash)]
        pub struct $name([u8; 32]);

        impl $name {
            /// Allocate an ID once, then persist its bytes with the record.
            pub fn generate() -> Result<Self, rand_core::Error> {
                loop {
                    let mut bytes = [0; 32];
                    OsRng.try_fill_bytes(&mut bytes)?;
                    if let Some(id) = Self::from_bytes(bytes) {
                        return Ok(id);
                    }
                }
            }

            /// Restore an opaque ID. The all-zero value is reserved.
            pub fn from_bytes(bytes: [u8; 32]) -> Option<Self> {
                (bytes != [0; 32]).then_some(Self(bytes))
            }

            pub const fn as_bytes(&self) -> &[u8; 32] {
                &self.0
            }
        }
    };
}

opaque_id!(
    /// An independent space; not a domain name or deployment address.
    NamespaceId
);
opaque_id!(
    /// A logical entity (including a person), not a role or device key.
    EntityId
);

/// The entity and the namespace in which it is addressed.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash)]
pub struct EntityRef {
    pub namespace: NamespaceId,
    pub entity: EntityId,
}

/// Application schema version; not the event envelope or transport version.
#[derive(Clone, Copy, Debug, PartialEq, Eq, Hash)]
pub struct SchemaVersion(NonZeroU32);

impl SchemaVersion {
    pub const fn new(value: u32) -> Option<Self> {
        match NonZeroU32::new(value) {
            Some(version) => Some(Self(version)),
            None => None,
        }
    }

    pub const fn get(self) -> u32 {
        self.0.get()
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::Identity;
    use std::collections::HashSet;

    #[test]
    fn fresh_ids_are_distinct_and_round_trip() {
        let mut namespaces = HashSet::new();
        let mut entities = HashSet::new();
        for _ in 0..64 {
            let namespace = NamespaceId::generate().unwrap();
            let entity = EntityId::generate().unwrap();
            assert!(namespaces.insert(namespace));
            assert!(entities.insert(entity));
            assert_eq!(
                NamespaceId::from_bytes(*namespace.as_bytes()),
                Some(namespace)
            );
            assert_eq!(EntityId::from_bytes(*entity.as_bytes()), Some(entity));
        }
        assert_eq!(NamespaceId::from_bytes([0; 32]), None);
        assert_eq!(EntityId::from_bytes([0; 32]), None);
    }

    #[test]
    fn entity_references_are_scoped_and_independent_of_signing_keys() {
        let namespace = NamespaceId::from_bytes([1; 32]).unwrap();
        let other_namespace = NamespaceId::from_bytes([2; 32]).unwrap();
        let entity = EntityId::from_bytes([3; 32]).unwrap();
        let before = EntityRef { namespace, entity };
        let old_device = Identity::generate().public_key();
        let new_device = Identity::generate().public_key();
        assert_ne!(old_device, new_device);

        let restored = EntityRef {
            namespace: NamespaceId::from_bytes(*before.namespace.as_bytes()).unwrap(),
            entity: EntityId::from_bytes(*before.entity.as_bytes()).unwrap(),
        };
        assert_eq!(before, restored);
        assert_ne!(
            before,
            EntityRef {
                namespace: other_namespace,
                entity
            }
        );
    }

    #[test]
    fn schema_version_reserves_zero_and_round_trips() {
        assert_eq!(SchemaVersion::new(0), None);
        for version in [1, 42, u32::MAX] {
            assert_eq!(SchemaVersion::new(version).unwrap().get(), version);
        }
    }
}
