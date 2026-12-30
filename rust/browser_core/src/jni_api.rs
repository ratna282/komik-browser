use crate::doh;
use crate::proxy;
use crate::vpn;
use jni::objects::{JClass, JString};
use jni::sys::{jint, jlong, jstring};
use jni::JNIEnv;
use std::collections::HashMap;
use std::sync::atomic::{AtomicI64, Ordering};
use std::sync::{Mutex, OnceLock};
use std::time::Duration;
use tokio_util::sync::CancellationToken;

static RUNTIME: OnceLock<tokio::runtime::Runtime> = OnceLock::new();
static VPN_HANDLES: OnceLock<Mutex<HashMap<i64, VpnEntry>>> = OnceLock::new();
static NEXT_VPN_HANDLE: AtomicI64 = AtomicI64::new(1);

struct VpnEntry {
    cancel: CancellationToken,
    join: tokio::task::JoinHandle<()>,
}

fn runtime() -> &'static tokio::runtime::Runtime {
    RUNTIME.get_or_init(|| {
        tokio::runtime::Builder::new_multi_thread()
            .enable_all()
            .build()
            .expect("gagal membuat runtime tokio")
    })
}

fn error_json(message: &str) -> String {
    serde_json::json!({ "ok": false, "error": message }).to_string()
}

#[no_mangle]
pub extern "system" fn Java_com_rafiramadhan_komikbrowser_vpn_NativeCore_validateDoh(
    mut env: JNIEnv,
    _class: JClass,
    url: JString,
) -> jstring {
    let input: String = match env.get_string(&url) {
        Ok(value) => value.into(),
        Err(_) => {
            let json = error_json("URL DoH tidak valid.");
            return env
                .new_string(json)
                .map(|s| s.into_raw())
                .unwrap_or(std::ptr::null_mut());
        }
    };

    let result = runtime().block_on(doh::validate(&input, Duration::from_secs(8)));
    let json = match result {
        Ok(rtt_ms) => serde_json::json!({ "ok": true, "rttMs": rtt_ms }).to_string(),
        Err(e) => error_json(&e.to_string()),
    };
    env.new_string(json)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[cfg(unix)]
fn owned_fd_from_jint(fd: jint) -> Result<vpn::OwnedFd, ()> {
    use std::os::fd::FromRawFd;
    if fd < 0 {
        return Err(());
    }
    Ok(unsafe { vpn::OwnedFd::from_raw_fd(fd) })
}

#[cfg(not(unix))]
fn owned_fd_from_jint(fd: jint) -> Result<vpn::OwnedFd, ()> {
    if fd < 0 {
        return Err(());
    }
    Ok(vpn::OwnedFd(fd))
}

#[no_mangle]
pub extern "system" fn Java_com_rafiramadhan_komikbrowser_vpn_NativeCore_startVpn(
    mut env: JNIEnv,
    _class: JClass,
    fd: jint,
    config_json: JString,
) -> jlong {
    let input: String = match env.get_string(&config_json) {
        Ok(value) => value.into(),
        Err(_) => return 0,
    };
    let config = match vpn::parse_config(&input) {
        Ok(config) => config,
        Err(_) => return 0,
    };
    let owned_fd = match owned_fd_from_jint(fd) {
        Ok(owned) => owned,
        Err(()) => return 0,
    };

    let handle = NEXT_VPN_HANDLE.fetch_add(1, Ordering::Relaxed);
    let cancel = CancellationToken::new();
    let child_cancel = cancel.clone();
    let mode = config.mode;
    let doh_url = config.doh_url;
    let join = runtime().spawn(async move {
        match mode {
            vpn::VpnMode::Dns => {
                let _ = vpn::run_dns_tunnel(owned_fd, doh_url, child_cancel).await;
            }
            vpn::VpnMode::Full => {
                let _ = vpn::run_dns_tunnel(owned_fd, doh_url, child_cancel).await;
            }
        }
    });

    let handles = VPN_HANDLES.get_or_init(|| Mutex::new(HashMap::new()));
    match handles.lock() {
        Ok(mut map) => {
            map.insert(handle, VpnEntry { cancel, join });
            handle
        }
        Err(_) => {
            cancel.cancel();
            0
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_rafiramadhan_komikbrowser_vpn_NativeCore_stopVpn(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    let entry = VPN_HANDLES
        .get()
        .and_then(|handles| handles.lock().ok())
        .and_then(|mut map| map.remove(&handle));
    if let Some(entry) = entry {
        entry.cancel.cancel();
        std::thread::spawn(move || {
            let _ = runtime().block_on(async move {
                let _ = entry.join.await;
            });
        });
    }
}

#[no_mangle]
pub extern "system" fn Java_com_rafiramadhan_komikbrowser_vpn_NativeCore_testProxy(
    mut env: JNIEnv,
    _class: JClass,
    proxy_json: JString,
) -> jstring {
    let input: String = match env.get_string(&proxy_json) {
        Ok(value) => value.into(),
        Err(_) => {
            let json = error_json("Konfigurasi proxy tidak valid.");
            return env
                .new_string(json)
                .map(|s| s.into_raw())
                .unwrap_or(std::ptr::null_mut());
        }
    };

    let json = match serde_json::from_str::<proxy::ProxyConfig>(&input) {
        Ok(config) => {
            let result = runtime().block_on(async {
                match tokio::time::timeout(
                    Duration::from_secs(10),
                    proxy::connect_via(&config, "example.com", 80, Duration::from_secs(8)),
                )
                .await
                {
                    Ok(Ok(_stream)) => Ok(()),
                    Ok(Err(e)) => Err(e.to_string()),
                    Err(_) => Err("Proxy tidak merespons (timeout).".to_string()),
                }
            });
            match result {
                Ok(()) => serde_json::json!({ "ok": true }).to_string(),
                Err(message) => error_json(&message),
            }
        }
        Err(e) => error_json(&format!("Konfigurasi proxy tidak valid: {e}")),
    };

    env.new_string(json)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}
