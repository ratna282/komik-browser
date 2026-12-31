PLAN PERBAIKAN TERPADU: BLOKIR IKLAN, ANTI-BLANK, UI CHROME & TERJEMAHAN
=========================================================================

Tanggal        : 2026-12-31
Proyek         : Komik Browser (C:\Users\RafiRamadhan\ApkProjects\komik-browser)
Basis Acuan    : alur-blokir-iklan-dan-pelacak.txt
                 tampilan-desain-ui.txt
Cakupan        : Menyelesaikan poin perbaikan 1 s.d. 7 secara menyeluruh
Status         : SIAP DIKERJAKAN (Task 1-7)

PETA MASALAH -> AKAR PENYEBAB -> SOLUSI
---------------------------------------
1. Loop cek robot      : InternalDnsFetchClient (default ON) memproses
                         main-frame lewat OkHttp (TLS fingerprint & cookie
                         cf_clearance tidak sinkron) + heuristic AGRESIF
                         & filter memblokir domain challenge/1st-party +
                         empty A/AAAA dianggap blocked di DoH.
                         -> Default internalDnsEnabled=false; jangan
                            intercept main-frame via OkHttp; sinkronisasi
                            Set-Cookie jika opt-in; whitelist domain
                            anti-bot/captcha; cek isThirdParty.

2. Halaman blank putih : Main-frame terblokir dibalas surrogate 200 kosong
                         atau 204 No Content; potensi MIME text/plain
                         pada surrogate subresource; injeksi javascript:
                         untuk CSS kosmetik.
                         -> Ganti blokir main-frame dengan halaman HTML
                            blokir internal (tombol Izinkan/Kembali);
                            MIME surrogate akurat per tipe resource; pakai
                            evaluateJavascript IIFE aman.

3. URL & nav bar hilang: Bottom nav + toolbar auto-hide saat scroll, tapi
   sampai hapus data     blank/unscrollable page tidak bisa digulir ke atas
                         untuk memunculkannya kembali (+ risiko state
                         hide/URL blank tersimpan saat restart).
                         -> Jangan pernah persist state hidden/immersive;
                            izinkan auto-hide HANYA bila halaman scrollable;
                            paksa tampil pada start/finish/error/blank/
                            ganti tab; pasang handle sentuh darurat.

4. UI ala Google Chrome: 3-4 lapis bar (chip tab + toolbar + baris aksi +
                         bottom nav) memakan tinggi layar baca komik.
                         -> 1 top bar ringkas gaya Chrome Mobile (tanpa
                            bottom nav di halaman web, tanpa baris aksi
                            kedua, chip tab default OFF di ponsel), menu
                            overflow ikon + list Chrome, tab switcher grid
                            2 kolom, NTP ala Chrome, swipe ganti tab.

5. Menu blokir & DNS   : AdblockDnsSettingsScreen menggabung semua kontrol;
   dipisah               config.enabled hanya mematikan DoH sementara
                         BuiltInBlocklist & FilterRuleEngine tetap jalan.
                         -> Pecah jadi 2 layar + 2 master toggle mandiri:
                            "Blokir Iklan & Pelacak" (adblockEnabled) dan
                            "DNS Aman (DoH)" (dohEnabled).

6. Kembali ke Beranda  : Berpindah layar/menu melepaskan BrowserScreen
   refresh & terjemah    dari komposisi sehingga WebView dibuat/dimuat
   hilang                ulang (loadUrl) & DOM terjemahan lenyap.
                         -> Pertahankan WebView di pool luar komposisi
                            & simpan BrowserScreen tetap mounted (overlay
                            route sekunder) atau cegah loadUrl ulang bila
                            URL sudah aktif di WebView.

7. Proses terjemahan   : Job terjemahan terikat scope Composable / satu
   berhenti saat buka    tab asal; keluar ke Settings atau buka tab baru
   tab baru / Settings   membatalkan coroutine / menghentikan apply DOM.
                         -> Pindahkan seluruh job & orkestrasi ke
                            AppViewModel.viewModelScope (SupervisorJob)
                            dengan sesi per-tab (Map<tabId, Session>);
                            WebView yang sedang menerjemahkan tidak boleh
                            di-destroy/evict oleh pool.

=========================================================================
TASK 1: PERBAIKI LOOP CEK ROBOT & HALAMAN BLANK PUTIH (MASALAH 1 & 2)
=========================================================================
Status: TODO

Target:
- Situs dengan Cloudflare Turnstile, reCAPTCHA, hCaptcha, dan SPA modern
  tetap terbuka normal saat Blokir Iklan & Pelacak / DNS diaktifkan.
- Tidak pernah muncul halaman blank putih akibat respons blokir 200/204.

