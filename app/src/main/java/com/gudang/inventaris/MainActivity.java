package com.gudang.inventaris;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.database.Cursor;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {

    private static final int REQ_EXPORT = 1001;
    private static final int REQ_EVENT = 1002;
    private static final int REQ_RESTOCK = 1003;
    private static final int REQ_IMPORT = 1004;
    private static final int REQ_TEMPLATE = 1005;
    private static final int TAB_STOCK = 0, TAB_EVENT = 1, TAB_LOG = 2;
    private static final int LOG_LIMIT = 500;
    private static final String XLSX_MIME =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private DbHelper db;
    private final List<Item> items = new ArrayList<>();
    private final List<EventRec> events = new ArrayList<>();
    private final List<LogEntry> logs = new ArrayList<>();
    private BaseAdapter stockAdapter, eventAdapter, logAdapter;

    private int tab = TAB_STOCK;
    private TextView[] tabViews;
    private TextView[] filterViews;
    /** Filter jenis di tab Stok: null = semua. */
    private String kindFilter = null;
    private static final String[] FILTER_KINDS = {null, Item.KIND_CONSUMABLE, Item.KIND_ASSET};
    private ListView listItems, listEvents, listLogs;
    private EditText editSearch;
    private TextView txtSummary, txtEmpty;
    private Button btnAdd, btnRestock;

    private final NumberFormat nf = Ui.num();
    private final SimpleDateFormat dateTimeFmt = Ui.date("dd MMM yyyy, HH:mm");
    private final SimpleDateFormat eventDateFmt = Ui.date("EEE, dd MMM yyyy");

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        Ui.edgeToEdge(this, findViewById(R.id.root), findViewById(R.id.header),
                findViewById(R.id.bottomBar));

        db = new DbHelper(this);
        editSearch = findViewById(R.id.editSearch);
        txtSummary = findViewById(R.id.txtSummary);
        txtEmpty = findViewById(R.id.txtEmpty);
        btnAdd = findViewById(R.id.btnAdd);
        btnRestock = findViewById(R.id.btnRestock);
        listItems = findViewById(R.id.listItems);
        listEvents = findViewById(R.id.listEvents);
        listLogs = findViewById(R.id.listLogs);

        stockAdapter = new StockAdapter();
        eventAdapter = new EventAdapter();
        logAdapter = new LogAdapter();
        listItems.setAdapter(stockAdapter);
        listEvents.setAdapter(eventAdapter);
        listLogs.setAdapter(logAdapter);

        listItems.setOnItemClickListener((p, v, pos, id) -> showItemDialog(items.get(pos)));
        listItems.setOnItemLongClickListener((p, v, pos, id) -> {
            confirmDelete(items.get(pos));
            return true;
        });
        listEvents.setOnItemClickListener((p, v, pos, id) -> showEventDetail(events.get(pos)));
        listEvents.setOnItemLongClickListener((p, v, pos, id) -> {
            confirmDeleteEvent(events.get(pos));
            return true;
        });

        tabViews = new TextView[]{findViewById(R.id.tabStock), findViewById(R.id.tabEvent),
                findViewById(R.id.tabLog)};
        for (int i = 0; i < tabViews.length; i++) {
            final int t = i;
            tabViews[i].setOnClickListener(v -> setTab(t));
        }

        filterViews = new TextView[]{findViewById(R.id.filterAll),
                findViewById(R.id.filterConsumable), findViewById(R.id.filterAsset)};
        for (int i = 0; i < filterViews.length; i++) {
            final String k = FILTER_KINDS[i];
            filterViews[i].setOnClickListener(v -> {
                kindFilter = k;
                updateFilterViews();
                refresh();
            });
        }
        updateFilterViews();

        btnAdd.setOnClickListener(v -> {
            if (tab == TAB_EVENT) openNewEvent();
            else showItemDialog(null);
        });
        btnRestock.setOnClickListener(v -> openRestock());
        findViewById(R.id.btnMenu).setOnClickListener(this::showMenu);
        findViewById(R.id.btnExport).setOnClickListener(v -> startExport());
        editSearch.addTextChangedListener(new EventActivity.SimpleWatcher(this::refresh));

        if (savedInstanceState != null) {
            tab = savedInstanceState.getInt("tab", TAB_STOCK);
            kindFilter = FILTER_KINDS[Math.max(0, Math.min(2, savedInstanceState.getInt("filter", 0)))];
            updateFilterViews();
        }
        setTab(tab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
        out.putInt("filter", Item.KIND_CONSUMABLE.equals(kindFilter) ? 1
                : Item.KIND_ASSET.equals(kindFilter) ? 2 : 0);
    }

    @Override
    protected void onDestroy() {
        db.close();
        super.onDestroy();
    }

    // ------------------------------------------------------------------- tab

    private void setTab(int t) {
        tab = t;
        for (int i = 0; i < tabViews.length; i++) {
            boolean sel = i == t;
            tabViews[i].setBackgroundResource(sel ? R.drawable.bg_tab_selected : 0);
            tabViews[i].setTextColor(getColor(sel ? R.color.primary : R.color.header_muted));
        }
        listItems.setVisibility(t == TAB_STOCK ? View.VISIBLE : View.GONE);
        listEvents.setVisibility(t == TAB_EVENT ? View.VISIBLE : View.GONE);
        listLogs.setVisibility(t == TAB_LOG ? View.VISIBLE : View.GONE);
        editSearch.setVisibility(t == TAB_STOCK ? View.VISIBLE : View.GONE);
        findViewById(R.id.filterBar).setVisibility(t == TAB_STOCK ? View.VISIBLE : View.GONE);

        btnRestock.setVisibility(t == TAB_STOCK ? View.VISIBLE : View.GONE);
        if (t == TAB_LOG) {
            btnAdd.setVisibility(View.GONE);
        } else {
            btnAdd.setVisibility(View.VISIBLE);
            btnAdd.setText(t == TAB_EVENT ? "+ Event Baru" : "+ Barang");
        }
        refresh();
    }

    private void updateFilterViews() {
        for (int i = 0; i < filterViews.length; i++) {
            boolean sel = FILTER_KINDS[i] == null ? kindFilter == null : FILTER_KINDS[i].equals(kindFilter);
            filterViews[i].setBackgroundResource(sel ? R.drawable.bg_filter_selected : R.drawable.bg_filter);
            filterViews[i].setTextColor(getColor(sel ? R.color.primary : R.color.header_muted));
        }
    }

    private void refresh() {
        String q = editSearch.getText().toString();
        items.clear();
        items.addAll(db.getAll(q, kindFilter));
        events.clear();
        events.addAll(db.getEvents());
        logs.clear();
        logs.addAll(db.getLogs(LOG_LIMIT));
        stockAdapter.notifyDataSetChanged();
        eventAdapter.notifyDataSetChanged();
        logAdapter.notifyDataSetChanged();

        String empty = null;
        if (tab == TAB_STOCK) {
            long[] s = db.summary();
            txtSummary.setText(nf.format(s[0]) + " jenis barang  •  " + nf.format(s[1]) + " tersedia"
                    + (s[2] > 0 ? "  •  " + nf.format(s[2]) + " rusak" : ""));
            if (items.isEmpty()) {
                String kindName = kindFilter == null ? "" : " jenis \"" + Item.kindLabel(kindFilter) + "\"";
                empty = s[0] == 0
                        ? "Belum ada barang.\nKetuk \"+ Barang\" untuk menambah satu per satu, "
                        + "\"Restock\" untuk banyak barang sekaligus, atau impor dari Excel lewat menu ⋮ di atas."
                        : q.trim().isEmpty()
                        ? "Belum ada barang" + kindName + "."
                        : "Tidak ada barang" + kindName + " yang cocok dengan \"" + q.trim() + "\".";
            }
        } else if (tab == TAB_EVENT) {
            long[] s = db.eventSummary();
            txtSummary.setText(nf.format(s[0]) + " event  •  " + nf.format(s[1])
                    + " unit belum kembali / terpakai");
            if (events.isEmpty()) {
                empty = "Belum ada event.\nKetuk \"+ Event Baru\" untuk mencatat barang yang dibawa "
                        + "ke sebuah acara. Stok gudang akan berkurang otomatis.";
            }
        } else {
            long n = db.logCount();
            txtSummary.setText(nf.format(n) + " catatan pergerakan stok"
                    + (n > LOG_LIMIT ? "  •  " + LOG_LIMIT + " terbaru ditampilkan" : ""));
            if (logs.isEmpty()) {
                empty = "Belum ada riwayat.\nSetiap barang masuk, keluar, atau diambil untuk event "
                        + "akan tercatat di sini.";
            }
        }
        txtEmpty.setVisibility(empty == null ? View.GONE : View.VISIBLE);
        if (empty != null) txtEmpty.setText(empty);
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    // ============================================================ BARANG

    private void showItemDialog(final Item existing) {
        final ItemForm f = new ItemForm(this, true);
        if (existing != null) {
            f.fill(existing);
        } else if (kindFilter != null) {
            f.setKind(kindFilter);
        }

        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(existing == null ? "Tambah Barang" : "Edit Barang")
                .setView(f.root)
                .setPositiveButton("Simpan", null)
                .setNegativeButton("Batal", null);
        if (existing != null) b.setNeutralButton("Hapus", null);
        final AlertDialog dialog = b.create();

        dialog.setOnShowListener(di -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String name = f.name.getText().toString().trim();
                if (name.isEmpty()) {
                    f.name.setError("Nama barang wajib diisi");
                    f.name.requestFocus();
                    return;
                }
                long qty = ItemForm.parse(f.qty);
                if (qty < 0) {
                    f.qty.setError("Jumlah tidak valid");
                    f.qty.requestFocus();
                    return;
                }
                String kind = f.kind();
                long damaged = 0;
                if (Item.KIND_ASSET.equals(kind)) {
                    damaged = ItemForm.parse(f.damaged);
                    if (damaged < 0) {
                        f.damaged.setError("Jumlah tidak valid");
                        f.damaged.requestFocus();
                        return;
                    }
                }
                String unit = f.unitOrDefault();

                Item same = db.findByName(name);
                if (existing == null) {
                    if (same != null) {
                        dialog.dismiss();
                        confirmMerge(same, qty);
                        return;
                    }
                    db.insert(name, qty, unit, kind, damaged);
                    toast("\"" + name + "\" ditambahkan");
                } else {
                    if (same != null && same.id != existing.id) {
                        f.name.setError("Nama ini sudah dipakai barang lain");
                        f.name.requestFocus();
                        return;
                    }
                    db.update(existing.id, name, qty, unit, kind, damaged);
                    toast("Perubahan disimpan");
                }
                dialog.dismiss();
                refresh();
            });
            if (existing != null) {
                Button del = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
                del.setTextColor(getColor(R.color.danger));
                del.setOnClickListener(v -> {
                    dialog.dismiss();
                    confirmDelete(existing);
                });
            }
        });
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        dialog.show();
        (existing == null ? f.name : f.qty).requestFocus();
    }

    private void confirmMerge(final Item same, final long addQty) {
        new AlertDialog.Builder(this)
                .setTitle("Barang sudah ada")
                .setMessage("\"" + same.name + "\" sudah tercatat dengan stok "
                        + nf.format(same.qty) + " " + same.unit + ".\n\n"
                        + "Tambahkan " + nf.format(addQty) + (same.isAsset() ? " (kondisi baik)" : "")
                        + " ke stok tersebut?")
                .setPositiveButton("Tambahkan", (d, w) -> {
                    db.addQty(same.id, addQty, "Stok masuk (tambah ke barang yang ada)");
                    toast("Stok \"" + same.name + "\" sekarang " + nf.format(same.qty + addQty));
                    refresh();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void confirmDelete(final Item item) {
        new AlertDialog.Builder(this)
                .setTitle("Hapus barang?")
                .setMessage("\"" + item.name + "\" akan dihapus dari daftar stok. "
                        + "Riwayat dan data event yang memakai barang ini tetap tersimpan.")
                .setPositiveButton("Hapus", (d, w) -> {
                    db.delete(item.id);
                    toast("\"" + item.name + "\" dihapus");
                    refresh();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    // =========================================================== RESTOCK

    @SuppressWarnings("deprecation")
    private void openRestock() {
        startActivityForResult(new Intent(this, RestockActivity.class), REQ_RESTOCK);
    }

    // ============================================================= EVENT

    @SuppressWarnings("deprecation")
    private void openNewEvent() {
        if (db.summary()[0] == 0) {
            new AlertDialog.Builder(this)
                    .setTitle("Gudang masih kosong")
                    .setMessage("Tambahkan barang di tab Stok terlebih dahulu, lalu buat event "
                            + "untuk mengambil barang dari gudang.")
                    .setPositiveButton("Ke tab Stok", (d, w) -> setTab(TAB_STOCK))
                    .setNegativeButton("Tutup", null)
                    .show();
            return;
        }
        startActivityForResult(new Intent(this, EventActivity.class), REQ_EVENT);
    }

    private String eventStatus(EventRec e) {
        if (e.totalTaken > 0 && e.outstanding() == 0) return "Semua sudah kembali";
        if (e.totalReturned > 0) return "Kembali sebagian (" + nf.format(e.totalReturned) + ")";
        return "Keluar dari gudang";
    }

    private void showEventDetail(final EventRec e) {
        final List<EventLine> lines = db.getEventLines(e.id);
        StringBuilder m = new StringBuilder();
        m.append("Tanggal: ").append(eventDateFmt.format(new Date(e.date))).append('\n');
        if (e.note != null && !e.note.isEmpty()) m.append("Catatan: ").append(e.note).append('\n');
        m.append("\nBarang yang diambil dari gudang:\n");
        for (EventLine l : lines) {
            m.append("• ").append(l.itemName).append(" [").append(Item.kindLabel(l.kind).toLowerCase())
                    .append("]: ").append(nf.format(l.qty)).append(' ').append(l.unit);
            if (l.returned > 0) {
                m.append("\n   kembali ").append(nf.format(l.returnedGood())).append(" baik");
                if (l.returnedDamaged > 0) m.append(", ").append(nf.format(l.returnedDamaged)).append(" rusak");
            }
            if (l.outstanding() > 0) {
                m.append(l.returned > 0 ? "; " : "\n   ")
                        .append(l.isAsset() ? "belum kembali " : "terpakai ")
                        .append(nf.format(l.outstanding()));
            }
            m.append('\n');
        }
        m.append("\nTotal keluar: ").append(nf.format(e.totalTaken))
                .append("\nSudah kembali: ").append(nf.format(e.totalReturned))
                .append(e.totalReturnedDamaged > 0 ? " (" + nf.format(e.totalReturnedDamaged) + " rusak)" : "")
                .append("\nTerpakai / belum kembali: ").append(nf.format(e.outstanding()));

        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(e.name)
                .setMessage(m.toString())
                .setNegativeButton("Tutup", null)
                .setNeutralButton("Hapus", (d, w) -> confirmDeleteEvent(e));
        if (e.outstanding() > 0) {
            b.setPositiveButton("Kembalikan Barang", (d, w) -> showReturnDialog(e, lines));
        }
        b.show();
    }

    /** Mencatat barang yang kembali dari event: stok gudang bertambah otomatis. */
    private void showReturnDialog(final EventRec e, List<EventLine> lines) {
        int pad = Ui.dp(this, 24);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, Ui.dp(this, 8), pad, 0);

        TextView hint = new TextView(this);
        hint.setText("Barang dipakai ulang: catat yang kembali dalam kondisi baik dan rusak. "
                + "Barang sekali pakai: isi sisa yang kembali (biasanya 0). "
                + "Sisanya dianggap terpakai / belum kembali.");
        hint.setTextColor(getColor(R.color.text_muted));
        hint.setTextSize(13);
        hint.setPadding(0, 0, 0, Ui.dp(this, 4));
        box.addView(hint);

        final Map<EventLine, EditText[]> inputs = new LinkedHashMap<>();
        for (EventLine l : lines) {
            if (l.outstanding() <= 0) continue;
            View row = getLayoutInflater().inflate(R.layout.row_return, box, false);
            ((TextView) row.findViewById(R.id.txtRetName)).setText(l.itemName);
            ((TextView) row.findViewById(R.id.txtRetInfo)).setText(Item.kindLabel(l.kind)
                    + "  •  keluar " + nf.format(l.qty)
                    + (l.returned > 0 ? ", sudah kembali " + nf.format(l.returned) : "")
                    + "  •  maks " + nf.format(l.outstanding()) + " " + l.unit);
            EditText good = row.findViewById(R.id.editRetQty);
            EditText bad = row.findViewById(R.id.editRetDamaged);
            if (l.isAsset()) {
                good.setText(String.valueOf(l.outstanding()));
            } else {
                ((TextView) row.findViewById(R.id.lblRetGood)).setText("Sisa yang kembali");
                row.findViewById(R.id.boxRetDamaged).setVisibility(View.GONE);
            }
            box.addView(row);
            inputs.put(l, new EditText[]{good, bad});
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Kembalikan ke gudang")
                .setView(scroll)
                .setPositiveButton("Simpan", null)
                .setNegativeButton("Batal", null)
                .create();
        dialog.setOnShowListener(di -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            Map<Long, long[]> back = new LinkedHashMap<>();
            long damagedTotal = 0;
            for (Map.Entry<EventLine, EditText[]> en : inputs.entrySet()) {
                EventLine l = en.getKey();
                EditText goodIn = en.getValue()[0];
                EditText badIn = en.getValue()[1];
                long g = ItemForm.parse(goodIn);
                long b = l.isAsset() ? ItemForm.parse(badIn) : 0;
                if (g < 0) {
                    goodIn.setError("Tidak valid");
                    goodIn.requestFocus();
                    return;
                }
                if (b < 0) {
                    badIn.setError("Tidak valid");
                    badIn.requestFocus();
                    return;
                }
                if (g + b > l.outstanding()) {
                    (b > 0 ? badIn : goodIn).setError("Total maksimal " + nf.format(l.outstanding()));
                    (b > 0 ? badIn : goodIn).requestFocus();
                    return;
                }
                if (g + b > 0) back.put(l.id, new long[]{g, b});
                damagedTotal += b;
            }
            if (back.isEmpty()) {
                toast("Tidak ada jumlah yang dikembalikan");
                return;
            }
            long total = db.returnItems(e.id, back);
            dialog.dismiss();
            toast(nf.format(total) + " unit dikembalikan ke gudang"
                    + (damagedTotal > 0 ? " (" + nf.format(damagedTotal) + " rusak)" : ""));
            refresh();
        }));
        dialog.show();
    }

    private void confirmDeleteEvent(final EventRec e) {
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle("Hapus event?");
        if (e.outstanding() > 0) {
            b.setMessage("\"" + e.name + "\" masih punya " + nf.format(e.outstanding())
                            + " unit yang belum kembali ke gudang.\n\n"
                            + "Pilih \"Hapus & kembalikan\" jika event dibatalkan dan barang "
                            + "masuk lagi ke stok. Pilih \"Hapus saja\" jika barang memang sudah terpakai.")
                    .setPositiveButton("Hapus & kembalikan", (d, w) -> {
                        db.deleteEvent(e.id, true);
                        toast("Event dihapus, " + nf.format(e.outstanding()) + " unit kembali ke stok");
                        refresh();
                    })
                    .setNeutralButton("Hapus saja", (d, w) -> {
                        db.deleteEvent(e.id, false);
                        toast("Event dihapus");
                        refresh();
                    });
        } else {
            b.setMessage("\"" + e.name + "\" akan dihapus dari rekap event. "
                            + "Riwayat pergerakan stok tetap tersimpan.")
                    .setPositiveButton("Hapus", (d, w) -> {
                        db.deleteEvent(e.id, false);
                        toast("Event dihapus");
                        refresh();
                    });
        }
        b.setNegativeButton("Batal", null).show();
    }

    // ============================================================ MENU

    private void showMenu(View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(0, 1, 0, "Impor dari Excel / CSV");
        m.getMenu().add(0, 2, 1, "Unduh template impor");
        m.getMenu().add(0, 3, 2, "Ekspor ke Excel");
        m.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1: startImport(); return true;
                case 2: startTemplate(); return true;
                case 3: startExport(); return true;
                default: return false;
            }
        });
        m.show();
    }

    // ============================================================ IMPOR

    @SuppressWarnings("deprecation")
    private void startImport() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{XLSX_MIME, "application/vnd.ms-excel",
                "text/csv", "text/comma-separated-values", "text/plain", "application/octet-stream"});
        try {
            startActivityForResult(i, REQ_IMPORT);
        } catch (ActivityNotFoundException e) {
            toast("Tidak bisa membuka pemilih file di perangkat ini");
        }
    }

    private String displayName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                if (n != null && !n.isEmpty()) return n;
            }
        } catch (Exception ignored) {
            // nama file tidak wajib
        }
        return "file";
    }

    private void readImport(final Uri uri) {
        final String fileName = displayName(uri);
        toast("Membaca " + fileName + "…");
        new Thread(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException("file tidak dapat dibuka");
                XlsxReader.Table table = XlsxReader.read(in, "Stok");
                ImportParser.Result res = ImportParser.parse(table.rows);
                int existing = 0;
                for (ImportParser.Row r : res.rows) if (db.findByName(r.name) != null) existing++;
                final int ex = existing;
                runOnUiThread(() -> showImportPreview(fileName, table.sheetName, res, ex));
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    new AlertDialog.Builder(this)
                            .setTitle("Tidak bisa membaca file")
                            .setMessage(e.getMessage() == null ? "Terjadi kesalahan." : e.getMessage())
                            .setPositiveButton("OK", null)
                            .show();
                });
            }
        }).start();
    }

    private void showImportPreview(final String fileName, String sheet, final ImportParser.Result res,
                                   final int existing) {
        if (isFinishing()) return;
        if (res.error != null) {
            StringBuilder m = new StringBuilder(res.error);
            appendSkipped(m, res);
            new AlertDialog.Builder(this)
                    .setTitle("Tidak bisa mengimpor")
                    .setMessage(m.toString())
                    .setPositiveButton("Unduh template", (d, w) -> startTemplate())
                    .setNegativeButton("Tutup", null)
                    .show();
            return;
        }
        int fresh = res.rows.size() - existing;
        StringBuilder m = new StringBuilder();
        m.append("File: ").append(fileName);
        if (!"CSV".equals(sheet)) m.append("  (sheet \"").append(sheet).append("\")");
        m.append("\n\nDitemukan ").append(res.rows.size()).append(" barang:\n")
                .append("• ").append(existing).append(" sudah ada di gudang\n")
                .append("• ").append(fresh).append(" barang baru");
        if (res.mergedDuplicates > 0) {
            m.append("\n• ").append(res.mergedDuplicates).append(" baris bernama sama digabung");
        }
        appendSkipped(m, res);

        m.append("\n\nContoh isi:");
        int shown = 0;
        for (ImportParser.Row r : res.rows) {
            if (shown++ == 6) {
                m.append("\n…");
                break;
            }
            m.append("\n• ").append(r.name).append(": ").append(nf.format(r.qty));
            if (r.unit != null && !r.unit.isEmpty()) m.append(' ').append(r.unit);
            if (r.damaged > 0) m.append(", ").append(nf.format(r.damaged)).append(" rusak");
            if (r.kind != null) m.append("  (").append(Item.kindLabel(r.kind).toLowerCase()).append(')');
        }
        if (!res.hasKind) m.append("\n\nKolom Jenis tidak ada: barang baru dianggap Sekali pakai.");

        m.append("\n\nPilih cara impor:\n")
                .append("• TAMBAH KE STOK: jumlah di file ditambahkan ke stok sekarang (untuk barang masuk).\n")
                .append("• GANTI JUMLAH: stok disamakan dengan file (untuk stok opname / pindah data). ")
                .append("Barang yang tidak ada di file tidak diubah.");

        new AlertDialog.Builder(this)
                .setTitle("Impor " + res.rows.size() + " barang?")
                .setMessage(m.toString())
                .setPositiveButton("Tambah ke stok", (d, w) -> doImport(res, false, fileName))
                .setNeutralButton("Ganti jumlah", (d, w) -> {
                    if (existing == 0) {
                        doImport(res, true, fileName);
                        return;
                    }
                    new AlertDialog.Builder(this)
                            .setTitle("Ganti jumlah stok?")
                            .setMessage("Jumlah stok " + existing + " barang yang sudah ada akan diganti "
                                    + "sesuai file" + (res.hasDamaged ? " (termasuk jumlah rusak)" : "")
                                    + ". Perubahan tercatat di Riwayat.")
                            .setPositiveButton("Ganti", (d2, w2) -> doImport(res, true, fileName))
                            .setNegativeButton("Batal", null)
                            .show();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private static void appendSkipped(StringBuilder m, ImportParser.Result res) {
        if (res.skipped.isEmpty()) return;
        m.append("\n\n").append(res.skipped.size()).append(" baris dilewati:");
        for (int i = 0; i < res.skipped.size() && i < 5; i++) m.append("\n– ").append(res.skipped.get(i));
        if (res.skipped.size() > 5) m.append("\n– …");
    }

    private void doImport(final ImportParser.Result res, final boolean replace, final String fileName) {
        new Thread(() -> {
            final int[] r = db.importItems(res.rows, replace, res.hasDamaged, fileName);
            runOnUiThread(() -> {
                kindFilter = null;
                updateFilterViews();
                editSearch.setText("");
                setTab(TAB_STOCK);
                if (isFinishing()) return;
                new AlertDialog.Builder(this)
                        .setTitle("Impor selesai")
                        .setMessage("• " + r[0] + " barang baru ditambahkan\n"
                                + "• " + r[1] + " barang diperbarui\n"
                                + "• " + r[2] + " barang tidak berubah"
                                + (res.skipped.isEmpty() ? "" : "\n• " + res.skipped.size() + " baris dilewati")
                                + "\n\nSemua perubahan tercatat di tab Riwayat.")
                        .setPositiveButton("OK", null)
                        .show();
            });
        }).start();
    }

    @SuppressWarnings("deprecation")
    private void startTemplate() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(XLSX_MIME);
        i.putExtra(Intent.EXTRA_TITLE, "Template_Impor_Gudang_PPMB.xlsx");
        try {
            startActivityForResult(i, REQ_TEMPLATE);
        } catch (ActivityNotFoundException e) {
            toast("Tidak bisa membuka pemilih lokasi file di perangkat ini");
        }
    }

    private void writeTemplate(final Uri uri) {
        new Thread(() -> {
            try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                if (os == null) throw new IOException("lokasi file tidak dapat ditulis");
                XlsxWriter.writeTemplate(os);
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    new AlertDialog.Builder(this)
                            .setTitle("Template tersimpan")
                            .setMessage("Isi template di Excel / Google Sheets / WPS, simpan sebagai .xlsx, "
                                    + "lalu impor lewat menu ⋮ → Impor dari Excel / CSV.\n\n"
                                    + "File hasil \"Ekspor ke Excel\" juga bisa langsung diimpor kembali.")
                            .setPositiveButton("Buka", (d, w) -> openFile(uri))
                            .setNegativeButton("Tutup", null)
                            .show();
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("Gagal menyimpan template: " + e.getMessage()));
            }
        }).start();
    }

    private void openFile(Uri uri) {
        Intent v = new Intent(Intent.ACTION_VIEW);
        v.setDataAndType(uri, XLSX_MIME);
        v.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(v);
        } catch (ActivityNotFoundException e) {
            toast("Tidak ada aplikasi untuk membuka file Excel. Pasang Excel, Google Sheets, atau WPS Office.");
        }
    }

    // ======================================================= EKSPOR EXCEL

    @SuppressWarnings("deprecation")
    private void startExport() {
        if (db.summary()[0] == 0 && db.eventSummary()[0] == 0 && db.logCount() == 0) {
            toast("Belum ada data untuk diekspor");
            return;
        }
        String fileName = "Gudang_PPMB_"
                + new SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(new Date()) + ".xlsx";
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(XLSX_MIME);
        i.putExtra(Intent.EXTRA_TITLE, fileName);
        try {
            startActivityForResult(i, REQ_EXPORT);
        } catch (ActivityNotFoundException e) {
            toast("Tidak bisa membuka pemilih lokasi file di perangkat ini");
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_EXPORT && resultCode == RESULT_OK
                && data != null && data.getData() != null) {
            exportTo(data.getData());
        } else if (requestCode == REQ_EVENT && resultCode == RESULT_OK) {
            setTab(TAB_EVENT);
        } else if (requestCode == REQ_IMPORT && resultCode == RESULT_OK
                && data != null && data.getData() != null) {
            readImport(data.getData());
        } else if (requestCode == REQ_TEMPLATE && resultCode == RESULT_OK
                && data != null && data.getData() != null) {
            writeTemplate(data.getData());
        } else if (requestCode == REQ_RESTOCK && resultCode == RESULT_OK) {
            editSearch.setText("");
            setTab(TAB_STOCK);
        }
    }

    private void exportTo(final Uri uri) {
        final List<Item> allItems = db.getAll(null);
        final List<RestockLine> allRestock = db.getRestockLines();
        final List<EventRec> allEvents = db.getEvents();
        final List<EventLine> allLines = db.getEventLines(-1);
        final List<LogEntry> allLogs = db.getLogs(0);
        new Thread(() -> {
            try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                if (os == null) throw new IOException("lokasi file tidak dapat ditulis");
                XlsxWriter.writeReport(os, allItems, allRestock, allEvents, allLines, allLogs, new Date());
                runOnUiThread(() -> showExportDone(uri, allItems.size(), allEvents.size(), allLogs.size()));
            } catch (Exception e) {
                runOnUiThread(() -> toast("Gagal mengekspor: " + e.getMessage()));
            }
        }).start();
    }

    private void showExportDone(final Uri uri, int nItems, int nEvents, int nLogs) {
        if (isFinishing()) return;
        new AlertDialog.Builder(this)
                .setTitle("Ekspor berhasil")
                .setMessage("File Excel berisi 5 sheet:\n"
                        + "• Stok: " + nItems + " barang\n"
                        + "• Restock: barang masuk\n"
                        + "• Rekap Event: " + nEvents + " event\n"
                        + "• Detail Event: barang per event\n"
                        + "• Riwayat Stok: " + nLogs + " catatan")
                .setPositiveButton("Buka", (d, w) -> {
                    Intent v = new Intent(Intent.ACTION_VIEW);
                    v.setDataAndType(uri, XLSX_MIME);
                    v.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    try {
                        startActivity(v);
                    } catch (ActivityNotFoundException e) {
                        toast("Tidak ada aplikasi untuk membuka file Excel. Pasang Excel, Google Sheets, atau WPS Office.");
                    }
                })
                .setNeutralButton("Bagikan", (d, w) -> {
                    Intent s = new Intent(Intent.ACTION_SEND);
                    s.setType(XLSX_MIME);
                    s.putExtra(Intent.EXTRA_STREAM, uri);
                    s.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    try {
                        startActivity(Intent.createChooser(s, "Bagikan file Excel"));
                    } catch (ActivityNotFoundException e) {
                        toast("Tidak ada aplikasi untuk berbagi file");
                    }
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    // ========================================================== ADAPTER

    private GradientDrawable chip(int colorRes) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(getColor(colorRes));
        d.setCornerRadius(Ui.dp(this, 20));
        return d;
    }

    private class StockAdapter extends BaseAdapter {
        @Override public int getCount() { return items.size(); }
        @Override public Item getItem(int position) { return items.get(position); }
        @Override public long getItemId(int position) { return items.get(position).id; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView != null ? convertView
                    : getLayoutInflater().inflate(R.layout.item_row, parent, false);
            final Item it = items.get(position);
            ((TextView) row.findViewById(R.id.txtName)).setText(it.name);
            ((TextView) row.findViewById(R.id.txtInfo)).setText(
                    (it.isAsset() ? "total " + nf.format(it.total()) + " " + it.unit : it.unit)
                            + "  •  diubah " + dateTimeFmt.format(new Date(it.updatedAt)));
            TextView kind = row.findViewById(R.id.txtKind);
            kind.setText(Item.kindLabel(it.kind).toUpperCase(Ui.ID));
            kind.setTextColor(getColor(it.isAsset() ? R.color.asset : R.color.primary));
            kind.setBackground(chip(it.isAsset() ? R.color.asset_bg : R.color.chip));
            TextView dmg = row.findViewById(R.id.txtDamaged);
            if (it.damaged > 0) {
                dmg.setText(nf.format(it.damaged) + " RUSAK");
                dmg.setBackground(chip(R.color.danger_bg));
                dmg.setVisibility(View.VISIBLE);
            } else {
                dmg.setVisibility(View.GONE);
            }
            TextView qty = row.findViewById(R.id.txtQty);
            qty.setText(nf.format(it.qty));
            qty.setTextColor(getColor(it.qty == 0 ? R.color.danger : R.color.text));
            ((TextView) row.findViewById(R.id.txtQtyLabel)).setText(it.isAsset() ? "baik" : it.unit);

            Button minus = row.findViewById(R.id.btnMinus);
            minus.setEnabled(it.qty > 0);
            minus.setAlpha(it.qty > 0 ? 1f : 0.35f);
            minus.setOnClickListener(v -> {
                db.addQty(it.id, -1, "Penyesuaian cepat (−1)");
                refresh();
            });
            row.findViewById(R.id.btnPlus).setOnClickListener(v -> {
                db.addQty(it.id, 1, "Penyesuaian cepat (+1)");
                refresh();
            });
            return row;
        }
    }

    private class EventAdapter extends BaseAdapter {
        @Override public int getCount() { return events.size(); }
        @Override public EventRec getItem(int position) { return events.get(position); }
        @Override public long getItemId(int position) { return events.get(position).id; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView != null ? convertView
                    : getLayoutInflater().inflate(R.layout.item_event, parent, false);
            EventRec e = events.get(position);
            ((TextView) row.findViewById(R.id.txtEventName)).setText(e.name);
            ((TextView) row.findViewById(R.id.txtEventInfo)).setText(
                    eventDateFmt.format(new Date(e.date)) + "  •  " + e.lineCount + " jenis barang");
            ((TextView) row.findViewById(R.id.txtEventTotal)).setText(nf.format(e.totalTaken));

            TextView st = row.findViewById(R.id.txtEventStatus);
            st.setText(eventStatus(e));
            int fg, bg;
            if (e.totalTaken > 0 && e.outstanding() == 0) {
                fg = R.color.success;
                bg = R.color.ok_bg;
            } else if (e.totalReturned > 0) {
                fg = R.color.warn;
                bg = R.color.warn_bg;
            } else {
                fg = R.color.primary;
                bg = R.color.chip;
            }
            st.setBackground(chip(bg));
            st.setTextColor(getColor(fg));
            return row;
        }
    }

    private class LogAdapter extends BaseAdapter {
        @Override public int getCount() { return logs.size(); }
        @Override public LogEntry getItem(int position) { return logs.get(position); }
        @Override public long getItemId(int position) { return logs.get(position).id; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView != null ? convertView
                    : getLayoutInflater().inflate(R.layout.item_log, parent, false);
            LogEntry g = logs.get(position);
            ((TextView) row.findViewById(R.id.txtLogItem)).setText(g.itemName);
            ((TextView) row.findViewById(R.id.txtLogNote)).setText(g.note);
            ((TextView) row.findViewById(R.id.txtLogTime)).setText(dateTimeFmt.format(new Date(g.time)));
            TextView d = row.findViewById(R.id.txtLogDelta);
            if (g.delta > 0) {
                d.setText("+" + nf.format(g.delta));
                d.setTextColor(getColor(R.color.success));
            } else if (g.delta < 0) {
                d.setText("−" + nf.format(-g.delta));
                d.setTextColor(getColor(R.color.danger));
            } else {
                d.setText("0");
                d.setTextColor(getColor(R.color.text_muted));
            }
            ((TextView) row.findViewById(R.id.txtLogAfter)).setText("stok: " + nf.format(g.stockAfter));
            return row;
        }
    }
}
