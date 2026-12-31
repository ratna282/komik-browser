# UI/UX Plan v1.0 Progress Ledger

Task 1 Ruling: token M3 diperluas (surfaceContainerLowest..Highest, shapes 8/12/16/24, typography line-height) + token semantik success/warning/info via `MaterialTheme.semantic`; mode tema System/Terang/Gelap/AMOLED dan dynamic color (Android 12+, default mati) disimpan di `BrowserSettings` (themeMode/dynamicColor/showTabStrip) dan dipakai `MainActivity`; komponen bersama `StatusBadge`, `AppEmptyState`, `SettingsSection`, `DomainMonogram`, `ConfirmActionDialog` ada di `ui/components/CommonComponents.kt`; `ui/HomeScreen.kt` dihapus tanpa import tersisa.
Task 1: complete (tests: DesignSystemTest + AppSettingsStoreTest -> BUILD SUCCESSFUL)

Task 2 Ruling: route "pengaturan" kini berjudul "Pengaturan" (bukan "Pengaturan Browser") dengan TopAppBar seragam; shell memakai AnimatedContent fade 180ms/150ms, `imePadding()` + `WindowInsets.safeDrawing`; bottom nav tersembunyi halus saat toolbar browser auto-hide (scroll turun) dan kembali saat scroll naik/pindah tab/route; `SnackbarHost` global di shell dipakai BrowserScreen. ProxyScreen adalah layar lama yang tidak dirutekan shell (rute "proxy" memakai ProxySettingsScreen tanpa SnackbarHost terpisah), jadi tidak diubah pada task ini.
Task 2: complete (tests: BrowserShellTest + BrowserUiTest + AppRoutesTest -> BUILD SUCCESSFUL)
