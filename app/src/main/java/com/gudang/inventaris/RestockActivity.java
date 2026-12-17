package com.gudang.inventaris;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Restock: menambah stok banyak barang sekaligus.
 * Jumlah yang diisi langsung ditambahkan ke stok saat disimpan.
 */
public class RestockActivity extends Activity {

    private DbHelper db;
    private final Map<Long, Item> itemById = new LinkedHashMap<>();
    private final Map<Long, EditText> inputs = new LinkedHashMap<>();
    private final Map<Long, View> rows = new LinkedHashMap<>();
    private final Set<Long> newIds = new HashSet<>();
    private long nextTempId = -1;
    private final NumberFormat nf = Ui.num();

    private LinearLayout container;
    private EditText editNote, editSearch, editFillAll;
    private TextView txtDate, txtSummary, txtEmpty;
    private long restockDate;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_restock);
        Ui.edgeToEdge(this, findViewById(R.id.root), findViewById(R.id.header),
                findViewById(R.id.bottomBar));

        db = new DbHelper(this);
        container = findViewById(R.id.pickContainer);
        editNote = findViewById(R.id.editRestockNote);
        editSearch = findViewById(R.id.editPickSearch);
        editFillAll = findViewById(R.id.editFillAll);
        txtDate = findViewById(R.id.txtRestockDate);
        txtSummary = findViewById(R.id.txtPickSummary);
        txtEmpty = findViewById(R.id.txtPickEmpty);

        restockDate = Ui.startOfDay(Calendar.getInstance());
        if (savedInstanceState != null) restockDate = savedInstanceState.getLong("date", restockDate);
        showDate();
        txtDate.setOnClickListener(v -> pickDate());

        for (Item it : db.getAll(null)) addRow(it, false);
        updateEmpty();

        editSearch.addTextChangedListener(new EventActivity.SimpleWatcher(this::applyFilter));
        findViewById(R.id.btnFillAll).setOnClickListener(v -> fillAllVisible());
        findViewById(R.id.btnClearAll).setOnClickListener(v -> clearAll());
        findViewById(R.id.btnNewItem).setOnClickListener(v -> showNewItemDialog());
        findViewById(R.id.btnCancel).setOnClickListener(v -> cancel());
        findViewById(R.id.btnSaveRestock).setOnClickListener(v -> save());
        updateSummary();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putLong("date", restockDate);
    }

    @Override
    protected void onDestroy() {
        db.close();
        super.onDestroy();
    }

    // -------------------------------------------------------------- tanggal

    private void showDate() {
        txtDate.setText(Ui.date("EEEE, dd MMMM yyyy").format(restockDate));
    }

    private void pickDate() {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(restockDate);
        new DatePickerDialog(this, (view, y, m, d) -> {
            Calendar sel = Calendar.getInstance();
            sel.set(y, m, d);
            restockDate = Ui.startOfDay(sel);
            showDate();
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    }

    // ---------------------------------------------------------------- baris

    /** @param atTop barang baru ditaruh paling atas agar langsung terlihat */
    private void addRow(final Item it, boolean atTop) {
        LayoutInflater inf = getLayoutInflater();
        View row = inf.inflate(R.layout.item_pick, container, false);
        ((TextView) row.findViewById(R.id.txtPickName)).setText(it.name);
        final TextView info = row.findViewById(R.id.txtPickStock);
        final EditText qty = row.findViewById(R.id.editPickQty);
        final boolean isNew = it.id < 0;
        qty.addTextChangedListener(new EventActivity.SimpleWatcher(() -> {
            showRowInfo(it, isNew, info, qty);
            updateSummary();
        }));
        showRowInfo(it, isNew, info, qty);

        View line = new View(this);
        line.setBackgroundColor(getColor(R.color.divider));
        line.setTag("divider");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 1);

        if (atTop) {
            if (container.getChildCount() > 0) container.addView(line, 0, lp);
            container.addView(row, 0);
        } else {
            if (container.getChildCount() > 0) container.addView(line, lp);
            container.addView(row);
        }
        itemById.put(it.id, it);
        inputs.put(it.id, qty);
        rows.put(it.id, row);
        if (isNew) newIds.add(it.id);
    }

    private void showRowInfo(Item it, boolean isNew, TextView info, EditText qty) {
        long add = parse(qty);
        if (isNew) {
            info.setText("Barang baru  •  " + Item.kindLabel(it.kind) + "  •  satuan " + it.unit);
            info.setTextColor(getColor(R.color.success));
        } else if (add > 0) {
            info.setText(Item.kindLabel(it.kind) + "  •  " + (it.isAsset() ? "baik: " : "stok: ")
                    + nf.format(it.qty) + " → " + nf.format(it.qty + add) + " " + it.unit);
            info.setTextColor(getColor(R.color.success));
        } else {
            info.setText(Item.kindLabel(it.kind) + "  •  " + (it.isAsset() ? "baik: " : "stok: ")
                    + nf.format(it.qty) + " " + it.unit
                    + (it.damaged > 0 ? " (" + nf.format(it.damaged) + " rusak)" : ""));
            info.setTextColor(getColor(it.qty == 0 ? R.color.danger : R.color.text_muted));
        }
    }

    private static long parse(EditText e) {
        String s = e.getText().toString().trim();
        if (s.isEmpty()) return 0;
        try {
            return Math.max(0, Long.parseLong(s));
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private void applyFilter() {
        String q = editSearch.getText().toString().trim().toLowerCase(Ui.ID);
        int shown = 0;
        for (Map.Entry<Long, View> e : rows.entrySet()) {
            boolean match = q.isEmpty()
                    || itemById.get(e.getKey()).name.toLowerCase(Ui.ID).contains(q);
            e.getValue().setVisibility(match ? View.VISIBLE : View.GONE);
            if (match) shown++;
        }
        for (int i = 0; i < container.getChildCount(); i++) {
            View v = container.getChildAt(i);
            if ("divider".equals(v.getTag())) v.setVisibility(q.isEmpty() ? View.VISIBLE : View.GONE);
        }
        if (rows.isEmpty()) {
            updateEmpty();
        } else if (shown == 0) {
            txtEmpty.setText("Tidak ada barang yang cocok dengan \"" + q
                    + "\".\nKetuk \"+ Barang baru\" untuk menambahkannya.");
            txtEmpty.setVisibility(View.VISIBLE);
        } else {
            txtEmpty.setVisibility(View.GONE);
        }
    }

    private void updateEmpty() {
        if (rows.isEmpty()) {
            txtEmpty.setText("Gudang masih kosong.\nKetuk \"+ Barang baru\" untuk menambahkan barang beserta jumlahnya.");
            txtEmpty.setVisibility(View.VISIBLE);
        } else {
            txtEmpty.setVisibility(View.GONE);
        }
    }

    // ------------------------------------------------------- isi jumlah cepat

    private void fillAllVisible() {
        long v = parse(editFillAll);
        if (v <= 0) {
            editFillAll.setError("Isi jumlah dulu");
            editFillAll.requestFocus();
            return;
        }
        int n = 0;
        for (Map.Entry<Long, View> e : rows.entrySet()) {
            if (e.getValue().getVisibility() == View.VISIBLE) {
                inputs.get(e.getKey()).setText(String.valueOf(v));
                n++;
            }
        }
        Toast.makeText(this, nf.format(v) + " diisikan ke " + n + " barang", Toast.LENGTH_SHORT).show();
    }

    private void clearAll() {
        for (EditText e : inputs.values()) e.setText("");
    }

    private void showNewItemDialog() {
        final ItemForm f = new ItemForm(this, false);
        String q = editSearch.getText().toString().trim();
        if (!q.isEmpty()) {
            f.name.setText(q);
            f.name.setSelection(q.length());
        }

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Barang baru")
                .setView(f.root)
                .setPositiveButton("Tambahkan", null)
                .setNegativeButton("Batal", null)
                .create();
        dialog.setOnShowListener(di -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = f.name.getText().toString().trim();
            if (name.isEmpty()) {
                f.name.setError("Nama barang wajib diisi");
                f.name.requestFocus();
                return;
            }
            long qv = Math.max(0, ItemForm.parse(f.qty));
            Long existingId = findRowByName(name);
            if (existingId != null) {
                dialog.dismiss();
                editSearch.setText(itemById.get(existingId).name);
                EditText in = inputs.get(existingId);
                if (qv > 0) in.setText(String.valueOf(qv));
                in.requestFocus();
                Toast.makeText(this, "Barang sudah ada di daftar, jumlahnya diisi di barisnya",
                        Toast.LENGTH_LONG).show();
                return;
            }
            Item it = new Item(nextTempId--, name, 0, f.unitOrDefault(), 0, f.kind(), 0);
            editSearch.setText("");
            addRow(it, true);
            if (qv > 0) inputs.get(it.id).setText(String.valueOf(qv));
            updateEmpty();
            updateSummary();
            dialog.dismiss();
            inputs.get(it.id).requestFocus();
        }));
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        dialog.show();
        f.name.requestFocus();
    }

    private Long findRowByName(String name) {
        for (Item it : itemById.values()) {
            if (it.name.equalsIgnoreCase(name)) return it.id;
        }
        return null;
    }

    // ------------------------------------------------------------- ringkasan

    private void updateSummary() {
        int lines = 0;
        long total = 0;
        for (Map.Entry<Long, EditText> e : inputs.entrySet()) {
            long v = parse(e.getValue());
            if (v > 0 || newIds.contains(e.getKey())) {
                lines++;
                total += v;
            }
        }
        if (lines == 0) {
            txtSummary.setText("Belum ada jumlah yang diisi");
            txtSummary.setTextColor(getColor(R.color.text_muted));
        } else {
            txtSummary.setText(lines + " jenis barang  •  +" + nf.format(total)
                    + " unit akan masuk ke gudang");
            txtSummary.setTextColor(getColor(R.color.success));
        }
    }

    // ---------------------------------------------------------------- simpan

    private void save() {
        final Map<Long, Long> add = new LinkedHashMap<>();
        final List<DbHelper.NewItem> newItems = new ArrayList<>();
        StringBuilder msg = new StringBuilder("Stok akan bertambah:\n\n");
        long total = 0;

        for (Map.Entry<Long, EditText> e : inputs.entrySet()) {
            EditText in = e.getValue();
            String s = in.getText().toString().trim();
            long v;
            try {
                v = s.isEmpty() ? 0 : Long.parseLong(s);
            } catch (NumberFormatException ex) {
                editSearch.setText("");
                in.setError("Jumlah tidak valid");
                in.requestFocus();
                return;
            }
            Item it = itemById.get(e.getKey());
            if (newIds.contains(it.id)) {
                newItems.add(new DbHelper.NewItem(it.name, it.unit, v, it.kind));
                msg.append("• ").append(it.name).append(" (baru): +").append(nf.format(v))
                        .append(' ').append(it.unit).append('\n');
                total += v;
            } else if (v > 0) {
                add.put(it.id, v);
                msg.append("• ").append(it.name).append(": +").append(nf.format(v)).append(' ')
                        .append(it.unit).append("  (").append(nf.format(it.qty)).append(" → ")
                        .append(nf.format(it.qty + v)).append(")\n");
                total += v;
            }
        }
        if (add.isEmpty() && newItems.isEmpty()) {
            Toast.makeText(this, "Isi jumlah minimal pada satu barang", Toast.LENGTH_SHORT).show();
            return;
        }
        msg.append("\nTotal +").append(nf.format(total)).append(" unit.");

        final String note = editNote.getText().toString().trim();
        new AlertDialog.Builder(this)
                .setTitle("Simpan restock?")
                .setMessage(msg.toString())
                .setPositiveButton("Ya, tambahkan", (d, w) -> {
                    long done = db.createRestock(restockDate, note, add, newItems);
                    Toast.makeText(this, "Restock tersimpan: +" + nf.format(done)
                            + " unit masuk ke gudang", Toast.LENGTH_LONG).show();
                    setResult(RESULT_OK);
                    finish();
                })
                .setNegativeButton("Periksa lagi", null)
                .show();
    }

    private void cancel() {
        boolean dirty = !newIds.isEmpty();
        for (EditText e : inputs.values()) if (parse(e) > 0) dirty = true;
        if (!dirty) {
            finish();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Batalkan restock?")
                .setMessage("Jumlah yang sudah diisi tidak akan disimpan dan stok tidak berubah.")
                .setPositiveButton("Batalkan", (d, w) -> finish())
                .setNegativeButton("Lanjut mengisi", null)
                .show();
    }
}
