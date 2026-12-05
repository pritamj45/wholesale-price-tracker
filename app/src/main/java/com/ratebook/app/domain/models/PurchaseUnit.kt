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
            return entries.firstOrNull {
                it.name.lowercase() == normalized ||
                    it.displayName.lowercase() == normalized ||
                    it.shortLabel.lowercase() == normalized
            }
        }
    }
}
