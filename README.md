# Gudang PPMB (Android)

Aplikasi Android untuk mencatat stok barang di gudang PPMB.

## Fitur
- **Tambah barang**: nama, jenis, jumlah, dan satuan (pcs, box, kg, dll.).
- **Jenis barang**:
  - **Sekali pakai**, mis. brosur dan keychain. Yang dibawa ke event dianggap terpakai, kecuali sisanya dikembalikan.
  - **Dipakai ulang**, mis. stand dan kursi. Kondisinya dicatat terpisah: jumlah **baik** dan jumlah **rusak/buruk**. Hanya yang baik yang bisa dibawa ke event. Saat kembali dari event, kamu memilih berapa yang kembali baik dan berapa yang rusak.
  - Filter **Semua / Sekali pakai / Dipakai ulang** tersedia di tab Stok. Setiap barang diberi label jenis, plus label merah jika ada yang rusak.
- **Restock (barang masuk dalam jumlah banyak)**: tombol *Restock* di tab Stok.
  - Semua barang tampil dalam satu daftar. Isi jumlah yang masuk pada setiap barang, dan stok langsung bertambah saat disimpan.
  - **Isi ke semua yang tampil**: ketik satu angka untuk mengisi semua barang sekaligus (bisa dikombinasikan dengan pencarian).
  - **+ Barang baru**: tambah barang yang belum ada langsung dari layar restock.
  - Setiap baris memperlihatkan perubahan stoknya (mis. `Stok: 120 → 170 pcs`). Tanggal dan keterangan/supplier ikut dicatat.
- **Edit jumlah dengan cepat**: tombol **−** / **+** di setiap baris, atau ketuk barang untuk mengubah nama, jumlah, dan satuan.
- **Hapus barang**: tekan lama pada barang, atau pilih **Hapus** di jendela edit.
- **Cari barang** lewat kotak pencarian.
- **Nama ganda dicegah**: jika menambah barang yang namanya sudah ada, aplikasi menawarkan untuk menambahkan jumlahnya ke stok yang ada.
- **Ringkasan**: jumlah jenis barang dan total stok tampil di bagian atas.
- **Event (barang keluar otomatis)** — tab *Event*:
  - Buat event (nama, tanggal, catatan), lalu isi jumlah barang yang dibawa.
  - Saat disimpan, **stok gudang langsung berkurang otomatis**. Jumlah tidak bisa melebihi stok yang ada.
  - Ketuk event untuk melihat detailnya, lalu **Kembalikan Barang**: isi jumlah yang kembali, stok bertambah lagi. Sisanya dihitung sebagai terpakai / belum kembali.
  - Menghapus event: pilih **Hapus & kembalikan** (event batal, barang masuk lagi ke stok) atau **Hapus saja** (barang memang terpakai).
- **Riwayat (log stok)** — tab *Riwayat*: setiap perubahan stok tercatat otomatis (barang baru, restock, edit, +/−, diambil untuk event, dikembalikan, dihapus) beserta waktu dan stok setelahnya.
- **Impor dari Excel / CSV** (menu **⋮** di kanan atas):
  - Membaca file **.xlsx** atau **.csv** dari HP, Google Drive, WhatsApp, dll.
  - Kolom dikenali dari **judulnya**, jadi urutannya bebas dan baris judul laporan di atas tabel tidak masalah:
    `Nama Barang` (wajib), `Jumlah`, `Jenis` (Sekali pakai / Dipakai ulang), `Rusak`, `Satuan`.
    Judul lain yang juga dikenali: Nama, Barang, Stok, Qty, Tersedia / Baik, Kategori, Unit.
  - Muncul **pratinjau** dulu (berapa barang baru, berapa yang sudah ada, baris yang dilewati beserta alasannya), lalu pilih:
    - **Tambah ke stok**: jumlah di file ditambahkan ke stok (untuk barang masuk).
    - **Ganti jumlah**: stok disamakan dengan file (untuk stok opname atau pindah data). Barang yang tidak ada di file tidak diubah.
  - Barang dicocokkan berdasarkan nama (huruf besar/kecil diabaikan). Nama yang sama di file dijumlahkan.
  - Angka seperti `1500`, `1.500`, atau `1,500` dibaca dengan benar. Baris TOTAL dilewati.
  - **Unduh template impor** tersedia di menu ⋮. File hasil **Ekspor ke Excel** juga bisa langsung diimpor kembali (sheet *Stok* dipakai).
  - File .xls (Excel lama) belum didukung. Simpan ulang sebagai .xlsx atau .csv.
