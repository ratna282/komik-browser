use browser_core::doh::{build_a_query, client_for, known_bootstrap_ip, post_query, validate, DohError};
use std::net::IpAddr;
use hickory_proto::op::{Message, MessageType, OpCode, Query, ResponseCode};
use hickory_proto::rr::{Name, RecordType};
use std::time::Duration;
use wiremock::matchers::{header, method, path};
use wiremock::{Mock, MockServer, ResponseTemplate};

fn dns_response_wire() -> Vec<u8> {
    let mut msg = Message::new();
    msg.set_id(0x1234);
    msg.set_message_type(MessageType::Response);
    msg.set_op_code(OpCode::Query);
    msg.set_recursion_desired(true);
    msg.set_recursion_available(true);
    msg.set_response_code(ResponseCode::NoError);
    msg.add_query(Query::query(
        Name::from_ascii("example.com.").unwrap(),
        RecordType::A,
    ));
    msg.to_vec().unwrap()
}

#[tokio::test]
async fn validate_rejects_plain_http() {
    let err = validate("http://example.test/dns-query", Duration::from_secs(1))
        .await
        .unwrap_err();
    assert!(matches!(err, DohError::NotHttps));
    assert!(err.to_string().contains("https"));
}

#[tokio::test]
async fn build_a_query_builds_valid_dns_message() {
    let (id, wire) = build_a_query("example.com").unwrap();
    let msg = Message::from_vec(&wire).unwrap();
    assert_eq!(msg.id(), id);
    assert_eq!(msg.message_type(), MessageType::Query);
    assert_eq!(msg.queries().len(), 1);
    assert_eq!(msg.queries()[0].query_type(), RecordType::A);
    assert_eq!(msg.queries()[0].name().to_ascii(), "example.com.");
}

#[tokio::test]
async fn post_query_posts_wire_and_returns_response() {
    let server = MockServer::start().await;
    let response_wire = dns_response_wire();
    Mock::given(method("POST"))
        .and(path("/dns-query"))
        .and(header("content-type", "application/dns-message"))
        .and(header("accept", "application/dns-message"))
        .respond_with(ResponseTemplate::new(200).set_body_bytes(response_wire.clone()))
        .mount(&server)
        .await;

    let (_, query) = build_a_query("example.com").unwrap();
    let got = post_query(
        &reqwest::Client::new(),
        &format!("{}/dns-query", server.uri()),
        &query,
    )
    .await
    .unwrap();

    assert_eq!(got, response_wire);
}

#[tokio::test]
async fn post_query_non_200_is_error() {
    let server = MockServer::start().await;
    Mock::given(method("POST"))
        .and(path("/dns-query"))
        .respond_with(ResponseTemplate::new(500))
        .mount(&server)
        .await;

    let (_, query) = build_a_query("example.com").unwrap();
    let err = post_query(
        &reqwest::Client::new(),
        &format!("{}/dns-query", server.uri()),
        &query,
    )
    .await
    .unwrap_err();

    assert!(matches!(err, DohError::Http(_)));
}

#[test]
fn known_bootstrap_ip_covers_direct_dns_providers() {
    assert_eq!(
        known_bootstrap_ip("dns.google"),
        Some(IpAddr::from([8, 8, 8, 8]))
    );
    assert_eq!(
        known_bootstrap_ip("cloudflare-dns.com"),
        Some(IpAddr::from([1, 1, 1, 1]))
    );
    assert_eq!(
        known_bootstrap_ip("dns.quad9.net"),
        Some(IpAddr::from([9, 9, 9, 9]))
    );
    assert_eq!(known_bootstrap_ip("my.ublockdns.com"), None);
}

#[tokio::test]
async fn client_for_builds_for_known_provider() {
    let client = client_for("https://dns.google/dns-query", Duration::from_secs(2))
        .await
        .unwrap();
    let _ = client;
}

#[tokio::test]
async fn validate_https_unreachable_is_error() {
    let err = validate("https://127.0.0.1:1/dns-query", Duration::from_millis(300))
        .await
        .unwrap_err();
    assert!(matches!(err, DohError::Network(_) | DohError::Http(_)));
}
