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
}
