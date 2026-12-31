# Komik Browser

Browser Android pribadi dengan multi-tab, tab pribadi, search engine, riwayat, unduhan, adblock uBlockDNS lewat VPN DoH, proxy HTTP/SOCKS5 lewat VPN full-tunnel Rust, serta penerjemah komik teks/gambar dengan instruksi gaya bebas.

## Fitur

- **Browser multi-tab**: input URL atau kata kunci pencarian (Google, DuckDuckGo, Bing, Brave), tab normal disimpan saat aplikasi ditutup.
- **Tab pribadi**: tidak masuk riwayat, unduhan, atau tab tersimpan; data sesi dibersihkan saat tab pribadi terakhir ditutup.
- **Riwayat dan unduhan**: kelola daftar riwayat dan file yang diunduh.
- **Adblock uBlockDNS**: DNS lewat VPN DoH (`dns_only`) memakai profil uBlockDNS; DoH URL wajib `https://` dan host `ublockdns.com`.
- **Proxy HTTP/SOCKS5**: kelola beberapa profil proxy, tes koneksi, lalu aktifkan untuk browser lewat VPN full-tunnel (`full`) di core Rust (smoltcp + relay TCP/UDP DNS).
- **Penerjemah komik**: terjemahkan teks dan gambar komik memakai endpoint AI kompatibel OpenAI, dengan target bahasa dan instruksi gaya bebas.
- **Terjemahan halaman web**: menu **Terjemahkan** di browser membuka panel untuk tab aktif dengan mode **Teks**, **Gambar**, dan **Semua**. Satu tombol **Terjemahkan** langsung menampilkan hasil di halaman (teks tertimpa in-place, gambar tertutup overlay) — bukan daftar di panel; panel otomatis menciut menjadi bar status kecil berisi progres/error/Batal/Kembalikan asli agar halaman terlihat. Switch **Otomatis** (tersimpan di pengaturan) menjalankan terjemahan langsung saat dinyalakan, saat panel dibuka, dan saat mode diganti. Semua blok teks halaman ikut diterjemahkan via paging pengumpulan (batch AI maks 40 blok/3500 karakter, progres, hasil parsial per batch, cache LRU + persisten 60 entri); mode **Gambar** mendeteksi gambar (termasuk lazy-load `data-src`/`data-original`/`data-lazy-src`, `srcset` terbesar, kanvas `toDataURL`), memotong gambar tinggi menjadi beberapa slice, mendeteksi teks per gambar lewat AI, lalu menampilkan overlay terjemahan di atas gambar. Batch gambar berjalan hingga 2 paralel (bisa diturunkan ke 1 lewat **Paralel gambar** di panel), viewport-first, memakai region decoder per slice 15-20 detik, melewati slice polos secara lokal, menggabungkan URL ganda, dan otomatis melambat ke 1 worker saat kena limit 429. Overlay mengikuti `visualViewport` saat pinch-zoom, menyesuaikan ukuran font, memakai kontras adaptif untuk area gelap, dan punya tombol **Intip Asli** tanpa menghapus hasil. Panel mini menampilkan ringkasan progres (`Teks x/y  Gambar a/b  n gagal`), indikator `Limit API, melambat 1x`, **Ulangi Gagal**, **Intip Asli**, **Batal**, **Kembalikan Asli**, **Perluas**, serta peringatan satu baris bila pengaturan AI kosong atau model non-vision. Panel terurai punya **Terjemahkan Ulang** (lewati cache), **Hapus Cache** + jumlah entri, **Paralel gambar: 2 / 1**, toggle **Lewati ikon/banner**, **Sertakan atribut UI**, **Jeda di tab ini**, dan hitungan request/cache-hit sesi. Cache memuat bahasa, gaya, model, dan versi prompt; kegagalan satu chunk teks tidak menghentikan chunk lain; retry 1x dengan backoff menghormati `Retry-After`; fallback hotlink tanpa Referer tetap ada saat 401/403/404.
- **Halaman teks .txt**: file `.txt` lokal (`file://`/`content://`, aman hingga 8 MB) dengan deteksi encoding UTF-8, UTF-16 BOM, Windows-1252, dan Shift-JIS, dibuka di tab konten lokal dengan mode baca Default/Sepia/Gelap dan zoom 80-200%; paragraf ikut diterjemahkan seperti halaman web.
- **Adblock & DNS browser**: pengaturan adblock browser terpisah dari VPN uBlockDNS lama. Pilihan DNS langsung **Google**, **Cloudflare**, **Quad9**, atau **Kustom** (mis. URL profil `https://my.ublockdns.com/<id>` dari dashboard uBlockDNS, yang pemblokirannya mengikuti daftar filter & aturan profil tersebut). Whitelist per host, penghitung blokir, dan blokir gambar/permintaan dari host yang diblokir DNS. Resolver DoH memakai format wire standar (`application/dns-message`) dengan fallback dns-json untuk provider generik; hasil resolver di-cache sehingga muatan berikutnya langsung terblokir. Menyimpan/menyalakan DNS di layar ini juga mengisi URL yang sama ke pengaturan VPN (`dns_only`) sehingga seluruh DNS perangkat — bukan hanya keputusan blokir browser — melewati DoH yang dipilih (perlu izin VPN pertama kali). Pemblokiran pelacak & iklan bawaan punya tiga mode: **Normal** (host iklan inti), **Agresif** (plus analytics/pelacak dikenal dan pola label ads/tracking), **Nonaktif**. Mode **DNS Internal Browser** (eksperimental, opt-in) membuat request GET di browser di-resolve lewat DoH pilihan lalu diambil aplikasi sendiri dengan IP ter-pin; POST/WebSocket/service worker tetap memakai jalur WebView biasa. Error sertifikat SSL pada halaman utama tetap dibatalkan dengan pesan host penyebabnya; kegagalan SSL subresource dibatalkan diam-diam.
- **Bookmark, cari di halaman, dan pengaturan browser**: kelola `content://` lokal, pencarian teks di halaman, mode desktop, serta pengaturan browser seperti auto-hide toolbar dan adblock.
- **Tes koneksi model AI**: tombol **Tes koneksi** di Pengaturan Penerjemah AI menguji Base URL, API key, dan model dari isi form saat ini tanpa harus menyimpan dulu.

