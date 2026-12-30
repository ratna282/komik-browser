MASTER PLAN v3.0: KOMIK BROWSER — HAPUS VPN, PROXY BROWSER (OPSI B),
                  ADBLOCK UPGRADE & AUTO-TRANSLATE v2.1 (2 PARALEL)
======================================================================

Tanggal        : 2026-12-31
Proyek         : Komik Browser (C:\Users\RafiRamadhan\ApkProjects\komik-browser)
Branch         : feature/android-browser-komik
Basis Kode     : adblock-tracker-dns-flow.txt (10 test terarah hijau)
                 alur-penerjemahan.txt (10 test terarah hijau)
                 baseline Fase 1 (commit 013b95f s.d. a89043f)
Keputusan      : Opsi B (Hapus VPN DNS & TUN/smoltcp; Proxy pindah ke
                 level browser tanpa VPN) + Auto-Translate hormati mode
                 + Default 2 gambar paralel
Status         : SIAP DIKERJAKAN (Fase A-D, Task 1-15)

TUJUAN UTAMA
------------
1. Menghapus total fitur VPN Android (BrowserVpnService, VpnModeResolver,
   UblockDnsPolicy, izin BIND_VPN_SERVICE, onboarding VPN, syncVpn,
   dan stack TUN/smoltcp) sehingga tidak ada dialog izin VPN maupun
   konflik dengan aplikasi VPN lain di perangkat.
2. Memindahkan fitur Proxy ke level browser tanpa VPN (Opsi B) untuk
   WebView, InternalDnsFetchClient, PageImageLoader, FilterListUpdater,
   dan (opsional) AiClient.
3. Meningkatkan pemblokiran iklan, pelacak, popup, dan redirect di level
   browser (filter list uBlock/hosts, custom rules, third-party matching,
   smart surrogates, cosmetic CSS, cache DNS persisten, anti-lolos
   pertama 3rd-party, dan Log Aktivitas Blokir).
4. Menyempurnakan auto-translate agar ketika switch Otomatis aktif,
   SEMUA halaman nyata diterjemahkan tanpa terkecuali sambil tetap
   menghormati pilihan mode pengguna (TEXT / IMAGE / ALL) dan toggle
   Hanya Terlihat, dengan default 2 gambar paralel yang aman.
5. Menjaga kerapian dan integrasi lintas subsistem (Proxy x Adblock x
   Terjemahan) serta menutup item Fase awal yang masih tersisa (seperti
   latensi tes koneksi AI bila belum masuk branch).

KEPUTUSAN DESAIN TERPADU
------------------------
1. Arsitektur Proxy Level Browser (Opsi B, Tanpa VPN):
   - Jalur sederhana (HTTP/HTTPS proxy tanpa auth):
     Gunakan AndroidX ProxyController (WebViewFeature.PROXY_OVERRIDE)
     untuk WebView + java.net.Proxy pada OkHttpClient internal.
   - Jalur lanjutan (proxy ber-auth user:pass, SOCKS5, atau protokol
     upstream non-TUN dari rust/browser_core):
     Jalankan bridge loopback lokal strictly di 127.0.0.1:<port acak>
     (tidak diekspos ke LAN, ditutup bersih saat app onDestroy / proxy
     OFF), lalu arahkan ProxyController + OkHttp ke loopback tersebut.
   - Bypass wajib (agar tidak loop):
     localhost, 127.0.0.1, <local>, IP/host upstream proxy sendiri,
     serta host endpoint AI (default bypass; user bisa aktifkan toggle
     "Lewatkan API AI melalui Proxy").
   - Fallback perangkat lama (tanpa PROXY_OVERRIDE):
     Tampilkan peringatan jelas di UI Proxy bahwa WebView perangkat
     tidak mendukung override proxy; komponen OkHttp tetap memakai proxy.

2. Matriks Interaksi Proxy x DNS Adblock (4 Kombinasi):
   +----------+-------------+----------------------------------------+
   | Proxy    | DNS Adblock | Perilaku Eksekusi                      |
   +----------+-------------+----------------------------------------+
   | OFF      | OFF         | Koneksi sistem normal.                 |
   |          |             | FilterRuleEngine + BuiltInBlocklist    |
   |          |             | tetap aktif sesuai mode pelacak.       |
   +----------+-------------+----------------------------------------+
   | OFF      | ON          | Cek Whitelist -> Bypass -> Filter ->   |
   |          |             | BuiltIn -> DohDnsResolver.             |
   |          |             | InternalDnsFetchClient mem-pin IP      |
   |          |             | hasil DoH untuk GET/HEAD.              |
   +----------+-------------+----------------------------------------+
   | ON       | OFF         | WebView (ProxyController) + OkHttp     |
   |          |             | lewat proxy browser.                   |
   |          |             | FilterRuleEngine + BuiltInBlocklist    |
   |          |             | tetap jalan di shouldInterceptRequest. |
   +----------+-------------+----------------------------------------+
   | ON       | ON          | Keputusan blokir tetap dicek duluan    |
   |          |             | (Filter + BuiltIn + cek NXDOMAIN /     |
   |          |             | sinkhole DoH sebelum diteruskan).      |
   |          |             | Request yang DIIZINKAN TIDAK di-pin IP |
   |          |             | langsung, melainkan tetap diteruskan   |
   |          |             | lewat Proxy agar rute tidak bocor.     |
   +----------+-------------+----------------------------------------+
   - Opsi "Resolve DoH lewat Proxy":
     Default mengikuti kebijakan aman (direct bila upstream proxy belum
     siap / supaya cepat; bisa diaktifkan lewat proxy bila jaringan ISP
     memblokir endpoint DoH).

3. Kebijakan Endpoint DoH Baru (Setelah UblockDnsPolicy Dihapus):
   - Semua URL DoH https:// dengan host domain valid diterima (termasuk
     my.ublockdns.com/<id>, preset populer, maupun DoH self-hosted).
   - Tetap tolak: kosong, http://, tls://, udp://, quic://, tcp://, host
     IP literal, dan localhost.

4. Integrasi Terjemahan dengan Adblock & Proxy:
   - Host endpoint AI (AiClient) selalu di-bypass dari adblock.
   - PageImageLoader mematuhi isRequestBlocked (status khusus
     BLOCKED_ADBLOCK, tidak dihitung sebagai error AI) dan mengikuti
     ProxyController/OkHttp Proxy saat Proxy ON agar gambar komik yang
     dibatasi wilayah/jaringan tetap bisa diambil oleh worker paralel.
   - FilterListUpdater juga mendukung OkHttp Proxy saat Proxy ON.

