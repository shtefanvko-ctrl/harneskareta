#![cfg(target_os = "linux")]

use rusqlite::Connection;
use std::{
    io::{BufRead, BufReader},
    path::Path,
    process::{Child, Command, Output, Stdio},
};

const BIN: &str = env!("CARGO_BIN_EXE_microcore-node");

fn cmd(action: &str, state: &Path, args: &[&str]) -> Output {
    Command::new(BIN)
        .arg(action)
        .arg(state)
        .args(args)
        .output()
        .unwrap()
}

fn ok(action: &str, state: &Path, args: &[&str]) -> String {
    let out = cmd(action, state, args);
    assert!(
        out.status.success(),
        "{action}: {}",
        String::from_utf8_lossy(&out.stderr)
    );
    String::from_utf8(out.stdout).unwrap().trim().to_owned()
}

struct Server {
    child: Child,
    addr: String,
}

impl Server {
    fn start(state: &Path, peer: &str, granted: &[&str]) -> Self {
        let child = Command::new(BIN)
            .arg("lab-serve")
            .arg(state)
            .arg(peer)
            .args(granted)
            .stdout(Stdio::piped())
            .stderr(Stdio::piped())
            .spawn()
            .unwrap();
        let mut server = Self {
            child,
            addr: String::new(),
        };
        // Keep the stdout pipe owned by the process until it has written ACK.
        let pipe = server.child.stdout.take().unwrap();
        let mut reader = BufReader::new(pipe);
        let mut line = String::new();
        reader.read_line(&mut line).unwrap();
        server.child.stdout = Some(reader.into_inner());
        let fields: Vec<_> = line.split_whitespace().collect();
        assert_eq!(fields.first(), Some(&"READY"), "{line}");
        server.addr = fields[2].to_owned();
        server
    }

    fn finish(mut self) -> Output {
        let status = self.child.wait().unwrap();
        use std::io::Read;
        let mut stdout = Vec::new();
        let mut stderr = Vec::new();
        self.child
            .stdout
            .take()
            .unwrap()
            .read_to_end(&mut stdout)
            .unwrap();
        self.child
            .stderr
            .take()
            .unwrap()
            .read_to_end(&mut stderr)
            .unwrap();
        Output {
            status,
            stdout,
            stderr,
        }
    }
}

impl Drop for Server {
    fn drop(&mut self) {
        if self.child.try_wait().ok().flatten().is_none() {
            let _ = self.child.kill();
            let _ = self.child.wait();
        }
    }
}

fn transfer(
    from: &Path,
    to: &Path,
    sender: &str,
    receiver: &str,
    fields: &[&str],
) -> (Output, Output) {
    let (grant, wanted) = fields.split_at(3);
    let server = Server::start(from, receiver, grant);
    let mut args = vec![sender, &server.addr];
    args.extend_from_slice(wanted);
    let receiver = cmd("lab-pull", to, &args);
    (server.finish(), receiver)
}

fn assert_exchange(outputs: (Output, Output), count: usize) {
    let (sender, receiver) = outputs;
    assert!(
        sender.status.success(),
        "{}",
        String::from_utf8_lossy(&sender.stderr)
    );
    assert!(
        receiver.status.success(),
        "{}",
        String::from_utf8_lossy(&receiver.stderr)
    );
    assert_eq!(
        String::from_utf8(sender.stdout).unwrap().trim(),
        format!("ACK {count}")
    );
    assert_eq!(
        String::from_utf8(receiver.stdout).unwrap().trim(),
        format!("COMMITTED {count} MORE false")
    );
}

