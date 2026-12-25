#[cfg(target_os = "linux")]
mod node_lab;
#[cfg(target_os = "linux")]
#[path = "node_lab/catalog_cli.rs"]
mod catalog_cli;
#[cfg(target_os = "linux")]
#[path = "node_lab/catalog_serve_cli.rs"]
mod catalog_serve_cli;
#[cfg(target_os = "linux")]
#[path = "node_lab/catalog_route_cli.rs"]
mod catalog_route_cli;

#[cfg(target_os = "linux")]
fn main() -> std::process::ExitCode {
    use microcore::device::DeviceIdentity;
    use std::{env, process::ExitCode};

    let argv: Vec<_> = env::args_os().skip(1).collect();
    if argv.first().is_some_and(|v| v == "catalog-manifest") {
        return catalog_cli::run(&argv[1..]);
    }
    if argv.first().is_some_and(|v| v == "catalog-approve-route") {
        return catalog_route_cli::run(&argv[1..]);
    }
    if argv.first().is_some_and(|v| v == "catalog-serve") {
        return catalog_serve_cli::run(&argv[1..]);
    }
    if argv
        .first()
        .and_then(|v| v.to_str())
        .is_some_and(|v| v.starts_with("lab-"))
    {
        return match node_lab::run(argv) {
            Ok(()) => ExitCode::SUCCESS,
            Err(error) => {
                eprintln!("{error}");
                ExitCode::FAILURE
            }
        };
    }
    let mut args = argv.into_iter();
    let (Some(command), Some(dir), None) = (args.next(), args.next(), args.next()) else {
        eprintln!("Usage: microcore-node id STATE_DIRECTORY");
        return ExitCode::from(2);
    };
    if command != "id" {
        eprintln!("Usage: microcore-node id STATE_DIRECTORY");
        return ExitCode::from(2);
    }
    match DeviceIdentity::load_or_create(dir) {
        Ok(identity) => {
            for byte in identity.public_key().as_bytes() {
                print!("{byte:02x}");
            }
            println!();
            ExitCode::SUCCESS
        }
        Err(error) => {
            eprintln!("Cannot open device identity: {error}");
            ExitCode::FAILURE
        }
    }
}

#[cfg(not(target_os = "linux"))]
fn main() -> std::process::ExitCode {
    eprintln!("The MicroCore identity test node currently supports Linux only.");
    std::process::ExitCode::FAILURE
}
