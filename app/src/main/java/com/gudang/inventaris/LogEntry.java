package com.gudang.inventaris;

/** Satu catatan pergerakan stok (masuk/keluar). */
public class LogEntry {
    public final long id;
    public final long time;
    public final String itemName;
    public final long delta;
    public final long stockAfter;
    public final String note;

    public LogEntry(long id, long time, String itemName, long delta, long stockAfter, String note) {
        this.id = id;
        this.time = time;
        this.itemName = itemName;
        this.delta = delta;
        this.stockAfter = stockAfter;
        this.note = note;
    }
}