5. Auto-Translate v2.1 (Semua Halaman Tanpa Kecuali, Hormati Mode):
   - Tidak ada allowlist/blocklist domain pada auto-translate: seluruh
     skema dokumen nyata (http://, https://, txt://lokal/<tabId>,
     file://, content://) otomatis diterjemahkan.
   - Dilewati hanya: URL kosong, about:blank, layar internal New Tab /
     Pengaturan.
   - Menghormati pilihan persisten pengguna:
     * mode (TEXT | IMAGE | ALL)
     * visibleOnly (Hanya Terlihat; bila false tetap viewport-first)
     * readerTheme & readerZoom (.txt)
     * imageConcurrency (default 2, pilihan manual 2 / 1)
   - Mismatch mode (.txt saat IMAGE, atau komik gambar murni saat TEXT):
     tampilkan hint status + tombol satu ketuk beralih mode, JANGAN
     ubah mode diam-diam dan JANGAN tampilkan error.
   - Tombol "Kembalikan asli" menahan muatan halaman saat ini saja
     (restoredForCurrentLoad = true), aktif kembali pada navigasi /
     reload / tab berikutnya.
   - Sesi per-tab (Map<String, TabTranslationSession>) menggantikan
     satu translationOriginTabId bersama.
   - Penjadwalan global gambar: Semaphore(2) lintas tab (tab aktif
     diprioritaskan; tab latar belakang maks 1 slot kosong). Adaptive
     throttle menurunkan konkurensi efektif sementara 2 -> 1 saat HTTP
     429 (menghormati Retry-After).
   - Saat aplikasi masuk background (onStop): jeda sementara antrean tab
     latar belakang; lanjutkan saat onStart.

6. Migrasi Penyimpanan Aman (Satu Sumber Kebenaran):
   - adblock_config_v1 : dohUrl, enabled, strictMode,
                         trackerBlockingMode, internalDnsEnabled,
                         blockFirstLoad3p, cosmeticHidingEnabled,
                         popupGuardEnabled, filterUrls, customBlockRules,
                         customAllowRules, autoUpdateFilters.
   - proxy_config_v1   : enabled, type (HTTP/HTTPS/SOCKS5/upstream),
                         host, port, auth (bila ada), bypassList,
                         proxyAiRequests, proxyDohRequests.
   - translation_prefs : autoTranslatePages, mode, visibleOnly,
                         readerTheme, readerZoom, imageConcurrency (2).
   - browser_settings_v1: hapus duplikasi dohUrl & adblockEnabled
                         setelah migrasi satu kali ke adblock_config_v1;
                         hapus flag mode VPN lama tanpa crash.

RUANG LINGKUP FILE
------------------
Dihapus (Task 1-2):
- vpn/UblockDnsPolicy.kt
- vpn/VpnModeResolver.kt
- vpn/BrowserVpnService.kt
- Layar/route onboarding VPN & dialog izin VPN
- Test: VpnModeResolverTest.kt, UblockDnsPolicyTest.kt (+ test VPN lain)
- Rust browser_core: dns_only, smoltcp/TUN, doh::post_query,
  doh::client_for bootstrap VPN, validate onboarding VPN

Baru (Proxy Level Browser - Task 3):
- proxy/ProxyModels.kt               (ProxyConfig, ProxyType,
                                      ProxyStatus, ProxyTestResult)
- proxy/ProxyStorage.kt              (persistensi proxy_config_v1 +
                                      migrasi dari browser_settings_v1)
- proxy/LocalProxyBridge.kt          (loopback 127.0.0.1 aman untuk
                                      auth/SOCKS5/upstream browser_core)
- proxy/BrowserProxyController.kt    (ProxyController WebView, OkHttp
                                      Proxy factory, bypass, tes proxy)
- ui/proxy/ProxySettingsScreen.kt    (UI konfigurasi, Tes Proxy + latensi)
- Test: ProxyStorageTest.kt, BrowserProxyControllerTest.kt,
  LocalProxyBridgeTest.kt, ProxySettingsScreenTest.kt

Baru (Peningkatan Adblock - Task 4-7):
- adblock/FilterRuleEngine.kt        (hosts, ||domain^, path,
                                      $third-party, @@exception, ##css)
- adblock/FilterListUpdater.kt       (streaming <= 10 MB, ETag, disk)
- adblock/AdblockSurrogates.kt       (200 JS/CSS/GIF 1x1)
- adblock/DnsCacheStore.kt           (cache persisten LRU + TTL)
- adblock/AdblockScripts.kt          (CSS kosmetik + guard popup komik)
- adblock/AdblockActivityLog.kt      (ring buffer log blokir/lolos)
- Test: FilterRuleEngineTest.kt, FilterListUpdaterTest.kt,
  AdblockSurrogatesTest.kt, DnsCacheStoreTest.kt, AdblockScriptsTest.kt,
  AdblockActivityLogTest.kt

Diperbarui (Integrasi Browser, Adblock & Auto-Translate v2.1):
- AndroidManifest.xml
- ui/KomikBrowserApp.kt
- ui/BrowserScreen.kt
- ui/AppViewModel.kt
- adblock/BuiltInBlocklist.kt
- adblock/AdblockDnsController.kt
- adblock/DnsAdblockStorage.kt
- adblock/DohDnsResolver.kt
- adblock/DohPresets.kt
- InternalDnsFetchClient.kt
- ui/adblock/AdblockDnsSettingsScreen.kt
- translator/PageTranslationController.kt
- translator/TranslationModels.kt
- translator/PageScripts.kt
- translator/PageImageLoader.kt
- translator/TranslationCache.kt
- translator/ImageSlicer.kt
- translator/ImageTextDetector.kt
- translator/PageTextChunker.kt
- translator/PromptBuilder.kt
- translator/ResponseParser.kt
- translator/AiClient.kt
- browser/TxtFileReader.kt
- ui/translator/PageTranslatorPanel.kt
- ui/translator/AiSettingsScreen.kt (cek latensi tes koneksi Task 14)
- README.md

(Catatan: sesuaikan nama package/folder tepat dengan konvensi repo.)

======================================================================

## Fase A: HAPUS VPN ANDROID & MIGRASI PROXY KE LEVEL BROWSER (OPSI B)
======================================================================

----------------------------------------------------------------
### Task 1: AUDIT & HAPUS FITUR VPN ANDROID + KEBIJAKAN HOST VPN
----------------------------------------------------------------
**Status:** TODO

Langkah:
- [ ] 1. Audit seluruh referensi VPN dan proxy di repo (grep):
       - BrowserVpnService, VpnModeResolver, UblockDnsPolicy, syncVpn,
         onApplyDns, VpnService.prepare, BIND_VPN_SERVICE, 10.111.222.2,
         onboarding VPN, serta field proxy di BrowserSettings.
       - Catat protokol proxy yang benar-benar aktif dipakai di repo
         (HTTP/HTTPS, SOCKS5, auth, atau upstream khusus di browser_core)
         untuk menentukan implementasi LocalProxyBridge di Task 2-3.
- [ ] 2. Update/hapus test terlebih dahulu:
       - Hapus VpnModeResolverTest dan UblockDnsPolicyTest (+ test UI/
         service VPN terkait).
       - Update AdblockDnsControllerTest & AdblockDnsSettingsScreenTest:
         * Host DoH https:// kustom di luar ublockdns.com & preset lama
           kini DITERIMA.
         * Save/enable tidak memanggil callback VPN.
         * Seluruh teks/error/dialog VPN hilang dari UI pengaturan.
- [ ] 3. Implementasi penghapusan:
       - Hapus BrowserVpnService, VpnModeResolver, UblockDnsPolicy,
         route/layar onboarding VPN, dan dialog izin VPN.
       - Bersihkan AndroidManifest.xml (hapus <service> VPN,
         BIND_VPN_SERVICE, dan foreground service izin VPN yang tidak
         dipakai komponen lain).
       - Hapus onApplyDns() dan syncVpn() dari KomikBrowserApp &
         AdblockDnsSettingsScreen.
       - Siapkan migrasi satu kali dari browser_settings_v1: pindahkan
         dohUrl/adblockEnabled ke adblock_config_v1 (bila kosong) dan
         konfigurasi proxy ke proxy_config_v1 (Task 3).
- [ ] 4. Jalankan test terkait -> PASS, commit
       "remove android vpn service and vpn-only doh host restrictions".

----------------------------------------------------------------
### Task 2: BERSIHKAN KODE TUN/SMOLTCP/DNS_ONLY DI RUST (browser_core)
----------------------------------------------------------------
**Status:** TODO

Langkah:
- [ ] 1. Audit semua fungsi & export di rust/browser_core:
       - Pisahkan modul khusus VPN/TUN (dns_only, stack TUN/smoltcp,
         doh::post_query, doh::client_for bootstrap 8.8.8.8/1.1.1.1/
         9.9.9.9, validate onboarding VPN) dari komponen proxy upstream
         non-TUN (bila masih ada dan dibutuhkan Opsi B).
- [ ] 2. Cabut kode VPN/TUN:
       - Jika proxy yang ada di browser_core hanya butuh upstream socket
         sederhana yang bisa diganti OkHttp/Kotlin murni: hapus modul
         TUN/smoltcp/DoH/VPN Rust dan evaluasi pelepasan crate/cargo-ndk
         (mempercepat CI & memperkecil APK).
       - Jika browser_core memuat protokol proxy khusus non-TUN: buang
         hanya smoltcp, TUN fd, dns_only, dan DoH VPN, lalu ekspos mode
         listener localhost 127.0.0.1 saja untuk LocalProxyBridge.
- [ ] 3. Verifikasi Rust (bila crate masih dipertahankan):
       - cargo test --manifest-path rust/browser_core/Cargo.toml
- [ ] 4. Commit "remove tun smoltcp and vpn dns modules from browser_core".

----------------------------------------------------------------
### Task 3: IMPLEMENTASI PROXY LEVEL BROWSER TANPA VPN (OPSI B)
----------------------------------------------------------------
**Status:** TODO

Target:
- Pengguna tetap bisa memakai Proxy di dalam Komik Browser tanpa
  VpnService, terintegrasi rapi dengan WebView, OkHttp fetcher,
  FilterListUpdater, PageImageLoader, dan opsi AiClient.

Langkah:
- [ ] 1. Test ProxyStorageTest:
       - Simpan & muat proxy_config_v1 (enabled, tipe, host, port, auth,
         bypassList, proxyAiRequests, proxyDohRequests).
       - Migrasi aman dari browser_settings_v1 lama; data korup/kosong
         fallback ke OFF tanpa crash.
- [ ] 2. Test LocalProxyBridgeTest (jika auth/SOCKS5/upstream dipakai):
       - Bind hanya di 127.0.0.1 (port ephemeral), meneruskan HTTP/HTTPS
         CONNECT ke upstream proxy dengan header auth bila perlu.
       - Menolak koneksi non-loopback dan menutup socket dengan bersih
         saat stop()/restart konfigurasi.
- [ ] 3. Test BrowserProxyControllerTest:
       - Validasi host/port/skema & cegah bypass kosong untuk localhost.
       - Memilih mode direct ProxyController untuk HTTP/HTTPS tanpa auth,
         dan LocalProxyBridge untuk SOCKS5/auth/upstream khusus.
       - Daftar bypass selalu memuat localhost, 127.0.0.1, <local>, dan
         host upstream proxy; hormati proxyAiRequests & proxyDohRequests.
       - okHttpProxy() menghasilkan Proxy yang tepat saat ON/OFF.
       - testProxy() (MockWebServer/fake clockMs) mengembalikan status +
         latensi (ms / dtk, memakai formatLatencyMs yang sama).
       - Fallback aman saat PROXY_OVERRIDE tidak didukung WebView.
- [ ] 4. Test ProxySettingsScreenTest (Robolectric Compose):
       - Switch aktifkan Proxy, input tipe/host/port/auth, daftar bypass,
         toggle "Lewatkan API AI melalui Proxy", toggle "Resolve DoH
         lewat Proxy", tombol "Tes Proxy" (tampil latensi), dan tombol
         "Simpan" / "Simpan & Gunakan".
       - Tidak ada teks/dialog izin VPN.
       - Tampilkan peringatan bila WebView perangkat tidak mendukung
         PROXY_OVERRIDE.
- [ ] 5. Implementasi:
       - proxy/ProxyModels.kt, ProxyStorage.kt, LocalProxyBridge.kt,
         BrowserProxyController.kt, ui/proxy/ProxySettingsScreen.kt.
       - Pasang BrowserProxyController di KomikBrowserApp & BrowserScreen
         (saat ON/OFF atau config berubah, langsung apply ke WebView +
         OkHttp client tanpa restart).
       - Kaitkan lifecycle app onDestroy untuk menutup LocalProxyBridge.
       - Kaitkan proxy ke FilterListUpdater, PageImageLoader,
         InternalDnsFetchClient (lihat matriks Task 6), dan AiClient
         (hanya bila proxyAiRequests = true).
- [ ] 6. Jalankan test terkait -> PASS, commit
       "move proxy to browser level without vpn using proxy override".

======================================================================

## Fase B: PENINGKATAN ADBLOCK & DNS TANPA VPN
======================================================================

----------------------------------------------------------------
### Task 4: UPGRADE MESIN FILTER (FILTER LIST, CUSTOM RULES & THIRD-PARTY)
----------------------------------------------------------------
**Status:** TODO

Target:
- Mengaktifkan kembali filterUrls/filterText dan meningkatkan akurasi
  BuiltInBlocklist untuk iklan/popup/pelacak situs komik.

Langkah:
- [ ] 1. Test FilterRuleEngineTest:
       - Parse hosts ("0.0.0.0 ..."), domain polos, komentar (# / !),
         "||domain.com^", "||domain.com/path", "$third-party" /
         "$~third-party", exception "@@||domain^", dan kosmetik
         "##.selector" / "domain#@#.selector".
       - Subdomain cocok, lookalike (notdoubleclick.net) tidak cocok.
       - Prioritas: Whitelist situs > Bypass (AI/DoH/Proxy/localhost) >
         Exception @@ > Custom Rules > Filter List > BuiltInBlocklist > DNS.
       - Uji performa ringan >= 10.000 aturan sintetis.
- [ ] 2. Test FilterListUpdaterTest (MockWebServer):
       - Unduh https:// saja, streaming cutoff <= 10 MB (termasuk
         chunked), dukungan ETag/If-Modified-Since (304), simpan cache ke
         disk, gagal unduh mempertahankan cache lama, rethrow
         CancellationException.
       - Menggunakan OkHttp Proxy saat BrowserProxyController aktif.
- [ ] 3. Update DnsAdblockStorageTest & BuiltInBlocklistTest:
       - Dukung filterUrls, customBlockRules, customAllowRules,
         autoUpdateFilters (migrasi rapi dari kunci lama).
       - Tambah daftar iklan/popup/redirect khas situs komik (tanpa
         menyentuh CDN gambar umum).
       - Persempit heuristik mode Agresif agar tidak salah blokir
         first-party (mis. "tracking.ekspedisi.com" aman).
- [ ] 4. Implementasi FilterRuleEngine, FilterListUpdater, update
       BuiltInBlocklist, DnsAdblockStorage, dan sambungkan ke
       AdblockDnsController.isRequestBlocked(url, pageHost, resourceHint).
- [ ] 5. Jalankan test terkait -> PASS, commit
       "upgrade adblock engine with filter lists, custom rules, and third-party matching".

----------------------------------------------------------------
### Task 5: SMART SURROGATES, COSMETIC CSS HIDING & GUARD POPUP/REDIRECT
----------------------------------------------------------------
**Status:** TODO

Langkah:
- [ ] 1. Test AdblockSurrogatesTest:
       - Script (.js / Sec-Fetch-Dest script) -> HTTP 200 JS noop aman.
       - Stylesheet (.css) -> HTTP 200 text/css kosong.
       - Pixel/gambar tracker -> HTTP 200 GIF 1x1 transparan.
       - JSON/XHR/lainnya -> 204 No Content (atau "{}" untuk JSON).
- [ ] 2. Test AdblockScriptsTest:
       - Generator CSS kosmetik (aturan global + domain halaman, hormati
         #@#.selector, escape aman).
       - Kosong bila domain di-whitelist atau cosmeticHidingEnabled OFF.
       - Guard JS anti-popup (window.open non-gesture) & penyembunyi
         overlay transparan penuh layar (tidak menyentuh tombol chapter).
- [ ] 3. Implementasi:
       - adblock/AdblockSurrogates.kt di shouldInterceptRequest().
       - adblock/AdblockScripts.kt via DOCUMENT_START_SCRIPT (jika
         didukung WebView) + fallback onPageStarted/onPageFinished.
       - shouldOverrideUrlLoading & onCreateWindow: tolak popup jika
         !isUserGesture atau host diblokir; tahan redirect lintas domain
         mencurigakan (isRedirect / !hasGesture) dengan snackbar aksi
         "Izinkan sekali".
- [ ] 4. Jalankan test terkait -> PASS, commit
       "add smart surrogates, cosmetic css hiding, and comic popup guard".

----------------------------------------------------------------
### Task 6: DoH UPGRADE, CACHE PERSISTEN, MATRIKS PROXY & ANTI-LOLOS 3P
----------------------------------------------------------------
**Status:** TODO

Langkah:
- [ ] 1. Test DnsCacheStoreTest:
       - Cache LRU persisten lintas sesi (maks 2.000 entri) dengan TTL +
         clockMs; prioritaskan simpan blocked=true; bersihkan saat URL
         DoH berubah atau tombol "Hapus Cache DNS".
       - Data korup/kosong tidak crash.
- [ ] 2. Update DohDnsResolverTest (MockWebServer):
       - POST wire-format dulu + fallback dns-json tetap hijau.
       - Negative cache (NXDOMAIN) dengan batas TTL aman min/max.
       - In-flight request coalescing (request paralel ke host sama
         hanya mengirim 1 query DoH).
       - testAdBlocking() menguji domain iklan kanonis untuk memastikan
         server DoH benar-benar memblokir iklan.
       - Pesan error SSL/timeout/HTTP tetap Bahasa Indonesia akurat.
       - Hormati opsi proxyDohRequests (route lewat OkHttp Proxy bila ON).
- [ ] 3. Update DohPresetsTest & InternalDnsFetchClientTest:
       - Preset Google/Cloudflare/Quad9 + preset DoH adblock terverifikasi
         (verifikasi URL resmi saat implementasi) + Kustom bebas https://.
       - InternalDnsFetchClient: dukung GET & HEAD; hormati strictMode
         (gagal DNS saat strict -> 204/error, bukan fallback resolver
         sistem); tetap fallback non-strict / body > 10 MB / Range.
       - PENTING (Opsi B - matriks Task 3): saat BrowserProxyController
         aktif, InternalDnsFetchClient TIDAK melakukan direct IP-pinning;
         cek NXDOMAIN/sinkhole DoH dijalankan dulu, lalu request yang
         diizinkan diteruskan via OkHttp/WebView Proxy.
       - Opsi "Anti-Lolos Pertama (Tunggu DNS 3rd-party)":
         timeout singkat 500-800 ms, thread pool terpisah & konkurensi
         terbatas agar tidak membuat WebView deadlock.
- [ ] 4. Implementasi DnsCacheStore, update DohDnsResolver, DohPresets,
       InternalDnsFetchClient, dan AdblockDnsController (aktifkan
       Internal DNS secara default saat DNS Adblock dinyalakan).
- [ ] 5. Jalankan test terkait -> PASS, commit
       "add persistent dns cache, proxy-aware fetch, and first-load 3p blocking".

----------------------------------------------------------------
### Task 7: UI PENGATURAN ADBLOCK, LOG AKTIVITAS & INTEGRASI BROWSER
----------------------------------------------------------------
**Status:** TODO

Langkah:
- [ ] 1. Test AdblockActivityLogTest:
       - Ring buffer (maks 200 entri): timestamp, pageHost, requestHost,
         keputusan (BLOCKED/ALLOWED/BYPASS), sumber (BUILT_IN /
         FILTER_LIST / CUSTOM / DNS / POPUP / WHITELIST).
       - Filter cepat (Semua / Diblokir / Diizinkan) & clear().
- [ ] 2. Update AdblockDnsSettingsScreenTest (Robolectric Compose):
       - Nol referensi VPN; status "Proteksi browser aktif (tanpa VPN)"
         + host DoH aktif + indikator bila sedang berdampingan Proxy.
       - Preset DoH + URL kustom bebas https://.
       - Tombol "Tes DNS" (latensi ms/dtk + hasil uji blokir iklan).
       - Tombol "Simpan" dan "Simpan & Gunakan" tanpa syncVpn.
       - Toggle: DNS Adblock, DNS Internal Browser, Anti-Lolos Pertama
         (3rd-party), Strict mode, Kosmetik CSS, Blokir Popup/Redirect,
         mode pelacak (Normal/Agresif/Nonaktif).
       - Filter List: URL langganan, jumlah aturan, waktu update,
         "Perbarui Filter", editor Custom Block/Allow, "Hapus Cache DNS".
       - Whitelist situs + panel/sheet "Log Aktivitas Blokir" dengan
         tombol satu ketuk "Blokir" / "Whitelist".
- [ ] 3. Implementasi AdblockActivityLog, update AdblockDnsSettingsScreen,
       menu overflow BrowserScreen ("Adblock: N diblokir", "Jeda situs
       ini", "Log Blokir", "Pengaturan Adblock & DNS", "Pengaturan
       Proxy"), dan integrasi PageImageLoader (bypass AI/DoH/Proxy +
       lempar kode khusus untuk status BLOCKED_ADBLOCK).
- [ ] 4. Jalankan test terkait -> PASS, commit
       "refresh adblock ui, activity log, and browser/proxy integration".

======================================================================

## Fase C: AUTO-TRANSLATE v2.1 (SEMUA HALAMAN, HORMATI MODE, 2 PARALEL)
======================================================================

----------------------------------------------------------------
### Task 8: MULTI-TAB SESSION, PERSISTENSI MODE & TRANSISI CERDAS
----------------------------------------------------------------
**Status:** TODO

Langkah:
- [ ] 1. Update PageTranslationControllerTest & TranslatorAutoGuardsTest:
       - Preferensi translationMode (TEXT/IMAGE/ALL), visibleOnly,
         readerTheme, readerZoom, dan imageConcurrency (default 2)
         persisten lintas restart/instance baru.
       - Tab A sedang menerjemahkan -> pindah Tab B (Otomatis ON, mode
         IMAGE) -> Tab B otomatis berjalan dengan mode IMAGE tanpa
         membatalkan Tab A; hasil Tab A hanya tertulis ke WebView Tab A.
       - Semaphore(2) global membatasi total worker gambar aktif <= 2
         lintas seluruh tab (tab aktif prioritas, tab latar belakang
         maks 1 slot kosong).
       - setMode() cerdas:
         * TEXT -> ALL pertahankan translations & textJob, tambah gambar.
         * IMAGE -> ALL pertahankan imageItems DONE & imageJob, tambah teks.
         * ALL -> TEXT / IMAGE hanya hentikan jalur yang dilepas.
       - openPanel() di tengah proses otomatis TIDAK membatalkan job atau
         me-reset progres.
       - shouldAutoTranslate = true untuk http, https, txt://lokal/*,
         file://, content://; false hanya untuk empty / about:blank /
         halaman internal.
       - restore() saat Otomatis ON menahan muatan itu saja
         (restoredForCurrentLoad = true); navigasi/reload berikutnya
         otomatis menerjemahkan lagi.
       - Mismatch mode (.txt saat IMAGE / komik gambar murni saat TEXT)
         menghasilkan hint ringan, bukan error, tanpa ubah mode.
- [ ] 2. Implementasi TabTranslationSession per tabId, hapus satu
       translationOriginTabId bersama, bersihkan di onTabClosed(tabId),
       pisahkan attachOrOpenPanel() vs restartTranslation(), simpan
       preferensi di storage, tambah Semaphore(2) global + hook
       pauseBackground()/resumeBackground().
- [ ] 3. Jalankan test terkait -> PASS, commit
       "add per-tab translation sessions, persistent mode, and smart transitions".

----------------------------------------------------------------
### Task 9: PEMICU AUTO-TRANSLATE GLOBAL (STARTUP, TAB, RELOAD, BFCACHE, SPA)
----------------------------------------------------------------
**Status:** TODO

Langkah:
- [ ] 1. Update TranslatorAutoGuardsTest & PageTranslationControllerTest:
       - Cold start dengan autoTranslatePages = true -> tab pertama
         otomatis collect + translate sesuai mode tersimpan tanpa
         memanggil openPanel().
       - Tab baru (omnibox, klik tautan, buka tab baru, popup gesture,
         openLocalTextTab .txt) -> otomatis diterjemahkan.
       - Reload URL yang SAMA -> forceReset = true lalu ulangi sesuai mode.
       - Back/Forward (bfcache) -> cek penanda DOM ([data-kb-tr] /
         #kb-tr-overlay-root sesuai mode); hilang/tidak lengkap -> ulangi.
       - Navigasi SPA (pushState/replaceState/hashchange) -> debounce
         600-900 ms lalu rescan & translate.
       - Toggle Otomatis OFF -> ON langsung memicu halaman aktif.
       - Lifecycle onStop menjeda tab latar belakang; onStart melanjutkan.
- [ ] 2. Implementasi hook dengan loadGeneration per tab di BrowserScreen &
       AppViewModel (onPageFinished, doUpdateVisitedHistory, reload,
       openLocalTextTab, onTabActivated, startup check, onStart/onStop).
       Tutup mini-bar hanya menyembunyikan bar, tidak memutus proses.
- [ ] 3. Jalankan test terkait -> PASS, commit
       "trigger auto translate across startup, tabs, reload, bfcache, and spa".

----------------------------------------------------------------
### Task 10: CAKUPAN TEKS, PRESERVASI TAG INLINE & HEMAT TOKEN
----------------------------------------------------------------
**Status:** TODO

Langkah:
- [ ] 1. Update PageScriptsTest & PageTextChunkerTest:
       - Preservasi markup inline (text-node replacement agar tag <a>,
         <b>, <br> dan href tetap utuh & bisa diklik; restore bersih).
       - Monotonic ID global window.__kbTrNextId; hapus batas keras
         2.000 blok (lanjut paging aman per batch).
       - Pindai iframe same-origin (abaikan cross-origin aman) & open
         Shadow DOM (el.shadowRoot).
       - Opsi atribut UI terlihat (placeholder, title, alt, aria-label,
         input value) dengan data-kb-tr-attr + backup/restore.
       - Filter token non-teks (angka murni, URL, email, simbol saja).
       - Dedupe string identik per halaman (kirim 1x ke AI, terapkan ke
         semua node kembar).
       - Tetap lewati script/style/noscript/textarea/overlay; HTML biasa
         lewati <pre>/<code> kode, .txt / <pre> tunggal tetap via
         preparePlainTextScript.
       - Opsi terjemah document.title (non-blocking, bisa dipulihkan).
- [ ] 2. Implementasi di PageScripts.kt & PageTranslationController.kt.
- [ ] 3. Jalankan test terkait -> PASS, commit
       "preserve inline markup, dedupe text, and cover attrs/shadow dom".

----------------------------------------------------------------
### Task 11: GAMBAR KOMIK, 2 PARALEL, REGION DECODER & VIEWPORT-FIRST
----------------------------------------------------------------
**Status:** TODO

Langkah:
- [ ] 1. Update PageScriptsTest, PageImageLoaderTest, ImageSlicerTest &
       PageImageBatchTest:
       - parseImages & PageImageLoader menerima data:image/... (hasil
         canvas toDataURL untuk blob:/data:) selain http/https, patuh
         MAX_BYTES 15 MB, tanpa request jaringan untuk data: URI.
       - Lazy-load diperluas: data-echo, data-url, data-lazy,
         <picture><source srcset>, CSS background-image url().
       - Canvas > 4.000.000 piksel di-downscale proporsional.
       - Hapus batas 150 gambar/halaman; ID stabil data-kb-img-key.
       - Antrean viewport-first (gambar di layar dikerjakan dulu);
         visibleOnly=true ikut mengantrekan panel saat masuk viewport.
       - Observer dinamis (MutationObserver + load gambar, throttle
         1.000-1.500 ms), abaikan #kb-tr-overlay-root & [data-kb-tr].
       - Tandai likelyNonComic (ikon/emoji/banner rasio ekstrem) dan
         guard format non-raster (image/svg+xml, GIF animasi).
       - ImageSlicer: BitmapRegionDecoder (+ inSampleSize lebar maks
         1280 px) agar maks 1 slice per worker (2 slice total saat 2
         paralel) berada di RAM; recycle segera; skip slice polos/blank
         secara lokal sebagai NO_TEXT tanpa memanggil API Vision.
       - Eksekusi 2 gambar paralel:
         * Maks in-flight benar-benar 2 (bukan 1 dan bukan > 2).
         * Error/timeout worker 1 tidak membatalkan worker 2.
         * Out-of-order completion tetap akurat (done/failed & overlay
           tepat lewat data-kb-img-key).
         * Cancel/restore/navigasi baru membatalkan kedua worker + buang
           hasil lama (imageVersion guard).
         * In-flight coalescing untuk URL / hash bytes identik.
         * Adaptive throttle HTTP 429 menurunkan konkurensi efektif
           2 -> 1 untuk sisa batch (set flag isThrottledToSingle).
         * Gambar ditolak adblock berstatus BLOCKED_ADBLOCK (bukan error
           AI) dan PageImageLoader memakai proxy saat Proxy ON.
- [ ] 2. Implementasi di PageScripts, PageImageLoader, ImageSlicer,
       ImageTextDetector, dan PageTranslationController (supervisorScope,
       update atomik, Semaphore(2) global, coalescing map).
- [ ] 3. Jalankan test terkait -> PASS, commit
       "add 2-way parallel comic translation, region slicing, and viewport priority".

----------------------------------------------------------------
### Task 12: CACHE, CHUNKING, RETRY 429 & .TXT BESAR/ENCODING
----------------------------------------------------------------
**Status:** TODO

Langkah:
- [ ] 1. Update TranslationCacheTest:
       - Kunci cache TEKS & GAMBAR (penuh + slice) wajib menyertakan
         targetLanguage + styleInstruction + model + promptVersion.
       - Entri lama tanpa metadata diabaikan aman.
       - Debounced flush aman untuk 2 worker paralel; tambah clearCache()
         & jumlah entri.
- [ ] 2. Update PageTextChunkerTest, PromptParserTest & AiClientTest:
       - Konteks kesinambungan read-only (maks 2 baris akhir) antar chunk.
       - Adaptive chunk split (bagi 2 dan coba ulang 1x saat JSON
         terpotong/invalid).
       - Retry 1x exponential backoff untuk error jaringan/5xx/429 &
         hormati header Retry-After.
       - Error 1 chunk teks mencatat peringatan & MELANJUTKAN chunk lain.
       - Timeout gambar PER SLICE (15-20 dtk per slice, independen per
         worker; ganti batas lama 8 dtk untuk seluruh gambar+slice).
       - Deteksi non-vision (HTTP 400/422): hentikan kedua worker gambar
         dengan 1 pesan jelas; mode ALL tetap menuntaskan teks.
       - AiClient mematuhi BrowserProxyController bila proxyAiRequests ON.
       - TxtFileReader: deteksi encoding fallback (UTF-8, UTF-16 BOM,
         Windows-1252/Shift-JIS) & penanganan aman file > 2 MB.
- [ ] 3. Implementasi di TranslationCache, PageTextChunker, PromptBuilder,
       ResponseParser, AiClient, PageTranslationController, TxtFileReader.
- [ ] 4. Jalankan test terkait -> PASS, commit
       "harden cache keys, adaptive chunk retry, per-slice timeouts, and txt encoding".

----------------------------------------------------------------
### Task 13: OVERLAY GAMBAR KOMIK & UI PANEL / MINI-BAR
----------------------------------------------------------------
**Status:** TODO

Langkah:
- [ ] 1. Update PageScriptsTest (overlay):
       - Sinkronisasi window.visualViewport (resize & scroll) agar posisi
         presisi saat pinch-zoom; bersihkan listener di remove script.
       - Auto-fit ukuran font (clamped min/max) & kontras adaptif
         opsional (balon terang vs gelap).
       - Toggle intip gambar asli (global / per gambar) tanpa hapus hasil.
       - Debounce rAF saat 2 worker selesai berdekatan.
- [ ] 2. Update PageTranslatorPanelTest:
       - Saat Otomatis ON: mode (Teks/Gambar/Semua) & Hanya Terlihat
         TETAP aktif/interaktif; label "Otomatis aktif: semua halaman
         (Mode: <Teks/Gambar/Semua>)".
       - Hint mismatch mode + tombol cepat beralih mode.
       - Mini-bar: progres ("Teks 5/6 • Gambar 12/15 • 1 gagal"),
         indikator throttle ("Limit API, melambat 1x"), aksi "Ulangi
         Gagal", "Intip Asli", "Batal", "Kembalikan Asli", "Perluas",
         banner 1 baris bila AI settings kosong / model non-vision.
       - Panel terurai: pilihan "Paralel gambar: 2 / 1" (default 2),
         "Terjemahkan Ulang" (bypass cache), "Hapus Cache" + jumlah
         entri, toggle "Lewati ikon/banner" & "Sertakan atribut UI",
         "Jeda di tab ini", serta hitungan request/cache-hit sesi.
- [ ] 3. Implementasi di PageScripts, TranslationModels/ImageSlicer
       (opsional flag darkBubble), PageTranslatorPanel, BrowserScreen,
       dan update README.md.
- [ ] 4. Jalankan test terkait -> PASS, commit
       "improve comic overlay sync and mode-aware translator controls".

======================================================================

## Fase D: AUDIT ITEM FASE AWAL & VERIFIKASI TERPADU
======================================================================

----------------------------------------------------------------
### Task 14: TUTUP SISA ITEM FASE AWAL (LATENSI AI & BROWSER UMUM)
----------------------------------------------------------------
**Status:** TODO

Langkah:
- [ ] 1. Cek apakah latensi tes koneksi model AI (ConnectionTestResult,
       clockMs = System.nanoTime() / 1_000_000L, formatLatencyMs "342 ms"
       / "1,25 dtk", reset saat validasi gagal) sudah terimplementasi di
       AiClient/TranslatorController/AiSettingsScreen; bila belum,
       lengkapi bersama helper formatLatencyMs yang dipakai bersama Tes
       DNS (Task 6) dan Tes Proxy (Task 3).
- [ ] 2. Cek cepat kesiapan utilitas browser umum yang diusulkan di v2.2
       (multi-tab + undo + LRU pool, BackHandler berprioritas, riwayat
       tab long-press Back/Forward, omnibox, Bookmark/Riwayat, Find in
       Page, Download/skema eksternal, Mode Desktop, auto-hide toolbar);
       catat mana yang sudah berjalan dan jadwalkan kekurangannya bila
       ada di luar lingkup migrasi ini.
- [ ] 3. Commit bila ada tambahan perbaikan.

----------------------------------------------------------------
### Task 15: AUDIT BEBAS VPN, REGRESI PENUH & UJI PERANGKAT NYATA
----------------------------------------------------------------
**Status:** TODO

Langkah:
- [ ] 1. Audit grep akhir bebas sisa VPN:
       Nol referensi tersisa ke BrowserVpnService, VpnModeResolver,
       UblockDnsPolicy, BIND_VPN_SERVICE, 10.111.222.2, syncVpn, atau
       onApplyDns (kecuali catatan riwayat di README.md bila perlu).
- [ ] 2. Jalankan suite test penuh lokal:
       - .\gradlew.bat :app:testDebugUnitTest --rerun --console=plain
       - cargo test --manifest-path rust/browser_core/Cargo.toml
         (hanya jika crate browser_core tetap dipertahankan)
- [ ] 3. Push ke GitHub -> jalankan CI workflow assembleDebug (dan pastikan
       pipeline cargo-ndk bila ada / removal-nya berjalan hijau).
- [ ] 4. Checklist uji manual terpadu di perangkat Android:
       a. Migrasi & Bebas VPN:
          - Update dari APK lama yang sebelumnya menyalakan VPN -> tidak
            crash, tidak muncul dialog izin VPN atau ikon VPN status bar.
          - Jalankan bersamaan dengan aplikasi VPN pihak ketiga -> tidak
            saling memutus.
       b. Matriks Proxy (Opsi B) x Adblock/DNS:
          - Proxy OFF + DNS ON (preset & kustom non-ublockdns): Tes DNS
            tampil latensi + uji blokir iklan; iklan/sticky/popup/redirect
            terblokir; reload & restart pakai cache DNS persisten.
          - Proxy ON + DNS OFF: cek IP browser & OkHttp lewat proxy;
            iklan di BuiltInBlocklist/FilterRuleEngine tetap diblokir.
          - Proxy ON + DNS ON: request iklan diblokir sebelum keluar,
            request yang diizinkan tetap lewat proxy (tidak bocor direct
            IP-pinning); coba toggle "Resolve DoH lewat Proxy".
          - Uji Log Blokir -> whitelist CDN gambar komik & aksi "Izinkan
            sekali" pada redirect yang salah tahan.
       c. Auto-Translate v2.1 (Hormati Mode, 2 Paralel):
          - Pilih ALL + Otomatis ON -> restart app -> tab pertama
            otomatis terjemahkan teks + gambar tanpa membuka panel.
          - Ganti ke IMAGE -> restart -> tetap IMAGE; buka file .txt ->
            muncul hint (bukan error) + tombol beralih ke Teks.
          - Buka 3 tab (HTML + komik + .txt lokal) -> tidak tertukar,
            ganti TEXT -> ALL di Tab 1 tidak ulangi teks yang selesai.
          - Reload URL sama & Back/Forward (bfcache) -> terjemahan ulang/
            pulih otomatis.
          - Chapter webtoon panjang (> 150 gambar, lazy-load, strip
            tinggi, slice polos): 2 gambar paralel, viewport-first,
            out-of-order rapi, slice polos skip lokal, pinch-zoom presisi,
            tidak OOM/ANR; cek status BLOCKED_ADBLOCK untuk gambar iklan.
          - Uji endpoint rate-limit/429 -> throttle otomatis ke 1 worker.
          - Uji ganti bahasa target + "Terjemahkan Ulang" (cache tidak
            basi), tombol "Kembalikan asli" -> Next Chapter lanjut
            otomatis, serta Home (onStop) -> kembali (onStart).
- [ ] 5. Catat hasil & commit penyesuaian review bila ada.

----------------------------------------------------------------
RISIKO & BATASAN YANG PERLU DIPERHATIKAN (JUJUR)
----------------------------------------------------------------
- Cakupan WebView tanpa VPN:
  * ProxyController (PROXY_OVERRIDE) tidak tersedia di WebView sangat
    lama; fallback OkHttp tetap berjalan tetapi halaman WebView harus
    memberi peringatan jujur.
  * DNS Internal Browser (tanpa proxy) mencakup GET/HEAD yang
    diintercept; POST, WebSocket, service worker, dan media Range tetap
    memakai resolver sistem (kecuali host yang sudah diblokir filter).
- Kebocoran/rute DNS saat Proxy ON + DNS ON:
  * Bila DoH di-resolve langsung (bukan lewat proxy), ISP bisa melihat
    query DNS domain yang dikunjungi meski konten lewat proxy. Sediakan
    toggle "Resolve DoH lewat Proxy" agar pengguna bisa memilih prioritas
    kecepatan vs privasi.
- Keamanan LocalProxyBridge:
  * Jika loopback lokal dipakai untuk auth/SOCKS5/upstream, wajib bind
    strictly ke 127.0.0.1 (tidak pernah 0.0.0.0), pakai port acak, dan
    tutup saat aplikasi berhenti atau proxy dimatikan.
- Anti-Lolos Pertama & deadlock WebView:
  * Blocking singkat di shouldInterceptRequest wajib dibatasi timeout
    500-800 ms, thread pool terpisah, dan default hanya untuk host
    third-party agar loading halaman tidak macet.
- Biaya API, HTTP 429 & RAM pada Auto-Translate 2 Paralel:
  * Mode semua halaman + 2 gambar paralel mempercepat pembacaan tetapi
    juga mempercepat pemakaian kuota; dedupe teks, skip slice polos,
    coalescing, BitmapRegionDecoder (1 slice/worker), Semaphore(2)
    global, dan adaptive throttle 429 ke 1 menjadi pengaman wajib.
- Situs komik ekstrem (DRM, canvas cross-origin, anti-adblock, animasi
  DOM):
  * Canvas tanpa CORS tetap gagal dibaca pikselnya; DOM observer wajib
    throttle 1-1,5 dtk; CSS kosmetik & guard popup dipisahkan dengan
    toggle "Whitelist situs ini".
- Verifikasi nyata:
  * Build APK (assembleDebug) dan Rust (bila dipertahankan) diverifikasi
    di CI GitHub; perilaku PROXY_OVERRIDE, DOCUMENT_START_SCRIPT,
    MutationObserver, visualViewport pinch-zoom, dan BitmapRegionDecoder
    wajib diuji langsung di perangkat Android nyata.

----------------------------------------------------------------
STATUS BASELINE SAAT INI
----------------------------------------------------------------
Hijau sebelum migrasi:
- Fase 1 (commit 013b95f s.d. a89043f): 212 unit test Android & 20 Rust
  test hijau (1 ignored).
- Adblock/DNS/VPN: BuiltInBlocklistTest, AdblockDnsControllerTest,
  DnsAdblockStorageTest, DohDnsResolverTest, DohPresetsTest,
  InternalDnsFetchClientTest, AdblockDnsSettingsScreenTest,
  VpnModeResolverTest (akan dihapus), UblockDnsPolicyTest (akan dihapus),
  PageImageLoaderTest.
- Terjemahan: PageTranslationControllerTest, PageImageBatchTest,
  PageTranslatorPanelTest, PageScriptsTest, PageTextChunkerTest,
  TranslationCacheTest, ImageSlicerTest, PromptParserTest, AiClientTest,
  TranslatorAutoGuardsTest.

----------------------------------------------------------------
URUTAN COMMIT RENCANA (FASE A-D)
----------------------------------------------------------------
Fase A (Hapus VPN + Proxy Opsi B):
1. remove android vpn service and vpn-only doh host restrictions
2. remove tun smoltcp and vpn dns modules from browser_core
3. move proxy to browser level without vpn using proxy override

Fase B (Upgrade Adblock & DNS):
4. upgrade adblock engine with filter lists, custom rules, and third-party matching
5. add smart surrogates, cosmetic css hiding, and comic popup guard
6. add persistent dns cache, proxy-aware fetch, and first-load 3p blocking
7. refresh adblock ui, activity log, and browser/proxy integration

Fase C (Auto-Translate v2.1):
8. add per-tab translation sessions, persistent mode, and smart transitions
9. trigger auto translate across startup, tabs, reload, bfcache, and spa
10. preserve inline markup, dedupe text, and cover attrs/shadow dom
11. add 2-way parallel comic translation, region slicing, and viewport priority
12. harden cache keys, adaptive chunk retry, per-slice timeouts, and txt encoding
13. improve comic overlay sync and mode-aware translator controls

Fase D (Audit & Finalisasi):
14. (bila perlu) show latency on ai connection test / close browser util gaps
15. verify full regression, vpn-free audit, and device checklist updates