#[test]
fn two_processes_keep_keys_and_history_and_catch_up_in_both_directions() {
    let dir = tempfile::tempdir().unwrap();
    let a = dir.path().join("a");
    let b = dir.path().join("b");
    let c = dir.path().join("outside");
    let ka = ok("id", &a, &[]);
    let kb = ok("id", &b, &[]);
    assert_ne!(ka, kb);
    let ns = "19".repeat(32);
    let shared = "29".repeat(32);
    let personal_space = "39".repeat(32);
    let personal = "49".repeat(32);
    let actor_a = "59".repeat(32);
    let actor_b = "69".repeat(32);

    let work = ok(
        "lab-append",
        &a,
        &[&ns, &shared, &actor_a, "synthetic work"],
    );
    let history_a = ok(
        "lab-append",
        &a,
        &[&personal_space, &personal, &actor_a, "personal history"],
    );
    let share_a = [&*ns, &*shared, &*ka, &*ns, &*shared, &*ka, &*actor_a];
    let share_b = [&*ns, &*shared, &*kb, &*ns, &*shared, &*kb, &*actor_b];
    assert_exchange(transfer(&a, &b, &ka, &kb, &share_a), 1);
    let receipt = ok(
        "lab-append",
        &b,
        &[&ns, &shared, &actor_b, "confirmed", &work],
    );
    assert_exchange(transfer(&b, &a, &kb, &ka, &share_b), 1);
    assert_eq!(ok("lab-history", &a, &[&ns, &shared, &kb]), receipt);
    assert_eq!(
        ok("lab-history", &b, &[&personal_space, &personal, &ka]),
        ""
    );

    // All previous network processes have exited. Both nodes accept local work offline.
    let offline_a = ok("lab-append", &a, &[&ns, &shared, &actor_a, "offline a"]);
    let offline_b = ok("lab-append", &b, &[&ns, &shared, &actor_b, "offline b"]);
    assert_eq!(ok("lab-history", &a, &[&ns, &shared, &kb]), receipt);
    assert_eq!(ok("lab-history", &b, &[&ns, &shared, &ka]), work);
    assert_eq!(ok("id", &a, &[]), ka);
    assert_eq!(ok("id", &b, &[]), kb);
    assert_exchange(transfer(&b, &a, &kb, &ka, &share_b), 1);
    assert_exchange(transfer(&a, &b, &ka, &kb, &share_a), 1);
    assert_exchange(transfer(&a, &b, &ka, &kb, &share_a), 0);
    assert_exchange(transfer(&b, &a, &kb, &ka, &share_b), 0);
    assert_eq!(
        ok("lab-history", &a, &[&ns, &shared, &kb]),
        format!("{receipt}\n{offline_b}")
    );
    assert_eq!(
        ok("lab-history", &b, &[&ns, &shared, &ka]),
        format!("{work}\n{offline_a}")
    );
    for root in [&a, &b] {
        let db = Connection::open(root.join("lab-journal.sqlite")).unwrap();
        let payload: Vec<u8> = db
            .query_row(
                "SELECT payload FROM events WHERE lower(hex(id)) = ?1",
                [&receipt],
                |r| r.get(0),
            )
            .unwrap();
        // The independently signed receipt retains the reference to A's work.
        let cause = payload.get(107..139).expect("one signed causal ID");
        let encoded: String = cause.iter().map(|b| format!("{b:02x}")).collect();
        assert_eq!(encoded, work);
    }

    let third = ok("id", &c, &[]);
    assert_ne!(third, ka);
    assert_ne!(third, kb);
    let server = Server::start(&a, &kb, &share_a[..3]);
    let outsider = cmd(
        "lab-pull",
        &c,
        &[&ka, &server.addr, &ns, &shared, &ka, &actor_a],
    );
    assert!(!outsider.status.success());
    let outcome = server.finish();
    assert!(!outcome.status.success());
    assert!(String::from_utf8_lossy(&outcome.stderr).contains("PermissionDenied"));

    // A peer still accepted by transport no longer receives new organizational data
    // after the explicit read grant is removed at the server.
    ok(
        "lab-append",
        &a,
        &[&ns, &shared, &actor_a, "after membership"],
    );
    let server = Server::start(&a, &kb, &[]);
    let revoked = cmd(
        "lab-pull",
        &b,
        &[&ka, &server.addr, &ns, &shared, &ka, &actor_a],
    );
    assert!(!revoked.status.success());
    assert!(String::from_utf8_lossy(&revoked.stderr).contains("Forbidden"));
    assert!(!server.finish().status.success());
    assert_eq!(
        ok("lab-history", &b, &[&ns, &shared, &ka]),
        format!("{work}\n{offline_a}")
    );
    assert_eq!(
        ok("lab-history", &a, &[&personal_space, &personal, &ka]),
        history_a
    );
}

#[test]
fn corrupt_signature_blocks_a_restarted_node_before_serving() {
    let dir = tempfile::tempdir().unwrap();
    let a = dir.path().join("corrupt");
    let b = dir.path().join("peer");
    let ns = "28".repeat(32);
    let subject = "38".repeat(32);
    let actor = "48".repeat(32);
    let author = ok("id", &a, &[]);
    let peer = ok("id", &b, &[]);
    ok("lab-append", &a, &[&ns, &subject, &actor, "local test"]);
    let db = Connection::open(a.join("lab-journal.sqlite")).unwrap();
    assert_eq!(
        db.execute("UPDATE events SET signature = zeroblob(64)", [])
            .unwrap(),
        1
    );
    drop(db);
    let output = cmd("lab-serve", &a, &[&peer, &ns, &subject, &author]);
    assert!(!output.status.success());
    assert!(output.stdout.is_empty());
    assert!(String::from_utf8_lossy(&output.stderr).contains("signature"));
}