## Antarmuka

- **Tema Material 3**: mode Ikuti Sistem, Terang, Gelap, dan Hitam AMOLED (plus Warna Dinamis Android 12+ opsional), token warna semantik bersama, dan komponen kartu/badge/empty-state yang seragam.
- **Chrome browser ringkas**: toolbar pill 48dp dengan ikon konteks (perisai adblock/gembok/cari), baris chip tab, bar pencarian halaman, mode baca layar penuh, serta bottom nav yang ikut tersembunyi saat toolbar auto-hide.
- **Menu overflow & tab switcher**: aksi cepat berikon, segmented tab Normal/Pribadi, kartu tab dengan badge aktif, duplikat/tutup 48dp, geser untuk menutup, dan konfirmasi sebelum menutup semua tab pribadi.
- **Beranda baru**: kotak cari pill, chip aksi cepat, kartu Terbaru, dan speed dial 4 kolom dari bookmark.
- **Panel penerjemah**: panel bawah dengan drag handle dan status badge, pilihan tema `.txt` + zoom, ringkasan progres, kotak error, mini-bar ber-tooltip, serta overlay komik tekan-tahan untuk melihat teks asli.
- **Pengaturan & daftar**: pengaturan berkelompok kartu, Adblock/DNS dengan provider DoH dan whitelist ber-undo, dialog proxy M3 dengan toggle password, pengaturan AI 3 kartu, serta riwayat (grup tanggal), unduhan (badge status), dan bookmark dengan pencarian cepat.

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