Langkah:
[ ] 1. Perbaiki InternalDnsFetchClient.kt & default konfigurasi:
       - Ubah default `internalDnsEnabled` dari `true` menjadi `false`
         (tandai jujur "Eksperimental" di layar DNS).
       - Jika pengguna mengaktifkan `internalDnsEnabled`:
         * Jangan pernah meng-intercept `main frame` HTML, `iframe`
           dokumen, request `POST`/XHR/API/WebSocket, atau URL yang
           mengandung path challenge (`/cdn-cgi/`, `/recaptcha/`,
           `/turnstile/`, dll.).
         * Salin SEMUA header `Set-Cookie` dari respons OkHttp kembali
           ke `CookieManager.getInstance().setCookie(url, cookie)` dan
           flush agar cookie sesi/`cf_clearance` tidak hilang.
         * Pastikan dekompresi body (`gzip`/`br`) & `Content-Type` /
           `charset` diparsing bersih (pisahkan MIME dasar dari
           `; charset=...`, jangan kirim header `Content-Encoding` /
           `Content-Length` yang sudah tidak cocok dengan stream decode).
         * Respons `304`, error TLS/IO, atau status >= 400 dengan
           challenge header (`cf-mitigated: challenge`, `Server:
           cloudflare` 403/503) -> WAJIB return `null` (fallback ke
           WebView asli, bukan 204/blank!).
[ ] 2. Perbaiki DohDnsResolver.kt:
       - Pisahkan status `blocked` sejati (RCODE 3 NXDOMAIN, sinkhole
         `0.0.0.0` / `::`) dari respons kosong ambigu (`NOERROR` tanpa
         A/AAAA saat CNAME/tipe AAAA tidak tersedia). Jangan blokir
         host jika hanya gagal mendapatkan tipe A atau respons parsial.
       - Default `strictMode = false` & `blockFirstLoad3p = false`.
       - Bila `strictMode = true` memblokir situs utama, tampilkan opsi
         cepat "Izinkan Situs Ini" atau "Matikan Strict Mode".
[ ] 3. Tambah daftar bypass anti-bot/challenge & perbaiki BuiltInBlocklist:
       - Tambah `AntiBotBypassHosts` (selalu diizinkan sebelum
         FilterRuleEngine/BuiltInBlocklist/DoH, kecuali user eksplisit
         memblokir manual):
         * `challenges.cloudflare.com`, `static.cloudflareinsights.com`
           (bila menyebabkan gagal challenge), `cdn-cgi/` path
           (`challenge-platform`, `scripts`, `trace`)
         * `recaptcha.net`, `www.google.com/recaptcha`,
           `www.gstatic.com/recaptcha`
         * `hcaptcha.com`, `newassets.hcaptcha.com`, `imgs.hcaptcha.com`
         * `arkoselabs.com`, `client-api.arkoselabs.com`, `funcaptcha.com`
         * `captcha-delivery.com`, `ddos-guard.net`, `geo.captcha-delivery.com`
       - Perbaiki `BuiltInBlocklist.kt` mode `AGRESIF`:
         * Terapkan heuristik label (`ads`, `adservice`, `adserving`,
           `analytics`, `tracking`) HANYA untuk request **pihak ketiga**
           (`isThirdParty(host, pageHost) == true`) — jangan memblokir
           subdomain first-party milik website itu sendiri.
         * Pastikan CDN aset/gambar umum dan host auth/login tidak ikut
           terkena pencocokan heuristik.
[ ] 4. Perbaiki surrogate & blokir main-frame di BrowserScreen.kt dan
       AdblockSurrogates.kt:
       - **Main-frame (isForMainFrame == true) & shouldOverrideUrlLoading:**
         * DILARANG mengembalikan surrogate 200 kosong atau 204 No Content!
         * Bila host utama benar-benar diblokir oleh pengaturan pengguna,
           tampilkan **halaman blokir HTML internal** yang jelas (judul
           "Situs diblokir", nama host, alasan/sumber blokir: `CUSTOM` /
           `FILTER_LIST` / `BUILT_IN` / `DNS`, plus tombol/link aksi
           **"Izinkan situs ini & muat ulang"** dan **"Kembali"**) —
           melalui `loadDataWithBaseURL` atau intersep HTML ber-status
           403 UTF-8.
         * Pastikan counter `"Iklan diblokir"` juga bertambah saat
           blokir main-frame aktif (menutup catatan 8.6 doc lama).
       - **Subresource (bukan main-frame):**
         * Pastikan `shouldInterceptRequest` memakai MIME type akurat
           dari `AdblockSurrogates` (`application/javascript`, `text/css`,
           `image/gif`, `image/png`, `application/json` `{}`), BUKAN
           hardcoded `text/plain`.
         * Gunakan stub JS aman (bukan kosong mentah untuk skrip yang
           wajib ada, melainkan komentar noop valid `/* blocked */`).
       - **Audit `FilterRuleEngine.kt`:**
         * Aturan substring URL minimal panjang aman & hormati `$third-party`
           agar aturan filter list pendek tidak menyapu URL situs sah.
         * Pastikan aturan exception `@@` selalu menang atas semua lapis.
[ ] 5. Perbaiki injeksi CSS kosmetik & popup guard di AdblockScripts.kt:
       - Audit `BrowserScreen.kt`: pastikan injeksi CSS menggunakan
         `webView.evaluateJavascript("(function(){ ... })();", null)`
         dan BUKAN `webView.loadUrl("javascript:...")` agar dokumen tidak
         pernah tertimpa nilai kembalian JS.
       - Hindari selector kosmetik agresif yang bisa menyembunyikan
         `html`, `body`, `#app`, `#root`, atau modal captcha/login;
         sambungkan aturan kosmetik `##` / `#@#` dari `FilterRuleEngine`
         secara aman.
       - Sambungkan toggle `popupGuardEnabled` ke `onCreateWindow` dan
         `shouldOverrideUrlLoading` (menutup catatan 8.4 doc lama) serta
         izinkan popup berbasis gesture pengguna atau domain captcha/auth
         (`accounts.google.com`, `hcaptcha.com`, dll.).
