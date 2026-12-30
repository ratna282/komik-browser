use super::{connect_tcp, ProxyConfig, ProxyError};
use base64::Engine;
use std::time::Duration;
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tokio::net::TcpStream;

const MAX_HEADER_BYTES: usize = 16 * 1024;

pub async fn connect(
    proxy: &ProxyConfig,
    target_host: &str,
    target_port: u16,
    timeout: Duration,
) -> Result<TcpStream, ProxyError> {
    let mut stream = connect_tcp(proxy, timeout).await?;
    match tokio::time::timeout(timeout, handshake(&mut stream, proxy, target_host, target_port))
        .await
    {
        Ok(result) => result.map(|()| stream),
        Err(_) => Err(ProxyError::Timeout),
    }
}

async fn handshake(
    stream: &mut TcpStream,
    proxy: &ProxyConfig,
    target_host: &str,
    target_port: u16,
) -> Result<(), ProxyError> {
    let authority = format!("{target_host}:{target_port}");
    let mut request = format!("CONNECT {authority} HTTP/1.1\r\nHost: {authority}\r\n");
    if let Some(username) = proxy.username.as_deref() {
        let password = proxy.password.as_deref().unwrap_or("");
        let credentials = base64::engine::general_purpose::STANDARD
            .encode(format!("{username}:{password}"));
        request.push_str(&format!("Proxy-Authorization: Basic {credentials}\r\n"));
    }
    request.push_str("\r\n");
    stream.write_all(request.as_bytes()).await.map_err(net)?;

    let mut response = Vec::with_capacity(256);
    let mut byte = [0u8; 1];
    loop {
        stream.read_exact(&mut byte).await.map_err(|e| {
            if e.kind() == std::io::ErrorKind::UnexpectedEof {
                ProxyError::Protocol("Proxy menutup koneksi sebelum merespons".to_string())
            } else {
                ProxyError::Network(e.to_string())
            }
        })?;
        response.push(byte[0]);
        if response.len() > MAX_HEADER_BYTES {
            return Err(ProxyError::Protocol(
                "Header respons proxy terlalu besar".to_string(),
            ));
        }
        if response.ends_with(b"\r\n\r\n") {
            break;
        }
    }

    let text = String::from_utf8_lossy(&response);
    let status_line = text
        .lines()
        .next()
        .unwrap_or("")
        .trim_end_matches('\r')
        .to_string();
    if status_line.contains(" 200") {
        return Ok(());
    }
    if status_line.is_empty() {
        return Err(ProxyError::Protocol("Proxy tidak merespons".to_string()));
    }
    Err(ProxyError::HttpStatus(status_line))
}

fn net(e: std::io::Error) -> ProxyError {
    ProxyError::Network(e.to_string())
}
