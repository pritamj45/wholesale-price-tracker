package com.ratebook.app.data.backup

import com.ratebook.app.domain.models.Product
import com.ratebook.app.domain.models.PurchaseRecord
import com.ratebook.app.domain.models.PurchaseUnit
import java.security.MessageDigest

data class FullBackupData(
    val schemaVersion: Int,
    val appVersion: String,
    val exportedAtMillis: Long,
    val products: List<Product>,
    val purchases: List<PurchaseRecord>
)

sealed class FullBackupParseResult {
    data class Valid(val data: FullBackupData) : FullBackupParseResult()
    data class Invalid(val reason: String) : FullBackupParseResult()
}

data class FullRestoreSummary(
    val restoredProducts: Int,
    val updatedProducts: Int,
    val restoredPurchases: Int,
    val skippedExistingPurchases: Int
)

object FullBackupManager {

    private const val FORMAT_NAME = "ratebook-backup"
    private const val CURRENT_SCHEMA_VERSION = 1

    fun exportFullBackup(
        products: List<Product>,
        purchases: List<PurchaseRecord>,
        appVersion: String,
        exportedAtMillis: Long = System.currentTimeMillis()
    ): String {
        val realProducts = products.filter { !it.isDemo }
        val realProductIds = realProducts.map { it.id }.toSet()
        val realPurchases = purchases.filter { !it.isDemo && it.productId in realProductIds }

        val dataPayload = buildDataJson(realProducts, realPurchases)
        val checksum = sha256Hex(dataPayload)

        return buildString {
            append("{")
            append("\"format\":\"").append(escapeJson(FORMAT_NAME)).append("\",")
            append("\"schemaVersion\":").append(CURRENT_SCHEMA_VERSION).append(",")
            append("\"appVersion\":\"").append(escapeJson(appVersion)).append("\",")
            append("\"exportedAtMillis\":").append(exportedAtMillis).append(",")
            append("\"sha256\":\"").append(checksum).append("\",")
            append("\"data\":").append(dataPayload)
            append("}")
        }
    }

