package com.gudang.inventaris;

/** Ringkasan satu event (barang yang diambil dari gudang untuk sebuah acara/kegiatan). */
public class EventRec {
    public final long id;
    public final String name;
    public final long date;
    public final String note;
    public final int lineCount;
    public final long totalTaken;
    /** Total yang kembali (baik + rusak). */
    public final long totalReturned;
    /** Bagian dari totalReturned yang kembali dalam kondisi rusak. */
    public final long totalReturnedDamaged;

    public EventRec(long id, String name, long date, String note, int lineCount,
                    long totalTaken, long totalReturned, long totalReturnedDamaged) {
        this.id = id;
        this.name = name;
        this.date = date;
        this.note = note;
        this.lineCount = lineCount;
        this.totalTaken = totalTaken;
        this.totalReturned = totalReturned;
        this.totalReturnedDamaged = totalReturnedDamaged;
    }

    /** Jumlah unit yang belum kembali / terpakai. */
    public long outstanding() {
        return totalTaken - totalReturned;
    }
}
