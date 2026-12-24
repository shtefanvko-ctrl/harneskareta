//! Versioned reference-data manifest. No network, filesystem mutation, or publication.
use crate::{verify, Identity};
use ed25519_dalek::{Signature, VerifyingKey};
use std::io::{self, Read};

const DOMAIN: &[u8] = b"microcore:catalog-manifest:v1\0";
pub const MAX_ENTRIES: usize = 64;
pub const MAX_FILE_BYTES: u64 = 512 * 1024 * 1024;
pub const MAX_ID_LEN: usize = 64;

#[derive(Clone, Debug, Eq, PartialEq)]
pub struct CatalogEntry {
    id: String,
    schema: u32,
    size: u64,
    digest: [u8; 32],
}

impl CatalogEntry {
    pub fn new(id: &str, schema: u32, size: u64, digest: [u8; 32]) -> Option<Self> {
        if id.is_empty() || id.len() > MAX_ID_LEN || schema == 0 || size == 0
            || size > MAX_FILE_BYTES || digest == [0; 32]
            || !id.bytes().all(|b| b.is_ascii_lowercase() || b.is_ascii_digit() || b == b'-')
            || !id.as_bytes()[0].is_ascii_lowercase()
        {
            return None;
        }
        Some(Self { id: id.to_owned(), schema, size, digest })
    }

    pub fn id(&self) -> &str { &self.id }
    pub fn size(&self) -> u64 { self.size }
    pub fn schema(&self) -> u32 { self.schema }
    pub fn digest(&self) -> [u8; 32] { self.digest }

    /// Bounded streaming verification — does not allocate the full data file.
    pub fn matches(&self, input: impl Read) -> io::Result<bool> {
        let (size, digest) = hash_bounded(input, self.size)?;
        Ok(size == self.size && digest == self.digest)
    }

    pub fn from_reader(id: &str, schema: u32, input: impl Read) -> io::Result<Self> {
        let (size, digest) = hash_bounded(input, MAX_FILE_BYTES)?;
        Self::new(id, schema, size, digest)
            .ok_or_else(|| io::Error::new(io::ErrorKind::InvalidData, "invalid catalog entry"))
    }
}

fn hash_bounded(input: impl Read, limit: u64) -> io::Result<(u64, [u8; 32])> {
    let mut bounded = input.take(limit + 1);
    let mut hasher = blake3::Hasher::new();
    let mut buf = [0u8; 32768];
    let mut total = 0u64;
    loop {
        let n = bounded.read(&mut buf)?;
        if n == 0 { break; }
        total += n as u64;
        if total > limit {
            return Err(io::Error::new(io::ErrorKind::InvalidData, "catalog file exceeds permitted size"));
        }
        hasher.update(&buf[..n]);
    }
    Ok((total, *hasher.finalize().as_bytes()))
}

#[derive(Clone, Debug, Eq, PartialEq)]
pub struct Manifest {
    generation: u64,
    entries: Vec<CatalogEntry>,
}

#[derive(Debug, Clone, Copy, Eq, PartialEq)]
pub struct ManifestCheckpoint {
    pub generation: u64,
    pub digest: [u8; 32],
}

impl Manifest {
    pub fn new(generation: u64, mut entries: Vec<CatalogEntry>) -> Option<Self> {
        if generation == 0 || entries.is_empty() || entries.len() > MAX_ENTRIES { return None; }
        entries.sort_by(|a, b| a.id.cmp(&b.id));
        if entries.windows(2).any(|w| w[0].id == w[1].id) { return None; }
        Some(Self { generation, entries })
    }

    pub fn entries(&self) -> &[CatalogEntry] { &self.entries }
    pub fn generation(&self) -> u64 { self.generation }

    /// Canonical ordered, length-prefixed format. No paths or arbitrary URLs.
    pub fn encode(&self) -> Vec<u8> {
        let mut out = DOMAIN.to_vec();
        out.extend_from_slice(&self.generation.to_be_bytes());
        out.push(self.entries.len() as u8);
        for e in &self.entries {
            out.push(e.id.len() as u8);
            out.extend_from_slice(e.id.as_bytes());
            out.extend_from_slice(&e.schema.to_be_bytes());
            out.extend_from_slice(&e.size.to_be_bytes());
            out.extend_from_slice(&e.digest);
        }
        out
    }

