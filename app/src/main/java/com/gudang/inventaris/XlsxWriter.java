package com.gudang.inventaris;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Membuat file Excel (.xlsx) tanpa library tambahan.
 * File .xlsx pada dasarnya adalah arsip ZIP berisi beberapa file XML.
 */
public final class XlsxWriter {

    private static final String NS_MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String NS_REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final int HEADER_ROW = 4;

    // Indeks gaya sel (lihat STYLES di bawah)
    private static final int S_TITLE = 1, S_HEADER = 2, S_TEXT = 3, S_NUM = 4,
            S_TOTAL_TEXT = 5, S_TOTAL_NUM = 6, S_NO = 7, S_SIGNED = 8;

    private XlsxWriter() {
    }

    /** Satu lembar kerja. Isi sel: String, angka (Number) atau null. */
    public static final class Sheet {
        final String name;
        final String title;
        final String subtitle;
        final String[] headers;
        final int[] widths;
        final List<Object[]> rows = new ArrayList<>();
        int[] totalCols = new int[0];
        int[] signedCols = new int[0];

        public Sheet(String name, String title, String subtitle, String[] headers, int[] widths) {
            this.name = name;
            this.title = title;
            this.subtitle = subtitle;
            this.headers = headers;
            this.widths = widths;
        }

        public Sheet totals(int... cols) {
            totalCols = cols;
            return this;
        }

        public Sheet signed(int... cols) {
            signedCols = cols;
            return this;
        }

        public void add(Object... cells) {
            rows.add(cells);
        }
    }

    // ------------------------------------------------------------ laporan app

    /** Laporan lengkap: Stok, Restock, Rekap Event, Detail Event, Riwayat Stok. */
    public static void writeReport(OutputStream out, List<Item> items, List<RestockLine> restocks,
                                   List<EventRec> events, List<EventLine> lines, List<LogEntry> logs,
                                   Date exportedAt)
            throws IOException {
        Locale id = Locale.forLanguageTag("id-ID");
        SimpleDateFormat full = new SimpleDateFormat("dd-MM-yyyy HH:mm", id);
        SimpleDateFormat day = new SimpleDateFormat("dd-MM-yyyy", id);
        String sub = "Diekspor: " + full.format(exportedAt);

        Sheet stok = new Sheet("Stok", "Stok Gudang PPMB", sub,
                new String[]{"No", "Nama Barang", "Jenis", "Tersedia / Baik", "Rusak", "Total",
                        "Satuan", "Terakhir Diubah"},
                new int[]{6, 36, 15, 15, 10, 10, 10, 18}).totals(3, 4, 5);
        int n = 1;
        for (Item it : items) {
            stok.add(n++, it.name, Item.kindLabel(it.kind), it.qty,
                    it.isAsset() ? (Object) it.damaged : null, it.total(), it.unit,
                    full.format(new Date(it.updatedAt)));
        }

        Sheet restock = new Sheet("Restock", "Riwayat Restock (Barang Masuk)", sub,
                new String[]{"No", "Tanggal", "Keterangan / Supplier", "Nama Barang", "Jenis",
                        "Satuan", "Jumlah Masuk", "Barang Baru"},
                new int[]{6, 13, 32, 32, 15, 10, 14, 13}).totals(6);
        n = 1;
        for (RestockLine r : restocks) {
            restock.add(n++, day.format(new Date(r.date)), r.note, r.itemName,
                    Item.kindLabel(r.kind), r.unit, r.qty, r.newItem ? "Ya" : "");
        }

        Sheet rekap = new Sheet("Rekap Event", "Rekap Event", sub,
                new String[]{"No", "Tanggal", "Nama Event", "Jenis Barang", "Total Keluar",
                        "Kembali Baik", "Kembali Rusak", "Terpakai / Belum Kembali", "Catatan"},
                new int[]{6, 13, 30, 13, 13, 13, 13, 24, 34}).totals(4, 5, 6, 7);
        n = 1;
        for (EventRec e : events) {
            rekap.add(n++, day.format(new Date(e.date)), e.name, e.lineCount, e.totalTaken,
                    e.totalReturned - e.totalReturnedDamaged, e.totalReturnedDamaged,
                    e.outstanding(), e.note);
        }

        Sheet detail = new Sheet("Detail Event", "Detail Barang per Event", sub,
                new String[]{"No", "Tanggal", "Nama Event", "Nama Barang", "Jenis", "Satuan",
                        "Diambil", "Kembali Baik", "Kembali Rusak", "Terpakai / Belum Kembali"},
                new int[]{6, 13, 28, 30, 15, 10, 11, 13, 13, 24}).totals(6, 7, 8, 9);
        n = 1;
        for (EventLine l : lines) {
            detail.add(n++, day.format(new Date(l.eventDate)), l.eventName, l.itemName,
                    Item.kindLabel(l.kind), l.unit, l.qty, l.returnedGood(),
                    l.isAsset() ? (Object) l.returnedDamaged : null, l.outstanding());
        }

        Sheet riwayat = new Sheet("Riwayat Stok", "Riwayat Pergerakan Stok", sub,
                new String[]{"No", "Waktu", "Nama Barang", "Perubahan", "Tersedia Setelahnya", "Keterangan"},
                new int[]{6, 18, 34, 12, 19, 48}).signed(3);
        n = 1;
        for (LogEntry g : logs) {
            riwayat.add(n++, full.format(new Date(g.time)), g.itemName, g.delta, g.stockAfter, g.note);
        }

        List<Sheet> sheets = new ArrayList<>();
        sheets.add(stok);
        sheets.add(restock);
        sheets.add(rekap);
        sheets.add(detail);
        sheets.add(riwayat);
        writeWorkbook(out, sheets);
    }