    fun parseAndVerifyFullBackup(rawContent: String): FullBackupParseResult {
        val trimmed = rawContent.removePrefix("\uFEFF").trim()
        if (trimmed.isEmpty()) {
            return FullBackupParseResult.Invalid("Backup file is empty.")
        }

        val root = try {
            SimpleJsonParser(trimmed).parseObject()
        } catch (e: Exception) {
            return FullBackupParseResult.Invalid("Invalid backup file format: ${e.message}")
        }

        val format = root["format"] as? String
        if (format != FORMAT_NAME) {
            return FullBackupParseResult.Invalid("Unrecognized backup file format.")
        }

        val schemaVersion = (root["schemaVersion"] as? Number)?.toInt()
        if (schemaVersion != CURRENT_SCHEMA_VERSION) {
            return FullBackupParseResult.Invalid("Unsupported backup schema version: $schemaVersion")
        }

        val expectedSha = (root["sha256"] as? String)?.lowercase()
            ?: return FullBackupParseResult.Invalid("Missing integrity checksum.")

        val dataRawSlice = extractJsonValueSlice(trimmed, "data")
            ?: return FullBackupParseResult.Invalid("Missing backup data section.")

        val actualSha = sha256Hex(dataRawSlice)
        if (actualSha != expectedSha) {
            return FullBackupParseResult.Invalid("Backup integrity check failed (file may be corrupted or modified).")
        }

        @Suppress("UNCHECKED_CAST")
        val dataObj = root["data"] as? Map<String, Any?>
            ?: return FullBackupParseResult.Invalid("Invalid backup data section.")

        @Suppress("UNCHECKED_CAST")
        val productListRaw = dataObj["products"] as? List<Map<String, Any?>> ?: emptyList()
        @Suppress("UNCHECKED_CAST")
        val purchaseListRaw = dataObj["purchases"] as? List<Map<String, Any?>> ?: emptyList()

        val products = try {
            productListRaw.map { m ->
                Product(
                    id = (m["id"] as Number).toLong(),
                    name = m["name"] as String,
                    brandOrGrade = (m["brandOrGrade"] as? String).orEmpty(),
                    packSize = (m["packSize"] as? String).orEmpty(),
                    defaultUnit = PurchaseUnit.fromString(m["defaultUnit"] as String)
                        ?: throw IllegalArgumentException("Invalid unit"),
                    aliases = (m["aliases"] as? String).orEmpty(),
                    isArchived = m["isArchived"] as? Boolean ?: false,
                    isDemo = false,
                    createdAtMillis = (m["createdAtMillis"] as Number).toLong(),
                    updatedAtMillis = (m["updatedAtMillis"] as Number).toLong()
                )
            }
        } catch (e: Exception) {
            return FullBackupParseResult.Invalid("Invalid product record in backup: ${e.message}")
        }

        val purchases = try {
            purchaseListRaw.map { m ->
                PurchaseRecord(
                    id = (m["id"] as Number).toLong(),
                    productId = (m["productId"] as Number).toLong(),
                    purchaseDateEpochDay = (m["purchaseDateEpochDay"] as Number).toLong(),
                    costPaise = (m["costPaise"] as Number).toLong(),
                    unit = PurchaseUnit.fromString(m["unit"] as String)
                        ?: throw IllegalArgumentException("Invalid unit"),
                    supplierName = (m["supplierName"] as? String).orEmpty(),
                    invoiceRef = (m["invoiceRef"] as? String).orEmpty(),
                    notes = (m["notes"] as? String).orEmpty(),
                    isInvalidated = m["isInvalidated"] as? Boolean ?: false,
                    invalidationReason = (m["invalidationReason"] as? String).orEmpty(),
                    invalidatedAtMillis = (m["invalidatedAtMillis"] as? Number)?.toLong(),
                    isDemo = false,
                    createdAtMillis = (m["createdAtMillis"] as Number).toLong()
                )
            }
        } catch (e: Exception) {
            return FullBackupParseResult.Invalid("Invalid purchase record in backup: ${e.message}")
        }

        return FullBackupParseResult.Valid(
            FullBackupData(
                schemaVersion = schemaVersion,
                appVersion = (root["appVersion"] as? String).orEmpty(),
                exportedAtMillis = (root["exportedAtMillis"] as? Number)?.toLong() ?: 0L,
                products = products,
                purchases = purchases
            )
        )
    }

