use crate::proxy::ProxyConfig;
use serde::{Deserialize, Serialize};
use thiserror::Error;
use url::Url;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum VpnMode {
    Dns,
    Full,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct VpnConfig {
    pub mode: VpnMode,
    #[serde(rename = "dohUrl", alias = "doh_url")]
    pub doh_url: String,
    #[serde(default)]
    pub proxy: Option<ProxyConfig>,
}

#[derive(Debug, Error)]
pub enum VpnError {
    #[error("Konfigurasi VPN tidak valid: {0}")]
    InvalidConfig(String),
    #[error("Gagal I/O tunnel VPN: {0}")]
    Io(String),
    #[error("Tunnel VPN tidak didukung di platform ini")]
    Unsupported,
}

pub fn parse_config(json: &str) -> Result<VpnConfig, VpnError> {
    let config: VpnConfig =
        serde_json::from_str(json).map_err(|e| VpnError::InvalidConfig(e.to_string()))?;
    let parsed = Url::parse(&config.doh_url)
        .map_err(|e| VpnError::InvalidConfig(format!("URL DoH tidak valid: {e}")))?;
    if parsed.scheme() != "https" {
        return Err(VpnError::InvalidConfig(
            "DoH URL harus menggunakan https".to_string(),
        ));
    }
    if config.mode == VpnMode::Full && config.proxy.is_none() {
        return Err(VpnError::InvalidConfig(
            "Mode full membutuhkan proxy".to_string(),
        ));
    }
    Ok(config)
}