    /** Template impor: judul kolom yang dikenali + contoh baris. */
    public static void writeTemplate(OutputStream out) throws IOException {
        Sheet t = new Sheet("Stok", "Template Impor Gudang PPMB",
                "Isi mulai baris 5 (contoh boleh dihapus). Jenis: Sekali pakai / Dipakai ulang. "
                        + "Kolom Rusak hanya untuk barang dipakai ulang.",
                new String[]{"Nama Barang", "Jenis", "Jumlah", "Rusak", "Satuan"},
                new int[]{36, 16, 12, 10, 12});
        t.add("Brosur PPMB", "Sekali pakai", 1000L, null, "lembar");
        t.add("Keychain Logo", "Sekali pakai", 250L, null, "pcs");
        t.add("Kursi Lipat", "Dipakai ulang", 40L, 2L, "unit");
        t.add("Stand Banner", "Dipakai ulang", 6L, 0L, "unit");
        List<Sheet> sheets = new ArrayList<>();
        sheets.add(t);
        writeWorkbook(out, sheets);
    }

    // ------------------------------------------------------------ penulis umum

    public static void writeWorkbook(OutputStream out, List<Sheet> sheets) throws IOException {
        ZipOutputStream zip = new ZipOutputStream(out);

        StringBuilder ct = new StringBuilder();
        ct.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                .append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
                .append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
                .append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
                .append("<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>")
                .append("<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>");
        for (int i = 1; i <= sheets.size(); i++) {
            ct.append("<Override PartName=\"/xl/worksheets/sheet").append(i)
                    .append(".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>");
        }
        ct.append("</Types>");

        StringBuilder wb = new StringBuilder();
        StringBuilder names = new StringBuilder();
        StringBuilder rels = new StringBuilder();
        wb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                .append("<workbook xmlns=\"").append(NS_MAIN).append("\" xmlns:r=\"").append(NS_REL).append("\"><sheets>");
        rels.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                .append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">");
        for (int i = 0; i < sheets.size(); i++) {
            Sheet s = sheets.get(i);
            int lastData = HEADER_ROW + Math.max(s.rows.size(), 1);
            wb.append("<sheet name=\"").append(esc(s.name)).append("\" sheetId=\"").append(i + 1)
                    .append("\" r:id=\"rId").append(i + 1).append("\"/>");
            names.append("<definedName name=\"_xlnm._FilterDatabase\" localSheetId=\"").append(i)
                    .append("\" hidden=\"1\">'").append(esc(s.name)).append("'!$A$").append(HEADER_ROW)
                    .append(":$").append(col(s.headers.length - 1)).append('$').append(lastData)
                    .append("</definedName>");
            rels.append("<Relationship Id=\"rId").append(i + 1)
                    .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet")
                    .append(i + 1).append(".xml\"/>");
        }
        wb.append("</sheets><definedNames>").append(names).append("</definedNames>")
                .append("<calcPr calcId=\"0\" fullCalcOnLoad=\"1\"/></workbook>");
        rels.append("<Relationship Id=\"rId").append(sheets.size() + 1)
                .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>")
                .append("</Relationships>");

