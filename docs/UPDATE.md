# Pembaruan Dalam Aplikasi (In-App Update)

Komik Browser memeriksa rilis baru di GitHub Releases repo
`ratna282/komik-browser`, mengunduh APK, memverifikasi SHA-256, lalu membuka
layar instalasi Android. Tidak perlu lagi mencari file APK secara manual.

## Persyaratan sekali saja

### 1. Jadikan repo public

GitHub API untuk Releases hanya bisa dibaca tanpa token jika repo public.
Buka **Settings → General → Danger Zone → Change visibility → Make public**.
Keystore rilis tidak pernah masuk repo (disimpan di GitHub Secrets).

### 2. Buat release keystore

Jalankan sekali di komputer (simpan file `.jks` dan password-nya baik-baik;
keystore yang hilang tidak bisa dipulihkan dan update berikutnya tidak bisa
menimpa versi lama):

```powershell
keytool -genkeypair -v -keystore komik-release.jks -alias komik -keyalg RSA -keysize 2048 -validity 10000
```

### 3. Isi GitHub Secrets

Buka **Settings → Secrets and variables → Actions → New repository secret**:

| Nama secret        | Isi                                                        |
|--------------------|------------------------------------------------------------|
| `KEYSTORE_BASE64`  | Isi base64 dari file `komik-release.jks`                   |
| `KEYSTORE_PASSWORD`| Password keystore                                          |
| `KEY_ALIAS`        | `komik` (atau alias yang dipakai saat membuat keystore)    |
| `KEY_PASSWORD`     | Password key (biasanya sama dengan password keystore)      |

Membuat base64 di PowerShell:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("komik-release.jks")) | Set-Clipboard
```

### 4. Pasang versi pertama yang punya fitur update (sekali saja)

Versi lama (0.1.0) belum punya fitur update dan ditandatangani dengan kunci
debug, sedangkan rilis resmi memakai keystore rilis. Android akan menolak
update jika tanda tangannya berbeda, jadi:

1. Hapus (uninstall) aplikasi lama dari HP.
2. Ambil APK dari GitHub Release `v0.2.0` (atau lebih baru) dan pasang.
3. Izinkan **Install unknown apps** untuk Komik Browser saat diminta.

Setelah versi ini terpasang, semua rilis berikutnya bisa diperbarui dari
dalam aplikasi.

## Cara merilis versi baru

1. Naikkan `versionCode` dan `versionName` di `app/build.gradle.kts`
   (misalnya `versionCode = 3`, `versionName = "0.2.1"`).
2. Commit, lalu buat dan push tag yang sama dengan `versionName`:

   ```powershell
   git tag v0.2.1
   git push origin v0.2.1
   ```

3. Workflow **Release APK** (`.github/workflows/release.yml`) akan menjalankan
   unit test, build `assembleRelease` bertanda tangan keystore rilis, lalu
   membuat GitHub Release berisi `komik-browser-0.2.1.apk` dan
   `komik-browser-0.2.1.apk.sha256`.
4. Pengguna menerima dialog **Pembaruan tersedia** saat membuka aplikasi
   (cek otomatis maksimal sekali per 24 jam) atau lewat
   **Pengaturan → Periksa Pembaruan**.

## Perilaku di aplikasi

- Cek otomatis saat aplikasi dibuka: senyap, maksimal sekali per 24 jam.
- Cek manual: **Pengaturan → Tentang & Pembaruan → Periksa Pembaruan**.
- Dialog update menampilkan versi terpasang → versi baru, catatan rilis,
  tombol **Perbarui** dan **Nanti**.
- Saat mengunduh: progress persen, tombol **Batalkan**; menutup dialog tidak
  menghentikan unduhan.
- Setelah unduhan selesai: SHA-256 dicocokkan dengan aset `.sha256`; jika
  cocok, layar instalasi Android langsung dibuka. Bila izin
  **Install unknown apps** belum diberikan, aplikasi membuka layar izinnya
  dan pengguna tinggal menekan **Install** lagi.
- Jika repo belum public atau rilis belum ada, cek manual menampilkan pesan
  kegagalan yang jelas dan tidak mengganggu pemakaian browser.