- **Ekspor ke Excel (.xlsx)** dengan 5 sheet (dari tombol bawah atau menu ⋮):
  1. **Stok**: Nama Barang, Jenis, Tersedia/Baik, Rusak, Total, Satuan, Terakhir Diubah + TOTAL
  2. **Restock**: tanggal, keterangan/supplier, barang, jenis, jumlah masuk, penanda barang baru
  3. **Rekap Event**: per event, berisi tanggal, jumlah jenis barang, total keluar, dikembalikan, terpakai/belum kembali, catatan
  4. **Detail Event**: setiap barang di setiap event
  5. **Riwayat Stok**: log lengkap pergerakan stok (+ hijau / − merah)

  Kamu bisa memilih lokasi simpan (Download, Google Drive, dll.), lalu langsung **Buka** atau **Bagikan** (WhatsApp, email, dsb.).
- Data tersimpan di perangkat (SQLite), jadi tetap ada walaupun aplikasi ditutup. Bisa dipakai tanpa internet.

Kebutuhan: Android 8.0 (Oreo) ke atas. Tidak memakai library tambahan.

---

## Update dari versi sebelumnya
Pasang APK baru di atas aplikasi lama. Semua data yang sudah ada (stok, event, riwayat) tetap aman.
Barang lama otomatis berjenis **Sekali pakai**. Ubah barang seperti stand dan kursi menjadi **Dipakai ulang** lewat menu edit (ketuk barangnya).

---

## Cara membuat APK

### Opsi A: Android Studio
1. Ekstrak ZIP ini, lalu buka Android Studio → **Open** → pilih folder `GudangPPMB`.
2. Tunggu proses *Gradle Sync* selesai (perlu internet saat pertama kali).
3. Untuk mencoba di HP: aktifkan **USB debugging**, sambungkan HP, lalu klik **Run ▶**.
4. Untuk membuat file APK: menu **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
   File ada di `app/build/outputs/apk/debug/app-debug.apk`.

### Opsi B: Tanpa Android Studio (GitHub Actions, gratis)
1. Buat repository baru di GitHub, lalu upload seluruh isi folder ini (termasuk folder `.github`).
2. Buka tab **Actions**. Workflow **Build APK** berjalan otomatis (atau klik **Run workflow**).
3. Setelah selesai (sekitar 3–5 menit), buka hasil build itu dan unduh **GudangPPMB-apk** di bagian *Artifacts*.
4. Ekstrak, salin `app-debug.apk` ke HP, lalu pasang (izinkan "Instal dari sumber tidak dikenal").

### Opsi C: Command line
Butuh JDK 17 dan Android SDK (variabel `ANDROID_HOME` sudah diatur):
```
./gradlew assembleDebug
```

---

## Struktur kode
| File | Fungsi |
|---|---|
| `MainActivity.java` | Tampilan utama, dialog tambah/edit/hapus, pencarian, ekspor |
| `DbHelper.java` | Database SQLite: stok, restock, event (ambil/kembalikan otomatis), riwayat |
| `XlsxReader.java` | Pembaca file .xlsx / .csv (tanpa library luar) |
| `ImportParser.java` | Pengenal kolom & data impor |
| `ItemForm.java` | Form barang (jenis, jumlah baik/rusak) |
| `RestockActivity.java` | Layar *Restock*: tambah stok banyak barang sekaligus |
| `EventActivity.java` | Layar *Event Baru*: pilih barang dan jumlah yang diambil |
| `XlsxWriter.java` | Pembuat file Excel `.xlsx` multi-sheet (tanpa library luar) |
| `Ui.java` | Utilitas tampilan bersama |
| `Item.java`, `EventRec.java`, `EventLine.java`, `LogEntry.java`, `RestockLine.java` | Model data |
| `res/layout/*.xml` | Tata letak layar, baris barang, dan form |

## Ide pengembangan
- Kolom tambahan: kode/SKU, lokasi rak, stok minimum (dengan peringatan)
- Scan barcode untuk menambah/mengurangi stok