        put(zip, "[Content_Types].xml", ct.toString());
        put(zip, "_rels/.rels", ROOT_RELS);
        put(zip, "xl/workbook.xml", wb.toString());
        put(zip, "xl/_rels/workbook.xml.rels", rels.toString());
        put(zip, "xl/styles.xml", STYLES);
        for (int i = 0; i < sheets.size(); i++) {
            put(zip, "xl/worksheets/sheet" + (i + 1) + ".xml", sheetXml(sheets.get(i)));
        }
        zip.finish();
        zip.flush();
    }

    private static String sheetXml(Sheet sh) {
        int cols = sh.headers.length;
        String lastCol = col(cols - 1);
        int firstData = HEADER_ROW + 1;
        int lastData = HEADER_ROW + Math.max(sh.rows.size(), 1);
        boolean hasTotal = sh.totalCols.length > 0;
        int lastRow = hasTotal ? lastData + 1 : lastData;

        StringBuilder s = new StringBuilder(4096 + sh.rows.size() * 300);
        s.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                .append("<worksheet xmlns=\"").append(NS_MAIN).append("\" xmlns:r=\"").append(NS_REL).append("\">")
                .append("<sheetPr><pageSetUpPr fitToPage=\"1\"/></sheetPr>")
                .append("<dimension ref=\"A1:").append(lastCol).append(lastRow).append("\"/>")
                .append("<sheetViews><sheetView workbookViewId=\"0\">")
                .append("<pane ySplit=\"").append(HEADER_ROW).append("\" topLeftCell=\"A").append(firstData)
                .append("\" activePane=\"bottomLeft\" state=\"frozen\"/>")
                .append("</sheetView></sheetViews>")
                .append("<sheetFormatPr defaultRowHeight=\"15\"/><cols>");
        for (int c = 0; c < cols; c++) {
            s.append("<col min=\"").append(c + 1).append("\" max=\"").append(c + 1)
                    .append("\" width=\"").append(sh.widths[c]).append("\" customWidth=\"1\"/>");
        }
        s.append("</cols><sheetData>");

        s.append("<row r=\"1\" ht=\"22\" customHeight=\"1\">");
        str(s, "A1", sh.title, S_TITLE);
        s.append("</row><row r=\"2\">");
        str(s, "A2", sh.subtitle, 0);
        s.append("</row>");

        s.append("<row r=\"").append(HEADER_ROW).append("\" ht=\"20\" customHeight=\"1\">");
        for (int c = 0; c < cols; c++) str(s, col(c) + HEADER_ROW, sh.headers[c], S_HEADER);
        s.append("</row>");

        int r = firstData;
        for (Object[] row : sh.rows) {
            s.append("<row r=\"").append(r).append("\">");
            for (int c = 0; c < cols; c++) {
                Object v = c < row.length ? row[c] : null;
                String ref = col(c) + r;
                if (v instanceof Number) {
                    int st = c == 0 ? S_NO : (contains(sh.signedCols, c) ? S_SIGNED : S_NUM);
                    num(s, ref, ((Number) v).longValue(), st);
                } else if (v == null || v.toString().isEmpty()) {
                    s.append("<c r=\"").append(ref).append("\" s=\"").append(S_TEXT).append("\"/>");
                } else {
                    str(s, ref, v.toString(), S_TEXT);
                }
            }
            s.append("</row>");
            r++;
        }

        if (hasTotal) {
            int tr = lastData + 1;
            s.append("<row r=\"").append(tr).append("\">");
            for (int c = 0; c < cols; c++) {
                String ref = col(c) + tr;
                if (contains(sh.totalCols, c)) {
                    long sum = 0;
                    for (Object[] row : sh.rows) {
                        if (c < row.length && row[c] instanceof Number) sum += ((Number) row[c]).longValue();
                    }
                    s.append("<c r=\"").append(ref).append("\" s=\"").append(S_TOTAL_NUM).append("\"><f>SUM(")
                            .append(col(c)).append(firstData).append(':').append(col(c)).append(lastData)
                            .append(")</f><v>").append(sum).append("</v></c>");
                } else if (c == 1) {
                    str(s, ref, "TOTAL (" + sh.rows.size() + " baris)", S_TOTAL_TEXT);
                } else {
                    s.append("<c r=\"").append(ref).append("\" s=\"").append(S_TOTAL_TEXT).append("\"/>");
                }
            }
            s.append("</row>");
        }
        s.append("</sheetData>");

        s.append("<autoFilter ref=\"A").append(HEADER_ROW).append(':').append(lastCol).append(lastData).append("\"/>");
        s.append("<mergeCells count=\"1\"><mergeCell ref=\"A1:").append(lastCol).append("1\"/></mergeCells>");
        s.append("<pageMargins left=\"0.5\" right=\"0.5\" top=\"0.75\" bottom=\"0.75\" header=\"0.3\" footer=\"0.3\"/>");
        s.append("<pageSetup orientation=\"landscape\" fitToHeight=\"0\"/>");
        s.append("</worksheet>");
        return s.toString();
    }

    private static boolean contains(int[] arr, int v) {
        for (int a : arr) if (a == v) return true;
        return false;
    }

    private static String col(int i) {
        return String.valueOf((char) ('A' + i));
    }

    private static void str(StringBuilder s, String ref, String text, int style) {
        s.append("<c r=\"").append(ref).append("\" t=\"inlineStr\"");
        if (style != 0) s.append(" s=\"").append(style).append('"');
        s.append("><is><t xml:space=\"preserve\">").append(esc(text)).append("</t></is></c>");
    }

    private static void num(StringBuilder s, String ref, long value, int style) {
        s.append("<c r=\"").append(ref).append("\" s=\"").append(style).append("\"><v>")
                .append(value).append("</v></c>");
    }

    private static String esc(String in) {
        if (in == null) return "";
        StringBuilder b = new StringBuilder(in.length() + 8);
        for (int i = 0; i < in.length(); i++) {
            char ch = in.charAt(i);
            switch (ch) {
                case '&': b.append("&amp;"); break;
                case '<': b.append("&lt;"); break;
                case '>': b.append("&gt;"); break;
                case '"': b.append("&quot;"); break;
                case '\'': b.append("&apos;"); break;
                default:
                    // Karakter kontrol tidak sah di XML, kecuali tab/baris baru.
                    if (ch < 0x20 && ch != '\t' && ch != '\n' && ch != '\r') continue;
                    b.append(ch);
            }
        }
        return b.toString();
    }

    private static void put(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static final String ROOT_RELS =
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
            + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
            + "</Relationships>";

    private static final String BORDER = "<left style=\"thin\"><color rgb=\"FFBFBFBF\"/></left>"
            + "<right style=\"thin\"><color rgb=\"FFBFBFBF\"/></right>"
            + "<top style=\"thin\"><color rgb=\"FFBFBFBF\"/></top>"
            + "<bottom style=\"thin\"><color rgb=\"FFBFBFBF\"/></bottom><diagonal/>";

    // Gaya: 0 normal, 1 judul, 2 header, 3 teks, 4 angka, 5 total-label, 6 total-angka, 7 nomor, 8 angka bertanda (+/-)
    private static final String STYLES =
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<styleSheet xmlns=\"" + NS_MAIN + "\">"
            + "<numFmts count=\"1\"><numFmt numFmtId=\"164\" formatCode=\"+#,##0;[Red]-#,##0;0\"/></numFmts>"
            + "<fonts count=\"4\">"
            + "<font><sz val=\"11\"/><name val=\"Calibri\"/><family val=\"2\"/></font>"
            + "<font><b/><sz val=\"11\"/><name val=\"Calibri\"/><family val=\"2\"/></font>"
            + "<font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/><family val=\"2\"/></font>"
            + "<font><b/><sz val=\"14\"/><color rgb=\"FF1F4E79\"/><name val=\"Calibri\"/><family val=\"2\"/></font>"
            + "</fonts>"
            + "<fills count=\"4\">"
            + "<fill><patternFill patternType=\"none\"/></fill>"
            + "<fill><patternFill patternType=\"gray125\"/></fill>"
            + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF1F4E79\"/><bgColor indexed=\"64\"/></patternFill></fill>"
            + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFDDEBF7\"/><bgColor indexed=\"64\"/></patternFill></fill>"
            + "</fills>"
            + "<borders count=\"2\">"
            + "<border><left/><right/><top/><bottom/><diagonal/></border>"
            + "<border>" + BORDER + "</border>"
            + "</borders>"
            + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
            + "<cellXfs count=\"9\">"
            + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"
            + "<xf numFmtId=\"0\" fontId=\"3\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/>"
            + "<xf numFmtId=\"0\" fontId=\"2\" fillId=\"2\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\" wrapText=\"1\"/></xf>"
            + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyBorder=\"1\"/>"
            + "<xf numFmtId=\"3\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyBorder=\"1\"/>"
            + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"3\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\"/>"
            + "<xf numFmtId=\"3\" fontId=\"1\" fillId=\"3\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\"/>"
            + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\"/></xf>"
            + "<xf numFmtId=\"164\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyNumberFormat=\"1\" applyBorder=\"1\"/>"
            + "</cellXfs>"
            + "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles>"
            + "</styleSheet>";
}
