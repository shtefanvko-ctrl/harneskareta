#[cfg(target_os = "linux")]
fn main() -> std::process::ExitCode {
    use microcore::device::DeviceIdentity;
    use std::{env, process::ExitCode};

    let mut args = env::args_os().skip(1);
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
