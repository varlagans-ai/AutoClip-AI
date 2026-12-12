# AutoClip AI Android

Nama aplikasi: AutoClip AI  
Nama file APK: AutoClip-AI-vX.Y.Z.apk  
Nama paket Android: com.autoclip.ai  
Versi baseline: 0.1.1 (versionCode 2)  
Minimum Android: 8.0 / API 26  
Target SDK: 35  
Distribusi awal: APK mandiri; Google Play menyusul setelah stabil.

## Build
Gunakan JDK 17 dan Gradle 8.9. Jalankan gradle assembleDebug --no-daemon.

GitHub Actions akan menghasilkan artefak AutoClip-AI-v0.1.1 dengan file AutoClip-AI-v0.1.1.apk.

## Catatan
- Build sukses membuktikan kompilasi dan pengemasan, bukan pengujian fitur di HP.
- Jangan mengganti applicationId com.autoclip.ai sembarangan karena Android akan mengenali paket berbeda.
- Semua rilis update harus memakai signing key yang sama. Signing key permanen belum dikonfigurasi pada workflow ini.
- Jangan pernah memasukkan API key, password, atau keystore ke repository.
- Klaim fitur harus sesuai hasil pengujian nyata.
