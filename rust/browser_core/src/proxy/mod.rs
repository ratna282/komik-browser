pub mod http_connect;
pub mod socks5;

use serde::{Deserialize, Serialize};
use std::time::Duration;
use thiserror::Error;
use tokio::net::TcpStream;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ProxyConfig {
    #[serde(rename = "type")]
    pub kind: String,
    pub host: String,
    pub port: u16,
    pub username: Option<String>,
    pub password: Option<String>,
}

#[derive(Debug, Error)]
pub enum ProxyError {
    #[error("Jenis proxy tidak didukung: {0}")]
    Unsupported(String),
    #[error("Koneksi ditolak proxy (kode {0})")]
    Rejected(u8),
    #[error("Autentikasi proxy gagal")]
    AuthFailed,
    #[error("Proxy tidak merespons: {0}")]
    Protocol(String),
    #[error("Gagal terhubung ke proxy: {0}")]
    Network(String),
    #[error("Proxy tidak merespons (timeout)")]
    Timeout,
    #[error("Proxy menolak koneksi: {0}")]
    HttpStatus(String),
}

pub async fn connect_via(
    proxy: &ProxyConfig,
    target_host: &str,
    target_port: u16,
    timeout: Duration,
) -> Result<TcpStream, ProxyError> {
    match proxy.kind.to_ascii_lowercase().as_str() {
        "http" => http_connect::connect(proxy, target_host, target_port, timeout).await,
        "socks5" => socks5::connect(proxy, target_host, target_port, timeout).await,
        other => Err(ProxyError::Unsupported(other.to_string())),
    }
}

pub(crate) async fn connect_tcp(
    proxy: &ProxyConfig,
    timeout: Duration,
) -> Result<TcpStream, ProxyError> {
    match tokio::time::timeout(timeout, TcpStream::connect((proxy.host.trim(), proxy.port))).await
    {
        Ok(Ok(stream)) => {
            let _ = stream.set_nodelay(true);
            Ok(stream)
        }
        Ok(Err(e)) => Err(ProxyError::Network(e.to_string())),
        Err(_) => Err(ProxyError::Timeout),
    }
}
