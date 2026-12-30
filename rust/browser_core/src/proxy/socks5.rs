use super::{connect_tcp, ProxyConfig, ProxyError};
use std::time::Duration;
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tokio::net::TcpStream;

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
    let username = proxy.username.as_deref();
    let password = proxy.password.as_deref().unwrap_or("");
    let has_credentials = username.is_some();

    if has_credentials {
        stream
            .write_all(&[0x05, 0x02, 0x00, 0x02])
            .await
            .map_err(net)?;
    } else {
        stream.write_all(&[0x05, 0x01, 0x00]).await.map_err(net)?;
    }

    let mut method_reply = [0u8; 2];
    stream.read_exact(&mut method_reply).await.map_err(net)?;
    if method_reply[0] != 0x05 {
        return Err(ProxyError::Protocol(format!(
            "versi SOCKS5 tidak dikenal: {}",
            method_reply[0]
        )));
    }
    match method_reply[1] {
        0x00 => {}
        0x02 => {
            let user = username.ok_or(ProxyError::AuthFailed)?;
            let user_bytes = user.as_bytes();
            let pass_bytes = password.as_bytes();
            if user_bytes.len() > 255 || pass_bytes.len() > 255 {
                return Err(ProxyError::AuthFailed);
            }
            let mut auth = Vec::with_capacity(3 + user_bytes.len() + pass_bytes.len());
            auth.push(0x01);
            auth.push(user_bytes.len() as u8);
            auth.extend_from_slice(user_bytes);
            auth.push(pass_bytes.len() as u8);
            auth.extend_from_slice(pass_bytes);
            stream.write_all(&auth).await.map_err(net)?;

            let mut status = [0u8; 2];
            stream.read_exact(&mut status).await.map_err(net)?;
            if status[0] != 0x01 || status[1] != 0x00 {
                return Err(ProxyError::AuthFailed);
            }
        }
        0xff => return Err(ProxyError::AuthFailed),
        other => {
            return Err(ProxyError::Protocol(format!(
                "metode autentikasi SOCKS5 tidak didukung: {other}"
            )))
        }
    }

    let host_bytes = target_host.as_bytes();
    if host_bytes.is_empty() || host_bytes.len() > 255 {
        return Err(ProxyError::Protocol(
            "host tujuan tidak valid untuk SOCKS5".to_string(),
        ));
    }
    let mut request = Vec::with_capacity(7 + host_bytes.len());
    request.extend_from_slice(&[0x05, 0x01, 0x00, 0x03, host_bytes.len() as u8]);
    request.extend_from_slice(host_bytes);
    request.extend_from_slice(&target_port.to_be_bytes());
    stream.write_all(&request).await.map_err(net)?;

    let mut head = [0u8; 4];
    stream.read_exact(&mut head).await.map_err(net)?;
    if head[0] != 0x05 {
        return Err(ProxyError::Protocol(format!(
            "versi balasan SOCKS5 tidak dikenal: {}",
            head[0]
        )));
    }
    if head[1] != 0x00 {
        return Err(ProxyError::Rejected(head[1]));
    }
    match head[3] {
        0x01 => {
            let mut addr = [0u8; 4];
            stream.read_exact(&mut addr).await.map_err(net)?;
        }
        0x03 => {
            let mut len = [0u8; 1];
            stream.read_exact(&mut len).await.map_err(net)?;
            let mut domain = vec![0u8; len[0] as usize];
            stream.read_exact(&mut domain).await.map_err(net)?;
        }
        0x04 => {
            let mut addr = [0u8; 16];
            stream.read_exact(&mut addr).await.map_err(net)?;
        }
        other => {
            return Err(ProxyError::Protocol(format!(
                "ATYP balasan SOCKS5 tidak dikenal: {other}"
            )))
        }
    }
    let mut bound_port = [0u8; 2];
    stream.read_exact(&mut bound_port).await.map_err(net)?;
    Ok(())
}

fn net(e: std::io::Error) -> ProxyError {
    ProxyError::Network(e.to_string())
}
