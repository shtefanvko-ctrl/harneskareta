#![forbid(unsafe_code)]
use ed25519_dalek::{SigningKey, VerifyingKey, Signature, Signer};
use rand_core::OsRng;

pub struct Identity(SigningKey);
impl Identity {
    pub fn generate() -> Self { Self(SigningKey::generate(&mut OsRng)) }
    pub fn public_key(&self) -> VerifyingKey { self.0.verifying_key() }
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