[ ] 6. Tambah/update unit test:
       - `InternalDnsFetchClientTest`: bypass main-frame/challenge/POST,
         sync `Set-Cookie`, fallback `null` pada 403 Cloudflare challenge,
         decoding `Content-Type` dengan charset.
       - `DohDnsResolverTest`: `NOERROR` tanpa A/AAAA tidak salah jadi
         `blocked`, NXDOMAIN/sinkhole tetap `blocked`.
       - `BuiltInBlocklistTest`: domain anti-bot aman; heuristik `AGRESIF`
         tidak memblokir first-party.
       - `AdblockSurrogatesTest`: MIME benar (bukan `text/plain`) dan
         main-frame blocked mengembalikan HTML halaman blokir, bukan 200
         kosong / 204.
[ ] 7. Jalankan test terkait -> PASS, commit
       "fix adblock bot-check loops, blank white pages, and main-frame block page".

=========================================================================
TASK 2: KUNCI PENGAMAN ANTI-HILANG URL BAR & NAV BAR (MASALAH 3)
=========================================================================
Status: TODO

Target:
- URL bar, tombol tab, dan menu tidak pernah bisa hilang permanen,
  termasuk saat halaman blank putih, error, offline, atau di restart app.

Langkah:
[ ] 1. Pisahkan state tampilan krom sementara dari penyimpanan persisten:
       - `toolbarVisible` dan `isImmersiveReading` adalah state in-memory
         per sesi UI (JANGAN disimpan ke SharedPreferences/DataStore).
         Setiap cold start aplikasi WAJIB menampilkan chrome penuh.
       - Jika auto-hide diaktifkan, simpan hanya *preferensinya*
         (`autoHideToolbar: Boolean`), bukan status *sedang tersembunyi*.
[ ] 2. Aturan ketat kapan chrome BOLEH disembunyikan (`canAutoHideChrome`):
       - Auto-hide ke bawah HANYA aktif bila SEMUA terpenuhi:
         * `autoHideToolbar == true`
         * bukan `NewTabContent` (halaman tab baru)
         * halaman **beneran dapat digulir**: `scrollHeight > clientHeight
           * 1.25` (dicek via JS ringan / `computeVerticalScrollRange() >
           height * 1.25`)
         * bukan halaman error / halaman blokir / blank putih
         * tidak sedang loading awal (`progress < 100`)
       - Paksa `toolbarVisible = true` otomatis setiap kali:
         * `onPageStarted`, `onPageFinished` (bila halaman pendek/blank),
           `onReceivedError`, `onReceivedHttpError`, `onRenderProcessGone`
         * `activeTabId` berubah, tab baru dibuat, tombol Reload ditekan
         * keyboard terbuka / omnibox fokus / Find in Page dibuka
         * tombol Back ditekan saat chrome tersembunyi (langkah prioritas
           awal di `BackActionResolver`)
         * `onContentSizeChanged` mendeteksi halaman menyusut menjadi
           tidak bisa digulir
[ ] 3. Sediakan tombol/handle darurat selalu terjangkau:
       - Di **Mode Baca Penuh** (Immersive Reading), tampilkan pill mini
         semi-transparan "Tampilkan bar" di pojok layar (dengan padding
         `WindowInsets.safeDrawing`) + dukung ketuk area tepi atas (16dp)
         untuk memunculkan top bar kembali kapan saja.
       - Pastikan `onHideCustomView` / keluar fullscreen selalu dipanggil
         saat pindah tab atau menutup tab yang sedang fullscreen.
[ ] 4. Recovery startup anti-terkunci:
       - Tangani `onRenderProcessGone` di `WebViewClient` (buat ulang
         WebView aman + tampilkan pesan error dengan tombol "Muat Ulang"
         & pastikan toolbar terlihat penuh).
       - Sediakan halaman/deteksi blank-screen safeguard: bila halaman
         bukan `about:blank` selesai memuat dengan body kosong
         (`textLength == 0 && mediaCount == 0`) saat adblock aktif,
         munculkan banner ringan (bukan layar mati!) dengan tombol
         **"Muat ulang tanpa blokir untuk situs ini"**.
[ ] 5. Test `BrowserChromeVisibilityTest` (unit/Robolectric):
       - Halaman pendek/blank/error menolak auto-hide (`toolbarVisible`
         tetap `true`).
       - `onPageStarted`, `onReceivedError`, ganti tab, dan Back
         memulihkan `toolbarVisible = true`.
       - Restart aplikasi selalu membuka dengan `toolbarVisible = true`.
[ ] 6. Jalankan test terkait -> PASS, commit
       "prevent url bar lockout on blank, unscrollable, or crashed pages".

=========================================================================
TASK 3: PISAHKAN MENU "BLOKIR IKLAN & PELACAK" DARI "DNS AMAN" (MASALAH 5)
=========================================================================
Status: TODO

Target:
- Pengguna bisa mengaktifkan/mematikan Blokir Iklan & Pelacak sepenuhnya
  terpisah dari pengaturan DNS-over-HTTPS (DoH).
