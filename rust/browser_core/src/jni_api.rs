use crate::doh;
use jni::objects::{JClass, JString};
use jni::sys::jstring;
use jni::JNIEnv;
use std::sync::OnceLock;
use std::time::Duration;

static RUNTIME: OnceLock<tokio::runtime::Runtime> = OnceLock::new();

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