    pub fn decode(mut data: &[u8]) -> Option<Self> {
        fn take<'a>(s: &mut &'a [u8], n: usize) -> Option<&'a [u8]> {
            if s.len() < n { return None; }
            let (head, rest) = s.split_at(n);
            *s = rest;
            Some(head)
        }
        if take(&mut data, DOMAIN.len())? != DOMAIN { return None; }
        let generation = u64::from_be_bytes(take(&mut data, 8)?.try_into().ok()?);
        let count = *take(&mut data, 1)?.first()? as usize;
        if count == 0 || count > MAX_ENTRIES { return None; }
        let mut entries: Vec<CatalogEntry> = Vec::with_capacity(count);
        for _ in 0..count {
            let n = *take(&mut data, 1)?.first()? as usize;
            if n == 0 || n > MAX_ID_LEN { return None; }
            let id = std::str::from_utf8(take(&mut data, n)?).ok()?;
            let schema = u32::from_be_bytes(take(&mut data, 4)?.try_into().ok()?);
            let size = u64::from_be_bytes(take(&mut data, 8)?.try_into().ok()?);
            let digest = take(&mut data, 32)?.try_into().ok()?;
            if entries.last().is_some_and(|previous| previous.id() >= id) { return None; }
            entries.push(CatalogEntry::new(id, schema, size, digest)?);
        }
        if !data.is_empty() { return None; }
        Self::new(generation, entries)
    }

    pub fn checkpoint(&self) -> ManifestCheckpoint {
        ManifestCheckpoint { generation: self.generation, digest: crate::digest(&self.encode()) }
    }

    /// Signature uses existing MicroCore signing primitive and a distinct manifest domain.
    pub fn sign(&self, identity: &Identity) -> Signature { identity.sign(&self.encode()) }

    /// The caller supplies a previously pinned catalog-owner key and last verified checkpoint.
    /// Same-generation changes and rollbacks are not accepted.
    pub fn verify_trusted(&self, pinned: &VerifyingKey, signature: &Signature,
        previous: Option<ManifestCheckpoint>) -> bool {
        let next = self.checkpoint();
        if previous.is_some_and(|p| next.generation < p.generation ||
            (next.generation == p.generation && next.digest != p.digest)) { return false; }
        verify(pinned, &self.encode(), signature)
    }

    /// Only changed files need downloading; removed entries are deliberately NOT deleted here.
    pub fn missing_or_changed<'a>(&'a self, previous: &Manifest) -> Vec<&'a CatalogEntry> {
        self.entries.iter().filter(|entry| !previous.entries.iter().any(|old| old == *entry)).collect()
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    fn e(id: &str, text: &[u8]) -> CatalogEntry { CatalogEntry::from_reader(id, 1, text).unwrap() }
    #[test]
    fn roundtrip_and_signature_are_bound_to_files_and_owner() {
        let id = Identity::generate();
        let m = Manifest::new(1, vec![e("z-table",b"two"),e("a-table",b"one")]).unwrap();
        assert_eq!(m.entries()[0].id(), "a-table");
        assert_eq!(Manifest::decode(&m.encode()), Some(m.clone()));
        let sig = m.sign(&id);
        assert!(m.verify_trusted(&id.public_key(), &sig, None));
        assert!(!m.verify_trusted(&Identity::generate().public_key(), &sig, None));
        let changed = Manifest::new(1, vec![e("a-table",b"new")]).unwrap();
        assert!(!changed.verify_trusted(&id.public_key(), &sig, None));
        assert!(!changed.verify_trusted(&id.public_key(), &changed.sign(&id), Some(m.checkpoint())));
        let newer = Manifest::new(2, m.entries().to_vec()).unwrap();
        assert!(newer.verify_trusted(&id.public_key(), &newer.sign(&id), Some(m.checkpoint())));
        assert!(!m.verify_trusted(&id.public_key(), &sig, Some(newer.checkpoint())));
    }
    #[test]
    fn rejects_malformed_and_duplicate_entries() {
        assert!(CatalogEntry::new("../key",1,1,[1;32]).is_none());
        assert!(CatalogEntry::new("table",0,1,[1;32]).is_none());
        assert!(CatalogEntry::new("table",1,MAX_FILE_BYTES+1,[1;32]).is_none());
        assert!(Manifest::new(0,vec![e("table",b"a")]).is_none());
        assert!(Manifest::new(1,vec![e("table",b"a"),e("table",b"b")]).is_none());
        let m=Manifest::new(1,vec![e("table",b"a")]).unwrap();
        let mut bytes=m.encode(); bytes.push(0);
        assert!(Manifest::decode(&bytes).is_none());
        bytes.pop(); bytes.pop(); assert!(Manifest::decode(&bytes).is_none());
    }
    #[test]
    fn checks_bytes_and_delta_without_removing_old_data() {
        let old = Manifest::new(1,vec![e("a",b"same"),e("b",b"old"),e("c",b"kept")]).unwrap();
        let new = Manifest::new(2,vec![e("a",b"same"),e("b",b"new")]).unwrap();
        assert_eq!(new.missing_or_changed(&old).iter().map(|e|e.id()).collect::<Vec<_>>(),vec!["b"]);
        assert!(new.entries()[0].matches(&b"same"[..]).unwrap());
        assert!(!new.entries()[0].matches(&b"xxxx"[..]).unwrap());
        assert!(!new.entries()[0].matches(&b"s"[..]).unwrap());
        assert!(new.entries()[0].matches(&b"same!"[..]).is_err());
        assert_eq!(old.entries().len(),3);
    }
}
