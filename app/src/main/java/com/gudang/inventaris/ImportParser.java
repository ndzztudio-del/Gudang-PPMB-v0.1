package com.gudang.inventaris;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Mengubah tabel dari file Excel/CSV menjadi daftar barang yang akan diimpor.
 * Kolom dikenali dari judulnya, jadi urutan kolom bebas.
 *
 * Judul yang dikenali (huruf besar/kecil bebas):
 *   Nama Barang | Nama | Barang | Item          (wajib)
 *   Tersedia / Baik | Jumlah Baik | Jumlah | Stok | Qty | Tersedia | Baik
 *   Rusak | Jumlah Rusak                        (khusus barang dipakai ulang)
 *   Jenis | Kategori | Tipe                     ("Sekali pakai" / "Dipakai ulang")
 *   Satuan | Unit
 */
public final class ImportParser {

    /** Satu barang hasil impor. Nilai -1 / null berarti kolomnya tidak ada di file. */
    public static final class Row {
        public final String name;
        public String kind;
        public long qty;
        public long damaged;
        public String unit;

        Row(String name, String kind, long qty, long damaged, String unit) {
            this.name = name;
            this.kind = kind;
            this.qty = qty;
            this.damaged = damaged;
            this.unit = unit;
        }
    }

    public static final class Result {
        public final List<Row> rows = new ArrayList<>();
        public final List<String> skipped = new ArrayList<>();
        public boolean hasQty, hasDamaged, hasKind, hasUnit;
        public int mergedDuplicates;
        public String error;
    }

    private static final String[] NAME = {"nama barang", "nama", "barang", "item", "nama item", "name"};
    private static final String[] QTY = {"tersedia / baik", "tersedia/baik", "jumlah baik", "jumlah",
            "stok", "stock", "qty", "kuantitas", "tersedia", "baik", "jml"};
    private static final String[] DAMAGED = {"rusak", "jumlah rusak", "rusak / buruk", "buruk", "kondisi rusak"};
    private static final String[] KIND = {"jenis", "jenis barang", "kategori", "tipe", "type"};
    private static final String[] UNIT = {"satuan", "unit", "uom"};

    private ImportParser() {
    }

