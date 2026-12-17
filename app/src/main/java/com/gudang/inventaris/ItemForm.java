package com.gudang.inventaris;

import android.app.Activity;
import android.view.View;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

/** Form barang (nama, jenis, jumlah, satuan, jumlah rusak) yang dipakai di beberapa dialog. */
final class ItemForm {

    final View root;
    final EditText name, qty, unit, damaged;
    private final RadioButton radioAsset, radioConsumable;
    private final View boxDamaged;
    private final TextView lblQty, txtTotal;
    private final boolean allowDamaged;

    /** @param allowDamaged tampilkan isian jumlah rusak untuk barang dipakai ulang */
    ItemForm(Activity a, boolean allowDamaged) {
        this.allowDamaged = allowDamaged;
        root = a.getLayoutInflater().inflate(R.layout.dialog_item, null);
        name = root.findViewById(R.id.editName);
        qty = root.findViewById(R.id.editQty);
        unit = root.findViewById(R.id.editUnit);
        damaged = root.findViewById(R.id.editDamaged);
        radioAsset = root.findViewById(R.id.radioAsset);
        radioConsumable = root.findViewById(R.id.radioConsumable);
        boxDamaged = root.findViewById(R.id.boxDamaged);
        lblQty = root.findViewById(R.id.lblQty);
        txtTotal = root.findViewById(R.id.txtTotal);

        RadioGroup group = root.findViewById(R.id.groupKind);
        group.setOnCheckedChangeListener((g, checkedId) -> updateKind());
        qty.addTextChangedListener(new EventActivity.SimpleWatcher(this::updateTotal));
        damaged.addTextChangedListener(new EventActivity.SimpleWatcher(this::updateTotal));
        updateKind();
    }

    void fill(Item it) {
        name.setText(it.name);
        name.setSelection(it.name.length());
        qty.setText(String.valueOf(it.qty));
        unit.setText(it.unit);
        setKind(it.kind);
        if (it.damaged > 0) damaged.setText(String.valueOf(it.damaged));
    }

    void setKind(String kind) {
        if (Item.KIND_ASSET.equals(kind)) radioAsset.setChecked(true);
        else radioConsumable.setChecked(true);
        updateKind();
    }

    String kind() {
        return radioAsset.isChecked() ? Item.KIND_ASSET : Item.KIND_CONSUMABLE;
    }

    String unitOrDefault() {
        String u = unit.getText().toString().trim();
        return u.isEmpty() ? "pcs" : u;
    }

    private void updateKind() {
        boolean asset = radioAsset.isChecked();
        lblQty.setText(asset ? "Jumlah baik" : "Jumlah");
        boxDamaged.setVisibility(asset && allowDamaged ? View.VISIBLE : View.GONE);
        updateTotal();
    }

    private void updateTotal() {
        long g = Math.max(0, parse(qty));
        long d = Math.max(0, parse(damaged));
        txtTotal.setText("Total: " + Ui.num().format(g + d) + " unit");
    }

    /** @return angka isian; 0 jika kosong; -1 jika tidak valid */
    static long parse(EditText e) {
        String s = e.getText().toString().trim();
        if (s.isEmpty()) return 0;
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException ex) {
            return -1;
        }
    }
}
