# AutoClip AI — Project Memory

Dokumen ini adalah catatan proyek yang wajib diperbarui saat ada keputusan teknis, bug, akar masalah, perubahan status, atau hasil pengujian.

## Identitas dan arah
- Nama aplikasi: AutoClip AI.
- Nama file APK: AutoClip-AI-vX.Y.Z.apk.
- Android applicationId: com.autoclip.ai. Jangan ubah tanpa rencana migrasi.
- Versi kerja berikutnya: 0.1.3, versionCode 4.
- Distribusi awal: APK mandiri; Play Store setelah stabil.
- Prioritas: kualitas, keamanan, biaya terukur, UX sederhana, build terverifikasi.
- Monetisasi yang dipertimbangkan: Free + Pro + kredit AI. Jangan implementasikan billing sebelum stabilitas dan biaya dihitung.

## Fitur yang pernah ditambahkan ke kode
Fitur berikut pernah masuk kode dan dibuild; ini bukan bukti seluruhnya sudah lolos uji HP:
- Pemilih video dari galeri.
- Analisis video Gemini dengan pemrosesan per potongan.
- Kandidat momen menarik; target sampai 10 klip bukan jaminan dan belum terbukti untuk semua video.
- Subtitle otomatis dan overlay; perbaikan duplikasi/tabrakan.
- Pengaturan subtitle, AI Hook Finder, teks hook, gaya subtitle.
- Metadata sosial judul/caption/hashtag ke file teks.
- Auto framing berdasarkan deteksi wajah pada satu frame sekitar titik tengah; bukan pelacakan wajah kontinu.
- Foreground service, notifikasi, dan progres.
- Editor sederhana: preview, trim, simpan, hapus.
- Pilihan ekspor 720p/1080p pernah ditambahkan.
- Ikon aplikasi dan logo header.
- Manifest menggunakan android:allowBackup=false.

## Akar masalah historis dan pencegahan
- Model Gemini gemini-2.5-flash menghasilkan 404 untuk akun baru; pernah diganti ke gemini-3.5-flash-lite. Verifikasi model tersedia sebelum perubahan berikutnya.
- MP4 hitam/kecil: track extractor belum dipilih dan output kosong tidak divalidasi. Solusi: pilih track, buffer memadai, hitung sample, validasi ukuran.
- Perubahan MainActivity dan service dalam commit terpisah pernah membuat intent extra/konstanta tidak sinkron. Perubahan lintas-file wajib dibatch.
- Paint.Style pernah dibandingkan dengan Int dan Media3 OverlayEffect salah tipe. Validasi tipe dan API.
- start() pada VideoView pernah resolve ke extension Compose yang salah. Gunakan receiver eksplisit.
- Commit kecil terpisah memicu banyak build dan antrean. Batch perubahan terkait.
- Workflow memakai concurrency cancel-in-progress untuk membatalkan build lama pada branch yang sama.
- APK debug runner tanpa signing key permanen dapat ditandatangani debug key berbeda. Update di atas instalasi lama dapat gagal signature mismatch. Jangan klaim update-in-place sebelum signing permanen diverifikasi.
- Build sukses bukan bukti fitur berjalan di HP. Pisahkan status compile, artifact, install, dan device test.

## Keamanan dan distribusi
- allowBackup=false mengurangi pencadangan data, tetapi TIDAK mengenkripsi API key.
- API key pernah disimpan di SharedPreferences; secure storage Android Keystore masih perlu ditinjau dan diuji.
- Jangan commit API key, password, keystore, atau token.
- Signing key permanen harus disimpan di GitHub Secrets dan dipakai konsisten. Rencanakan migrasi karena APK debug sebelumnya memakai kunci sementara.
- GitHub Actions artifact bersifat sementara dan punya tanggal kedaluwarsa; gunakan GitHub Releases untuk distribusi versi.
- Siapkan privacy policy, dukungan/kontak, release notes, dan pemeriksaan kebijakan sebelum Play Store.

