use browser_core::doh::build_a_query;
use browser_core::vpn::{
    answer_dns_query, build_ipv4_udp_reply, parse_config, parse_ipv4_udp_dns_query, DnsDatagram,
    VpnMode,
};
use hickory_proto::op::{Message, MessageType, ResponseCode};
use std::time::Duration;
use wiremock::matchers::{method, path};
use wiremock::{Mock, MockServer, ResponseTemplate};

fn ones_complement(data: &[u8]) -> u16 {
    let mut sum: u32 = 0;
    let mut chunks = data.chunks_exact(2);
    for chunk in &mut chunks {
        sum += u16::from_be_bytes([chunk[0], chunk[1]]) as u32;
    }
    if let Some(&last) = chunks.remainder().first() {
        sum += (last as u32) << 8;
    }
    while (sum >> 16) != 0 {
        sum = (sum & 0xffff) + (sum >> 16);
    }
    !(sum as u16)
}

fn ipv4_header_checksum_ok(packet: &[u8]) -> bool {
    let ihl = ((packet[0] & 0x0f) as usize) * 4;
    ones_complement(&packet[..ihl]) == 0
}

fn udp_checksum_ok(packet: &[u8]) -> bool {
    let ihl = ((packet[0] & 0x0f) as usize) * 4;
    let udp_len = u16::from_be_bytes([packet[ihl + 4], packet[ihl + 5]]) as usize;
    if udp_len < 8 {
        return false;
    }
    let mut pseudo = Vec::with_capacity(12 + udp_len);
    pseudo.extend_from_slice(&packet[12..20]);
    pseudo.push(0);
    pseudo.push(packet[9]);
    pseudo.extend_from_slice(&(udp_len as u16).to_be_bytes());
    pseudo.extend_from_slice(&packet[ihl..ihl + udp_len]);
    ones_complement(&pseudo) == 0
}

fn build_query_packet(
    src: [u8; 4],
    src_port: u16,
    dst: [u8; 4],
    dst_port: u16,
    payload: &[u8],
) -> Vec<u8> {
    let total = 20 + 8 + payload.len();
    let mut packet = vec![0u8; total];
    packet[0] = 0x45;
    packet[2..4].copy_from_slice(&(total as u16).to_be_bytes());
    packet[8] = 64;
    packet[9] = 17;
    packet[12..16].copy_from_slice(&src);
    packet[16..20].copy_from_slice(&dst);
    let udp = 20;
    packet[udp..udp + 2].copy_from_slice(&src_port.to_be_bytes());
    packet[udp + 2..udp + 4].copy_from_slice(&dst_port.to_be_bytes());
    packet[udp + 4..udp + 6].copy_from_slice(&((8 + payload.len()) as u16).to_be_bytes());
    packet[udp + 8..].copy_from_slice(payload);
    packet
}

#[test]
fn parse_config_accepts_dns_and_full_with_proxy() {
    let dns = parse_config(
        r#"{"mode":"dns","dohUrl":"https://dns.example/dns-query"}"#,
    )
    .unwrap();
    assert_eq!(dns.mode, VpnMode::Dns);
    assert_eq!(dns.doh_url, "https://dns.example/dns-query");
    assert!(dns.proxy.is_none());

    let full = parse_config(
        r#"{"mode":"full","dohUrl":"https://dns.example/dns-query","proxy":{"type":"socks5","host":"127.0.0.1","port":1080,"username":null,"password":null}}"#,
    )
    .unwrap();
    assert_eq!(full.mode, VpnMode::Full);
    assert_eq!(full.doh_url, "https://dns.example/dns-query");
    let proxy = full.proxy.expect("proxy harus ada");
    assert_eq!(proxy.kind, "socks5");
    assert_eq!(proxy.host, "127.0.0.1");
    assert_eq!(proxy.port, 1080);
}

#[test]
fn parse_config_rejects_full_without_proxy_and_broken_json() {
    let full_without_proxy = parse_config(
        r#"{"mode":"full","dohUrl":"https://dns.example/dns-query"}"#,
    )
    .unwrap_err();
    assert!(
        full_without_proxy.to_string().to_lowercase().contains("proxy"),
        "pesan: {full_without_proxy}"
    );

    assert!(parse_config("{rusak").is_err());
    assert!(parse_config("").is_err());
}

