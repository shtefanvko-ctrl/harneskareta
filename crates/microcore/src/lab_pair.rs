//! Expiring LAN invitation, separate from the journal protocols.
use crate::{
    device::DeviceIdentity,
    lan_trial::{ipv4, peer_id},
    transport::{failure, ProbeNode},
};
use iroh::{EndpointAddr, EndpointId};
use std::{
    io,
    net::{Ipv4Addr, SocketAddrV4},
    path::Path,
    time::Duration,
};
use tokio::time::timeout;
use zeroize::Zeroizing;

pub(crate) const ALPN: &[u8] = b"microcore/lab-pair/1";
const WAIT: Duration = Duration::from_secs(90);
const TOKEN_SIZE: usize = 32;

fn invalid() -> io::Error {
    io::Error::new(
        io::ErrorKind::InvalidInput,
        "invalid LAN pairing invitation",
    )
}

fn token(input: &str) -> io::Result<Zeroizing<[u8; TOKEN_SIZE]>> {
    if input.len() != 2 * TOKEN_SIZE || !input.bytes().all(|b| b.is_ascii_hexdigit()) {
        return Err(invalid());
    }
    let mut out = Zeroizing::new([0; TOKEN_SIZE]);
    for (i, byte) in out.iter_mut().enumerate() {
        *byte = u8::from_str_radix(&input[i * 2..i * 2 + 2], 16).map_err(failure)?;
    }
    Ok(out)
}

pub fn join(state: &Path, remote: &str, address: &str, invitation: &str) -> io::Result<()> {
    let peer = peer_id(remote)?;
    let address = ipv4(address)?;
    let secret = token(invitation)?;
    let device = DeviceIdentity::load_or_create(state)?;
    tokio::runtime::Builder::new_current_thread()
        .enable_all()
        .build()?
        .block_on(join_peer(&device, peer, address, &secret))
}

async fn join_peer(
    device: &DeviceIdentity,
    server: EndpointId,
    address: SocketAddrV4,
    secret: &[u8; TOKEN_SIZE],
) -> io::Result<()> {
    if device.public_key().as_bytes() == server.as_bytes() {
        return Err(invalid());
    }
    let mut node = ProbeNode::bind_for(
        device,
        SocketAddrV4::new(Ipv4Addr::UNSPECIFIED, 0).into(),
        vec![server],
        None,
        ALPN,
    )
    .await?;
    let result = async {
        let conn = node
            .connect_authorized(EndpointAddr::new(server).with_ip_addr(address.into()), ALPN)
            .await?;
        let result = timeout(WAIT, async {
            let (mut send, mut recv) = conn.open_bi().await.map_err(failure)?;
            send.write_all(secret).await.map_err(failure)?;
            send.finish().map_err(failure)?;
            if recv.read_to_end(1).await.map_err(failure)? == [1] {
                Ok(())
            } else {
                Err(io::Error::new(
                    io::ErrorKind::PermissionDenied,
                    "Pairing not approved",
                ))
            }
        })
        .await;
        conn.close(0u32.into(), b"pair done");
        result?
    }
    .await;
    node.close().await;
    result
}

#[cfg(target_os = "linux")]
mod linux {
    use super::*;
    use iroh::endpoint::Connection;
    use rand_core::{OsRng, RngCore};
    use std::{
        fs::File,
        io::{BufRead, Read, Write},
        process::{Command, Stdio},
    };
    use subtle::ConstantTimeEq;
    use tokio::time::{timeout_at, Instant};

    const FILE: &str = "lab-paired-peer";

    fn hex(bytes: &[u8]) -> String {
        use std::fmt::Write;
        let mut text = String::with_capacity(bytes.len() * 2);
        for byte in bytes {
            write!(text, "{byte:02x}").expect("hex");
        }
        text
    }

