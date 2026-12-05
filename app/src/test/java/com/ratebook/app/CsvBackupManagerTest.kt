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
}
