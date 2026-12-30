use super::config::VpnError;
#[cfg(unix)]
use super::packet::{build_ipv4_udp_reply, parse_ipv4_udp_dns_query};
use crate::doh;
use hickory_proto::op::{Message, MessageType, ResponseCode};
#[cfg(unix)]
use std::time::Duration;
use tokio_util::sync::CancellationToken;

pub async fn answer_dns_query(
    client: &reqwest::Client,
    doh_url: &str,
    query_wire: &[u8],
) -> Vec<u8> {
    match doh::post_query(client, doh_url, query_wire).await {
        Ok(bytes) => bytes,
        Err(_) => servfail_wire(query_wire),
    }
}

fn servfail_wire(query_wire: &[u8]) -> Vec<u8> {
    let mut message = match Message::from_vec(query_wire) {
        Ok(message) => message,
        Err(_) => {
            let mut fallback = Message::new();
            if query_wire.len() >= 2 {
                fallback.set_id(u16::from_be_bytes([query_wire[0], query_wire[1]]));
            }
            fallback
        }
    };
    let id = message.id();
    message.set_message_type(MessageType::Response);
    message.set_response_code(ResponseCode::ServFail);
    message.set_recursion_available(true);
    message.to_vec().unwrap_or_else(|_| {
        let mut fallback = Message::new();
        fallback.set_id(id);
        fallback.set_message_type(MessageType::Response);
        fallback.set_response_code(ResponseCode::ServFail);
        fallback.to_vec().unwrap_or_default()
    })
}

#[cfg(unix)]
mod platform {
    use super::*;
    use std::os::fd::{AsRawFd, OwnedFd};
    use std::sync::Arc;
    use tokio::io::unix::AsyncFd;
    use tokio::io::Interest;

    pub async fn run(
        fd: OwnedFd,
        doh_url: String,
        cancel: CancellationToken,
    ) -> Result<(), VpnError> {
        set_nonblocking(&fd)?;
        // SAFETY: fd is a valid owned TUN fd, already set nonblocking above,
        // transferred into AsyncFd and never closed or replaced while owned.
        let async_fd = Arc::new(
            unsafe { AsyncFd::register_with_interest(fd, Interest::READABLE | Interest::WRITABLE) }
                .map_err(|e| VpnError::Io(e.to_string()))?,
        );
        let client = reqwest::Client::builder()
            .timeout(Duration::from_secs(8))
            .build()
            .map_err(|e| VpnError::Io(e.to_string()))?;
        let mut buf = vec![0u8; 32767];
        loop {
            let mut guard = tokio::select! {
                _ = cancel.cancelled() => break,
                ready = async_fd.readable() => ready.map_err(|e| VpnError::Io(e.to_string()))?,
            };
            let read = loop {
                match guard.try_io(|inner| {
                    let n = unsafe {
                        libc::read(
                            inner.get_ref().as_raw_fd(),
                            buf.as_mut_ptr().cast(),
                            buf.len(),
                        )
                    };
                    if n < 0 {
                        Err(std::io::Error::last_os_error())
                    } else {
                        Ok(n as usize)
                    }
                }) {
                    Ok(result) => break result.map_err(|e| VpnError::Io(e.to_string()))?,
                    Err(_would_block) => continue,
                }
            };
            drop(guard);
            if read == 0 {
                break;
            }
            let Some(datagram) = parse_ipv4_udp_dns_query(&buf[..read]) else {
                continue;
            };
            if datagram.dst_port != 53 {
                continue;
            }
            let task_fd = Arc::clone(&async_fd);
            let task_client = client.clone();
            let task_url = doh_url.clone();
            let task_cancel = cancel.clone();
            tokio::spawn(async move {
                let answer = tokio::select! {
                    _ = task_cancel.cancelled() => return,
                    answer = answer_dns_query(&task_client, &task_url, &datagram.payload) => answer,
                };
                let reply = build_ipv4_udp_reply(
                    datagram.dst_ip,
                    datagram.dst_port,
                    datagram.src_ip,
                    datagram.src_port,
                    &answer,
                );
                let _ = tokio::select! {
                    _ = task_cancel.cancelled() => Ok(()),
                    result = write_packet(&task_fd, &reply) => result,
                };
            });
        }
        Ok(())
    }

    fn set_nonblocking(fd: &OwnedFd) -> Result<(), VpnError> {
        let raw = fd.as_raw_fd();
        let flags = unsafe { libc::fcntl(raw, libc::F_GETFL) };
        if flags < 0 {
            return Err(VpnError::Io(std::io::Error::last_os_error().to_string()));
        }
        if unsafe { libc::fcntl(raw, libc::F_SETFL, flags | libc::O_NONBLOCK) } < 0 {
            return Err(VpnError::Io(std::io::Error::last_os_error().to_string()));
        }
        Ok(())
    }

    async fn write_packet(fd: &AsyncFd<OwnedFd>, data: &[u8]) -> std::io::Result<()> {
        let mut offset = 0;
        while offset < data.len() {
            let mut guard = fd.writable().await?;
            match guard.try_io(|inner| {
                let n = unsafe {
                    libc::write(
                        inner.get_ref().as_raw_fd(),
                        data[offset..].as_ptr().cast(),
                        data.len() - offset,
                    )
                };
                if n < 0 {
                    Err(std::io::Error::last_os_error())
                } else {
                    Ok(n as usize)
                }
            }) {
                Ok(Ok(0)) => {
                    return Err(std::io::Error::new(
                        std::io::ErrorKind::WriteZero,
                        "tulis TUN mengembalikan 0",
                    ))
                }
                Ok(Ok(n)) => offset += n,
                Ok(Err(e)) => return Err(e),
                Err(_would_block) => continue,
            }
        }
        Ok(())
    }
}

pub async fn run_dns_tunnel(
    fd: super::OwnedFd,
    doh_url: String,
    cancel: CancellationToken,
) -> Result<(), VpnError> {
    #[cfg(unix)]
    {
        platform::run(fd, doh_url, cancel).await
    }
    #[cfg(not(unix))]
    {
        let _ = (fd, doh_url, cancel);
        Err(VpnError::Unsupported)
    }
}
