use browser_core::vpn::{is_tunnelable, parse_config, VpnMode};

#[test]
fn rejects_non_tunnelable_targets() {
    for ip in [
        "0.0.0.0",
        "127.0.0.1",
        "224.0.0.1",
        "169.254.1.1",
        "255.255.255.255",
        "::",
        "::1",
        "ff02::1",
        "fe80::1",
    ] {
        assert!(!is_tunnelable(ip.parse().unwrap()), "{ip}");
    }
    for ip in ["1.1.1.1", "93.184.216.34", "192.168.2.10"] {
        assert!(is_tunnelable(ip.parse().unwrap()), "{ip}");
    }
}

#[test]
fn parses_valid_full_config_with_proxy() {
    let json = r#"{
        "mode": "full",
        "dohUrl": "https://cloudflare-dns.com/dns-query",
        "proxy": {
            "type": "socks5",
            "host": "127.0.0.1",
            "port": 1080,
            "username": null,
            "password": null
        }
    }"#;
    let config = parse_config(json).expect("konfigurasi full valid");
    assert_eq!(config.mode, VpnMode::Full);
    assert!(config.proxy.is_some());
}

#[test]
#[ignore = "butuh perangkat TUN asli; verifikasi manual di perangkat Android"]
fn full_tunnel_entrypoint_compiles() {
    let _ = browser_core::vpn::run_full_tunnel;
}
