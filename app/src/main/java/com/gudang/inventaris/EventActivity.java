package com.gudang.inventaris;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.NumberFormat;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Membuat event baru: pilih barang + jumlah, lalu stok gudang otomatis dikurangi.
 */
public class EventActivity extends Activity {

    private DbHelper db;
    private final Map<Long, Item> itemById = new LinkedHashMap<>();
    private final Map<Long, EditText> inputs = new LinkedHashMap<>();
    private final Map<Long, View> rows = new LinkedHashMap<>();
    private final NumberFormat nf = Ui.num();

    private EditText editName, editNote, editSearch;
    private TextView txtDate, txtSummary, txtEmpty;
    private Button btnSave;
    private long eventDate;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_event);
        Ui.edgeToEdge(this, findViewById(R.id.root), findViewById(R.id.header),
                findViewById(R.id.bottomBar));

        db = new DbHelper(this);
        editName = findViewById(R.id.editEventName);
        editNote = findViewById(R.id.editEventNote);
        editSearch = findViewById(R.id.editPickSearch);
        txtDate = findViewById(R.id.txtEventDate);
        txtSummary = findViewById(R.id.txtPickSummary);
        txtEmpty = findViewById(R.id.txtPickEmpty);
        btnSave = findViewById(R.id.btnSaveEvent);

        eventDate = Ui.startOfDay(Calendar.getInstance());
        if (savedInstanceState != null) eventDate = savedInstanceState.getLong("date", eventDate);
        showDate();
        txtDate.setOnClickListener(v -> pickDate());

        buildRows();
        editSearch.addTextChangedListener(new SimpleWatcher(this::applyFilter));

        findViewById(R.id.btnCancel).setOnClickListener(v -> cancel());
        btnSave.setOnClickListener(v -> save());
        updateSummary();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putLong("date", eventDate);
    }

    @Override
    protected void onDestroy() {
        db.close();
        super.onDestroy();
    }

    // -------------------------------------------------------------- tanggal

    private void showDate() {
        txtDate.setText(Ui.date("EEEE, dd MMMM yyyy").format(eventDate));
    }

    private void pickDate() {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(eventDate);
        new DatePickerDialog(this, (view, y, m, d) -> {
            Calendar sel = Calendar.getInstance();
            sel.set(y, m, d);
            eventDate = Ui.startOfDay(sel);
            showDate();
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    }

    // -------------------------------------------------------- daftar barang

    private void buildRows() {
        List<Item> items = db.getAll(null);
        LinearLayout container = findViewById(R.id.pickContainer);
        LayoutInflater inf = getLayoutInflater();
        int divider = getColor(R.color.divider);

        for (Item it : items) {
            if (!rows.isEmpty()) {
                View line = new View(this);
                line.setBackgroundColor(divider);
                line.setTag("divider");
                container.addView(line, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, 1));
            }
            View row = inf.inflate(R.layout.item_pick, container, false);
            ((TextView) row.findViewById(R.id.txtPickName)).setText(it.name);
            TextView stock = row.findViewById(R.id.txtPickStock);
            EditText qty = row.findViewById(R.id.editPickQty);
            if (it.qty <= 0) {
                stock.setText(it.isAsset() && it.damaged > 0
                        ? "Tidak ada yang baik (" + nf.format(it.damaged) + " rusak)" : "Stok habis");
                stock.setTextColor(getColor(R.color.danger));
                qty.setEnabled(false);
                qty.setHint("–");
                row.setAlpha(0.55f);
            } else {
                stock.setText(Item.kindLabel(it.kind) + "  •  "
                        + (it.isAsset() ? "baik tersedia: " : "stok: ") + nf.format(it.qty) + " " + it.unit
                        + (it.damaged > 0 ? " (" + nf.format(it.damaged) + " rusak)" : ""));
            }
            qty.addTextChangedListener(new SimpleWatcher(this::updateSummary));
            container.addView(row);
            itemById.put(it.id, it);
            inputs.put(it.id, qty);
            rows.put(it.id, row);
        }

        if (items.isEmpty()) {
            txtEmpty.setText("Gudang masih kosong.\nTambahkan barang di tab Stok terlebih dahulu.");
            txtEmpty.setVisibility(View.VISIBLE);
            editSearch.setVisibility(View.GONE);
            btnSave.setEnabled(false);
            btnSave.setAlpha(0.5f);
        }
    }

    private void applyFilter() {
        if (itemById.isEmpty()) return;
        String q = editSearch.getText().toString().trim().toLowerCase(Ui.ID);
        int shown = 0;
        for (Map.Entry<Long, View> e : rows.entrySet()) {
            boolean match = q.isEmpty()
                    || itemById.get(e.getKey()).name.toLowerCase(Ui.ID).contains(q);
            e.getValue().setVisibility(match ? View.VISIBLE : View.GONE);
            if (match) shown++;
        }
        // Garis pemisah hanya saat tidak memfilter, agar tidak ada garis ganda.
        LinearLayout container = findViewById(R.id.pickContainer);
        for (int i = 0; i < container.getChildCount(); i++) {
            View v = container.getChildAt(i);
            if ("divider".equals(v.getTag())) v.setVisibility(q.isEmpty() ? View.VISIBLE : View.GONE);
        }
        if (shown == 0) {
            txtEmpty.setText("Tidak ada barang yang cocok dengan \"" + q + "\".");
            txtEmpty.setVisibility(View.VISIBLE);
        } else {
            txtEmpty.setVisibility(View.GONE);
        }
    }

    /** Membaca jumlah yang diisi. Mengabaikan isian kosong/tidak valid. */
    private Map<Long, Long> readQuantities() {
        Map<Long, Long> take = new LinkedHashMap<>();
        for (Map.Entry<Long, EditText> e : inputs.entrySet()) {
            String s = e.getValue().getText().toString().trim();
            if (s.isEmpty()) continue;
            try {
                long v = Long.parseLong(s);
                if (v > 0) take.put(e.getKey(), v);
            } catch (NumberFormatException ignored) {
                // abaikan
            }
        }
        return take;
    }

    private void updateSummary() {
        Map<Long, Long> take = readQuantities();
        long total = 0;
        boolean over = false;
        for (Map.Entry<Long, Long> e : take.entrySet()) {
            total += e.getValue();
            if (e.getValue() > itemById.get(e.getKey()).qty) over = true;
        }
        if (over) {
            txtSummary.setText("Ada jumlah yang melebihi stok gudang");
            txtSummary.setTextColor(getColor(R.color.danger));
        } else if (take.isEmpty()) {
            txtSummary.setText("Belum ada barang dipilih");
            txtSummary.setTextColor(getColor(R.color.text_muted));
        } else {
            txtSummary.setText(take.size() + " jenis barang  •  " + nf.format(total)
                    + " unit akan diambil dari gudang");
            txtSummary.setTextColor(getColor(R.color.primary));
        }
    }

    // ---------------------------------------------------------------- simpan

    private void save() {
        String name = editName.getText().toString().trim();
        if (name.isEmpty()) {
            editName.setError("Nama event wajib diisi");
            editName.requestFocus();
            return;
        }
        Map<Long, Long> take = readQuantities();
        for (Map.Entry<Long, Long> e : take.entrySet()) {
            Item it = itemById.get(e.getKey());
            if (e.getValue() > it.qty) {
                EditText in = inputs.get(e.getKey());
                editSearch.setText("");
                in.setError("Maksimal " + nf.format(it.qty));
                in.requestFocus();
                return;
            }
        }
        if (take.isEmpty()) {
            Toast.makeText(this, "Isi jumlah minimal pada satu barang", Toast.LENGTH_SHORT).show();
            return;
        }

        StringBuilder msg = new StringBuilder("Barang berikut akan diambil dari gudang:\n\n");
        long total = 0;
        for (Map.Entry<Long, Long> e : take.entrySet()) {
            Item it = itemById.get(e.getKey());
            long q = e.getValue();
            total += q;
            msg.append("• ").append(it.name).append(": ").append(nf.format(q)).append(' ')
                    .append(it.unit).append("  (sisa ").append(nf.format(it.qty - q)).append(")\n");
        }
        msg.append("\nTotal ").append(nf.format(total)).append(" unit.");

        final String note = editNote.getText().toString().trim();
        new AlertDialog.Builder(this)
                .setTitle("Simpan event \"" + name + "\"?")
                .setMessage(msg.toString())
                .setPositiveButton("Ya, ambil barang", (d, w) -> {
                    String err = db.createEvent(name, eventDate, note, take);
                    if (err != null) {
                        new AlertDialog.Builder(this)
                                .setTitle("Gagal menyimpan")
                                .setMessage(err)
                                .setPositiveButton("OK", null)
                                .show();
                        return;
                    }
                    Toast.makeText(this, "Event disimpan. Stok gudang sudah dikurangi.",
                            Toast.LENGTH_LONG).show();
                    setResult(RESULT_OK);
                    finish();
                })
                .setNegativeButton("Periksa lagi", null)
                .show();
    }

    private void cancel() {
        boolean dirty = !editName.getText().toString().trim().isEmpty() || !readQuantities().isEmpty();
        if (!dirty) {
            finish();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Batalkan event?")
                .setMessage("Isian event ini tidak akan disimpan dan stok tidak berubah.")
                .setPositiveButton("Batalkan", (d, w) -> finish())
                .setNegativeButton("Lanjut mengisi", null)
                .show();
    }

    /** TextWatcher ringkas. */
    static final class SimpleWatcher implements TextWatcher {
        private final Runnable onChange;

        SimpleWatcher(Runnable onChange) {
            this.onChange = onChange;
        }

        @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
        @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
        @Override public void afterTextChanged(Editable s) { onChange.run(); }
    }
}
