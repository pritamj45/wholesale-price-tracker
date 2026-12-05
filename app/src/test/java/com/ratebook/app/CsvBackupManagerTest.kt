package com.ratebook.app

import com.ratebook.app.data.csv.CsvBackupManager
import com.ratebook.app.domain.models.CsvRowStatus
import com.ratebook.app.domain.models.Product
import com.ratebook.app.domain.models.PurchaseRecord
import com.ratebook.app.domain.models.PurchaseUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CsvBackupManagerTest {

    @Test
    fun `export and repeatable import preview skips duplicates and catches errors`() {
        val product = Product(
            id = 1L,
            name = "Toor Dal",
            brandOrGrade = "Fatka",
            packSize = "30 kg bag",
            defaultUnit = PurchaseUnit.KILOGRAM,
            aliases = "Arhar"
        )
        val purchase = PurchaseRecord(
            id = 10L,
            productId = 1L,
            purchaseDateEpochDay = LocalDate.of(2026, 10, 18).toEpochDay(),
            costPaise = 11200L,
            unit = PurchaseUnit.KILOGRAM,
            supplierName = "Supplier A",
            invoiceRef = "INV-1"
        )

        val exportedCsv = CsvBackupManager.exportPurchasesCsv(listOf(product), listOf(purchase))
        assertTrue(exportedCsv.contains("Toor Dal"))
        assertTrue(exportedCsv.contains("112.00"))

        val incomingCsv = exportedCsv + "\n" +
            "0,Moong Dal,Grade A,30 kg bag,2026-10-19,98.00,kg,Supplier B,INV-2,\n" +
            "0,Bad Row,,,not-a-date,0,unknown,,,"

        val preview = CsvBackupManager.previewPurchasesCsv(
            csvContent = incomingCsv,
            existingProducts = listOf(product),
            existingPurchases = listOf(purchase)
        )

        assertEquals(1, preview.duplicateCount)
        assertEquals(1, preview.validCount)
        assertEquals(1, preview.errorCount)
        assertEquals(CsvRowStatus.DUPLICATE_SKIP, preview.rows[0].status)
        assertEquals(CsvRowStatus.VALID_NEW, preview.rows[1].status)
        assertEquals(CsvRowStatus.ERROR, preview.rows[2].status)
    }

    @Test
    fun `products and invalidated purchases preserve full fidelity on round trip`() {
        val product = Product(
            id = 5L,
            name = "Toor Dal",
            brandOrGrade = "Fatka",
            packSize = "30 kg bag",
            defaultUnit = PurchaseUnit.KILOGRAM,
            aliases = "Arhar, Tuvar",
            isArchived = true
        )
        val productsCsv = CsvBackupManager.exportProductsCsv(listOf(product))
        val prodPreview = CsvBackupManager.previewPurchasesCsv(
            csvContent = productsCsv,
            existingProducts = emptyList(),
            existingPurchases = emptyList()
        )
        assertEquals(1, prodPreview.validCount)
        assertTrue(prodPreview.rows[0].isProductOnly)
        assertEquals("Arhar, Tuvar", prodPreview.rows[0].aliases)
        assertTrue(prodPreview.rows[0].isArchived)

        val invalidated = PurchaseRecord(
            id = 20L,
            productId = 5L,
            purchaseDateEpochDay = LocalDate.of(2026, 10, 18).toEpochDay(),
            costPaise = 99900L,
            unit = PurchaseUnit.KILOGRAM,
            isInvalidated = true,
            invalidationReason = "Typo",
            createdAtMillis = 123456789L
        )
        val purchasesCsv = CsvBackupManager.exportPurchasesCsv(listOf(product), listOf(invalidated))
        val purchPreview = CsvBackupManager.previewPurchasesCsv(
            csvContent = purchasesCsv,
            existingProducts = emptyList(),
            existingPurchases = emptyList()
        )
        assertEquals(1, purchPreview.validCount)
        assertTrue(purchPreview.rows[0].isInvalidated)
        assertEquals("Typo", purchPreview.rows[0].invalidationReason)
        assertEquals(123456789L, purchPreview.rows[0].createdAtMillis)
    }

    @Test
    fun `merchant custom headers and indian date formats are supported`() {
        val merchantCsv = """
            Item Name,Party Name,Bill Date,Rate,UOM,Bill No,Brand,Local Name
            Chana Dal,Patel Pulses,18/10/2026,74.50,kgs,B-101,Sortex,"Bengal Gram, Chana"
            Sugar,Deccan Sugar,05-10-2026,2020,bags,B-102,M-30,Cheeni
        """.trimIndent()

        val preview = CsvBackupManager.previewPurchasesCsv(
            csvContent = merchantCsv,
            existingProducts = emptyList(),
            existingPurchases = emptyList()
        )

        assertEquals(2, preview.validCount)
        assertEquals(0, preview.errorCount)
        assertEquals("Chana Dal", preview.rows[0].productName)
        assertEquals(7450L, preview.rows[0].costPaise)
        assertEquals(PurchaseUnit.KILOGRAM, preview.rows[0].unit)
        assertEquals("Bengal Gram, Chana", preview.rows[0].aliases)
        assertEquals(LocalDate.of(2026, 10, 18).toEpochDay(), preview.rows[0].purchaseDateEpochDay)
        assertEquals(PurchaseUnit.BAG, preview.rows[1].unit)
    }

    @Test
    fun `merchant template csv parses cleanly with zero errors`() {
        val template = CsvBackupManager.exportMerchantTemplateCsv()
        val preview = CsvBackupManager.previewPurchasesCsv(
            csvContent = template,
            existingProducts = emptyList(),
            existingPurchases = emptyList()
        )
        assertEquals(5, preview.validCount)
        assertEquals(0, preview.errorCount)
    }

    @Test
    fun `quoted multiline notes and CRLF with UTF8 BOM parse cleanly`() {
        val product = Product(
            id = 1L,
            name = "Toor Dal",
            brandOrGrade = "Fatka",
            packSize = "30 kg bag"
        )
        val purchase = PurchaseRecord(
            id = 10L,
            productId = 1L,
            purchaseDateEpochDay = LocalDate.of(2026, 12, 1).toEpochDay(),
            costPaise = 11200L,
            unit = PurchaseUnit.KILOGRAM,
            notes = "Line 1 note\nLine 2 \"quoted\", extra",
            isInvalidated = true,
            invalidationReason = "Wrong bag\nre-entered",
            createdAtMillis = 555111L
        )
        val exported = "\uFEFF" + CsvBackupManager.exportPurchasesCsv(listOf(product), listOf(purchase))
            .replace("\n", "\r\n")

        val preview = CsvBackupManager.previewPurchasesCsv(
            csvContent = exported,
            existingProducts = emptyList(),
            existingPurchases = emptyList()
        )
        assertEquals(1, preview.validCount)
        assertEquals(0, preview.errorCount)
        assertEquals("Line 1 note\nLine 2 \"quoted\", extra", preview.rows[0].notes.replace("\r\n", "\n"))
        assertEquals("Wrong bag\nre-entered", preview.rows[0].invalidationReason.replace("\r\n", "\n"))
        assertTrue(preview.rows[0].isInvalidated)
    }

    @Test
    fun `two legitimate same-day purchases with blank invoiceRef are preserved`() {
        val product = Product(id = 1L, name = "Sugar", brandOrGrade = "M-30", packSize = "50 kg bag")
        val day = LocalDate.of(2026, 12, 2).toEpochDay()
        val p1 = PurchaseRecord(
            id = 1L,
            productId = 1L,
            purchaseDateEpochDay = day,
            costPaise = 202000L,
            unit = PurchaseUnit.BAG,
            supplierName = "Deccan Sugar",
            invoiceRef = "",
            createdAtMillis = 1000L
        )
        val p2 = PurchaseRecord(
            id = 2L,
            productId = 1L,
            purchaseDateEpochDay = day,
            costPaise = 202000L,
            unit = PurchaseUnit.BAG,
            supplierName = "Deccan Sugar",
            invoiceRef = "",
            createdAtMillis = 2000L
        )

        val exported = CsvBackupManager.exportPurchasesCsv(listOf(product), listOf(p1, p2))
        val freshRestorePreview = CsvBackupManager.previewPurchasesCsv(
            csvContent = exported,
            existingProducts = emptyList(),
            existingPurchases = emptyList()
        )
        assertEquals(2, freshRestorePreview.validCount)
        assertEquals(0, freshRestorePreview.duplicateCount)

        // Re-importing the exact same RateBook backup is idempotent
        val repeatRestorePreview = CsvBackupManager.previewPurchasesCsv(
            csvContent = exported,
            existingProducts = listOf(product),
            existingPurchases = listOf(p1, p2)
        )
        assertEquals(0, repeatRestorePreview.validCount)
        assertEquals(2, repeatRestorePreview.duplicateCount)
    }

    @Test
    fun `unclosed quote at EOF returns error row instead of crashing`() {
        val brokenCsv = """
            productName,purchaseDate,costRupees,unit
            Toor Dal,2026-12-01,"112.00,kg
        """.trimIndent()

        val preview = CsvBackupManager.previewPurchasesCsv(
            csvContent = brokenCsv,
            existingProducts = emptyList(),
            existingPurchases = emptyList()
        )
        assertEquals(0, preview.validCount)
        assertEquals(1, preview.errorCount)
    }
}
