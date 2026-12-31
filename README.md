# RuangDua

Aplikasi dual space (Work Profile) + proxy SOCKS5, mirip konsep Island / Bunshin.

## Cara dapat APK tanpa install Android Studio

1. Buat akun GitHub (gratis) kalau belum punya: https://github.com
2. Buat repository baru (public atau private, terserah)
3. Extract file `RuangDua.zip` ini
4. Upload **semua isi** folder (termasuk folder `.github`) ke repository itu
5. Buka tab **Actions** di repository
6. Pilih workflow **Build APK** → klik **Run workflow**
7. Tunggu sampai selesai (biasanya 5–10 menit)
8. Download artifact bernama **RuangDua-apk**
9. Extract lalu install APK-nya di HP

## Cara pakai setelah terinstall

1. Buka aplikasi RuangDua
2. Ketuk **Buat ruang kedua**
3. Ikuti proses pembuatan Work Profile
4. Setelah selesai, buka RuangDua yang muncul di profil kerja (biasanya ada ikon koper)
5. Di situ bisa:
   - Atur proxy SOCKS5
   - Sambungkan / Putuskan
   - Pasang aplikasi ke ruang kedua
   - Hapus aplikasi dari ruang kedua

## Catatan

- HP yang sudah punya Work Profile (dari Island, Shelter, atau Bunshin) biasanya tidak bisa buat lagi.
- Proxy butuh library native yang di-build otomatis di GitHub Actions.
- Kalau build error, lihat log di tab Actions lalu kirim ke sini.

Selamat mencoba.