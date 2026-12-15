# SPEC.md — Aplikasi Photobooth Android

Dokumen acuan untuk agent. Kerjakan bertahap per fase. Jangan menambah fitur di luar dokumen ini tanpa bertanya.

---

## 1. Ringkasan

Aplikasi photobooth mode kiosk untuk tablet/HP Android. Tamu menyentuh layar, memilih mode dan template, difoto otomatis dengan countdown, lalu mendapat foto yang sudah digabung dengan frame. Hasil bisa disimpan, dicetak, diunduh lewat QR code, atau dibagikan. Operator punya menu admin untuk mengelola template dan pengaturan.

## 2. Tech Stack

| Bagian | Pilihan |
|---|---|
| Bahasa | Kotlin |
| UI | Jetpack Compose, Material 3 |
| Arsitektur | MVVM (ViewModel + StateFlow) |
| Kamera | CameraX (Preview, ImageCapture) + USB UVC (OTG untuk Webcam / DSLR / Mirrorless) |
| Database | Room |
| Pengaturan | DataStore (Preferences) |
| Gambar | Coil |
| QR code | ZXing (core) |
| Cloud / Drive | Google Drive REST API v3 (OAuth 2.0 + WorkManager) |
| Cetak | Android Print Framework |
| Min SDK | 26 |
| Orientasi | Landscape dan portrait |
| Build | Gradle (Kotlin DSL) |

## 3. Struktur Folder

```
app/src/main/java/.../photobooth/
├── ui/
│   ├── home/
│   ├── mode/
│   ├── template/
│   ├── capture/
│   ├── review/
│   ├── result/
│   ├── admin/
│   └── theme/
├── data/
│   ├── db/            (Room: entity, dao, database)
│   ├── repository/
│   └── settings/      (DataStore)
├── domain/
│   ├── model/
│   └── usecase/       (ComposePhotoUseCase, SaveSessionUseCase, dll.)
├── camera/            (CameraController)
├── print/             (PrintHelper)
└── util/
```

## 4. Model Data

**Session** (Room)
- id, createdAt, mode (SINGLE / STRIP / GIF), templateId, resultPath, photoPaths (list), printed (boolean), shared (boolean), driveFileId (string?), driveWebLink (string?), uploadStatus (NONE / PENDING / UPLOADED / FAILED)

**Template** (disimpan sebagai file + JSON)
- id, name, orientation (PORTRAIT / LANDSCAPE), canvasWidth, canvasHeight, overlayFile, slots (list)

**Contoh template.json**

```json
{
  "id": "strip-classic",
  "name": "Strip Klasik",
  "orientation": "PORTRAIT",
  "canvas": { "width": 1200, "height": 1800 },
  "overlay": "overlay.png",
  "slots": [
    { "x": 100, "y": 100, "width": 1000, "height": 500 },
    { "x": 100, "y": 650, "width": 1000, "height": 500 },
    { "x": 100, "y": 1200, "width": 1000, "height": 500 }
  ]
}
```

Aturan: foto diletakkan di bawah overlay PNG transparan. Foto di-crop center-fill sesuai ukuran slot.

**Settings** (DataStore)
- countdownSeconds (default 3), photosPerSession (default 3), cameraFacing (FRONT/BACK/EXTERNAL), mirrorPreview (true), saveFolder, printerName, thankYouText, adminPin, idleTimeoutSeconds (default 30), kioskModeEnabled (false), driveAutoUploadEnabled (false), driveFolderName (default "Photobooth"), driveAccountEmail

## 5. Alur Tamu dan Spesifikasi Layar

### 5.1 Home (layar awal)
- Teks besar "Sentuh untuk Mulai" dan background preview kamera atau animasi.
- Tap di mana saja mulai sesi baru.
- Pojok kiri atas: area tekan lama (3 detik) menuju PIN admin. Tidak terlihat oleh tamu.

### 5.2 Pilih Mode
- Tiga kartu besar: Foto Tunggal, Strip (3 atau 4 foto), GIF.
- Tombol "Kembali" ke Home.

### 5.3 Pilih Template
- Grid thumbnail template yang sesuai dengan mode terpilih.
- Satu template terpilih diberi highlight, tombol "Lanjut".

### 5.4 Capture (sesi foto)
- Preview kamera penuh layar (mirror sesuai pengaturan).
- Countdown angka besar 3-2-1 di tengah, lalu efek flash putih 150 ms, lalu capture.
- Mode Strip: ulangi otomatis hingga jumlah foto terpenuhi, dengan jeda 1,5 detik dan indikator "Foto 2 dari 3".
- Mode GIF: ambil 4 frame cepat dengan jeda 0,5 detik.

