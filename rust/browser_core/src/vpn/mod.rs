pub mod config;
pub mod dns_only;
pub mod full;
pub mod packet;
pub mod target;

pub use config::{parse_config, VpnConfig, VpnError, VpnMode};
pub use dns_only::{answer_dns_query, run_dns_tunnel};
pub use full::run_full_tunnel;
pub use packet::{build_ipv4_udp_reply, parse_ipv4_udp_dns_query, DnsDatagram};
pub use target::is_tunnelable;

#[cfg(unix)]
pub use std::os::fd::OwnedFd;

#[cfg(not(unix))]
#[derive(Debug)]
pub struct OwnedFd(pub i32);
