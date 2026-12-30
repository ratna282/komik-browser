use browser_core::proxy::{connect_via, ProxyConfig, ProxyError};
use std::time::Duration;
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tokio::net::TcpListener;

fn config(kind: &str, port: u16, username: Option<&str>, password: Option<&str>) -> ProxyConfig {
    ProxyConfig {
        kind: kind.to_string(),
        host: "127.0.0.1".to_string(),
        port,
        username: username.map(str::to_string),
        password: password.map(str::to_string),
    }
}

async fn read_socks5_connect_request(socket: &mut tokio::net::TcpStream) -> (String, u16) {
    let mut head = [0u8; 5];
    socket.read_exact(&mut head).await.unwrap();
    assert_eq!(head[0], 0x05, "versi request");
    assert_eq!(head[1], 0x01, "perintah CONNECT");
    assert_eq!(head[2], 0x00, "reserved");
    assert_eq!(head[3], 0x03, "ATYP domain");
    let host_len = head[4] as usize;
    let mut host = vec![0u8; host_len];
    socket.read_exact(&mut host).await.unwrap();
    let mut port = [0u8; 2];
    socket.read_exact(&mut port).await.unwrap();
    (
        String::from_utf8(host).unwrap(),
        u16::from_be_bytes(port),
    )
}

#[tokio::test]
async fn socks5_without_auth_connects_and_echoes() {
    let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
    let port = listener.local_addr().unwrap().port();
    let server = tokio::spawn(async move {
        let (mut socket, _) = listener.accept().await.unwrap();
        let mut greeting = [0u8; 3];
        socket.read_exact(&mut greeting).await.unwrap();
        assert_eq!(greeting, [0x05, 0x01, 0x00]);
        socket.write_all(&[0x05, 0x00]).await.unwrap();

        let (host, target_port) = read_socks5_connect_request(&mut socket).await;
        assert_eq!(host, "example.com");
        assert_eq!(target_port, 80);
        socket
            .write_all(&[0x05, 0x00, 0x00, 0x01, 127, 0, 0, 1, 0, 0])
            .await
            .unwrap();

        let mut echo = [0u8; 4];
        socket.read_exact(&mut echo).await.unwrap();
        socket.write_all(&echo).await.unwrap();
    });

    let proxy = config("socks5", port, None, None);
    let mut stream = connect_via(&proxy, "example.com", 80, Duration::from_secs(2))
        .await
        .unwrap();
    stream.write_all(b"ping").await.unwrap();
    let mut echoed = [0u8; 4];
    stream.read_exact(&mut echoed).await.unwrap();
    assert_eq!(&echoed, b"ping");
    server.await.unwrap();
}

#[tokio::test]
async fn socks5_with_auth_uses_username_password_subnegotiation() {
    let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
    let port = listener.local_addr().unwrap().port();
    let server = tokio::spawn(async move {
        let (mut socket, _) = listener.accept().await.unwrap();
        let mut greeting = [0u8; 2];
        socket.read_exact(&mut greeting).await.unwrap();
        assert_eq!(greeting[0], 0x05);
        let n_methods = greeting[1] as usize;
        let mut methods = vec![0u8; n_methods];
        socket.read_exact(&mut methods).await.unwrap();
        assert_eq!(methods, vec![0x00, 0x02], "metode no-auth dan user/pass");
        socket.write_all(&[0x05, 0x02]).await.unwrap();

        let mut auth_header = [0u8; 2];
        socket.read_exact(&mut auth_header).await.unwrap();
        assert_eq!(auth_header[0], 0x01, "versi subnegosiasi");
        let user_len = auth_header[1] as usize;
        let mut user = vec![0u8; user_len];
        socket.read_exact(&mut user).await.unwrap();
        let mut pass_len = [0u8; 1];
        socket.read_exact(&mut pass_len).await.unwrap();
        let mut pass = vec![0u8; pass_len[0] as usize];
        socket.read_exact(&mut pass).await.unwrap();
        let mut auth = vec![auth_header[0], auth_header[1]];
        auth.extend_from_slice(&user);
        auth.push(pass_len[0]);
        auth.extend_from_slice(&pass);
        assert_eq!(auth, vec![0x01, 0x01, b'u', 0x01, b'p']);
        socket.write_all(&[0x01, 0x00]).await.unwrap();

        let (host, target_port) = read_socks5_connect_request(&mut socket).await;
        assert_eq!(host, "example.com");
        assert_eq!(target_port, 80);
        socket
            .write_all(&[0x05, 0x00, 0x00, 0x03, 0x03, b'a', b'b', b'c', 0x01, 0xbb])
            .await
            .unwrap();

        let mut echo = [0u8; 4];
        socket.read_exact(&mut echo).await.unwrap();
        socket.write_all(&echo).await.unwrap();
    });

    let proxy = config("socks5", port, Some("u"), Some("p"));
    let mut stream = connect_via(&proxy, "example.com", 80, Duration::from_secs(2))
        .await
        .unwrap();
    stream.write_all(b"pong").await.unwrap();
    let mut echoed = [0u8; 4];
    stream.read_exact(&mut echoed).await.unwrap();
    assert_eq!(&echoed, b"pong");
    server.await.unwrap();
}

