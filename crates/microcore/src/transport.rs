//! One bounded network probe over Iroh. Journal replication is a separate layer.
use crate::device::DeviceIdentity;
use iroh::{
    dns::DnsResolver,
    endpoint::{presets, Connection, QuicTransportConfig, VarInt},
    Endpoint, EndpointAddr, EndpointId, RelayMode,
};
use std::{io, net::SocketAddr, time::Duration};
use tokio::time::timeout;

pub use iroh::RelayUrl;

const ALPN: &[u8] = b"microcore/probe/1";
const REQUEST: &[u8] = b"MC-PING";
const RESPONSE: &[u8] = b"MC-PONG";
pub(crate) const EXCHANGE_TIMEOUT: Duration = Duration::from_secs(10);
const WAIT_TIMEOUT: Duration = Duration::from_secs(30);
const MAX_PEERS: usize = 64;

#[cfg(target_os = "linux")]
pub(crate) enum CatalogAcceptError {
    Idle,
    Peer(io::Error),
    Closed(io::Error),
}

pub struct ProbeNode {
    endpoint: Endpoint,
    allowed: Vec<EndpointId>,
}

pub(crate) fn failure(err: impl std::fmt::Display) -> io::Error {
    io::Error::other(err.to_string())
}

fn denied() -> io::Error {
    io::Error::new(io::ErrorKind::PermissionDenied, "peer ID is not allowed")
}

impl ProbeNode {
    /// By default no relay or discovery is enabled. A relay is an explicit
    /// operator choice; it does not change the authenticated peer allowlist.
    pub async fn bind(
        identity: &DeviceIdentity,
        addr: SocketAddr,
        allowed: Vec<EndpointId>,
        relay: Option<RelayUrl>,
    ) -> io::Result<Self> {
        Self::bind_for(identity, addr, allowed, relay, ALPN).await
    }

    pub(crate) async fn bind_for(
        identity: &DeviceIdentity,
        addr: SocketAddr,
        allowed: Vec<EndpointId>,
        relay: Option<RelayUrl>,
        protocol: &[u8],
    ) -> io::Result<Self> {
        if allowed.len() > MAX_PEERS {
            return Err(io::Error::new(
                io::ErrorKind::InvalidInput,
                "too many allowed peers",
            ));
        }
        let idle_ms = if protocol == crate::lab_pair::ALPN {
            // Operator approval may take longer than an ordinary data exchange.
            95_000
        } else {
            10_000
        };
        // Catalog payloads are bounded at 64 KiB; keep one stream and a bounded
        // window, independently from the tiny probe/journal configuration.
        let catalog = protocol == crate::catalog_transport::ALPN;
        let stream_window = if catalog { 128 * 1024u32 } else { 1024u32 };
        let connection_window = if catalog { 256 * 1024u32 } else { 4096u32 };
        let transport = QuicTransportConfig::builder()
            .max_concurrent_bidi_streams(1u32.into())
            .max_concurrent_uni_streams(0u32.into())
            .stream_receive_window(stream_window.into())
            .receive_window(connection_window.into())
            .send_window(u64::from(connection_window))
            .datagram_receive_buffer_size(None)
            .datagram_send_buffer_size(0)
            .max_idle_timeout(Some(VarInt::from_u32(idle_ms).into()))
            .build();
        let literal_routes_only = relay.is_none();
        let mut builder = Endpoint::builder(presets::Minimal)
            .clear_ip_transports()
            .bind_addr(addr)
            .map_err(failure)?
            .relay_mode(relay.map_or(RelayMode::Disabled, |url| RelayMode::custom([url])))
            .transport_config(transport)
            .secret_key(identity.transport_key())
            .alpns(vec![protocol.to_vec()]);
        if catalog && literal_routes_only {
            // Catalog LAN service must not initiate gateway port mapping or optional
            // external connectivity probes. Other ALPNs retain existing behaviour.
            builder = builder
                .portmapper_config(iroh::endpoint::PortmapperConfig::Disabled)
                .net_report_config(iroh::endpoint::NetReportConfig::minimal());
        }
        if literal_routes_only {
            // No hostname lookup or public fallback for literal IP-only routes.
            // Android does not need a JVM context to read DNS in this mode.
            builder = builder.dns_resolver(DnsResolver::builder().disable_fallback().build());
        }
        let endpoint = builder.bind().await.map_err(failure)?;
        Ok(Self { endpoint, allowed })
    }

    pub fn id(&self) -> EndpointId {
        self.endpoint.id()
    }

    pub fn sockets(&self) -> Vec<SocketAddr> {
        self.endpoint.bound_sockets()
    }

    pub(crate) async fn accept_authorized(&mut self) -> io::Result<Connection> {
        let connection = self.accept_identity_only().await?;
        if !self.allowed.contains(&connection.remote_id()) {
            connection.close(1u32.into(), b"peer not allowed");
            return Err(denied());
        }
        Ok(connection)
    }

