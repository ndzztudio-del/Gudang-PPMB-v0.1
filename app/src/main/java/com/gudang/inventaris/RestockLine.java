package com.gudang.inventaris;

/** Satu barang yang masuk pada sebuah restock. */
public class RestockLine {
    public final long restockId;
    public final long date;
    public final String note;
    public final String itemName;
    public final String unit;
    public final long qty;
    public final boolean newItem;
    public final String kind;

    public RestockLine(long restockId, long date, String note, String itemName, String unit,
                       long qty, boolean newItem, String kind) {
        this.restockId = restockId;
        this.date = date;
        this.note = note;
        this.itemName = itemName;
        this.unit = unit;
        this.qty = qty;
        this.newItem = newItem;
        this.kind = kind;
    }
}
