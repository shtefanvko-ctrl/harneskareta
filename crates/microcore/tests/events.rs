use microcore::{digest, verify, Identity};

#[test]
fn signed_payload_integrity() {
    let author = Identity::generate();
    let payload = b"microcore:genesis:example";
    let signature = author.sign(payload);
    assert!(verify(&author.public_key(), payload, &signature));
    assert!(!verify(
        &author.public_key(),
        b"microcore:genesis:modified",
        &signature
    ));
    assert_ne!(digest(payload), digest(b"microcore:genesis:modified"));
}

#[test]
fn signatures_are_bound_to_author() {
    let author = Identity::generate();
    let other = Identity::generate();
    let signature = author.sign(b"event");
    assert!(!verify(&other.public_key(), b"event", &signature));
}