- Mematikan switch utama "Blokir Iklan & Pelacak" benar-benar mematikan
  SELURUH filter/blocklist/cosmetic/popup (menutup celah catatan 8.1-8.2
  doc lama).

Langkah:
[ ] 1. Pisahkan model config & migrasi aman di `DnsAdblockStorage.kt` /
       `AdblockConfig.kt`:
       - Kelompok **Blokir Iklan & Pelacak** (`adblockEnabled: Boolean`,
         terpisah dari `dohEnabled`):
         * `adblockEnabled` (default `true` atau ikuti state lama; bila
           `false` -> lewati `FilterRuleEngine`, `BuiltInBlocklist`,
           `cosmeticHidingEnabled`, `popupGuardEnabled` sepenuhnya!)
         * `trackerBlockingMode` (`NORMAL` / `AGRESIF` / `NONAKTIF`)
         * `filterUrls`, `customBlockRules`, `customAllowRules`,
           `autoUpdateFilters`
         * `cosmeticHidingEnabled` (default `false`)
         * `popupGuardEnabled` (default `true`, terhubung ke runtime)
         * `whitelist` & `blockedCount` & `AdblockActivityLog`
       - Kelompok **DNS Aman (DoH)** (`dohEnabled`, memakai field lama
         `config.enabled`):
         * `dohEnabled` (default `false`)
         * `dohUrl` (preset Google/Cloudflare/Quad9/AdGuard/Kustom)
         * `internalDnsEnabled` (default `false`, label Eksperimental)
         * `blockFirstLoad3p` (default `false`)
         * `strictMode` (default `false`)
         * `DnsCacheStore`
       - Pastikan migrasi dari SharedPreferences `"komik_browser"` lama
         aman (tidak mereset whitelist/URL DoH yang sudah disimpan user).
[ ] 2. Perbarui `AdblockDnsController.isRequestBlocked(...)`:
       - Cek `whitelist` & `isBypassedHost` (termasuk `AntiBotBypassHosts`)
         terlebih dulu.
       - Evaluasi `FilterRuleEngine` + `BuiltInBlocklist` **HANYA JIKA
         `adblockEnabled == true`**.
       - Evaluasi cache DoH / `warmHost` / `strictMode` / `blockFirstLoad3p`
         **HANYA JIKA `dohEnabled == true`**.
       - Dengan begitu:
         * Blokir Iklan ON + DNS OFF -> hanya filter & built-in aktif.
         * Blokir Iklan OFF + DNS ON -> hanya DoH yang menyaring DNS.
         * Keduanya OFF -> 100% browser murni tanpa intervensi.
[ ] 3. Buat 2 layar terpisah di UI:
       - **Layar 1: `AdblockTrackerScreen.kt`** (route `"adblock-tracker"`):
         * TopAppBar `"Blokir Iklan & Pelacak"`
         * Kartu Ringkasan: `"Iklan diblokir: N"` + badge Aktif/Nonaktif
           + Switch utama **"Aktifkan Blokir Iklan & Pelacak"**
         * Kartu Mode: `Normal` (disarankan & aman) | `Agresif` (peringatan
           bisa mengganggu beberapa situs) | `Nonaktif`
         * Kartu Fitur Tambahan: `Sembunyikan iklan kosmetik (CSS)`,
           `Blokir Popup & Redirect`
         * Kartu `Situs diizinkan (Whitelist)` + tombol Hapus & Urungkan
         * Kartu `Filter List & Aturan Kustom` (URL HTTPS, Blokir Kustom,
           Izin Kustom, Simpan Filter, Perbarui Filter)
         * Kartu `Log Aktivitas Blokir` (Semua / Diblokir / Diizinkan,
           aksi cepat Blokir / Whitelist, Bersihkan Log)
       - **Layar 2: `DnsSettingsScreen.kt`** (route `"dns-settings"`,
         tetap sediakan alias route `"adblock-dns"` -> `dns-settings`):
         * TopAppBar `"DNS Aman (DoH)"`
         * Switch utama **"Aktifkan DNS Aman (DoH)"**
         * Kartu Provider DoH (`Google`, `Cloudflare`, `Quad9`, `AdGuard`,
           `Kustom`) + field URL DoH HTTPS + `Tes DNS` + `Tes Blokir Iklan`
           + `Simpan` / `Simpan & Gunakan`
         * Kotak hasil tes (success/error semantik)
         * Kartu Opsi Lanjutan:
           - `DNS Internal Browser (Eksperimental)` + catatan risiko
             captcha/loop
           - `Anti-Lolos Pertama (3rd-party)`
           - `Strict mode (fail-closed)` + catatan risiko situs gagal buka
           - Tombol `Hapus Cache DNS`
[ ] 4. Perbarui `SettingsScreen.kt` (grup `"Privasi & Koneksi"`):
       - Baris 1: `"Blokir Iklan & Pelacak"` -> `"adblock-tracker"`
         (subjudul mis. `"Aktif · Normal · 128 diblokir"` / `"Nonaktif"`)
       - Baris 2: `"DNS Aman (DoH)"` -> `"dns-settings"`
         (subjudul mis. `"Aktif · Cloudflare"` / `"Nonaktif"`)
       - Baris 3: `"Proxy"` -> `"proxy"`
       - Hapus penggabungan lama & tambah pintasan `"Blokir Iklan &
         Pelacak"` di menu overflow dan popup perisai omnibox.