## Checklist uji perangkat
- Instal APK dan catat versi serta signature.
- Uji video panjang sekitar 1 jam; catat durasi proses, data, memori, dan jumlah klip aktual.
- Pastikan MP4 dapat diputar, tidak hitam/kosong, dan tersimpan di folder benar.
- Periksa rasio 9:16, 720p/1080p, audio, subtitle, timing, dan teks hook.
- Uji toggle subtitle, hook, teks hook, metadata sosial.
- Uji background, notifikasi, progres, kegagalan API, retry, pembatalan, storage rendah.
- Uji editor: preview, batas trim, simpan, hapus.
- Jangan nyatakan fitur lolos sebelum hasil uji dicatat.

## Aturan kerja
1. Baca file dan kondisi branch sebelum edit.
2. Tentukan akar masalah dan dampak lintas-file.
3. Batch perubahan terkait dalam satu commit.
4. Periksa import, fungsi, tipe, intent extras, manifest, dependency, konfigurasi.
5. Baca log langkah build yang gagal.
6. Verifikasi artifact, nama file, ukuran, versi, digest.
7. Jangan sebut device-tested tanpa uji nyata.
8. Catat akar masalah, solusi, commit, build, status uji.
9. Jangan mengubah applicationId atau signing identity sembarangan.
10. Utamakan stabilitas daripada buru-buru menambah fitur.

## Roadmap
1. Verifikasi nama APK, versionName/versionCode, artifact, signing.
2. Siapkan signing permanen dengan GitHub Secrets.
3. Audit penyimpanan API key.
4. Audit penggunaan Gemini, cache hasil, hindari upload/panggilan berulang, bersihkan file sementara.
5. Audit cancellation, error handling, progress, storage.
6. Uji seluruh fitur di perangkat.
7. Siapkan privacy policy, dokumentasi, GitHub Release, dukungan.
8. Rencanakan monetisasi dan Play Store setelah kualitas dan biaya terukur.

## Build record terbaru
- Build #54, run ID 48999828910: conclusion success.
- Artifact AutoClipAI-APK, ID 16627616317, ukuran 18,780,554 bytes.
- SHA-256 0246273602da7cb62f3ca7cc1382dd70cf5db02bfb736e2dfb50dedb1fd6b2eb.
- Build #54 hanya mengubah android:allowBackup=false; belum diuji di perangkat.
- Run: https://github.com/varlagans-ai/AutoClip-AI/actions/runs/48999828910
\n\n## Audit lanjutan dan perubahan 0.1.2\n- API key Gemini sebelumnya disimpan plaintext di SharedPreferences. Implementasi baru memakai AES/GCM dengan key non-exportable dari Android Keystore; data lama dimigrasikan ketika pertama kali berhasil dibaca. Jika migrasi/dekripsi gagal, UI meminta key dimasukkan kembali, bukan fallback ke plaintext.\n- Batas perlindungan: key tetap berada di memori saat digunakan dan dikirim ke service; aplikasi klien tidak dapat menyembunyikan API key dari perangkat yang dikompromikan. Untuk layanan berbayar multi-pengguna, gunakan backend/proxy dengan autentikasi dan kuota.\n- Pemeriksaan pipeline menemukan: video sumber diunggah per 20 menit untuk pemilihan momen; kemudian setiap klip diunggah lagi untuk transkripsi; lalu ada panggilan AI terpisah untuk hook dan metadata sosial. Ini berpotensi menambah waktu, kuota, dan biaya. Belum diubah; perlu desain penggabungan analisis yang tidak menurunkan akurasi.\n- Temp file scan, trim, render dan editor punya beberapa jalur delete di finally; perlu audit file remote Gemini dan lifecycle/cancel.\n- Perubahan versi 0.1.2: versionCode 3; nama APK dan artifact disamakan menjadi AutoClip-AI-v0.1.2.apk.\n- Status keamanan: enkripsi lokal sudah masuk kode, tetapi harus dibuktikan lewat build dan uji migrasi di perangkat; jangan klaim runtime-tested sebelum diuji.\n