    // Catalog-only: distinguish an idle listen timeout from a peer/handshake
    // failure. Preserve the existing probe/pair/journal APIs and behavior.
    #[cfg(target_os = "linux")]
    pub(crate) async fn accept_catalog(&mut self) -> Result<Connection, CatalogAcceptError> {
        self.accept_catalog_with_wait(WAIT_TIMEOUT).await
    }

    #[cfg(target_os = "linux")]
    async fn accept_catalog_with_wait(&mut self, wait: Duration) -> Result<Connection, CatalogAcceptError> {
        let incoming = match timeout(wait, self.endpoint.accept()).await {
            Err(_) => return Err(CatalogAcceptError::Idle),
            Ok(None) => return Err(CatalogAcceptError::Closed(io::Error::new(
                io::ErrorKind::NotConnected, "endpoint closed"))),
            Ok(Some(incoming)) => incoming,
        };
        let connection = timeout(EXCHANGE_TIMEOUT, incoming)
            .await
            .map_err(|e| CatalogAcceptError::Peer(e.into()))?
            .map_err(|e| CatalogAcceptError::Peer(failure(e)))?;
        if !self.allowed.contains(&connection.remote_id()) {
            connection.close(1u32.into(), b"peer not allowed");
            return Err(CatalogAcceptError::Peer(denied()));
        }
        Ok(connection)
    }

    // Only pairing calls this directly, on its separate ALPN; no journal is exposed.
    pub(crate) async fn accept_identity_only(&mut self) -> io::Result<Connection> {
        let incoming = timeout(WAIT_TIMEOUT, self.endpoint.accept())
            .await?
            .ok_or_else(|| io::Error::new(io::ErrorKind::NotConnected, "endpoint closed"))?;
        let connection = timeout(EXCHANGE_TIMEOUT, incoming)
            .await?
            .map_err(failure)?;
        Ok(connection)
    }

    pub(crate) async fn connect_authorized(
        &mut self,
        route: EndpointAddr,
        protocol: &[u8],
    ) -> io::Result<Connection> {
        if !self.allowed.contains(&route.id) {
            return Err(denied());
        }
        timeout(EXCHANGE_TIMEOUT, self.endpoint.connect(route, protocol))
            .await?
            .map_err(failure)
    }

    /// Serve at most one connection and one fixed-size request.
    pub async fn serve_once(&mut self) -> io::Result<EndpointId> {
        let connection = self.accept_authorized().await?;
        let peer = connection.remote_id();
        timeout(EXCHANGE_TIMEOUT, async {
            let (mut send, mut recv) = connection.accept_bi().await.map_err(failure)?;
            if recv.read_to_end(REQUEST.len()).await.map_err(failure)? != REQUEST {
                connection.close(2u32.into(), b"unknown request");
                return Err(io::Error::new(
                    io::ErrorKind::InvalidData,
                    "unknown request",
                ));
            }
            send.write_all(RESPONSE).await.map_err(failure)?;
            send.finish().map_err(failure)?;
            // Give the QUIC stream time to deliver the response before drop.
            // The client closes after reading it.
            connection.closed().await;
            Ok(peer)
        })
        .await?
    }

    /// Each probe uses a fresh connection; callers may retry explicitly after failure.
    pub async fn probe(&mut self, route: EndpointAddr) -> io::Result<()> {
        let connection = self.connect_authorized(route, ALPN).await?;
        timeout(EXCHANGE_TIMEOUT, async {
            let (mut send, mut recv) = connection.open_bi().await.map_err(failure)?;
            send.write_all(REQUEST).await.map_err(failure)?;
            send.finish().map_err(failure)?;
            let response = recv.read_to_end(RESPONSE.len()).await.map_err(failure)?;
            connection.close(0u32.into(), b"complete");
            if response != RESPONSE {
                return Err(io::Error::new(
                    io::ErrorKind::InvalidData,
                    "invalid response",
                ));
            }
            Ok(())
        })
        .await?
    }

    pub async fn close(self) {
        self.endpoint.close().await;
    }
}


#[cfg(all(test,target_os="linux"))]
mod catalog_accept_tests {
    use super::*;
    #[tokio::test]
    async fn idle_catalog_accept_is_distinct() {
        let dir=tempfile::tempdir().unwrap();
        let owner=DeviceIdentity::load_or_create(&dir.path().join("owner")).unwrap();
        let mut node=ProbeNode::bind_for(&owner,"127.0.0.1:0".parse().unwrap(),vec![],None,crate::catalog_transport::ALPN).await.unwrap();
        assert!(matches!(node.accept_catalog_with_wait(Duration::from_millis(5)).await,Err(CatalogAcceptError::Idle)));
        node.close().await;
    }
}
