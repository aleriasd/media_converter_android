# Vincy Media

Aplikasi Android untuk mengunduh dan mengonversi media (video, audio, dan gambar) secara lokal tanpa iklan atau layanan eksternal, dibangun dengan **Tauri v2**, **Rust**, **Kotlin**, **yt-dlp**, dan **FFmpeg**.

Hasil unduhan dan konversi disimpan langsung ke folder **`Download/`** perangkat Android.

## Fitur Utama

- **Downloader (`yt-dlp` + `Aria2c`)**
  - Cek metadata tautan sebelum mengunduh (thumbnail, judul, uploader, durasi).
  - Mode **Video** dan **Audio Only** dengan pilihan format serta kualitas.
  - Opsi sematkan thumbnail, sematkan metadata, unduh subtitle (`ID/EN`), lewati SponsorBlock, multi-koneksi **Aria2c**, dan mode playlist.
  - Dukungan terima tautan langsung lewat Android Share Intent.
  - Tombol pembaruan **`yt-dlp`** langsung dari header aplikasi.
- **Converter (`FFmpegKit`)**
  - Pilih file lokal video, audio, atau gambar melalui Android Storage Access Framework.
  - Pengaturan nama output, format target, codec video, resolusi (`source` hingga `2160p`), FPS (`source`, `60`, `30`, `24`), dan kualitas **CRF**.
  - Pengaturan audio: bitrate (`source`, `320k`–`64k`), sample rate, channel, dan bisukan audio (`-an`).
  - Pemotongan durasi (*trim*) dengan timestamp awal dan akhir.
- **Antrean & Manajemen File**
  - Pantau progres real-time (persentase/ETA untuk download, durasi/kecepatan/ukuran untuk konversi).
  - Batalkan proses yang sedang berjalan dan bersihkan riwayat yang sudah selesai.
  - Lihat daftar hasil di `Download/` dan buka langsung menggunakan aplikasi pemutar perangkat.

## Tech Stack

- **Shell & Core**: Tauri v2, Rust (`src-tauri/src/lib.rs`, `src-tauri/src/formats.rs`)
- **Frontend**: HTML, CSS, TypeScript, Vite (dark-mode UI)
- **Android Bridge**: Kotlin Tauri Plugin (`MediaBridgePlugin.kt`), Coroutines `1.9.0`
- **Engine Downloader**: `io.github.junkfood02.youtubedl-android` `0.18.1` (`library`, `ffmpeg`, `aria2c`)
- **Engine Converter**: `dev.ffmpegkit-maintained:ffmpeg-kit-full-gpl:8.1.9` + `com.arthenica:smart-exception-java:0.2.1`
- **Konfigurasi Android**: `minSdk 24`, `compileSdk 37`, `targetSdk 37`, ABI `arm64-v8a` & `x86_64`, `useLegacyPackaging = true`

## Struktur Proyek

```text
.
├── index.html
├── src/
│   ├── main.ts
│   └── styles.css
├── src-tauri/
│   ├── tauri.conf.json
│   ├── src/
│   │   ├── lib.rs
│   │   └── formats.rs
│   └── gen/android/app/
│       ├── build.gradle.kts
│       ├── proguard-rules.pro
│       └── src/main/
│           ├── AndroidManifest.xml
│           ├── java/com/aleria/mediastudio/
│           │   ├── MainActivity.kt
│           │   └── MediaBridgePlugin.kt
│           └── res/
│               ├── values/strings.xml
│               └── xml/file_paths.xml
├── LICENSE
└── README.md