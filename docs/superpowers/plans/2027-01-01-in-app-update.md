RENCANA FITUR PEMBARUAN DALAM APLIKASI (IN-APP UPDATE)
======================================================

Tanggal        : 2027-01-01
Proyek         : Komik Browser (C:\Users\RafiRamadhan\ApkProjects\komik-browser)
Cakupan        : Update dari GitHub Releases + unduh APK + pasang lewat
                 layar instalasi Android, signing rilis, workflow rilis.
Keputusan user : - Sumber update: GitHub Releases repo ratna282/komik-browser
                   (repo akan dijadikan public oleh user).
                 - Signing: release keystore disimpan di GitHub Secrets.
                 - UX: cek otomatis saat app dibuka (maks 1x/24 jam, senyap),
                   tombol "Periksa Pembaruan" di Pengaturan, dialog
                   Perbarui / Nanti (opsional).

ALUR
----
1. User bump versionCode/versionName di app/build.gradle.kts, commit, lalu
   push tag `vX.Y.Z` (harus sama dengan versionName).
2. Workflow `.github/workflows/release.yml` menjalankan unit test, build
   `assembleRelease` dengan keystore dari Secrets, memberi nama APK
   `komik-browser-X.Y.Z.apk`, membuat `...apk.sha256`, lalu membuat GitHub
   Release berisi kedua aset itu.
3. App memanggil GitHub API `/repos/ratna282/komik-browser/releases/latest`.
   - tag_name `v0.2.0` dibandingkan dengan versionName terpasang.
   - Bila lebih baru: dialog "Pembaruan tersedia" (versi + catatan rilis).
4. "Perbarui" -> unduh aset `.apk` ke `cacheDir/updates/` sambil update
   progress, verifikasi SHA-256 dari aset `.apk.sha256`, lalu buka layar
   instalasi Android via FileProvider (butuh izin "Install unknown apps";
   app mengarahkan ke pengaturan izin bila belum diberikan).
5. "Nanti" -> dialog ditutup; cek otomatis berikutnya setelah 24 jam atau
   lewat tombol di Pengaturan.

TASK 1 - Pipeline rilis & signing
---------------------------------
- app/build.gradle.kts: buildConfig = true; versionCode 2 / versionName
  "0.2.0"; signingConfigs.release dari env KEYSTORE_FILE,
  KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD (fallback debug signing saat
  lokal tanpa env).
- AndroidManifest: izin REQUEST_INSTALL_PACKAGES + FileProvider
  `${applicationId}.updatefileprovider` (res/xml/update_file_paths.xml).
- .github/workflows/release.yml (trigger tag v*).
- .gitignore: *.jks, keystore.properties.
- docs/UPDATE.md: panduan setup secrets, jadikan repo public, cara rilis.
Commit: `add release signing, apk file provider, and release workflow`

TASK 2 - Modul update (versi, repositori, controller, installer)
----------------------------------------------------------------
- update/UpdateModels.kt: UpdateRelease, UpdatePhase, UpdateState,
  UpdateVersions, updateSubtitle.
- update/UpdateRepository.kt: fetch rilis terbaru + fetch teks checksum,
  pesan error Indonesia.
- update/UpdateInstaller.kt: interface + AndroidUpdateInstaller (FileProvider)
  + UnavailableUpdateInstaller.
- update/UpdateController.kt: cek otomatis (throttle 24 jam di KeyValueStore)
  & manual, unduh dengan progress + verifikasi SHA-256, batalkan unduhan,
  pasang, dialog/message state.
- Test: UpdateVersionsTest, UpdateRepositoryTest, UpdateControllerTest.
Commit: `add in-app update checker, apk downloader, and installer`

TASK 3 - Integrasi UI (dialog, Pengaturan, AppViewModel, KomikBrowserApp)
------------------------------------------------------------------------
- ui/UpdateDialog.kt + UpdateDialog di KomikBrowserApp; snackbar pesan.
- AppViewModel: updateController dengan installer/downloadDir dari
  appContext; auto check hanya aktif saat appContext ada.
- SettingsScreen: baris "Periksa Pembaruan" (tag settings-update) dengan
  subtitle status.
- Test: UpdateDialogTest, integrasi AppViewModel/KomikBrowserApp auto check
  + unduh + install dengan fake installer + MockWebServer.
Commit: `show update dialog and settings update check`

TASK 4 - Verifikasi penuh
-------------------------
- .\gradlew.bat :app:testDebugUnitTest --rerun --console=plain
- .\gradlew.bat :app:assembleDebug --console=plain
- Push branch; catat batasan: buat repo public, isi Secrets, dan pasang
  APK v0.2.0 sekali secara manual (dari versi lama) dilakukan user di GitHub.