#[test]
fn parse_ipv4_udp_dns_query_reads_dns_query_and_rejects_non_dns() {
    let (_, dns_query) = build_a_query("example.com").unwrap();
    let packet = build_query_packet(
        [10, 0, 0, 2],
        40000,
        [1, 1, 1, 1],
        53,
        &dns_query,
    );
    let parsed = parse_ipv4_udp_dns_query(&packet).expect("paket DNS valid");
    assert_eq!(
        parsed,
        DnsDatagram {
            src_ip: [10, 0, 0, 2],
            src_port: 40000,
            dst_ip: [1, 1, 1, 1],
            dst_port: 53,
            payload: dns_query.clone(),
        }
    );

    let mut tcp = packet.clone();
    tcp[9] = 6;
    assert!(parse_ipv4_udp_dns_query(&tcp).is_none());

    let udp_443 = build_query_packet([10, 0, 0, 2], 40000, [1, 1, 1, 1], 443, &dns_query);
    assert!(parse_ipv4_udp_dns_query(&udp_443).is_none());

    let empty_payload = build_query_packet([10, 0, 0, 2], 40000, [1, 1, 1, 1], 53, &[]);
    assert!(parse_ipv4_udp_dns_query(&empty_payload).is_none());
}

#[test]
fn build_ipv4_udp_reply_swaps_endpoints_and_parses_back() {
    let original = DnsDatagram {
        src_ip: [10, 0, 0, 2],
        src_port: 40000,
        dst_ip: [8, 8, 8, 8],
        dst_port: 53,
        payload: b"respons-dns".to_vec(),
    };
    let reply = build_ipv4_udp_reply(
        original.dst_ip,
        original.dst_port,
        original.src_ip,
        original.src_port,
        &original.payload,
    );

    let parsed = parse_ipv4_udp_dns_query(&reply).expect("balasan bisa di-parse balik");
    assert_eq!(parsed.src_ip, original.dst_ip);
    assert_eq!(parsed.src_port, original.dst_port);
    assert_eq!(parsed.dst_ip, original.src_ip);
    assert_eq!(parsed.dst_port, original.src_port);
    assert_eq!(parsed.payload, original.payload);

    assert_eq!(reply[0] >> 4, 4, "versi IPv4");
    assert_eq!(reply[9], 17, "protokol UDP");
    assert_eq!(
        u16::from_be_bytes([reply[2], reply[3]]) as usize,
        reply.len(),
        "total length IPv4"
    );
    assert!(ipv4_header_checksum_ok(&reply), "checksum header IPv4");
    assert!(udp_checksum_ok(&reply), "checksum UDP");
}

#[tokio::test]
async fn answer_dns_query_returns_doh_response_bytes() {
    let server = MockServer::start().await;
    let (id, query) = build_a_query("example.com").unwrap();
    let mut response = Message::from_vec(&query).unwrap();
    response.set_id(id);
    response.set_message_type(MessageType::Response);
    response.set_response_code(ResponseCode::NoError);
    let response_wire = response.to_vec().unwrap();

    Mock::given(method("POST"))
        .and(path("/dns-query"))
        .respond_with(ResponseTemplate::new(200).set_body_bytes(response_wire.clone()))
        .mount(&server)
        .await;

    let client = reqwest::Client::builder()
        .timeout(Duration::from_secs(5))
        .build()
        .unwrap();
    let url = format!("{}/dns-query", server.uri());
    let answer = answer_dns_query(&client, &url, &query).await;
    assert_eq!(answer, response_wire);
}

#[tokio::test]
async fn answer_dns_query_doh_error_builds_servfail_with_same_id() {
    let server = MockServer::start().await;
    let (id, query) = build_a_query("example.com").unwrap();
    Mock::given(method("POST"))
        .and(path("/dns-query"))
        .respond_with(ResponseTemplate::new(500))
        .mount(&server)
        .await;

    let client = reqwest::Client::builder()
        .timeout(Duration::from_secs(5))
        .build()
        .unwrap();
    let url = format!("{}/dns-query", server.uri());
    let answer = answer_dns_query(&client, &url, &query).await;

    let message = Message::from_vec(&answer).expect("SERVFAIL harus wire DNS valid");
    assert_eq!(message.id(), id);
    assert_eq!(message.message_type(), MessageType::Response);
    assert_eq!(message.response_code(), ResponseCode::ServFail);
}
