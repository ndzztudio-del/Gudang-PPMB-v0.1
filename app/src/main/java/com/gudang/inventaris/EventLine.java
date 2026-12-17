package com.gudang.inventaris;

/** Satu barang yang diambil untuk sebuah event. */
public class EventLine {
    public final long id;
    public final long eventId;
    public final String eventName;
    public final long eventDate;
    public final long itemId;
    public final String itemName;
    public final String unit;
    public final long qty;
    /** Total yang kembali (baik + rusak). */
    public final long returned;
    /** Bagian dari returned yang kembali rusak. */
    public final long returnedDamaged;
    public final String kind;

    public EventLine(long id, long eventId, String eventName, long eventDate, long itemId,
                     String itemName, String unit, long qty, long returned, long returnedDamaged,
                     String kind) {
        this.id = id;
        this.eventId = eventId;
        this.eventName = eventName;
        this.eventDate = eventDate;
        this.itemId = itemId;
        this.itemName = itemName;
        this.unit = unit;
        this.qty = qty;
        this.returned = returned;
        this.returnedDamaged = returnedDamaged;
        this.kind = Item.KIND_ASSET.equals(kind) ? Item.KIND_ASSET : Item.KIND_CONSUMABLE;
    }

    public long outstanding() {
        return qty - returned;
    }

    public boolean isAsset() {
        return Item.KIND_ASSET.equals(kind);
    }

    public long returnedGood() {
        return returned - returnedDamaged;
    }
}