[ ] 5. Tambah/update unit & UI test:
       - `AdblockDnsControllerTest`: 4 kombinasi (`adblockEnabled` x
         `dohEnabled`); saat `adblockEnabled=false`, built-in & filter
         tidak memblokir sama sekali!
       - `AdblockTrackerScreenTest` & `DnsSettingsScreenTest`: verifikasi
         kedua layar terpisah, tidak saling mencampur kontrol.
[ ] 6. Jalankan test terkait -> PASS, commit
       "split tracker/adblock settings from dns-over-https with independent toggles".

=========================================================================
TASK 4: REDESIGN UI BROWSER ALA GOOGLE CHROME ANDROID (MASALAH 4)
=========================================================================
Status: TODO

Target:
- Tampilan akrab seperti Google Chrome Mobile: ruang baca komik maksimal
  (hanya 1 top bar ringkas yang bisa sembunyi aman), tanpa bottom bar
  dan tanpa baris tombol ganda.

Langkah:
[ ] 1. Hapus Bottom Navigation Bar & baris aksi kedua di layar browser:
       - Hapus `NavigationBar` permanen (`Beranda | Unduhan | Riwayat |
         Pengaturan`) dari shell utama; pindahkan navigasi `Riwayat`,
         `Unduhan`, `Bookmark`, dan `Pengaturan` ke **Menu Overflow `⋮`**
         (dan pintasan di Tab Baru), persis seperti Google Chrome Android.
       - Hapus `Baris navigasi/aksi cepat` (baris 48dp kedua di bawah
         toolbar).
       - Set default `"Tampilkan baris chip tab"` menjadi **OFF di layar
         ponsel** (opsi tetap ada di Pengaturan Browser bagi yang mau
         gaya desktop/tablet).
       -> Total menghemat ~100-150dp tinggi layar vertikal untuk komik!
[ ] 2. Top Bar tunggal gaya Google Chrome (`BrowserToolbar.kt`, ~56dp):
       - Kiri: tombol **Home** (`48dp`, `nav-home`) menuju Tab Baru.
       - Tengah: **Omnibox Pill** (`surfaceContainerHighest`, rounded
         penuh 24dp, tinggi sentuh `48dp`):
         * Ikon leading: **Gembok HTTPS / Perisai Blokir** (ketuk untuk
           sheet ringkas `"Info & Proteksi Situs"` -> lihat jumlah iklan
           diblokir di halaman ini + 1 ketuk **Jeda Blokir Situs Ini**
           + pintasan ke `"Blokir Iklan & Pelacak"`).
         * Teks domain tegas + path halus saat tidak fokus; URL penuh
           + clear `"X"` saat fokus (dengan panel saran: `"Tempel & Buka"`
           + maks 3 riwayat/bookmark).
         * (Bila perlu ruang, Reload/Stop ditaruh di strip ikon menu `⋮`
           seperti Chrome — atau ikon ringkas di ujung kanan omnibox).
       - Kanan:
         * Tombol **Jumlah Tab** gaya kotak Chrome `[N]` (`48dp`,
           `tab-count-button`; bila sedang menerjemahkan tab lain, tampil
           titik/progres indikator halus!).
         * Tombol **Menu Overflow `⋮`** (`48dp`, `menu-button`).
       - Garis **progress bar 2.5dp** menempel tepat di tepi bawah top bar.
       - **Gestur ala Chrome:**
         * Geser kiri/kanan pada top bar -> pindah tab sebelumnya/berikutnya.
         * Pull-to-refresh (tarik ke bawah saat di puncak halaman) -> muat
           ulang halaman (pastikan tidak bentrok dengan scroll komik ke atas).
       - Tetap patuhi aturan anti-lockout dari Task 2 saat auto-hide!
[ ] 3. Menu Overflow gaya Google Chrome (`DropdownMenu` / `Popup` rapi):
       - **Baris paling atas (strip 5 ikon horizontal `48dp`):**
         `←` (Back, `nav-back`), `→` (Forward, `nav-forward`),
         `☆` (Bookmark, `bookmark-button`), `ℹ` (Info/Perisai situs),
         `↻`/`✕` (Reload/Stop, `nav-reload-stop`).
         *(Jika test UI lama memeriksa tag tersebut di luar menu, perbarui
         UI test sesuai desain Chrome.)*
       - **Daftar vertikal berikon (1 baris rapi, divider halus):**
         * Tab baru
         * Tab samaran baru (`menu-private-tab`)
         * ---
         * Terjemahkan halaman (`menu-translator`)
         * Blokir Iklan & Pelacak (tampil status/angka `N` diblokir)
         * ---
         * Riwayat (`menu-history`)
         * Unduhan (`menu-downloads`)
         * Bookmark (`menu-bookmarks`)
         * ---
         * Bagikan (`menu-share`)
         * Salin tautan (`menu-copy-link`)
         * Cari di halaman (`menu-find-in-page`)
         * Situs desktop (`menu-desktop-mode`, dengan checkbox kanan)
         * Layar penuh baca
         * ---
         * Pengaturan (`menu-settings`)
