package com.gudang.inventaris;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Membaca isi tabel dari file Excel (.xlsx) atau CSV tanpa library tambahan.
 * Hasilnya daftar baris; setiap baris berisi teks sel (kolom A = indeks 0).
 */
public final class XlsxReader {

    private static final int MAX_BYTES = 30 * 1024 * 1024;

    /** Hasil pembacaan. */
    public static final class Table {
        public final String sheetName;
        public final List<List<String>> rows;

        Table(String sheetName, List<List<String>> rows) {
            this.sheetName = sheetName;
            this.rows = rows;
        }
    }

    private XlsxReader() {
    }

    /**
     * Membaca file. Format dikenali dari isinya: ZIP = .xlsx, selain itu dianggap CSV.
     *
     * @param preferredSheet nama sheet yang diutamakan (mis. "Stok"); jika tidak ada, sheet pertama
     */
    public static Table read(InputStream in, String preferredSheet) throws IOException {
        byte[] data = readAll(in);
        if (data.length >= 2 && data[0] == 'P' && data[1] == 'K') {
            return readXlsx(data, preferredSheet);
        }
        if (data.length >= 8 && (data[0] & 0xFF) == 0xD0 && (data[1] & 0xFF) == 0xCF) {
            throw new IOException("File .xls (Excel lama) belum didukung. Buka di Excel/Google Sheets "
                    + "lalu simpan sebagai .xlsx atau .csv.");
        }
        return new Table("CSV", readCsv(new String(data, StandardCharsets.UTF_8)));
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) {
            bo.write(buf, 0, n);
            if (bo.size() > MAX_BYTES) throw new IOException("File terlalu besar (maks 30 MB).");
        }
        return bo.toByteArray();
    }

    // ================================================================= XLSX

    private static Table readXlsx(byte[] data, String preferredSheet) throws IOException {
        Map<String, byte[]> parts = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(data))) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                String name = e.getName().replace('\\', '/');
                if (name.startsWith("/")) name = name.substring(1);
                if ((name.startsWith("xl/") && name.endsWith(".xml")) || name.endsWith(".rels")) {
                    parts.put(name, readAll(zip));
                }
            }
        }
        if (!parts.containsKey("xl/workbook.xml")) {
            throw new IOException("File ini bukan file Excel (.xlsx) yang valid.");
        }

        try {
            DocumentBuilder db = builder();

            // Daftar sheet: nama → target file
            Map<String, String> relTarget = new HashMap<>();
            byte[] rels = parts.get("xl/_rels/workbook.xml.rels");
            if (rels != null) {
                NodeList rl = db.parse(new ByteArrayInputStream(rels)).getElementsByTagNameNS("*", "Relationship");
                for (int i = 0; i < rl.getLength(); i++) {
                    Element r = (Element) rl.item(i);
                    relTarget.put(r.getAttribute("Id"), r.getAttribute("Target"));
                }
            }
            Document wb = db.parse(new ByteArrayInputStream(parts.get("xl/workbook.xml")));
            NodeList sheets = wb.getElementsByTagNameNS("*", "sheet");
            if (sheets.getLength() == 0) throw new IOException("Workbook tidak berisi sheet.");

            Element chosen = (Element) sheets.item(0);
            if (preferredSheet != null) {
                for (int i = 0; i < sheets.getLength(); i++) {
                    Element s = (Element) sheets.item(i);
                    if (preferredSheet.equalsIgnoreCase(s.getAttribute("name").trim())) {
                        chosen = s;
                        break;
                    }
                }
            }
            String sheetName = chosen.getAttribute("name");
            String rid = chosen.getAttributeNS(
                    "http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id");
            if (rid.isEmpty()) rid = chosen.getAttribute("r:id");
            String target = relTarget.get(rid);
            String path = target == null ? "xl/worksheets/sheet1.xml" : resolve(target);
            byte[] sheetXml = parts.get(path);
            if (sheetXml == null) throw new IOException("Sheet \"" + sheetName + "\" tidak ditemukan.");

            List<String> shared = sharedStrings(db, parts.get("xl/sharedStrings.xml"));
            return new Table(sheetName, readSheet(db, sheetXml, shared));
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Gagal membaca file Excel: " + e.getMessage(), e);
        }
    }

    private static DocumentBuilder builder() throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        f.setExpandEntityReferences(false);
        try {
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        } catch (Exception ignored) {
            // tidak semua parser mendukung fitur ini
        }
        return f.newDocumentBuilder();
    }

    private static String resolve(String target) {
        String t = target.replace('\\', '/');
        if (t.startsWith("/")) return t.substring(1);
        if (t.startsWith("xl/")) return t;
        return "xl/" + t;
    }

    private static List<String> sharedStrings(DocumentBuilder db, byte[] xml) throws Exception {
        List<String> out = new ArrayList<>();
        if (xml == null) return out;
        NodeList si = db.parse(new ByteArrayInputStream(xml)).getElementsByTagNameNS("*", "si");
        for (int i = 0; i < si.getLength(); i++) out.add(textOf((Element) si.item(i)));
        return out;
    }

    /** Menggabungkan semua <t> di dalam elemen (mendukung teks berformat), kecuali teks fonetik. */
    private static String textOf(Element el) {
        StringBuilder b = new StringBuilder();
        NodeList ts = el.getElementsByTagNameNS("*", "t");
        for (int i = 0; i < ts.getLength(); i++) {
            Node t = ts.item(i);
            Node p = t.getParentNode();
            if (p != null && "rPh".equals(p.getLocalName())) continue;
            b.append(t.getTextContent());
        }
        return b.toString();
    }

    private static List<List<String>> readSheet(DocumentBuilder db, byte[] xml, List<String> shared)
            throws Exception {
        List<List<String>> rows = new ArrayList<>();
        NodeList rowNodes = db.parse(new ByteArrayInputStream(xml)).getElementsByTagNameNS("*", "row");
        int nextRow = 1;
        for (int i = 0; i < rowNodes.getLength(); i++) {
            Element row = (Element) rowNodes.item(i);
            int r = parseIntOr(row.getAttribute("r"), nextRow);
            while (rows.size() < r - 1) rows.add(new ArrayList<>()); // baris kosong yang dilewati
            List<String> cells = new ArrayList<>();
            int nextCol = 0;
            for (Node n = row.getFirstChild(); n != null; n = n.getNextSibling()) {
                if (!(n instanceof Element) || !"c".equals(n.getLocalName())) continue;
                Element c = (Element) n;
                int col = colIndex(c.getAttribute("r"), nextCol);
                while (cells.size() < col) cells.add("");
                cells.add(cellValue(c, shared));
                nextCol = col + 1;
            }
            rows.add(cells);
            nextRow = r + 1;
        }
        return rows;
    }

    private static String cellValue(Element c, List<String> shared) {
        String type = c.getAttribute("t");
        if ("inlineStr".equals(type)) {
            NodeList is = c.getElementsByTagNameNS("*", "is");
            return is.getLength() > 0 ? textOf((Element) is.item(0)) : "";
        }
        String v = "";
        for (Node n = c.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element && "v".equals(n.getLocalName())) {
                v = n.getTextContent();
                break;
            }
        }
        if (v.isEmpty() && c.getElementsByTagNameNS("*", "f").getLength() > 0) {
            return "(rumus belum dihitung — buka & simpan ulang di Excel)";
        }
        if ("s".equals(type)) {
            int idx = parseIntOr(v.trim(), -1);
            return idx >= 0 && idx < shared.size() ? shared.get(idx) : "";
        }
        if ("b".equals(type)) return "1".equals(v.trim()) ? "TRUE" : "FALSE";
        return v;
    }

    /** "C12" → 2. Jika referensi kosong, pakai kolom berikutnya. */
    static int colIndex(String ref, int fallback) {
        if (ref == null || ref.isEmpty()) return fallback;
        int col = 0;
        int i = 0;
        while (i < ref.length() && Character.isLetter(ref.charAt(i))) {
            col = col * 26 + (Character.toUpperCase(ref.charAt(i)) - 'A' + 1);
            i++;
        }
        return i == 0 ? fallback : col - 1;
    }

    private static int parseIntOr(String s, int fallback) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    // ================================================================== CSV

    static List<List<String>> readCsv(String text) {
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        String firstLine = text.split("\r?\n", 2)[0];
        char sep = count(firstLine, ';') > count(firstLine, ',') ? ';'
                : count(firstLine, '\t') > count(firstLine, ',') ? '\t' : ',';

        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (quoted) {
                if (ch == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    cell.append(ch);
                }
            } else if (ch == '"') {
                quoted = true;
            } else if (ch == sep) {
                row.add(cell.toString());
                cell.setLength(0);
            } else if (ch == '\n' || ch == '\r') {
                if (ch == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                row.add(cell.toString());
                cell.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
            } else {
                cell.append(ch);
            }
        }
        if (cell.length() > 0 || !row.isEmpty()) {
            row.add(cell.toString());
            rows.add(row);
        }
        return rows;
    }

    private static int count(String s, char c) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == c) n++;
        return n;
    }

    static String norm(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }
}
