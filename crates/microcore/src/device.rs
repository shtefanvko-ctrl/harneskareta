//! Persistent Linux/Android test-node identity. This does not represent a user account.
use crate::Identity;
use ed25519_dalek::{SigningKey, VerifyingKey};
use rustix::{
    fs::{open, openat, Mode, OFlags},
    process::geteuid,
};
use std::{
    fs::{DirBuilder, File, Metadata},
    io::{self, Read, Write},
    os::unix::fs::{DirBuilderExt, MetadataExt},
    path::Path,
};
use tempfile::Builder;
use zeroize::Zeroizing;

const NAME: &str = "device.key";
const HEADER: &[u8; 8] = b"MCDEV1\0\0";
const LENGTH: usize = 72;

pub struct DeviceIdentity(Identity);

fn denied(reason: &str) -> io::Error {
    io::Error::new(io::ErrorKind::PermissionDenied, reason)
}

fn invalid(reason: &str) -> io::Error {
    io::Error::new(io::ErrorKind::InvalidData, reason)
}

fn private(meta: &Metadata, mode: u32) -> bool {
    meta.uid() == geteuid().as_raw() && (meta.mode() & 0o7777) == mode
}

impl DeviceIdentity {
    /// `state_dir` must be under a trusted parent controlled by the local operator.
    /// Unix permissions protect against other unprivileged users, not root or
    /// processes of the same user. This test-node backend is not encrypted at rest.
    pub fn load_or_create(state_dir: impl AsRef<Path>) -> io::Result<Self> {
        let path = state_dir.as_ref();
        let created = match DirBuilder::new().mode(0o700).create(path) {
            Ok(()) => true,
            Err(e) if e.kind() == io::ErrorKind::AlreadyExists => false,
            Err(e) => return Err(e),
        };
        let dir = Self::state_directory(path)?;
        if created {
            let parent = path
                .parent()
                .filter(|p| !p.as_os_str().is_empty())
                .unwrap_or(Path::new("."));
            File::open(parent)?.sync_all()?;
        }

        match Self::read(&dir) {
            Ok(identity) => return Ok(identity),
            Err(e) if e.kind() == io::ErrorKind::NotFound => {}
            Err(e) => return Err(e),
        }

        let identity = Self(Identity::generate());
        let seed = Zeroizing::new(identity.0 .0.to_bytes());
        let mut file = Builder::new().prefix("device.key.tmp-").tempfile_in(path)?;
        if !private(&file.as_file().metadata()?, 0o600) {
            return Err(denied("temporary device key must be private"));
        }
        file.write_all(HEADER)?;
        file.write_all(seed.as_ref())?;
        file.write_all(identity.public_key().as_bytes())?;
        file.as_file().sync_all()?;
        match file.persist_noclobber(path.join(NAME)) {
            Ok(_) => {
                dir.sync_all()?;
                Ok(identity)
            }
            Err(e) if e.error.kind() == io::ErrorKind::AlreadyExists => {
                // Another process published a complete key. Never overwrite it.
                let existing = Self::read(&dir)?;
                dir.sync_all()?;
                Ok(existing)
            }
            Err(e) => Err(e.error),
        }
    }

    pub(crate) fn load_existing(path: &Path) -> io::Result<Self> {
        Self::read(&Self::state_directory(path)?)
    }

    fn state_directory(path: &Path) -> io::Result<File> {
        let flags = OFlags::RDONLY | OFlags::DIRECTORY | OFlags::NOFOLLOW | OFlags::CLOEXEC;
        let dir = File::from(open(path, flags, Mode::empty()).map_err(io::Error::from)?);
        if !private(&dir.metadata()?, 0o700) {
            return Err(denied(
                "device state directory must be owned by the process user and mode 0700",
            ));
        }
        Ok(dir)
    }

    fn read(dir: &File) -> io::Result<Self> {
        let flags = OFlags::RDONLY | OFlags::NOFOLLOW | OFlags::NONBLOCK | OFlags::CLOEXEC;
        let mut file =
            File::from(openat(dir, NAME, flags, Mode::empty()).map_err(io::Error::from)?);
        let meta = file.metadata()?;
        if !meta.is_file() || meta.nlink() != 1 || !private(&meta, 0o600) {
            return Err(denied(
                "device key must be an owned regular file with mode 0600 and no aliases",
            ));
        }
        if meta.len() != LENGTH as u64 {
            return Err(invalid("invalid device key file length"));
        }
        let mut bytes = Zeroizing::new([0u8; LENGTH]);
        file.read_exact(bytes.as_mut())?;
        if &bytes[..8] != HEADER {
            return Err(invalid("unknown device key format"));
        }
        let seed: &[u8; 32] = bytes[8..40].try_into().expect("fixed file format");
        let key = SigningKey::from_bytes(seed);
        if key.verifying_key().as_bytes() != &bytes[40..] {
            return Err(invalid("device key does not match its stored public key"));
        }
        Ok(Self(Identity(key)))
    }

    pub(crate) fn transport_key(&self) -> iroh::SecretKey {
        let seed = Zeroizing::new(self.0 .0.to_bytes());
        iroh::SecretKey::from_bytes(&seed)
    }

    pub fn sign_entity(
        &self,
        event: &crate::protocol::EntityEvent,
        sequence: u64,
        previous: [u8; 32],
    ) -> Result<crate::Event, crate::protocol::EventError> {
        event.sign(&self.0, sequence, previous)
    }

    #[cfg(target_os = "linux")]
    pub(crate) fn sign_catalog_manifest(
        &self,
        manifest: &crate::catalog_manifest::Manifest,
    ) -> ed25519_dalek::Signature {
        manifest.sign(&self.0)
    }

    #[cfg(target_os = "linux")]
    pub(crate) fn sign_catalog_route(&self, wire: &[u8]) -> ed25519_dalek::Signature {
        self.0.sign(wire)
    }

    pub fn public_key(&self) -> VerifyingKey {
        self.0.public_key()
    }
}
