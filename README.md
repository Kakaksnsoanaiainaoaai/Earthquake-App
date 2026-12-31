# Quake Alert Indonesia

Aplikasi Android native (**Kotlin + Jetpack Compose**) untuk pemantauan dan peringatan gempa otomatis wilayah Indonesia berdasarkan data gempa yang **sudah terdeteksi** dari sumber resmi **BMKG** dan **USGS** — bukan alat prediksi gempa.

> **Catatan Arsitektur Penting:** Project ini dibangun sebagai **aplikasi Android native Gradle** (`app/`), bukan Capacitor WebView, agar seluruh fitur yang sudah terhubung (Google Sign-In Credential Manager, Cloud Firestore, Firebase App Check, Firebase AI Logic, WorkManager latar belakang, peta interaktif Compose Canvas, dan ikon adaptif) tetap berjalan utuh tanpa membangun ulang dari nol. Tersedia pula layanan **backend worker 24/7 terpisah** di folder `backend/` untuk polling independen, endpoint `/health`, dan kesiapan integrasi server-push FCM.

## Struktur Project

```text
.
├── app/
│   ├── build.gradle.kts                 # compileSdk 37, targetSdk 37, minSdk 24
│   ├── google-services.json             # Client Firebase config (tanpa private key server)
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/example/
│       │   │   ├── MainActivity.kt
│       │   │   ├── QuakeAlertApplication.kt
│       │   │   ├── data/
│       │   │   │   ├── auth/            # Google Sign-In Credential Manager
│       │   │   │   ├── config/          # EndpointConfig (BMKG/USGS URL & risk thresholds)
│       │   │   │   ├── engine/          # EarthquakeProcessor, NotificationHelper, NetworkMonitor
│       │   │   │   ├── model/           # Domain, Firestore & DTO models
│       │   │   │   ├── remote/          # Retrofit/OkHttp BMKG & USGS + exponential backoff
│       │   │   │   ├── repository/      # SeismicRepository, AiAnalysisRepository, ErrorHandler
│       │   │   │   └── worker/          # WorkManager periodic background worker
│       │   │   └── ui/                  # Theme, Components, Map, Navigation & 8 Screens
│       │   └── res/                     # Adaptive icon, bundled Google Fonts, hero artwork
│       └── test/java/com/example/
│           └── EarthquakeProcessorTest.kt
├── backend/                             # Independent 24/7 BMKG+USGS polling worker (Node.js)
│   ├── .env.example
│   ├── package.json
│   ├── processor.js
│   ├── server.js                        # GET /health, GET /events, POST /admin/test-notification
│   └── test/processor.test.js
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/gradle-wrapper.properties # Gradle 9.3.1
├── .github/workflows/
│   ├── android-build.yml                # Automated debug APK CI build
│   └── android-release.yml              # Signed release APK & GitHub Release workflow
├── firestore.rules
├── firestore.test.js
└── firebase.json
```

## Versi SDK & Toolchain

| Komponen | Versi |
| :--- | :--- |
| Gradle Wrapper | `9.3.1` |
| Android Gradle Plugin | `9.1.1` |
| Kotlin | `2.4.21` |
| JDK (CI) | Temurin `21` |
| `compileSdk` / `targetSdk` | `37` |
| `minSdk` | `24` (Android 7.0+) |
| `applicationId` | `com.aistudio.quakealert.idqmpk` (default) |
| `versionName` / `versionCode` | `1.0.0` / `1` (dinamis via `-PappVersionName` & `-PappVersionCode`) |

## Channel Notifikasi Android

- **`QUAKE_ALERT_HIGH`** — Importance HIGH, suara & pola getar darurat (gempa Level 2/3, dekat, signifikan, atau potensi tsunami resmi).
- **`QUAKE_ALERT_NORMAL`** — Importance DEFAULT, notifikasi standar (Level 1 Waspada).
- **`QUAKE_INFO`** — Importance LOW, hening tanpa suara keras (Level 0 Info & `TEST NOTIFICATION`).

## Menjalankan & Menguji Lokal

### 1. Android Unit Tests
```bash
./gradlew :app:testDebugUnitTest
```

### 2. Build Debug APK Lokal
```bash
./gradlew :app:assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

### 3. Backend Worker 24/7 & Tests
```bash
cd backend
cp .env.example .env
npm test
npm start
```
Health check: `GET http://localhost:8080/health`