[ ] 4. Tab Switcher Grid 2 Kolom ala Chrome (`TabSwitcherSheet.kt` / layar
       penuh):
       - Header: segmented ikon Tab Normal `(N)` | Tab Samaran `(N)`,
         tombol **`+` Tab Baru**, tombol Urungkan (bila baru menutup tab),
         dan menu `⋮` (`Tutup semua tab` dengan konfirmasi).
       - Isi: **`LazyVerticalGrid(columns = GridCells.Fixed(2))`** berisi
         kartu pratinjau tab (sudut 16dp, header kecil `DomainMonogram` +
         judul 1 baris + tombol `X` 48dp, isi snapshot thumbnail ringan
         atau blok monogram+domain bila tab belum ter-capture, border
         aksen primary pada tab aktif, badge kecil bila tab sedang
         **menerjemahkan**!).
       - Dukungan geser samping untuk menutup kartu tab + snackbar Undo.
[ ] 5. New Tab Page ala Google Chrome (`NewTabContent.kt`):
       - Minimalis: wordmark `"Komik Browser"`, kotak pencarian pill besar
         (`"Telusuri atau ketik alamat"`, ikon Search + Go), tanpa kartu
         berita atau elemen ramai.
       - Grid **2x4 shortcut tiles** (ikon lingkaran/squircle `48-56dp` +
         label 2 baris): 7 bookmark teratas + shortcut **`Buka .txt`**.
       - Bagian ringkas **`Lanjutkan / Terbaru`** di bawahnya (maks 5 item)
         + indikator pill kecil bila Blokir Iklan / Terjemah Otomatis aktif.
[ ] 6. Tetap pertahankan tema Material 3 Indigo / Gelap / AMOLED dari
       `tampilan-desain-ui.txt` (nyaman untuk membaca komik malam hari).
[ ] 7. Update UI test (`BrowserToolbarTest`, `TabSwitcherTest`,
       `NewTabContentTest`, `KomikBrowserAppTest`), jalankan -> PASS,
       commit "redesign browser chrome to match google chrome android layout".

=========================================================================
TASK 5: CEGAH REFRESH & HILANGNYA TERJEMAHAN SAAT PINDAH MENU (MASALAH 6)
=========================================================================
Status: TODO

Target:
- Membuka Menu `⋮`, Pengaturan, Blokir Iklan, DNS, Proxy, Bookmark,
  Riwayat, Unduhan, atau Tab Switcher lalu kembali ke halaman web TIDAK
  pernah me-refresh halaman, mereset posisi scroll, atau menghapus
  terjemahan yang sudah terpasang.

Langkah:
[ ] 1. Pertahankan `BrowserScreen` & `WebView` tetap hidup di luar
       transisi route:
       - Ubah `KomikBrowserApp.kt`: JANGAN mengganti `BrowserScreen`
         dengan `when (routePath)` yang meng-unmount `BrowserScreen`!
       - Pola aman: selalu render `BrowserScreen` di lapisan dasar
         (`Box`), lalu **tumpuk** route sekunder (`Settings`,
         `AdblockTracker`, `DnsSettings`, `Proxy`, `History`, `Downloads`,
         `Bookmarks`, `AiSettings`, `Translator`) di lapisan atasnya
         menggunakan `AnimatedVisibility` + latar `colorScheme.background`
         penuh (blokir sentuhan tembus ke belakang).
       - Dengan pola ini: ketika pengguna kembali dari Settings/Riwayat/
         Unduhan, `BrowserScreen` dan `AndroidView` WebView-nya **tidak
         pernah dihancurkan, di-recreate, atau di-reload**!
[ ] 2. Pasang pengaman ketat di `WebViewPool` & `AndroidView.update`:
       - Pisahkan **`WebViewPool`** ke level `AppViewModel` (tidak di
         `remember` di dalam Composable).
       - Saat memasang `webView` ke container `AndroidView`, selalu
         lepaskan parent lama (`(webView.parent as? ViewGroup)?.removeView(webView)`)
         TANPA memanggil `destroy()`, `clearView()`, atau `loadUrl()`.
       - Lacak `tab.pendingLoadUrl` / `lastCommittedRequestId` (atau
         `webView.tag`): **`webView.loadUrl(url)` HANYA boleh dipanggil**
         bila:
         * navigasi baru eksplisit dari pengguna (omnibox/bookmark/riwayat),
         * tombol Reload ditekan, atau
         * WebView baru saja dibuat untuk tab baru yang belum pernah
           memuat URL apa pun (`webView.url == null`).
         DILARANG memanggil `loadUrl(tab.url)` di dalam `AndroidView.update`
         atau `LaunchedEffect(tab.id)` saat tab sudah memuat URL tersebut!
[ ] 3. Jaga posisi scroll & hasil terjemahan:
       - Simpan `scrollY` di objek state tab hanya sebagai cadangan bila
         OS mematikan WebView (low-memory).
       - Saat kembali dari route sekunder, jangan panggil `restore()`,
         `reset()`, atau `onTextBlocks()` ulang; pastikan `[data-kb-tr]`
         dan `#kb-tr-overlay-root` tetap utuh di DOM dan sesi
         `PageTranslationController` tetap tersimpan.
