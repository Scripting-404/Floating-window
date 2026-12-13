# Floating Window

Aplikasi Android launcher mengambang bergaya desktop untuk membuka aplikasi yang memiliki ikon launcher.

## Fitur
- Panel overlay yang dapat dipindahkan dari bagian header.
- Daftar aplikasi dalam grid empat kolom.
- Panel tidak mengambil fokus dan sentuhan di luar panel diteruskan ke aplikasi di belakangnya; panel tetap aktif.
- Notifikasi foreground saat layanan berjalan.
- Tombol mulai dan hentikan dari aplikasi utama.

## Build
Gunakan Android Studio dengan JDK 17 dan Android SDK Platform 35. Buka folder project ini, tunggu Gradle Sync, lalu pilih **Build > Build APK(s)**.

APK debug biasanya berada di `app/build/outputs/apk/debug/app-debug.apk`.

## Izin
Pengguna harus mengaktifkan **Display over other apps** dari pengaturan Android. Di Android 13+, izinkan notifikasi bila diminta oleh sistem/versi aplikasi.

## Catatan kompatibilitas
Aplikasi memakai foreground service bertipe `specialUse` agar overlay tetap berjalan setelah Activity ditutup. Android/OEM dapat membatasi layanan latar belakang dan perilaku overlay. Daftar aplikasi hanya menampilkan aplikasi yang mengekspos launcher activity.
