package com.gudang.inventaris;

/** Satu barang di gudang. */
public class Item {
    /** Barang habis pakai, mis. brosur, keychain. */
    public static final String KIND_CONSUMABLE = "habis";
    /** Barang dipakai ulang (aset), mis. stand, kursi — punya kondisi baik/rusak. */
    public static final String KIND_ASSET = "aset";

    public final long id;
    public final String name;
    /** Jumlah tersedia (untuk barang dipakai ulang: jumlah dalam kondisi baik). */
    public final long qty;
    public final String unit;
    public final long updatedAt;
    public final String kind;
    /** Jumlah rusak (hanya untuk barang dipakai ulang). */
    public final long damaged;

    public Item(long id, String name, long qty, String unit, long updatedAt, String kind, long damaged) {
        this.id = id;
        this.name = name;
        this.qty = qty;
        this.unit = unit;
        this.updatedAt = updatedAt;
        this.kind = KIND_ASSET.equals(kind) ? KIND_ASSET : KIND_CONSUMABLE;
        this.damaged = this.kind.equals(KIND_ASSET) ? damaged : 0;
    }

    public boolean isAsset() {
        return KIND_ASSET.equals(kind);
    }

    public long total() {
        return qty + damaged;
    }

    public static String kindLabel(String kind) {
        return KIND_ASSET.equals(kind) ? "Dipakai ulang" : "Sekali pakai";
    }
}
