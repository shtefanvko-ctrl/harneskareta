#![cfg(target_os = "linux")]

use microcore::device::DeviceIdentity;
use std::{
    fs,
    os::unix::fs::{symlink, PermissionsExt},
    path::Path,
    process::{Command, Output, Stdio},
};

fn cli(path: &Path) -> Command {
    let mut cmd = Command::new(env!("CARGO_BIN_EXE_microcore-node"));
    cmd.arg("id").arg(path);
    cmd
}

fn public_id(result: Output) -> String {
    assert!(
        result.status.success(),
        "{}",
        String::from_utf8_lossy(&result.stderr)
    );
    let out = String::from_utf8(result.stdout).unwrap();
    let id = out.trim();
    assert_eq!(id.len(), 64);
    assert!(id.bytes().all(|b| b.is_ascii_hexdigit()));
    id.into()
}

#[test]
fn node_process_restarts_and_nodes_have_distinct_ids() {
    let temp = tempfile::tempdir().unwrap();
    let a = temp.path().join("a");
    let b = temp.path().join("b");
    let id_a = public_id(cli(&a).output().unwrap());
    let id_b = public_id(cli(&b).output().unwrap());
    assert_ne!(id_a, id_b);
    assert_eq!(id_a, public_id(cli(&a).output().unwrap()));
    assert_eq!(id_b, public_id(cli(&b).output().unwrap()));
    assert_eq!(
        fs::metadata(&a).unwrap().permissions().mode() & 0o777,
        0o700
    );
    assert_eq!(
        fs::metadata(a.join("device.key"))
            .unwrap()
            .permissions()
            .mode()
            & 0o777,
        0o600
    );
}

#[test]
fn concurrent_initialization_reuses_one_identity() {
    let temp = tempfile::tempdir().unwrap();
    let path = temp.path().join("same-node");
    let children: Vec<_> = (0..8)
        .map(|_| {
            cli(&path)
                .stdout(Stdio::piped())
                .stderr(Stdio::piped())
                .spawn()
                .unwrap()
        })
        .collect();
    let ids: Vec<_> = children
        .into_iter()
        .map(|c| public_id(c.wait_with_output().unwrap()))
        .collect();
    assert!(ids.iter().all(|id| id == &ids[0]));
}

#[test]
fn corrupt_existing_key_is_never_replaced() {
    let temp = tempfile::tempdir().unwrap();
    let path = temp.path().join("node");
    DeviceIdentity::load_or_create(&path).unwrap();
    let key = path.join("device.key");
    let mut bytes = fs::read(&key).unwrap();
    bytes[50] ^= 1;
    fs::write(&key, &bytes).unwrap();
    assert!(DeviceIdentity::load_or_create(&path).is_err());
    assert_eq!(fs::read(&key).unwrap(), bytes);
}

#[test]
fn refuses_loose_permissions_and_symlinks() {
    let temp = tempfile::tempdir().unwrap();
    let path = temp.path().join("node");
    DeviceIdentity::load_or_create(&path).unwrap();
    let key = path.join("device.key");
    fs::set_permissions(&key, fs::Permissions::from_mode(0o644)).unwrap();
    assert!(DeviceIdentity::load_or_create(&path).is_err());
    fs::set_permissions(&key, fs::Permissions::from_mode(0o600)).unwrap();
    fs::set_permissions(&path, fs::Permissions::from_mode(0o755)).unwrap();
    assert!(DeviceIdentity::load_or_create(&path).is_err());
    fs::set_permissions(&path, fs::Permissions::from_mode(0o700)).unwrap();
    let alias = temp.path().join("alias");
    symlink(&path, &alias).unwrap();
    assert!(DeviceIdentity::load_or_create(&alias).is_err());
    let moved_key = path.join("moved");
    fs::rename(&key, &moved_key).unwrap();
    symlink(&moved_key, &key).unwrap();
    assert!(DeviceIdentity::load_or_create(&path).is_err());
}
