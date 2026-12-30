use hickory_proto::op::{Message, MessageType, OpCode, Query, ResponseCode};
use hickory_proto::rr::{Name, RecordType};
use reqwest::header::{ACCEPT, CONTENT_TYPE};
use std::time::{Duration, Instant};
use thiserror::Error;
use url::Url;

const DNS_MESSAGE: &str = "application/dns-message";

#[derive(Debug, Error)]
pub enum DohError {
    #[error("URL DoH tidak valid: {0}")]
    InvalidUrl(String),
    #[error("DoH hanya boleh menggunakan https")]
    NotHttps,
    #[error("Server DoH mengembalikan HTTP {0}")]
    Http(String),
    #[error("Gagal terhubung ke server DoH: {0}")]
    Network(String),
    #[error("Respons DNS tidak valid")]
    InvalidResponse,
}

pub fn build_a_query(host: &str) -> Result<(u16, Vec<u8>), DohError> {
    let trimmed = host.trim().trim_end_matches('.');
    if trimmed.is_empty() {
        return Err(DohError::InvalidUrl("host kosong".to_string()));
    }
    let name = Name::from_ascii(trimmed)
        .or_else(|_| Name::from_ascii(format!("{trimmed}.")))
        .map_err(|e| DohError::InvalidUrl(e.to_string()))?;
    let id = pseudo_random_id();
    let mut message = Message::new();
    message.set_id(id);
    message.set_message_type(MessageType::Query);
    message.set_op_code(OpCode::Query);
    message.set_recursion_desired(true);
    message.add_query(Query::query(name, RecordType::A));
    let wire = message
        .to_vec()
        .map_err(|_| DohError::InvalidResponse)?;
    Ok((id, wire))
}

pub async fn post_query(
    client: &reqwest::Client,
    doh_url: &str,
    query_wire: &[u8],
) -> Result<Vec<u8>, DohError> {
    let response = client
        .post(doh_url)
        .header(CONTENT_TYPE, DNS_MESSAGE)
        .header(ACCEPT, DNS_MESSAGE)
        .body(query_wire.to_vec())
        .send()
        .await
        .map_err(|e| DohError::Network(e.to_string()))?;
    let status = response.status();
    if !status.is_success() {
        return Err(DohError::Http(status.as_u16().to_string()));
    }
    let bytes = response
        .bytes()
        .await
        .map_err(|e| DohError::Network(e.to_string()))?;
    Ok(bytes.to_vec())
}

pub async fn validate(doh_url: &str, timeout: Duration) -> Result<u64, DohError> {
    let parsed = Url::parse(doh_url).map_err(|e| DohError::InvalidUrl(e.to_string()))?;
    if parsed.scheme() != "https" {
        return Err(DohError::NotHttps);
    }
    let client = reqwest::Client::builder()
        .timeout(timeout)
        .build()
        .map_err(|e| DohError::Network(e.to_string()))?;
    let (_, query) = build_a_query("example.com")?;
    let started = Instant::now();
    let response_wire = post_query(&client, doh_url, &query).await?;
    let response = Message::from_vec(&response_wire).map_err(|_| DohError::InvalidResponse)?;
    if response.message_type() != MessageType::Response
        || response.response_code() != ResponseCode::NoError
    {
        return Err(DohError::InvalidResponse);
    }
    Ok(started.elapsed().as_millis() as u64)
}

fn pseudo_random_id() -> u16 {
    let nanos = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.subsec_nanos())
        .unwrap_or(0);
    ((nanos ^ (nanos >> 16)) & 0xFFFF) as u16
}