    private fun buildDataJson(products: List<Product>, purchases: List<PurchaseRecord>): String = buildString {
        append("{\"products\":[")
        products.forEachIndexed { idx, p ->
            if (idx > 0) append(",")
            append("{")
            append("\"id\":").append(p.id).append(",")
            append("\"name\":\"").append(escapeJson(p.name)).append("\",")
            append("\"brandOrGrade\":\"").append(escapeJson(p.brandOrGrade)).append("\",")
            append("\"packSize\":\"").append(escapeJson(p.packSize)).append("\",")
            append("\"defaultUnit\":\"").append(p.defaultUnit.name).append("\",")
            append("\"aliases\":\"").append(escapeJson(p.aliases)).append("\",")
            append("\"isArchived\":").append(p.isArchived).append(",")
            append("\"createdAtMillis\":").append(p.createdAtMillis).append(",")
            append("\"updatedAtMillis\":").append(p.updatedAtMillis)
            append("}")
        }
        append("],\"purchases\":[")
        purchases.forEachIndexed { idx, r ->
            if (idx > 0) append(",")
            append("{")
            append("\"id\":").append(r.id).append(",")
            append("\"productId\":").append(r.productId).append(",")
            append("\"purchaseDateEpochDay\":").append(r.purchaseDateEpochDay).append(",")
            append("\"costPaise\":").append(r.costPaise).append(",")
            append("\"unit\":\"").append(r.unit.name).append("\",")
            append("\"supplierName\":\"").append(escapeJson(r.supplierName)).append("\",")
            append("\"invoiceRef\":\"").append(escapeJson(r.invoiceRef)).append("\",")
            append("\"notes\":\"").append(escapeJson(r.notes)).append("\",")
            append("\"isInvalidated\":").append(r.isInvalidated).append(",")
            append("\"invalidationReason\":\"").append(escapeJson(r.invalidationReason)).append("\",")
            append("\"invalidatedAtMillis\":").append(r.invalidatedAtMillis?.toString() ?: "null").append(",")
            append("\"createdAtMillis\":").append(r.createdAtMillis)
            append("}")
        }
        append("]}")
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun escapeJson(value: String): String = buildString {
        value.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    private fun extractJsonValueSlice(json: String, key: String): String? {
        val needle = "\"$key\":"
        val keyIdx = json.indexOf(needle)
        if (keyIdx < 0) return null
        var i = keyIdx + needle.length
        while (i < json.length && json[i].isWhitespace()) i++
        if (i >= json.length || json[i] != '{') return null

        val start = i
        var depth = 0
        var inQuotes = false
        while (i < json.length) {
            val ch = json[i]
            if (ch == '"' && (i == 0 || json[i - 1] != '\\')) {
                inQuotes = !inQuotes
            } else if (!inQuotes) {
                if (ch == '{') depth++
                else if (ch == '}') {
                    depth--
                    if (depth == 0) {
                        return json.substring(start, i + 1)
                    }
                }
            }
            i++
        }
        return null
    }
}

private class SimpleJsonParser(private val text: String) {
    private var pos = 0

    fun parseObject(): Map<String, Any?> {
        skipWhitespace()
        expect('{')
        val map = LinkedHashMap<String, Any?>()
        skipWhitespace()
        if (peek() == '}') {
            pos++
            return map
        }
        while (true) {
            skipWhitespace()
            val key = parseString()
            skipWhitespace()
            expect(':')
            val value = parseValue()
            map[key] = value
            skipWhitespace()
            when (peek()) {
                ',' -> pos++
                '}' -> {
                    pos++
                    return map
                }
                else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
            }
        }
    }

    private fun parseArray(): List<Any?> {
        expect('[')
        val list = mutableListOf<Any?>()
        skipWhitespace()
        if (peek() == ']') {
            pos++
            return list
        }
        while (true) {
            list.add(parseValue())
            skipWhitespace()
            when (peek()) {
                ',' -> pos++
                ']' -> {
                    pos++
                    return list
                }
                else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
            }
        }
    }

    private fun parseValue(): Any? {
        skipWhitespace()
        return when (val ch = peek()) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> {
                expectLiteral("true")
                true
            }
            'f' -> {
                expectLiteral("false")
                false
            }
            'n' -> {
                expectLiteral("null")
                null
            }
            '-', in '0'..'9' -> parseNumber()
            else -> throw IllegalArgumentException("Unexpected char '$ch' at $pos")
        }
    }

    private fun parseString(): String {
        expect('"')
        val sb = StringBuilder()
        while (pos < text.length) {
            val ch = text[pos++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (pos >= text.length) throw IllegalArgumentException("Unterminated escape")
                    when (val esc = text[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        else -> sb.append(esc)
                    }
                }
                else -> sb.append(ch)
            }
        }
        throw IllegalArgumentException("Unterminated string")
    }

    private fun parseNumber(): Number {
        val start = pos
        if (peek() == '-') pos++
        while (pos < text.length && text[pos] in '0'..'9') pos++
        val isFloat = pos < text.length && (text[pos] == '.' || text[pos] == 'e' || text[pos] == 'E')
        if (isFloat) {
            while (pos < text.length && text[pos] in "0123456789.eE+-") pos++
            return text.substring(start, pos).toDouble()
        }
        return text.substring(start, pos).toLong()
    }

    private fun expect(ch: Char) {
        if (pos >= text.length || text[pos] != ch) {
            throw IllegalArgumentException("Expected '$ch' at $pos")
        }
        pos++
    }

    private fun expectLiteral(lit: String) {
        if (!text.startsWith(lit, pos)) {
            throw IllegalArgumentException("Expected '$lit' at $pos")
        }
        pos += lit.length
    }

    private fun skipWhitespace() {
        while (pos < text.length && text[pos].isWhitespace()) pos++
    }

    private fun peek(): Char {
        if (pos >= text.length) throw IllegalArgumentException("Unexpected end of JSON")
        return text[pos]
    }
}