    pub(crate) fn saved_peer(state: &Path) -> io::Result<Option<EndpointId>> {
        use rustix::fs::{open, Mode, OFlags};
        let fd = match open(
            state.join(FILE),
            OFlags::RDONLY | OFlags::NOFOLLOW | OFlags::NONBLOCK | OFlags::CLOEXEC,
            Mode::empty(),
        ) {
            Ok(fd) => fd,
            Err(e) if e == rustix::io::Errno::NOENT => return Ok(None),
            Err(e) => return Err(e.into()),
        };
        let file = File::from(fd);
        if !file.metadata()?.is_file() || file.metadata()?.len() != 64 {
            return Err(invalid());
        }
        let mut text = String::new();
        file.take(65).read_to_string(&mut text)?;
        peer_id(&text).map(Some)
    }

    fn persist(state: &Path, peer: EndpointId) -> io::Result<()> {
        let mut tmp = tempfile::NamedTempFile::new_in(state)?;
        tmp.write_all(hex(peer.as_bytes()).as_bytes())?;
        tmp.as_file().sync_all()?;
        tmp.persist_noclobber(state.join(FILE))
            .map_err(|e| e.error)?;
        File::open(state)?.sync_all()
    }

    fn show_qr(value: &str) -> io::Result<()> {
        let mut child = Command::new("qrencode")
            .args(["-t", "ANSIUTF8"])
            .stdin(Stdio::piped())
            .spawn()?;
        child
            .stdin
            .take()
            .ok_or_else(|| io::Error::other("qrencode stdin missing"))?
            .write_all(value.as_bytes())?;
        if !child.wait()?.success() {
            return Err(io::Error::other("qrencode failed"));
        }
        Ok(())
    }

    async fn take_invite(
        node: &mut ProbeNode,
        secret: &[u8; TOKEN_SIZE],
        deadline: Instant,
    ) -> io::Result<(Connection, iroh::endpoint::SendStream)> {
        for _ in 0..8 {
            let conn = match timeout_at(deadline, node.accept_identity_only()).await {
                Ok(Ok(conn)) => conn,
                Ok(Err(e)) if e.kind() == io::ErrorKind::TimedOut => continue,
                Ok(Err(e)) => return Err(e),
                Err(e) => return Err(e.into()),
            };
            let request = timeout(Duration::from_secs(2), async {
                let (send, mut recv) = conn.accept_bi().await.map_err(failure)?;
                let token = Zeroizing::new(recv.read_to_end(TOKEN_SIZE).await.map_err(failure)?);
                if token.len() != TOKEN_SIZE || !bool::from(token.as_slice().ct_eq(secret)) {
                    return Err(invalid());
                }
                Ok::<_, io::Error>(send)
            })
            .await;
            if let Ok(Ok(send)) = request {
                if Instant::now() < deadline {
                    // Move the listener and stop accepting: one valid request consumes the invitation,
                    // even if the operator subsequently rejects it.
                    return Ok((conn, send));
                }
            }
            conn.close(1u32.into(), b"invalid invitation");
        }
        Err(invalid())
    }

    async fn decision(
        state: &Path,
        conn: Connection,
        mut send: iroh::endpoint::SendStream,
        approved: bool,
    ) -> io::Result<()> {
        if approved {
            persist(state, conn.remote_id())?;
        }
        timeout(Duration::from_secs(2), async {
            send.write_all(&[u8::from(approved)])
                .await
                .map_err(failure)?;
            send.finish().map_err(failure)?;
            conn.closed().await;
            Ok(())
        })
        .await?
    }

