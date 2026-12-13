# Floating Window

Taskbar + menu Start mengambang bergaya **Windows 11** untuk Android. Semua aplikasi
terinstal dibuka sebagai **jendela freeform** (mengambang, bisa digeser & diubah ukuran).
Jendela menu Start **tidak menutup otomatis** saat menyentuh di luar jendelanya.

## Fitur
- Taskbar bawah (ikon di tengah / kiri), jam & tanggal, bisa disembunyikan
- Menu Start berupa jendela: geser lewat bilah judul, resize lewat pegangan kanan-bawah, tutup lewat X
- Pencarian cepat, tab *Disematkan* / *Semua aplikasi*, tekan lama untuk sematkan ke taskbar
- Ukuran jendela: standar, besar, layar penuh, separuh kiri/kanan, ukuran ponsel
- Tema otomatis / gelap / terang, blur latar (Android 12+ jika perangkat mendukung)
- Berjalan otomatis lagi setelah reboot
- Daftar aplikasi lengkap: semua profil (klon / kerja), aplikasi tanpa ikon launcher; klon lain via Shizuku/Root
- Mesin peluncur: Default, Shizuku, atau Root
- Watchdog: taskbar dan Start dipulihkan otomatis bila dibuang sistem

## Syarat
Android 8.0+ . Agar aplikasi benar-benar mengambang, aktifkan **freeform windows** + **force activities resizable**
(Opsi Pengembang, atau tombol *Aktifkan otomatis* setelah `WRITE_SECURE_SETTINGS` diberikan via ADB).

## Build
APK dibuild otomatis oleh GitHub Actions (`.github/workflows/build.yml`) setiap push ke `main`,
hasilnya ada di tab **Releases → latest** dan di artifact workflow.

Build lokal: `./gradlew assembleDebug` (butuh JDK 17 + Android SDK 34).

## Upload dari Termux
```
bash scripts/termux-push.sh
```
