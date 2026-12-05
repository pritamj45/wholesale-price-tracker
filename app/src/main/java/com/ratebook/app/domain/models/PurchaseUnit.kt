package com.ratebook.app.domain.models

enum class PurchaseUnit(
    val displayName: String,
    val shortLabel: String
) {
    KILOGRAM("Kilogram", "kg"),
    GRAM("Gram", "g"),
    PACKET("Packet", "pkt"),
    BAG("Bag", "bag"),
    CARTON("Carton", "ctn"),
    LITRE("Litre", "L"),
    PIECE("Piece", "pc");

    companion object {
        fun fromString(raw: String): PurchaseUnit? {
            val normalized = raw.trim().lowercase()
            return when (normalized) {
                "kg", "kgs", "kilo", "kilos", "kilogram", "kilograms" -> KILOGRAM
                "g", "gm", "gms", "gram", "grams" -> GRAM
                "pkt", "pkts", "pack", "packet", "packets" -> PACKET
                "bag", "bags", "bora", "bori" -> BAG
                "ctn", "ctns", "carton", "cartons", "box", "boxes", "case", "cases" -> CARTON
                "l", "ltr", "ltrs", "liter", "liters", "litre", "litres" -> LITRE
                "pc", "pcs", "piece", "pieces", "nos", "no", "unit" -> PIECE
                else -> entries.firstOrNull {
                    it.name.lowercase() == normalized ||
                        it.displayName.lowercase() == normalized ||
                        it.shortLabel.lowercase() == normalized
                }
            }
        }
    }
}
