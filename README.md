# Puttx - Android PuTTY-Style Terminal Client

Proyek Android Kotlin dengan tampilan klasik bergaya PuTTY yang mendukung:
- **SSH** (Password & Private Key `.pem`/OpenSSH)
- **Telnet** (dengan negosiasi dasar IAC)
- **Raw Socket** TCP
- **Saved Sessions** (Load, Save, Delete menggunakan `SharedPreferences`)

## Cara Build
1. Ekstrak file `Puttx-Android.zip`.
2. Buka folder `Puttx` di **Android Studio** (atau jalankan `./gradlew assembleDebug` jika Gradle wrapper sudah terpasang).
- Pastikan koneksi internet aktif saat sinkronisasi Gradle pertama kali untuk mengunduh library `com.github.mwiede:jsch:0.2.16`.

## Build release (GitHub Actions)
- Tag `v1.0.0` memicu workflow `.github/workflows/build.yml`.
- APK release ditandatangani dengan keystore yang disimpan sebagai rahasia GitHub (`KS_BASE64`, `KS_PASS`, `KS_ALIAS`), bukan disimpan di repo.
- Aset APK dipublikasikan di halaman Releases repo ini.

## Perangkat POC
Aplikasi ini adalah klien SSH/Telnet/Raw umum, bukan klien radio POC; tidak menyimpan daftar model/layar perangkat. Untuk referensi perangkat POC, lihat katalog `irgunawan/list-poc-model` (pribadi) / salinan publik di `https://portal.irgun.web.id/files/list-poc-model.xlsx`.