    public static Result parse(List<List<String>> table) {
        Result res = new Result();

        // Cari baris judul (yang punya kolom nama) di 30 baris pertama.
        int headerRow = -1;
        int cName = -1;
        for (int r = 0; r < Math.min(30, table.size()) && headerRow < 0; r++) {
            List<String> row = table.get(r);
            for (int c = 0; c < row.size(); c++) {
                if (matches(row.get(c), NAME)) {
                    headerRow = r;
                    cName = c;
                    break;
                }
            }
        }
        if (headerRow < 0) {
            res.error = "Kolom \"Nama Barang\" tidak ditemukan. Pastikan ada baris judul dengan kolom "
                    + "Nama Barang dan Jumlah (gunakan template impor jika perlu).";
            return res;
        }
        List<String> header = table.get(headerRow);
        int cQty = findBest(header, QTY);
        int cDmg = findBest(header, DAMAGED);
        int cKind = findBest(header, KIND);
        int cUnit = findBest(header, UNIT);
        res.hasQty = cQty >= 0;
        res.hasDamaged = cDmg >= 0;
        res.hasKind = cKind >= 0;
        res.hasUnit = cUnit >= 0;
        if (!res.hasQty) {
            res.error = "Kolom jumlah tidak ditemukan. Beri judul \"Jumlah\" pada kolom jumlah barang.";
            return res;
        }

        Map<String, Row> byName = new LinkedHashMap<>();
        for (int r = headerRow + 1; r < table.size(); r++) {
            List<String> row = table.get(r);
            int excelRow = r + 1;
            String name = cell(row, cName).trim();
            if (name.isEmpty()) continue;
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.startsWith("total")) continue;
            if (name.length() > 100) name = name.substring(0, 100);

            Long qty = number(cell(row, cQty));
            if (qty == null) {
                res.skipped.add("Baris " + excelRow + " (" + name + "): jumlah \"" + cell(row, cQty) + "\" bukan angka");
                continue;
            }
            Long dmg = cDmg >= 0 ? number(cell(row, cDmg)) : Long.valueOf(0);
            if (dmg == null) {
                res.skipped.add("Baris " + excelRow + " (" + name + "): jumlah rusak \"" + cell(row, cDmg) + "\" bukan angka");
                continue;
            }
            if (qty < 0 || dmg < 0) {
                res.skipped.add("Baris " + excelRow + " (" + name + "): jumlah tidak boleh negatif");
                continue;
            }
            String kind = cKind >= 0 ? kind(cell(row, cKind)) : null;
            if (kind == null && dmg > 0) kind = Item.KIND_ASSET; // ada yang rusak → barang dipakai ulang
            String unit = cUnit >= 0 ? cell(row, cUnit).trim() : null;
            if (unit != null && unit.length() > 20) unit = unit.substring(0, 20);

            String key = lower.replaceAll("\\s+", " ");
            Row prev = byName.get(key);
            if (prev != null) {
                // Nama sama muncul lagi di file: jumlahnya digabung.
                prev.qty += qty;
                prev.damaged += dmg;
                if (prev.kind == null) prev.kind = kind;
                if ((prev.unit == null || prev.unit.isEmpty()) && unit != null) prev.unit = unit;
                res.mergedDuplicates++;
            } else {
                byName.put(key, new Row(name, kind, qty, dmg, unit));
            }
        }
        res.rows.addAll(byName.values());
        if (res.rows.isEmpty() && res.error == null) {
            res.error = "Tidak ada baris barang yang bisa diimpor di bawah baris judul.";
        }
        return res;
    }

    // ---------------------------------------------------------------- bantu

    private static boolean matches(String cell, String[] names) {
        String n = XlsxReader.norm(cell);
        for (String s : names) if (n.equals(s)) return true;
        return false;
    }

    /** Kolom dengan judul paling cocok (urutan alias = prioritas). */
    private static int findBest(List<String> header, String[] names) {
        for (String want : names) {
            for (int c = 0; c < header.size(); c++) {
                if (XlsxReader.norm(header.get(c)).equals(want)) return c;
            }
        }
        return -1;
    }

    private static String cell(List<String> row, int c) {
        return c >= 0 && c < row.size() && row.get(c) != null ? row.get(c) : "";
    }

    /** "Sekali pakai" / "Dipakai ulang" (juga: habis pakai, aset, tetap, reusable). */
    static String kind(String s) {
        String n = XlsxReader.norm(s);
        if (n.isEmpty()) return null;
        if (n.contains("ulang") || n.contains("aset") || n.contains("asset") || n.contains("tetap")
                || n.contains("reus") || n.contains("inventaris")) {
            return Item.KIND_ASSET;
        }
        return Item.KIND_CONSUMABLE;
    }

    /**
     * Membaca angka: kosong = 0. Mendukung "1500", "1500.0" (nilai Excel), "1.500" dan "1,500"
     * (pemisah ribuan), "1.500 pcs". Pecahan dibulatkan ke bawah.
     */
    static Long number(String s) {
        String t = s == null ? "" : s.trim();
        if (t.isEmpty() || t.equals("-")) return 0L;
        t = t.replaceAll("[^0-9.,\\-eE]", "");
        if (t.isEmpty()) return null;
        try {
            // Nilai mentah dari Excel, mis. "1500" atau "1500.0" atau "1.5E3"
            if (t.matches("-?\\d+(\\.\\d+)?([eE][-+]?\\d+)?") && !t.matches("-?\\d{1,3}(\\.\\d{3})+")) {
                return new BigDecimal(t).longValue();
            }
            // Pemisah ribuan gaya Indonesia (1.500) atau Inggris (1,500)
            if (t.matches("-?\\d{1,3}([.,]\\d{3})+")) {
                return Long.parseLong(t.replaceAll("[.,]", ""));
            }
            // "1.500,75" atau "1,500.75"
            if (t.matches("-?[\\d.]+,\\d+")) return new BigDecimal(t.replace(".", "").replace(',', '.')).longValue();
            if (t.matches("-?[\\d,]+\\.\\d+")) return new BigDecimal(t.replace(",", "")).longValue();
            if (t.matches("-?\\d+,\\d+")) return new BigDecimal(t.replace(',', '.')).longValue();
        } catch (NumberFormatException ignored) {
            // jatuh ke null
        }
        return null;
    }
}