### 5.5 Review
- Tampilkan foto hasil (semua foto jika strip).
- Tombol "Ulangi" (kembali ke Capture, buang foto) dan "Lanjut".
- Pada mode Strip, tamu boleh mengulang satu foto saja (opsional, fase 2).

### 5.6 Processing
- Indikator loading. Penggabungan foto + overlay berjalan di background thread (Dispatchers.Default).
- Hasil disimpan di folder aplikasi dan dicatat di tabel Session.

### 5.7 Result
- Tampilkan gambar akhir.
- Tombol: **Simpan** (ke galeri), **Cetak**, **QR Unduh** (otomatis link Google Drive jika sudah terunggah, fallback ke server Wi-Fi lokal jika offline/masih proses), **Bagikan**.
- Teks ucapan terima kasih dari pengaturan.
- Tombol "Selesai" kembali ke Home.
- Idle timeout: kembali ke Home otomatis setelah idleTimeoutSeconds tanpa sentuhan.

## 6. Alur Admin

### 6.1 Masuk
- Tekan lama pojok Home, masukkan PIN 4 digit. Salah 3 kali: kunci 30 detik.

### 6.2 Menu Admin
- **Template**: daftar, impor PNG transparan, atur slot (x, y, lebar, tinggi) dengan editor visual sederhana atau input angka, hapus.
- **Pengaturan sesi**: countdown, jumlah foto, kamera (depan/belakang/eksternal USB OTG: webcam atau DSLR/mirrorless via capture card/mode USB webcam), mirror, idle timeout.
- **Output**: folder simpan, pilih printer, ucapan terima kasih, Google Drive (hubungkan/putuskan akun, toggle auto upload, nama folder Drive, status antrean & unggah ulang).
- **Statistik**: total sesi, total foto, jumlah cetak.
- **Keamanan**: ganti PIN, aktifkan/matikan mode kiosk.

## 7. Fase Pengerjaan

### Fase 1 — MVP
- Setup project, izin kamera.
- Home, Capture (preview, countdown, flash, capture), 1 template bawaan, Result, simpan ke galeri.
- **Selesai jika**: bisa foto tunggal dengan frame dan hasilnya muncul di galeri.

### Fase 2
- Mode Strip, banyak template, layar Review, idle timeout, Room untuk Session.
- **Selesai jika**: strip 3 foto tergabung benar ke template dan kembali ke Home otomatis.

### Fase 3
- Cetak, QR unduh, Bagikan, menu Admin dengan PIN, impor template.
- **Selesai jika**: operator bisa menambah template sendiri tanpa mengubah kode.

### Fase 4
- Filter, stiker, GIF, statistik, mode kiosk penuh (lock task).
- **Selesai jika**: semua alur di bagian 5 dan 6 berjalan.

## 8. Ketentuan Teknis

- Tombol minimal 72dp, teks terbaca dari jarak 1 meter.
- Ukuran hasil minimal 1800x1200 px (landscape) atau 1200x1800 px (portrait), JPEG kualitas 95.
- Penggabungan gambar dan operasi file tidak boleh di main thread.
- Semua teks UI Bahasa Indonesia di `strings.xml`. Tidak ada teks hardcode di composable.
- Jangan menyimpan PIN dalam bentuk teks biasa (simpan hash).
- Jangan menyimpan password keystore di kode. Baca dari `keystore.properties` yang masuk `.gitignore`.
- Beri komentar singkat di bagian penting (pipeline kamera, penggabungan gambar).

## 9. Penanganan Kasus Khusus

| Kasus | Perilaku |
|---|---|
| Izin kamera ditolak | Tampilkan layar penjelasan + tombol buka pengaturan |
| Penyimpanan hampir penuh | Peringatan di Admin dan blokir sesi baru jika sisa < 100 MB |
| Printer tidak terhubung | Pesan jelas, tombol "Coba lagi", sesi tidak hilang |
| Kamera gagal dibuka | Pesan error dan tombol coba lagi |
| Aplikasi ditutup saat sesi | Sesi yang belum selesai dibuang, tidak crash saat dibuka lagi |
| Template rusak/tidak valid | Lewati template itu dan catat di log, jangan crash |

## 10. Build dan APK

- APK debug: `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`
- Setiap fase selesai: salin APK ke `/release/photobooth-fase-N.apk`.
- Fase 4: siapkan signing config release (via `keystore.properties`) dan buat `./gradlew assembleRelease`.

## 11. Cara Kerja Agent

1. Buat Implementation Plan dan Task List sebelum menulis kode, tunggu persetujuan.
2. Satu fase per giliran. Jalankan build, perbaiki error sampai sukses.
3. Setelah tiap fase, buat Walkthrough singkat: apa yang jadi dan cara mengetesnya.
4. Tanya sebelum menambah fitur di luar dokumen ini.
