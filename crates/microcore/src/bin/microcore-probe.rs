#[cfg(target_os = "linux")]
#[tokio::main(flavor = "current_thread")]
async fn main() -> std::process::ExitCode {
    if let Err(error) = run().await {
        eprintln!("{error}");
        return std::process::ExitCode::FAILURE;
    }
    std::process::ExitCode::SUCCESS
}

#[cfg(target_os = "linux")]
async fn run() -> Result<(), Box<dyn std::error::Error>> {
    use iroh::{EndpointAddr, EndpointId};
    use microcore::{device::DeviceIdentity, transport::ProbeNode};
    use std::io::Write;

    let args: Vec<_> = std::env::args().skip(1).collect();
    match args.as_slice() {
        [mode, dir, bind, peer] if mode == "listen" => {
            let peer: EndpointId = peer.parse()?;
            let key = DeviceIdentity::load_or_create(dir)?;
            let mut node = ProbeNode::bind(&key, bind.parse()?, vec![peer], None).await?;
            let sockets = node.sockets();
            println!("READY {} {}", node.id(), sockets.first().ok_or("no local socket")?);
            std::io::stdout().flush()?;
            let result = node.serve_once().await;
            node.close().await;
            println!("ACCEPTED {}", result?);
        }
        [mode, dir, bind, peer, addr] if mode == "ping" => {
            let peer: EndpointId = peer.parse()?;
            let target = EndpointAddr::new(peer).with_ip_addr(addr.parse()?);
            let key = DeviceIdentity::load_or_create(dir)?;
            let mut node = ProbeNode::bind(&key, bind.parse()?, vec![peer], None).await?;
            let result = node.probe(target).await;
            node.close().await;
            result?;
            println!("PONG {peer}");
        }
        _ => return Err("Usage: microcore-probe listen STATE_DIR BIND ALLOWED_PEER | microcore-probe ping STATE_DIR BIND PEER PEER_SOCKET".into()),
    }
    Ok(())
}

#[cfg(not(target_os = "linux"))]
fn main() -> std::process::ExitCode {
    eprintln!("The MicroCore transport probe currently supports Linux only.");
    std::process::ExitCode::FAILURE
}
