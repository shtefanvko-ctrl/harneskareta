# MicroCore Genesis

Experimental Rust foundation for a decentralized service environment. No currency or token.

Initial scope: local identity, signatures and hashes. Includes a local SQLite signed-event journal with replay. No production deployment, persistent keys, peer networking, consensus or authorization yet.

Roadmap: canonical signed events and replay protection; local storage; authenticated peer discovery and synchronization; scoped permissions; JSON API; web and native clients; communities, contacts, KARETA, Hermes and CARAT integration.

Run `cargo test --workspace --locked` with a Rust toolchain. Dependencies are locked but not yet audited. Never commit real keys or personal data. Public development repository; no open-source license granted for original project code at this stage.

Linux test-node identity: `cargo run --locked --bin microcore-node -- id ./device-state-a`.
The node prints only its public ID. Run it again with the same directory to
check persistence; a different private directory represents a separate device.
The Linux backend uses file permissions, not encryption at rest. Use test data only.

Linux loopback transport probe (synthetic data only): build with
`cargo build --locked --bin microcore-probe --bin microcore-node`.
Create two identities with `microcore-node id ./device-state-a` and
`microcore-node id ./device-state-b`. In one terminal, run
`microcore-probe listen ./device-state-a 127.0.0.1:0 B_PUBLIC_ID`.
When it prints `READY A_PUBLIC_ID LOCAL_SOCKET`, run
`microcore-probe ping ./device-state-b 127.0.0.1:0 A_PUBLIC_ID LOCAL_SOCKET`
in a second terminal. The probe transfers no journal or user data.

The Linux acceptance test is reproducible with
`cargo test --locked --test linux_nodes -- --nocapture`.
It starts separate local processes with separate SQLite journals and keys,
tests bidirectional catch-up after both disconnect and restart, and uses
only synthetic data. Run `microcore-node lab-help` to see the loopback
test commands.
