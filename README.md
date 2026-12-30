# Komik Browser

Browser Android pribadi dengan multi-tab, tab pribadi, search engine, riwayat, unduhan, adblock uBlockDNS lewat VPN DoH, proxy HTTP/SOCKS5 lewat VPN full-tunnel Rust, serta penerjemah komik teks/gambar dengan instruksi gaya bebas.

## Fitur

- **Browser multi-tab**: input URL atau kata kunci pencarian (Google, DuckDuckGo, Bing, Brave), tab normal disimpan saat aplikasi ditutup.
- **Tab pribadi**: tidak masuk riwayat, unduhan, atau tab tersimpan; data sesi dibersihkan saat tab pribadi terakhir ditutup.
- **Riwayat dan unduhan**: kelola daftar riwayat dan file yang diunduh.
- **Adblock uBlockDNS**: DNS lewat VPN DoH (`dns_only`) memakai profil uBlockDNS; DoH URL wajib `https://` dan host `ublockdns.com`.
- **Proxy HTTP/SOCKS5**: kelola beberapa profil proxy, tes koneksi, lalu aktifkan untuk browser lewat VPN full-tunnel (`full`) di core Rust (smoltcp + relay TCP/UDP DNS).
- **Penerjemah komik**: terjemahkan teks dan gambar komik memakai endpoint AI kompatibel OpenAI, dengan target bahasa dan instruksi gaya bebas.
- **Terjemahan halaman web**: menu **Terjemahkan** di browser membuka panel untuk tab aktif. Mode **Teks** mengganti teks halaman langsung di tempat dengan tombol **Kembalikan teks asli**; mode **Gambar** mendeteksi gambar di halaman, mengunduhnya (dengan cookie, referer, dan user-agent tab), lalu menampilkan hasil terjemahan di atas gambar.
- **Tes koneksi model AI**: tombol **Tes koneksi** di Pengaturan Penerjemah AI menguji Base URL, API key, dan model dari isi form saat ini tanpa harus menyimpan dulu.

## Prasyarat build

- JDK 17 atau lebih baru (proyek memakai JVM target 17; JDK 21 juga cocok).
- Android SDK platform 35 dan build-tools; atur `ANDROID_HOME` atau `local.properties` (`sdk.dir=...`).
- Android NDK (untuk build `.so` JNI lewat `cargo-ndk`).
- Rust stable via rustup dengan target Android:
  - `rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android`
- `cargo install cargo-ndk`
- Di Windows, pastikan `%USERPROFILE%\.cargo\bin` dan toolchain C (mis. MinGW) ada di `PATH`.

## Perintah

```bash
# Test unit Kotlin/Robolectric
./gradlew testDebugUnitTest

# Test Rust
cargo test --manifest-path rust/browser_core/Cargo.toml

# Build APK debug (butuh Rust + cargo-ndk + NDK)
./gradlew assembleDebug
# Hasil: app/build/outputs/apk/debug/app-debug.apk
```

Catatan: mesin pengembangan awal belum memiliki Rust/`cargo`/`cargo-ndk`/NDK, sehingga build `.so` JNI pertama perlu instalasi toolchain di atas atau dijalankan di CI. Selama toolchain belum tersedia, task `cargoNdkBuild` dilewati dengan pesan peringatan dan APK belum berisi library native.

## Cara pakai uBlockDNS

1. Buka **Pengaturan → Adblock (uBlockDNS) → Buat akun** dan buat akun/key di uBlockDNS.
2. Buka **Dashboard** uBlockDNS dan buat profil.
3. Salin **DoH URL** dari profil (harus `https://` dengan host `ublockdns.com`).
4. Tempel DoH URL, tekan **Tes**, lalu aktifkan **Aktifkan adblock (VPN)** dan setujui izin VPN.
5. Matikan VPN untuk mengembalikan DNS normal.

## Batasan tab pribadi

- Tab pribadi tidak pernah ditulis ke riwayat, daftar unduhan, atau tab tersimpan.
- Menutup tab pribadi terakhir memicu pembersihan data sesi (cookie, cache, dan data WebView tab pribadi).
- Permintaan izin VPN dan notifikasi foreground service diperlukan agar VPN berjalan.

## Izin aplikasi

- `INTERNET`, `ACCESS_NETWORK_STATE`
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS` (notifikasi VPN)
- `WRITE_EXTERNAL_STORAGE` (hanya sampai Android 9 / API 28)
- Layanan `BrowserVpnService` dengan `BIND_VPN_SERVICE`

Data sensitif (API key AI, DoH URL, kredensial proxy) disimpan di `SharedPreferences` privat; `android:allowBackup="false"`; nilai rahasia tidak ditulis ke log.
