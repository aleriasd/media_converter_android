# Vincy Media

Aplikasi Android untuk mengunduh dan mengonversi media (video, audio, dan gambar) secara lokal langsung di perangkat—tanpa iklan, akun, atau server pihak ketiga. Dibangun menggunakan **Tauri v2**, **Rust**, **TypeScript**, **Kotlin**, **yt-dlp**, dan **FFmpeg**.

Seluruh file hasil unduhan dan konversi disimpan langsung ke folder **`Download/`** perangkat Android.

- **Package ID**: `com.aleria.mediastudio`
- **Versi**: `0.1.0`
- **Target Android**: Android 7.0+ (`minSdk 24`, `compileSdk 37`, `targetSdk 37`)
- **Arsitektur**: `arm64-v8a`, `x86_64`

---

## Daftar Isi

- [Fitur Utama](#fitur-utama)
- [Arti Indikator Status Engine](#arti-indikator-status-engine)
- [Panduan Instalasi di HP (APK)](#panduan-instalasi-di-hp-apk)
- [Panduan Penggunaan](#panduan-penggunaan)
- [Tech Stack & Arsitektur](#tech-stack--arsitektur)
- [Struktur Proyek](#struktur-proyek)
- [Build dari Source (Windows / PowerShell)](#build-dari-source-windows--powershell)
- [Troubleshooting](#troubleshooting)
- [Pembersihan Cache Build](#pembersihan-cache-build)
- [Keamanan & Lisensi](#keamanan--lisensi)

---

## Fitur Utama

### 1. Downloader (`yt-dlp` + `Aria2c`)
- **Cek Metadata**: tampilkan thumbnail, judul, uploader, dan durasi sebelum mengunduh tautan.
- **Mode Video & Audio Only**: pilihan format dan kualitas menyesuaikan katalog dari core Rust.
- **Opsi Tambahan**:
  - Sematkan thumbnail (*aktif secara default*)
  - Sematkan metadata (*aktif secara default*)
  - Unduh subtitle (`ID/EN`)
  - Lewati SponsorBlock
  - Multi-koneksi **Aria2c**
  - Izinkan playlist
- **Share Intent**: terima tautan langsung dari menu *Bagikan / Share* di aplikasi Android lain.
- **Update `yt-dlp`**: perbarui engine `yt-dlp` (channel `STABLE`) langsung lewat tombol refresh di header aplikasi tanpa perlu rebuild APK.
- **Filter File Sementara**: otomatis menyaring file `.part`, `.ytdl`, `.tmp`, `.temp`, dan `.aria2` sebelum memindahkan hasil akhir ke `Download/`.

### 2. Converter (`FFmpegKit`)
- **Picker File Lokal**: mendukung pemilihan `video/*`, `audio/*`, dan `image/*` melalui Android Storage Access Framework (`ACTION_OPEN_DOCUMENT`).
- **Nama Output Kustom**: sanitasi otomatis nama file hasil.
- **Pengaturan Video**: format target, codec video, resolusi (`Asli`, `4K · 2160p`, `2K · 1440p`, `1080p`, `720p`, `480p`, `360p`), FPS (`Asli`, `60`, `30`, `24`), dan kualitas **CRF**.
- **Pengaturan Audio**: bitrate (`Asli`, `320 kbps`, `256 kbps`, `192 kbps`, `128 kbps`, `96 kbps`, `64 kbps`), sample rate, channel, serta opsi **Bisukan Audio (`-an`)**.
- **Pemotongan Durasi (*Trim*)**: potong media menggunakan timestamp **Potong Awal** (`00:00:00`) dan **Potong Akhir** (`00:01:30`).
- **Pembersihan Otomatis**: file input dan folder kerja sementara di `cacheDir` dihapus otomatis setelah proses selesai atau dibatalkan.

### 3. Antrean (`Queue`)
- Pantau progres real-time untuk setiap tugas:
  - *Download*: persentase, ETA, dan ringkasan baris output `yt-dlp`.
  - *Konversi*: persentase (berdasarkan durasi media/trim via `FFprobeKit`), durasi terproses, kecepatan (`x`), dan ukuran output (`MB`).
- Batalkan tugas yang sedang berjalan (`running`) dan bersihkan riwayat tugas yang sudah selesai (`done`, `error`, `cancelled`).

### 4. File Tersimpan (`Download/`)
- **Android 10+ (API 29+)**: ditulis ke `MediaStore.Downloads` (`RELATIVE_PATH = Download`) dan menampilkan daftar file milik paket aplikasi (`OWNER_PACKAGE_NAME`).
- **Android 9 ke bawah**: ditulis ke folder publik `Download/` disertai `MediaScannerConnection` dan penomoran otomatis bila nama duplikat (`nama (1).ext`).
- Buka file langsung lewat pemutar atau aplikasi default perangkat (`FileProvider` / `ACTION_VIEW`).
- **MIME Type Lengkap**: video (`mp4`, `m4v`, `mkv`, `webm`, `mov`, `avi`, `flv`, `wmv`, `3gp`), audio (`mp3`, `m4a`, `alac`, `opus`, `ogg`, `flac`, `wav`, `ac3`, `aiff`, `wma`), gambar (`gif`, `jpg`, `jpeg`, `png`, `webp`), dan subtitle (`srt`, `vtt`).

---

## Arti Indikator Status Engine

Di header atas samping nama **Vincy Media** terdapat titik indikator status:

| Warna | Status | Keterangan |
| :--- | :--- | :--- |
| Kuning | `pending` | Engine Python, `yt-dlp`, `FFmpeg`, dan `Aria2c` sedang diinisialisasi saat aplikasi pertama kali dibuka. Tunggu beberapa saat. |
| Hijau | `ready` | Engine siap dipakai untuk cek metadata, download, dan konversi. |
| Merah | `error` | Gagal inisialisasi engine. Cek pesan error di notifikasi/snackbar atau logcat. |

---

## Panduan Instalasi di HP (APK)

### Instalasi Langsung di HP
1. Unduh file **`Vincy Media.apk`** (dari halaman **Releases** jika tersedia, atau hasil build lokal).
2. Buka file APK lewat pengelola file, izinkan **Instal aplikasi tidak dikenal (*Install unknown apps*)** untuk browser/file manager yang dipakai.
3. Tekan **Instal** lalu buka **Vincy Media** dari App Drawer.

### Instalasi via ADB (PC → HP)
1. Aktifkan **Opsi Developer** dan **USB Debugging** di HP, lalu sambungkan lewat kabel USB.
2. Pastikan perangkat terbaca:
   ```powershell
   adb devices
   ```
3. Pasang APK langsung ke profil utama (`--user 0`):
   ```powershell
   adb install --user 0 "release_apk\Vincy Media.apk"
   adb shell am start --user 0 -n com.aleria.mediastudio/.MainActivity
   ```

> **Pindah dari versi debug ke release:** Signature APK debug dan release berbeda. Hapus dulu versi lama dari seluruh user HP sebelum menginstal APK release agar tidak terkena `INSTALL_FAILED_UPDATE_INCOMPATIBLE`.

---

## Panduan Penggunaan

1. **Mengunduh Media**
   - Buka tab **Unduh**, tempel tautan (`http://` atau `https://`) ke kolom **Tautan Media**.
   - *(Opsional)* Tekan **Cek** untuk memastikan thumbnail, judul, dan durasi sesuai.
   - Pilih mode **Video** atau **Audio Only**, lalu tentukan **Format** dan **Kualitas**.
   - Atur toggle sesuai kebutuhan (thumbnail, metadata, subtitle ID/EN, SponsorBlock, Aria2c, playlist).
   - Tekan **Mulai Download** dan pantau progresnya di tab **Antrean**.
2. **Mengunduh dari Menu Share Android**
   - Saat membuka video/tautan di aplikasi lain, tekan **Bagikan / Share** lalu pilih **Vincy Media**. Tautan akan otomatis diterima saat aplikasi membaca state.
3. **Mengonversi / Memotong File Lokal**
   - Buka tab **Konversi**, tekan area **Pilih file video, audio, atau gambar**.
   - Isi **Nama Output** (tanpa ekstensi).
   - Pilih **Format Target**, serta atur opsi video (codec, resolusi, FPS, CRF), audio (bitrate, sample rate, channel, mute), atau timestamp **Potong Awal / Akhir** bila perlu.
   - Tekan **Mulai Konversi** dan pantau hasilnya di tab **Antrean**.
4. **Membuka Hasil**
   - Buka tab **File** (tekan **Muat Ulang** bila perlu), lalu ketuk file untuk membukanya dengan aplikasi pemutar pilihan. File juga bisa diakses langsung melalui pengelola file HP di folder **`Download/`**.
5. **Memperbarui `yt-dlp`**
   - Jika situs tertentu gagal mengambil metadata atau mengunduh, tekan ikon **refresh** di pojok kanan atas untuk memperbarui `yt-dlp` ke rilis `STABLE` terbaru (butuh koneksi internet).

---

## Tech Stack & Arsitektur

| Komponen | Teknologi / Versi |
| :--- | :--- |
| Shell & Core | Tauri v2, Rust (`src-tauri/src/lib.rs`, `src-tauri/src/formats.rs`) |
| Frontend | HTML, CSS, TypeScript, Vite (`8.4.5`), UI dark-mode |
| Bridge Android | Kotlin Tauri Plugin (`MediaBridgePlugin.kt`), Coroutines `1.9.0` |
| AndroidX & UI | `webkit 1.14.0`, `appcompat 1.7.1`, `activity-ktx 1.10.1`, `material 1.12.0`, `lifecycle-process 2.10.0` |
| Engine Downloader | `io.github.junkfood02.youtubedl-android` `0.18.1` (`library`, `ffmpeg`, `aria2c`) |
| Engine Converter | `dev.ffmpegkit-maintained:ffmpeg-kit-full-gpl:8.1.9` + `com.arthenica:smart-exception-java:0.2.1` |
| Build Config | `useLegacyPackaging = true`, `pickFirsts += "**/libc++_shared.so"`, `lint.checkReleaseBuilds = false` |

**Alur Perintah Frontend → Rust → Kotlin (`MediaBridgePlugin`):**
`get_format_catalog` · `pick_local_file` · `fetch_info` · `start_download` · `start_convert` · `cancel_job` · `update_ytdlp` · `list_outputs` · `open_output` · `poll_state` · `clear_completed_jobs`

---

## Struktur Proyek

```text
media_converter_android/
├── index.html
├── package.json
├── package-lock.json
├── tsconfig.json
├── vite.config.ts
├── .gitignore
├── LICENSE
├── README.md
├── src/
│   ├── main.ts
│   ├── styles.css
│   └── assets/
└── src-tauri/
    ├── Cargo.toml
    ├── Cargo.lock
    ├── build.rs
    ├── tauri.conf.json
    ├── capabilities/default.json
    ├── icons/
    ├── src/
    │   ├── main.rs
    │   ├── lib.rs
    │   └── formats.rs
    └── gen/android/
        ├── build.gradle.kts
        ├── gradle.properties
        ├── settings.gradle
        ├── gradlew / gradlew.bat
        ├── buildSrc/
        └── app/
            ├── build.gradle.kts
            ├── proguard-rules.pro
            └── src/main/
                ├── AndroidManifest.xml
                ├── java/com/aleria/mediastudio/
                │   ├── MainActivity.kt
                │   └── MediaBridgePlugin.kt
                └── res/
                    ├── layout/activity_main.xml
                    ├── values/ (strings.xml, colors.xml, themes.xml)
                    ├── values-night/themes.xml
                    ├── xml/file_paths.xml
                    ├── drawable/ & drawable-v24/
                    └── mipmap-*/
```

---

## Build dari Source (Windows / PowerShell)

### Prasyarat
- **Node.js & npm**
- **Rust (`rustup`)** dengan target Android (`rustup target add aarch64-linux-android`)
- **Android SDK & NDK** (teruji pada NDK `28.2.13676358`, `compileSdk 37`)
- **JDK** dengan variabel environment **`JAVA_HOME`** terkonfigurasi
- **ADB** *(opsional, untuk instalasi langsung ke HP via USB)*

> **Catatan**: `tauri.build.gradle.kts` dan file di `jniLibs/` di-generate otomatis oleh proses build Tauri/Android dan tidak di-commit ke Git.

### 1. Clone Repo & Install Dependencies

```powershell
git clone [https://github.com/aleriasd/media_converter_android.git](https://github.com/aleriasd/media_converter_android.git)
cd media_converter_android
npm install
```

### 2. Build Mode Debug (Opsional — untuk Testing)

```powershell
npx tauri android build --apk --debug --target aarch64
adb install -r --user 0 "src-tauri\gen\android\app\build\outputs\apk\universal\debug\app-universal-debug.apk"
adb shell am start --user 0 -n com.aleria.mediastudio/.MainActivity
```

### 3. Siapkan Keystore Release (Cukup Sekali)

Simpan file `.jks` **di luar folder repo** dan jangan pernah meng-commit file `.jks` maupun `keystore.properties` ke Git. Snippet ini menampilkan password saat diketik (tidak tersembunyi seperti prompt default `keytool`):

```powershell
$pw = Read-Host "Buat password keystore (min 6 karakter, huruf/angka)"
if ($pw.Length -lt 6) { throw "Password minimal 6 karakter." }

& "$env:JAVA_HOME\bin\keytool.exe" -genkeypair -v `
  -keystore "C:\path\to\vincy-media-release.jks" `
  -storetype JKS `
  -keyalg RSA `
  -keysize 2048 `
  -validity 10000 `
  -alias upload `
  -storepass $pw `
  -keypass $pw `
  -dname "CN=Vincy Media, O=Vincentius Aleria, L=Jakarta, C=ID"

@"
password=$pw
keyAlias=upload
storeFile=C:\\path\\to\\vincy-media-release.jks
"@ | Set-Content -Path ".\src-tauri\gen\android\keystore.properties" -Encoding ASCII
```

*(Ganti `C:\path\to\vincy-media-release.jks` dengan lokasi penyimpanan pribadimu. Di dalam `keystore.properties`, backslash wajib ganda `\\`. Simpan baik-baik file `.jks` dan passwordnya agar pembaruan versi mendatang dapat menimpa APK lama tanpa uninstall.)*

### 4. Compile APK Release (`arm64-v8a`)

```powershell
npx tauri android build --apk --target aarch64

New-Item -ItemType Directory -Force -Path ".\release_apk" | Out-Null
$apk = Get-ChildItem ".\src-tauri\gen\android\app\build\outputs\apk" -Recurse -Filter "*-release.apk" |
    Where-Object { $_.Name -notlike "*unsigned*" } |
    Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $apk) { throw "APK release bertanda tangan tidak ditemukan. Cek build.gradle.kts & keystore.properties." }

Copy-Item $apk.FullName ".\release_apk\Vincy Media.apk" -Force
Get-Item ".\release_apk\Vincy Media.apk" | Select-Object Name, @{N='SizeMB';E={[math]::Round($_.Length/1MB,2)}}, LastWriteTime
```

*(APK disimpan di `release_apk\`—bukan `dist\`—agar tidak terhapus Vite saat build frontend berikutnya.)*

### 5. Install APK Release ke HP

```powershell
# Jika sebelumnya ada versi debug, uninstall dulu dari semua user:
adb shell pm uninstall --user 0 com.aleria.mediastudio
adb uninstall com.aleria.mediastudio

# Install versi release ke profil utama (User 0)
adb install --user 0 "release_apk\Vincy Media.apk"
adb shell am start --user 0 -n com.aleria.mediastudio/.MainActivity
```

---

## Troubleshooting

### 1. `adb install` keluar `Success`, tapi ikon tidak muncul di HP
Biasanya APK hanya terpasang di profil sekunder (misalnya *Tamu* / `User 10` / *Work Profile*), bukan profil utama (`User 0`). Cek dengan:
```powershell
adb shell pm list users
adb shell dumpsys package com.aleria.mediastudio | Select-String "installed="
```
Aktifkan di profil utama lalu jalankan:
```powershell
adb shell cmd package install-existing --user 0 com.aleria.mediastudio
adb shell am start --user 0 -n com.aleria.mediastudio/.MainActivity
```
Untuk install berikutnya, selalu tambahkan flag **`--user 0`** pada `adb install`.

### 2. `INSTALL_FAILED_UPDATE_INCOMPATIBLE: signatures do not match`
Terjadi saat menimpa APK debug dengan release (atau sebaliknya), atau APK lama masih tersisa di profil user lain (misalnya `User 10`). Hapus bersih dari semua user lalu install ulang:
```powershell
adb shell pm uninstall --user 0 com.aleria.mediastudio
adb shell pm uninstall --user 10 com.aleria.mediastudio
adb uninstall com.aleria.mediastudio
adb install --user 0 "release_apk\Vincy Media.apk"
```

### 3. Build gagal: `Connection timed out` ke `dl.google.com`
`build.gradle.kts` sudah menonaktifkan `lint.checkReleaseBuilds = false` agar tidak gagal mengunduh tool lint rilis saat jaringan lambat. Jika error timeout masih terjadi untuk dependensi yang sebenarnya sudah ter-cache dari build sebelumnya, jalankan Gradle offline setelah library Rust selesai dikompilasi:
```powershell
cd src-tauri\gen\android
.\gradlew.bat :app:assembleUniversalRelease --offline --no-configuration-cache
```

### 4. `keytool` terlihat "tidak bisa diketik" saat memasukkan password
`keytool` menyembunyikan seluruh karakter password (tidak menampilkan huruf maupun `*`). Gunakan snippet `Read-Host` pada bagian [Siapkan Keystore Release](#3-siapkan-keystore-release-cukup-sekali) agar password terlihat jelas saat diketik.

### 5. Aplikasi *force close* di mode release (tetapi aman di debug)
Tarik log crash untuk memeriksa apakah aturan minify/R8 (`optimization.enable = true`) menghapus class `youtubedl-android` atau `ffmpeg-kit`, lalu sesuaikan `src-tauri/gen/android/app/proguard-rules.pro`:
```powershell
adb logcat -d -s AndroidRuntime:E RustStdoutStderr:E | Select-Object -Last 60
```

### 6. Warning `LF will be replaced by CRLF` saat `git add`
Peringatan normal dari Git di Windows terkait format baris file dan aman diabaikan.

---

## Pembersihan Cache Build

Folder `target/`, `build/`, `.gradle/`, `jniLibs/`, dan `node_modules/` bisa memakan belasan GB. Setelah APK final aman di `release_apk\Vincy Media.apk`, kamu boleh menghapus artefak build:

```powershell
# Hentikan daemon Gradle dulu agar file tidak terkunci
Push-Location ".\src-tauri\gen\android"
.\gradlew.bat --stop 2>$null
Pop-Location

Remove-Item -Recurse -Force `
  ".\src-tauri\target", `
  ".\src-tauri\gen\android\app\build", `
  ".\src-tauri\gen\android\build", `
  ".\src-tauri\gen\android\.gradle", `
  ".\src-tauri\gen\android\app\src\main\jniLibs", `
  ".\dist", `
  ".\node_modules" `
  -ErrorAction SilentlyContinue
```

> **Jangan hapus:** file **`vincy-media-release.jks`** (beserta passwordnya), **`src-tauri\gen\android\keystore.properties`**, dan **`release_apk\Vincy Media.apk`**. Untuk rebuild di kemudian hari, cukup jalankan `npm install` lalu `npx tauri android build --apk --target aarch64`.

---

## Keamanan & Lisensi

- File sensitif (`keystore.properties`, `*.jks`, `*.keystore`) serta artefak besar (`*.apk`, `*.aab`, `release_apk/`, `jniLibs/`, `target/`, `build/`) sudah diblokir di `.gitignore`. Pastikan tidak ada file signing yang ikut ter-commit ke repositori publik.
- **Copyright © 2026 Vincentius Aleria**.
- Proyek ini menautkan komponen berlisensi **GPL-3.0**, yaitu [`youtubedl-android`](https://github.com/junkfood02/youtubedl-android) dan [`ffmpeg-kit-full-gpl`](https://github.com/ffmpegkit-maintained). Distribusi ulang APK hasil kompilasi ke publik wajib mematuhi ketentuan **GNU General Public License v3.0 (GPL-3.0)**. Lihat file [`LICENSE`](LICENSE) untuk detailnya.