## Optimasi kuota Gemini — perubahan kode
- Hook dan metadata sosial per klip sebelumnya memakai dua panggilan generateContent terpisah. Digabung menjadi satu permintaan JSON terstruktur; hanya field yang toggle-nya aktif yang diminta.
- Subtitle tetap permintaan terpisah karena butuh timestamp. Analisis momen sumber tetap dibagi per 20 menit.
- Penghematan yang diharapkan: satu permintaan teks tambahan per klip saat hook dan metadata sama-sama aktif. Ini mengurangi request/latensi, tetapi belum tentu memangkas token video terbesar secara signifikan.
- Belum ada pengukuran token API aktual dan belum diuji di perangkat. Build dan tes perangkat tetap wajib sebelum klaim berhasil.


## Optimasi kuota dan privasi — versi 0.1.3
- Hook + metadata sosial per klip digabung ke satu permintaan Gemini JSON; subtitle tetap terpisah karena timestamp.
- Transkripsi klip tetap dijalankan saat fitur metadata sosial aktif, sekalipun subtitle dan hook dimatikan, agar judul/caption/hashtag tetap punya konteks ucapan.
- Tambah DELETE Files API pada blok finally untuk file video sumber per 20 menit dan file klip untuk subtitle. Penghapusan best-effort; kegagalan dicatat di Logcat dan tidak menggagalkan ekspor. Google menyatakan file otomatis kedaluwarsa setelah 48 jam; penghapusan manual dilakukan setelah pemakaian selesai.
- Penghapusan file sementara mengurangi retensi/penumpukan file, bukan token yang sudah dipakai saat analisis.
- Build #63 membuktikan versi kode konsolidasi hook/metadata bisa dikompilasi; versi 0.1.3 mencakup perbaikan penyimpanan metadata, prompt JSON, dan cleanup file yang masih menunggu build.
- Perlu ukur penggunaan token dari response usageMetadata (promptTokenCount/candidatesTokenCount) pada run nyata sebelum membuat klaim penghematan kuota.


## Instrumentasi token Gemini — pekerjaan berikutnya
- Menambahkan pembacaan response `usageMetadata` untuk tiga operasi: analisis video sumber per 20 menit, transkripsi subtitle tiap klip, dan hook + metadata sosial.
- Log hanya penghitung prompt/candidate/total token melalui tag Android Logcat `AutoClipAI_Tokens`; tidak mencatat prompt, transkrip, isi video, maupun API key.
- Angka aktual baru tersedia ketika aplikasi menjalankan permintaan Gemini setelah APK hasil build dipasang. Nilai -1 berarti properti tidak dikirim oleh respons.
- Ini instrumentasi pengukuran, belum optimasi penghematan token. Selanjutnya rancang reuse upload sumber per chunk untuk menghindari upload ulang klip, setelah evaluasi timestamp dan cleanup lifecycle.


## Perbaikan stabilitas subtitle dan durasi klip — pekerjaan 0.1.4
- Laporan uji pengguna: subtitle kadang macet/bertumpuk; durasi klip bervariasi 16, 20, 30 detik meskipun target produk sekitar 40 detik.
- Audit kode menemukan prompt analisis memang meminta rentang 15–45 detik dan parser menerima 10–45 detik; karena itu hasil 16/20/30 detik memang lolos.
- Perubahan: normalisasi kandidat ke target 40 detik dengan menjaga momen pilihan AI tetap dekat bagian tengah; durasi lebih pendek hanya bila potongan sumber sendiri kurang dari 40 detik.
- Subtitle memakai durasi aktual file hasil potong untuk batas timestamp, membuang timestamp di luar rentang, membatasi satu rentang maksimal 3,5 detik, menggabungkan duplikat berdekatan, dan memotong subtitle sebelumnya sebelum subtitle berikutnya agar tidak saling aktif.
- Belum dinyatakan lolos perangkat. Wajib cek compile, artifact, lalu uji video nyata untuk durasi aktual, sinkronisasi subtitle, klip di ujung chunk, dan audio.


## Penyempurnaan tampilan teks video — pekerjaan berikutnya
- Permintaan pengguna: hook dan background teks terlihat jelek; subtitle diinginkan tanpa background.
- Perubahan: hapus panel rounded rectangle subtitle; subtitle tetap putih dengan outline hitam untuk kontras.
- Hook: hapus panel ungu, gunakan teks putih tebal dengan outline hitam, sedikit lebih kecil dan maksimal dua baris.
- Wajib uji hasil render di berbagai footage terang/gelap sebelum menganggap desain final.