[ ] 4. Tambah test `BrowserNavigationPersistenceTest`:
       - Simulasi: buka halaman -> terapkan terjemahan teks/gambar ->
         navigasi ke Settings -> Adblock -> Riwayat -> kembali ke
         Beranda -> verifikasi `loadUrlCount` tetap `1` (tidak refresh!),
         posisi scroll terjaga, dan `translations` / `imageItems` tetap
         `DONE` dan `applied == true`.
[ ] 5. Jalankan test terkait -> PASS, commit
       "keep browser webview and translations alive across menu and settings navigation".

=========================================================================
TASK 6: TERJEMAHAN TETAP BERJALAN SAAT BUKA TAB BARU / SETTINGS (MASALAH 7)
=========================================================================
Status: TODO

Target:
- Saat Tab A sedang menerjemahkan (teks, gambar, atau keduanya), membuka
  Tab Baru (Tab B), berpindah tab, atau masuk ke Settings/Menu TIDAK
  membatalkan atau menghentikan proses di Tab A.

Langkah:
[ ] 1. Pisahkan coroutine & orkestrasi terjemahan dari UI lifecycle:
       - Pastikan `PageTranslationController` (atau `TranslationManager`)
         dimiliki oleh `AppViewModel` / singleton aplikasi, dan semua
         job (`collectJob`, `textJob`, `imageJob`) dijalankan pada
         **`SupervisorJob() + Dispatchers.Main.immediate`** (mis.
         `viewModelScope`), BUKAN `rememberCoroutineScope()` atau
         `LaunchedEffect` di `BrowserScreen`.
       - Audit `BrowserScreen.kt`: hapus pembatalan/reset job di dalam
         `DisposableEffect.onDispose`, `onTabChanged`, `openSettings`,
         dan `openNewTab`.
       - Job hanya boleh dibatalkan oleh: aksi pengguna `Batalkan` /
         `Kembalikan asli`, penutupan tab tersebut (`onTabClosed(tabId)`),
         atau navigasi baru di tab yang **sama**.
[ ] 2. Terapkan Sesi Per-Tab (`Map<String, TabTranslationSession>`):
       - Hapus ketergantungan state tunggal bersama (`translationOriginTabId`).
       - Tiap tab menyimpan `textBlocks`, `translations`, `applied`,
         `images`, `imageItems`, `progress`, `isLoading`, `error`,
         `textJob`, `imageJob`, dan `pendingDomApply`.
       - Tab B yang dibuka sebagai New Tab atau halaman baru tidak
         menimpa progres maupun hasil Tab A.
[ ] 3. Lindungi WebView yang sedang menerjemahkan & sinkronkan apply DOM:
       - Di `WebViewPool`, aturan eviction (batas maksimum WebView aktif)
         **WAJIB melewati** tab yang statusnya `isTranslating == true`
         supaya WebView Tab A tidak ditutup di tengah jalan.
       - Saat batch teks atau gambar selesai di latar:
         * Selalu simpan hasilnya ke `TabTranslationSession[tabId]`.
         * Jika `WebView` Tab A masih tersedia di pool, jalankan
           `evaluateJavascript` lewat `WebViewBridge` milik pool (bukan
           menunggu Composable `LaunchedEffect` aktif!). Jika sementara
           dijeda oleh OS / tidak siap, tandai `pendingDomApply = true`
           lalu terapkan otomatis begitu Tab A kembali tampil.
[ ] 4. Tampilkan indikator progres ringan lintas layar:
       - Bila Tab A masih menerjemahkan saat pengguna berada di Tab B:
         tampilkan titik/progress ringkas pada tombol tab counter `[N]`
         dan badge `"Menerjemahkan..."` pada kartu Tab A di Tab Switcher
         Grid.
       - Saat kembali ke Tab A, `PageTranslatorPanel` / mini-bar langsung
         menampilkan progres terbaru yang sudah berjalan (tidak mulai
         dari 0).
[ ] 5. Tambah test `TranslationBackgroundContinuityTest`:
       - Mulai `translateText()` & batch gambar di Tab A -> buka Tab B
         (New Tab) & masuk ke route `"settings"` -> biarkan fake gateway
         selesai -> verifikasi job Tab A TIDAK dibatalkan, progres maju
         sampai selesai, hasil tersimpan di sesi Tab A, tidak bocor ke
         Tab B, dan langsung tampil saat kembali ke Tab A.
       - Tutup Tab A -> barulah job Tab A dibatalkan bersih.
[ ] 6. Jalankan test terkait -> PASS, commit
       "run per-tab translation jobs in viewmodel scope without ui cancellation".

=========================================================================
TASK 7: VERIFIKASI PENUH, REGRESI & CHECKLIST PERANGKAT NYATA
=========================================================================
Status: TODO

Langkah:
[ ] 1. Jalankan suite unit & UI test penuh lokal:
       - Test baru/update: `InternalDnsFetchClientTest`,
         `DohDnsResolverTest`, `BuiltInBlocklistTest`,
         `AdblockSurrogatesTest`, `AdblockDnsControllerTest`,
         `AdblockTrackerScreenTest`, `DnsSettingsScreenTest`,
         `BrowserChromeVisibilityTest`, `BrowserNavigationPersistenceTest`,
         `TranslationBackgroundContinuityTest`, serta test UI Chrome.
       - `.\gradlew.bat :app:testDebugUnitTest --rerun --console=plain`