    pub async fn pair_window(state: &Path, input: &str) -> io::Result<()> {
        let address = ipv4(input)?;
        let device = DeviceIdentity::load_or_create(state)?;
        if let Some(peer) = saved_peer(state)? {
            show_qr(&format!(
                "microcore://lan/v1/{}?route={address}",
                hex(device.public_key().as_bytes())
            ))?;
            return crate::lan_trial::offer_window(state, input, &hex(peer.as_bytes())).await;
        }
        let mut secret = Zeroizing::new([0u8; TOKEN_SIZE]);
        OsRng.try_fill_bytes(secret.as_mut()).map_err(failure)?;
        let mut node = ProbeNode::bind_for(&device, address.into(), vec![], None, ALPN).await?;
        let url = Zeroizing::new(format!(
            "microcore://pair/v1/{}?route={address}&token={}",
            hex(node.id().as_bytes()),
            hex(secret.as_ref())
        ));
        show_qr(&url)?;
        println!("Приглашение на 90 секунд. Сканируй только своим телефоном.");
        let deadline = Instant::now() + WAIT;
        let (conn, send) = take_invite(&mut node, &secret, deadline).await?;
        let peer = conn.remote_id();
        println!(
            "Запрос телефона: {}. Сверь ID с экраном APK. Разрешить? [yes/no]",
            hex(peer.as_bytes())
        );
        io::stdout().flush()?;
        let (notify, response) = tokio::sync::oneshot::channel();
        std::thread::spawn(move || {
            let mut input = String::new();
            let accepted =
                io::stdin().lock().take(32).read_line(&mut input).is_ok() && input.trim() == "yes";
            let _ = notify.send(accepted);
        });
        let allowed = matches!(timeout_at(deadline, response).await, Ok(Ok(true)));
        let accepted = decision(state, conn, send, allowed).await;
        node.close().await;
        accepted?;
        if allowed {
            println!("Телефон подтверждён. Включаю тестовый журнал.");
            crate::lan_trial::offer_window(state, input, &hex(peer.as_bytes())).await?;
        }
        Ok(())
    }

    #[cfg(test)]
    mod tests {
        use super::*;
        #[tokio::test]
        async fn authenticated_pair_persists_only_after_approval() {
            let root = tempfile::tempdir().unwrap();
            let state = root.path().join("linux");
            let linux = DeviceIdentity::load_or_create(&state).unwrap();
            let phone = DeviceIdentity::load_or_create(root.path().join("phone")).unwrap();
            let phone_id = EndpointId::from_bytes(phone.public_key().as_bytes()).unwrap();
            for approved in [false, true] {
                let mut listener =
                    ProbeNode::bind_for(&linux, "127.0.0.1:0".parse().unwrap(), vec![], None, ALPN)
                        .await
                        .unwrap();
                let std::net::SocketAddr::V4(route) = listener.sockets()[0] else {
                    panic!("IPv4")
                };
                let server = listener.id();
                let (result, ()) =
                    tokio::join!(join_peer(&phone, server, route, &[7; 32]), async {
                        let (conn, stream) = take_invite(
                            &mut listener,
                            &[7; 32],
                            Instant::now() + Duration::from_secs(20),
                        )
                        .await
                        .unwrap();
                        assert_eq!(conn.remote_id(), phone_id);
                        assert!(saved_peer(&state).unwrap().is_none());
                        if approved {
                            tokio::time::sleep(Duration::from_millis(10_200)).await;
                        }
                        decision(&state, conn, stream, approved).await.unwrap();
                    });
                assert_eq!(result.is_ok(), approved);
                assert_eq!(saved_peer(&state).unwrap(), approved.then_some(phone_id));
                listener.close().await;
            }
            assert!(
                persist(&state, phone_id).is_err(),
                "never replace paired ID silently"
            );
        }

        #[tokio::test]
        async fn invalid_token_and_expired_invitation_never_pair() {
            let root = tempfile::tempdir().unwrap();
            let linux = DeviceIdentity::load_or_create(root.path().join("linux")).unwrap();
            let phone = DeviceIdentity::load_or_create(root.path().join("phone")).unwrap();
            let mut server =
                ProbeNode::bind_for(&linux, "127.0.0.1:0".parse().unwrap(), vec![], None, ALPN)
                    .await
                    .unwrap();
            let std::net::SocketAddr::V4(addr) = server.sockets()[0] else {
                panic!("IPv4")
            };
            let id = server.id();
            let (client, accepted) = tokio::join!(
                join_peer(&phone, id, addr, &[2; 32]),
                take_invite(
                    &mut server,
                    &[1; 32],
                    Instant::now() + Duration::from_millis(250)
                )
            );
            assert!(client.is_err() && accepted.is_err());
            assert!(take_invite(&mut server, &[1; 32], Instant::now())
                .await
                .is_err());
            server.close().await;
        }
    }
}
#[cfg(target_os = "linux")]
pub use linux::pair_window;
#[cfg(target_os = "linux")]
pub(crate) use linux::saved_peer;