### 4. Uji Security Rules Firestore (jika emulator terpasang)
```bash
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

## Setup Firebase & FCM

1. Client Android sudah menggunakan **Cloud Firestore**, **Google Sign-In**, **App Check**, dan **Firebase AI Logic** (tanpa API key Gemini di client).
2. Untuk mengaktifkan **server-push FCM lintas perangkat** saat APK tertutup penuh:
   - Aktifkan Firebase Cloud Messaging di Firebase Console.
   - Buat Service Account JSON di *Project Settings → Service accounts*.
   - Isi `FCM_PROJECT_ID`, `FCM_CLIENT_EMAIL`, dan `FCM_PRIVATE_KEY` **hanya pada server backend** (`backend/.env` / Cloud Run Secrets). **Jangan pernah** memasukkan private key ke APK atau repository GitHub.

## GitHub Secrets untuk Release APK

Di GitHub: **Settings → Secrets and variables → Actions → New repository secret**:

- `ANDROID_KEYSTORE_BASE64`: hasil `base64 -w 0 my-upload-key.jks` (pastikan alias key adalah `upload`)
- `ANDROID_KEYSTORE_PASSWORD`: password keystore
- `ANDROID_KEY_PASSWORD`: password key alias `upload`

## GitHub Actions

- **Debug APK**: otomatis berjalan di setiap push/PR ke `main`/`master` via `.github/workflows/android-build.yml` dan menghasilkan artifact `quake-alert-indonesia-debug-apk` (berisi `app-debug.apk`).
- **Signed Release APK**: otomatis berjalan saat tag versi di-push (`git tag v1.0.1 && git push origin v1.0.1`) atau manual via *workflow_dispatch* di `.github/workflows/android-release.yml`, lalu mengunggah `QuakeAlertIndonesia-vX.Y.Z.apk` ke artifact dan GitHub Release.
- **Catatan API 37**: Android SDK package resmi untuk API 37 bernama `platforms;android-37.0` (bukan `platforms;android-37`).
- **Debug Keystore di CI**: `debug.keystore` ada di `.gitignore`, sehingga workflow debug otomatis mendekode `debug.keystore.base64` menjadi `debug.keystore` sebelum `assembleDebug` lalu membersihkannya kembali setelah job selesai.

## Checklist Pengujian Android

- [x] `./gradlew :app:testDebugUnitTest` lulus
- [x] `node --test backend/test/processor.test.js` lulus
- [x] `./gradlew :app:assembleDebug` menghasilkan `app-debug.apk`
- [ ] Push ke GitHub & verifikasi `android-build.yml` berstatus SUCCESS
- [ ] Install APK pada perangkat Android 7.0–15+
- [ ] Login Google berhasil & dashboard memuat data BMKG/USGS asli
- [ ] Peta interaktif zoom/pan & ketuk marker membuka detail gempa
- [ ] Filter riwayat (magnitudo, wilayah, sumber, tanggal, level risiko) bekerja
- [ ] Izin lokasi GPS, pilih kota manual, dan nonaktifkan lokasi bekerja
- [ ] Izin notifikasi diminta pada Android 13+ dan `QUAKE ALERT — TEST` muncul di status bar
- [ ] Mode offline (airplane mode) menampilkan banner peringatan sumber data dengan data terakhir

## Troubleshooting

- **`Failed to find package 'platforms;android-37'`**: mulai API 37, gunakan `sdkmanager "platforms;android-37.0"`. Sudah diperbaiki di `.github/workflows/android-build.yml` dan `android-release.yml`.
- **`Keystore file .../debug.keystore not found`**: workflow debug sudah otomatis mendekode `debug.keystore.base64` ke `debug.keystore`.
- **`Permission denied` saat `./gradlew`**: jalankan `chmod +x ./gradlew` (sudah ditangani otomatis di GitHub Actions).
- **Peringatan `Node.js 20 is deprecated` di GitHub Actions**: action sudah dinaikkan ke versi yang mendukung Node.js 24 (`actions/checkout@v6`, `actions/setup-node@v6`, `actions/setup-java@v6`, `actions/upload-artifact@v6`, `android-actions/setup-android@v4`).
- **Release build gagal karena missing secret**: pastikan `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, dan `ANDROID_KEY_PASSWORD` sudah diatur di GitHub Secrets.
- **Google Sign-In dibatalkan (`GetCredentialCancellationException`)**: daftarkan SHA-1 / SHA-256 keystore yang menandatangani APK di Firebase Console lalu unduh ulang `app/google-services.json`.
- **Notifikasi tidak muncul di Android 13+**: aktifkan izin `POST_NOTIFICATIONS` di Pengaturan Aplikasi Android dan pastikan channel `QUAKE_ALERT_HIGH` tidak dibisukan sistem.
