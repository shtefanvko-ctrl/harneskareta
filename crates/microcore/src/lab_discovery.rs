//! Local address hints for an already pinned identity. Never a trust source.
use crate::{lan_trial::ipv4, transport::failure};
use futures_util::StreamExt;
use iroh::{address_lookup::AddressLookup, EndpointAddr, EndpointId};
use iroh_mdns_address_lookup::MdnsAddressLookup;
use std::{io, net::SocketAddrV4, time::Duration};

const SERVICE: &str = "microcore-lab";
pub(crate) const ORDER_SERVICE: &str = "microcore-order";
const LOOKUP_WINDOW: Duration = Duration::from_secs(4);

#[cfg(target_os = "linux")]
pub(crate) fn advertise(id: EndpointId, addr: SocketAddrV4) -> io::Result<MdnsAddressLookup> {
    advertise_for(SERVICE, id, addr)
}

#[cfg(target_os = "linux")]
pub(crate) fn advertise_for(
    service: &str,
    id: EndpointId,
    addr: SocketAddrV4,
) -> io::Result<MdnsAddressLookup> {
    use iroh::{address_lookup::EndpointData, TransportAddr};
    let lookup = builder(service)
        .advertise(true)
        .build(id)
        .map_err(failure)?;
    // Only this lab listener's address; no public fallback, phone ID, or content.
    lookup.publish(&EndpointData::from_iter([TransportAddr::Ip(addr.into())]));
    Ok(lookup)
}

fn builder(service: &str) -> iroh_mdns_address_lookup::MdnsAddressLookupBuilder {
    MdnsAddressLookup::builder()
        .service_name(service)
        .advertise(false)
}

fn candidate(addr: EndpointAddr, peer: EndpointId, old: SocketAddrV4) -> Option<SocketAddrV4> {
    if addr.id != peer {
        return None;
    }
    addr.ip_addrs()
        .filter_map(|hint| ipv4(&hint.to_string()).ok())
        .find(|hint| *hint != old)
}

pub(crate) async fn resolve(
    local: EndpointId,
    peer: EndpointId,
    old: SocketAddrV4,
) -> io::Result<SocketAddrV4> {
    resolve_for(SERVICE, local, peer, old).await
}

pub(crate) async fn resolve_for(
    service: &str,
    local: EndpointId,
    peer: EndpointId,
    old: SocketAddrV4,
) -> io::Result<SocketAddrV4> {
    let lookup = builder(service).build(local).map_err(failure)?;
    let mut hints = lookup
        .resolve(peer)
        .ok_or_else(|| io::Error::other("mDNS cannot resolve this peer"))?;
    tokio::time::timeout(LOOKUP_WINDOW, async {
        // Bound the work even when the LAN announces repetitive or invalid hints.
        for _ in 0..8 {
            match hints.next().await {
                Some(Ok(hint)) => {
                    if let Some(next) = candidate(hint.into_endpoint_addr(), peer, old) {
                        return Ok(next);
                    }
                }
                Some(Err(_)) => {}
                None => break,
            }
        }
        Err(io::Error::new(
            io::ErrorKind::NotFound,
            "no new private address for the pinned peer",
        ))
    })
    .await?
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::Identity;

    fn identity() -> EndpointId {
        EndpointId::from_bytes(Identity::generate().public_key().as_bytes()).unwrap()
    }

    #[test]
    fn hints_cannot_replace_the_id_or_select_public_addresses() {
        let known = identity();
        let other = identity();
        let old = "192.168.4.1:9933".parse().unwrap();
        let new: SocketAddrV4 = "192.168.4.2:9933".parse().unwrap();
        assert_eq!(
            candidate(
                EndpointAddr::new(other).with_ip_addr(new.into()),
                known,
                old
            ),
            None
        );
        let invalid = EndpointAddr::new(known)
            .with_ip_addr("8.8.8.8:9933".parse().unwrap())
            .with_ip_addr("[::1]:9933".parse().unwrap())
            .with_ip_addr(old.into());
        assert_eq!(candidate(invalid.clone(), known, old), None);
        assert_eq!(
            candidate(invalid.with_ip_addr(new.into()), known, old),
            Some(new)
        );
    }

    #[cfg(target_os = "linux")]
    #[tokio::test]
    #[ignore = "requires local multicast sockets"]
    async fn published_private_address_is_discoverable_by_pinned_id() {
        let known = identity();
        let local = identity();
        let old = "192.168.4.1:9933".parse().unwrap();
        let new = "192.168.4.2:9933".parse().unwrap();
        let _owned = advertise(known, new).unwrap();
        assert_eq!(resolve(local, known, old).await.unwrap(), new);
    }
}