[ ] 2. Push ke GitHub -> pastikan CI workflow `assembleDebug` hijau.
[ ] 3. Checklist uji manual di perangkat Android:
       a. **Cek Robot & Blank Putih (#1 & #2):**
          - Aktifkan Blokir Iklan (mode `Normal`, lalu coba `Agresif`)
            dan aktifkan DNS Aman (Google / Cloudflare / AdGuard /
            uBlockDNS) dengan `internalDnsEnabled = false`:
            buka 3+ situs dengan Cloudflare Turnstile / cek robot /
            hCaptcha -> harus lolos normal tanpa loop!
          - Buka situs SPA berat & situs komik -> tidak ada blank putih.
          - Coba blokir manual 1 domain lewat Aturan Kustom -> muncul
            halaman HTML blokir internal dengan tombol "Izinkan situs ini"
            (bukan putih polos).
          - Coba aktifkan `DNS Internal Browser (Eksperimental)` di situs
            Cloudflare -> pastikan fallback ke WebView / cookie tetap
            aman.
       b. **URL Bar & Nav Bar (#3):**
          - Aktifkan auto-hide toolbar -> buka halaman pendek, halaman
            blokir, dan halaman blank -> URL bar tetap tampil dan bisa
            diklik.
          - Aktifkan Mode Baca Penuh -> pastikan tombol/handle "Tampilkan
            bar" selalu bisa memulihkan UI tanpa hapus data.
          - Force-close & buka ulang app -> toolbar selalu muncul penuh.
       c. **UI Google Chrome (#4):**
          - Cek tinggi area baca komik (hanya 1 top bar, tanpa bottom bar
            & baris aksi kedua).
          - Uji menu `⋮`, strip ikon atas, tab switcher grid 2 kolom
            (Normal & Samaran), swipe kiri/kanan top bar ganti tab,
            pull-to-refresh, dan NTP shortcut grid.
       d. **Menu Terpisah (#5):**
          - Buka `Pengaturan` -> pastikan `"Blokir Iklan & Pelacak"` dan
            `"DNS Aman (DoH)"` terpisah.
          - Matikan switch `"Blokir Iklan & Pelacak"` saat `"DNS Aman"`
            ON -> pastikan filter & built-in tidak memblokir lagi.
          - Nyalakan `"Blokir Iklan"` saat `"DNS Aman"` OFF -> pastikan
            iklan inti terblokir tanpa query DoH.
       e. **Tidak Refresh & Terjemahan Tetap Jalan (#6 & #7):**
          - Terjemahkan halaman komik -> buka `Menu ⋮` -> `Pengaturan` ->
            `Riwayat` -> `Bookmark` -> kembali ke halaman -> halaman
            tidak reload, scroll tetap, terjemahan tetap ada.
          - Mulai proses terjemahan (teks + gambar) di Tab A -> langsung
            buka Tab B (Tab Baru) & buka `Pengaturan` selama 15 detik ->
            kembali ke Tab A -> progres terus berjalan / sudah selesai
            tanpa berhenti.
[ ] 4. Catat hasil & commit penyesuaian review bila ada.

=========================================================================
RISIKO & CATATAN JUJUR
=========================================================================
- **DNS Internal Browser (`InternalDnsFetchClient`):** di WebView Android,
  mengambil HTML utama lewat OkHttp hampir selalu memicu WAF/Cloudflare
  karena perbedaan *TLS fingerprint* JA3/JA4 dibanding Chromium. Karena
  itu opsi ini wajib default `false` (khusus eksperimen lanjutan), dan
  DNS-over-HTTPS tanpa OkHttp tetap bekerja sebagai penyaring blokir
  (atau melalui DNS Privat bawaan Android di level OS).
- **Kompatibilitas UI Test lama:** perubahan ke layout Google Chrome
  (memindahkan Back/Forward/Bookmark ke menu `⋮` dan menghapus Bottom
  Navigation Bar) akan memengaruhi test Compose UI lama yang mencari
  tombol navigasi atau `nav-downloads`/`nav-history`/`nav-settings` di
  bottom bar; test-test tersebut perlu diperbarui serentak di Task 4.
- **Batas RAM `WebViewPool`:** mempertahankan WebView tab yang sedang
  menerjemahkan dan menyimpan `BrowserScreen` tetap mounted berarti
  penggunaan RAM sedikit naik saat banyak tab dibuka. Tetap jaga batas
  maksimal WebView aktif (mis. 3–4 WebView non-translating) dan bersihkan
  WebView segera saat tab ditutup.
- **Verifikasi nyata:** perilaku Cloudflare Turnstile, `Set-Cookie`
  `cf_clearance`, pull-to-refresh vs scroll vertikal komik, serta
  auto-hide chrome wajib diuji di perangkat Android nyata (tidak cukup
  dengan unit test Robolectric).

=========================================================================
URUTAN COMMIT RENCANA
=========================================================================
1. fix adblock bot-check loops, blank white pages, and main-frame block page
2. prevent url bar lockout on blank, unscrollable, or crashed pages
3. split tracker/adblock settings from dns-over-https with independent toggles
4. redesign browser chrome to match google chrome android layout
5. keep browser webview and translations alive across menu and settings navigation
6. run per-tab translation jobs in viewmodel scope without ui cancellation
7. verify full regression suite and device test checklist