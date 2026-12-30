# Desain: DNS Internal Browser (Intercept-Fetch, Opt-In)

Tanggal: 2026-12-31
Status: menunggu persetujuan pengguna

## Intent

Maksud pengguna: resolver DNS di dalam browser itu sendiri, seperti Chrome
Secure DNS — bukan meneruskan DNS seluruh perangkat lewat VPN. WebView tidak
menyediakan API mengganti resolver, jadi pendekatan yang dipilih pengguna:
**intercept-fetch opt-in** di `shouldInterceptRequest`.

## Perilaku

- Switch "DNS Internal Browser" di Pengaturan → Adblock & DNS (browser),
  tersimpan di `BrowserSettings.internalDnsEnabled` (default **false**).
- Aktif hanya bila: switch menyala DAN URL DoH terisi+valid (validator
  controller yang sama) DAN fetcher tersedia.
- Untuk request yang memenuhi syarat, aplikasi me-resolve host lewat DoH
  pilihan (`DohDnsResolver`, cache TTL yang sudah ada), lalu mengambil
  konten sendiri dengan OkHttp yang DNS-nya di-override ke hasil resolve
  itu (pin per-host; SNI/sertifikat tetap nama hostname asli), dan
  mengembalikan `WebResourceResponse` ke WebView.
- Deklarasi: ini meniru efek Chrome Secure DNS untuk request yang
  diintercept, bukan resolver internal WebView yang sebenarnya.

## Cakupan v1 (sengaja dibatasi)

- Hanya GET http/https (frame utama + subresource). Selain GET → null
  (jalur WebView normal).
- Request dengan header `Range` → null (streaming media tidak di-buffer).
- Host IP-literal / localhost → null.
- Urutan di intercept: pemeriksaan adblock yang ada tetap pertama
  (blocked → 204), baru internal-fetch.
- Host terblokir menurut jawaban DNS (NXDOMAIN/sinkhole) → 204 kosong.
- Error/timeout resolve atau fetch → null (fallback resolver sistem WebView).
- Timeout total 15 detik; body dibuffer dengan batas ukuran (di atas batas
  → null fallback). Tanpa HTTP cache v1.
- Header diteruskan: header request WebView + Cookie dari `CookieManager`
  bila belum ada. Redirect diikuti OkHttp (DNS override berlaku per-host).

## Bukan tujuan

- Mengganti resolver WebView/Chromium (tidak ada API-nya).
- Mengambil alih POST, WebSocket, service worker, atau media streaming.
- Mengubah jalur VPN `dns_only`/`full` yang sudah ada; mode ini independen
  dan bisa dipakai dengan atau tanpa VPN.

## Komponen baru

- `adblock/InternalDnsFetchClient.kt`:
  - `data class InterceptedRequest(url, method, headers)`
  - `sealed FetchOutcome { Blocked; Response(statusCode, headers, body) }`
  - `suspend fun fetch(request, dohUrl): FetchOutcome?` (null = fallback)
  - `Dns` override OkHttp berbasis `DohDnsResolver` (blokir via runBlocking,
    hasil lookup di-cache resolver).
- `BrowserSettings.internalDnsEnabled` (+ encode/decode, default false).
- `AppViewModel`: satu `DohDnsResolver` dipakai bersama controller adblock
  dan fetcher; fetcher diteruskan ke `BrowserScreen`.
- `BrowserScreen`: parameter `internalDnsFetcher: InternalDnsFetchClient? = null`;
  cabang intercept setelah adblock; mapping outcome → `WebResourceResponse`.
- `AdblockDnsSettingsScreen`: switch tag `adblock-internal-dns-toggle`,
  parameter `internalDnsEnabled: Boolean` + `onInternalDnsChange: (Boolean) -> Unit`.
- `KomikBrowserApp`: meneruskan nilai + callback ke `updateSettings`.

## Test

- `InternalDnsFetchClientTest` (MockWebServer + resolver palsu): GET ter-pin
  berhasil + header diteruskan; lookup blocked → Blocked; exception →
  null; non-GET → null; Range → null; body di atas batas → null.
- `AppSettingsStoreTest`: round-trip `internalDnsEnabled`.
- `AdblockDnsSettingsScreenTest`: toggle memanggil callback.
- Suite lama tetap hijau (fetcher null/default-off di jalur test lain).

## Risiko yang diterima

- Kompatibilitas situs bisa turun saat mode ini menyala (itulah sebabnya
  opt-in + fallback null seluas mungkin).
- Request yang tidak diintercept (POST/WS/SW) tetap memakai resolver
  sistem — kebocoran DNS parsial yang jujur, sama seperti batasan yang
  dinyatakan ke pengguna.