#[tokio::test]
async fn socks5_reply_refused_is_rejected_error() {
    let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
    let port = listener.local_addr().unwrap().port();
    let server = tokio::spawn(async move {
        let (mut socket, _) = listener.accept().await.unwrap();
        let mut greeting = [0u8; 3];
        socket.read_exact(&mut greeting).await.unwrap();
        socket.write_all(&[0x05, 0x00]).await.unwrap();
        let _ = read_socks5_connect_request(&mut socket).await;
        socket
            .write_all(&[0x05, 0x05, 0x00, 0x01, 127, 0, 0, 1, 0, 0])
            .await
            .unwrap();
    });

    let proxy = config("socks5", port, None, None);
    let err = connect_via(&proxy, "example.com", 80, Duration::from_secs(2))
        .await
        .unwrap_err();
    assert!(matches!(err, ProxyError::Rejected(5)));
    assert!(err.to_string().contains("ditolak"), "pesan: {err}");
    server.await.unwrap();
}

#[tokio::test]
async fn http_connect_with_credentials_sends_basic_auth_and_echoes() {
    let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
    let port = listener.local_addr().unwrap().port();
    let server = tokio::spawn(async move {
        let (mut socket, _) = listener.accept().await.unwrap();
        let mut buf = Vec::new();
        let mut chunk = [0u8; 256];
        loop {
            let n = socket.read(&mut chunk).await.unwrap();
            assert!(n > 0, "koneksi ditutup sebelum header lengkap");
            buf.extend_from_slice(&chunk[..n]);
            if buf.windows(4).any(|w| w == b"\r\n\r\n") {
                break;
            }
        }
        let text = String::from_utf8(buf).unwrap();
        let first_line = text.lines().next().unwrap();
        assert_eq!(first_line, "CONNECT example.com:443 HTTP/1.1");
        assert!(text.contains("Host: example.com:443\r\n"), "header: {text}");
        assert!(
            text.contains("Proxy-Authorization: Basic dTpw\r\n"),
            "header: {text}"
        );
        socket
            .write_all(b"HTTP/1.1 200 Connection Established\r\n\r\n")
            .await
            .unwrap();

        let mut echo = [0u8; 4];
        socket.read_exact(&mut echo).await.unwrap();
        socket.write_all(&echo).await.unwrap();
    });

    let proxy = config("http", port, Some("u"), Some("p"));
    let mut stream = connect_via(&proxy, "example.com", 443, Duration::from_secs(2))
        .await
        .unwrap();
    stream.write_all(b"data").await.unwrap();
    let mut echoed = [0u8; 4];
    stream.read_exact(&mut echoed).await.unwrap();
    assert_eq!(&echoed, b"data");
    server.await.unwrap();
}

#[tokio::test]
async fn http_connect_407_is_error_with_status() {
    let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
    let port = listener.local_addr().unwrap().port();
    let server = tokio::spawn(async move {
        let (mut socket, _) = listener.accept().await.unwrap();
        let mut buf = Vec::new();
        let mut chunk = [0u8; 256];
        loop {
            let n = socket.read(&mut chunk).await.unwrap();
            if n == 0 {
                break;
            }
            buf.extend_from_slice(&chunk[..n]);
            if buf.windows(4).any(|w| w == b"\r\n\r\n") {
                break;
            }
        }
        let text = String::from_utf8(buf).unwrap();
        assert_eq!(
            text.lines().next().unwrap(),
            "CONNECT example.com:443 HTTP/1.1"
        );
        assert!(!text.contains("Proxy-Authorization"), "tanpa kredensial");
        socket
            .write_all(b"HTTP/1.1 407 Proxy Authentication Required\r\nContent-Length: 0\r\n\r\n")
            .await
            .unwrap();
    });

    let proxy = config("http", port, None, None);
    let err = connect_via(&proxy, "example.com", 443, Duration::from_secs(2))
        .await
        .unwrap_err();
    assert!(err.to_string().contains("407"), "pesan: {err}");
    assert!(matches!(err, ProxyError::HttpStatus(_) | ProxyError::AuthFailed));
    server.await.unwrap();
}

#[tokio::test]
async fn unsupported_proxy_kind_is_error() {
    let proxy = config("ftp", 21, None, None);
    let err = connect_via(&proxy, "example.com", 80, Duration::from_secs(1))
        .await
        .unwrap_err();
    assert!(matches!(err, ProxyError::Unsupported(_)));
}

#[test]
fn proxy_config_serializes_type_field() {
    let proxy = config("http", 8080, Some("u"), Some("p"));
    let json = serde_json::to_string(&proxy).unwrap();
    assert!(json.contains("\"type\":\"http\""), "json: {json}");
    assert!(json.contains("\"port\":8080"), "json: {json}");
    let parsed: ProxyConfig = serde_json::from_str(
        r#"{"type":"socks5","host":"127.0.0.1","port":1080,"username":null,"password":null}"#,
    )
    .unwrap();
    assert_eq!(parsed.kind, "socks5");
    assert_eq!(parsed.host, "127.0.0.1");
    assert_eq!(parsed.port, 1080);
    assert!(parsed.username.is_none());
    assert!(parsed.password.is_none());
}
