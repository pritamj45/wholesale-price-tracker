package com.ratebook.app

import com.ratebook.app.data.backup.FullBackupManager
import com.ratebook.app.data.backup.FullBackupParseResult
import com.ratebook.app.domain.models.Product
import com.ratebook.app.domain.models.PurchaseRecord
import com.ratebook.app.domain.models.PurchaseUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FullBackupManagerTest {

    @Test
    fun `full backup preserves all product and purchase audit metadata`() {
        val prodWithHistory = Product(
            id = 1L,
            name = "Toor Dal",
            brandOrGrade = "Fatka",
            packSize = "30 kg bag",
            defaultUnit = PurchaseUnit.KILOGRAM,
            aliases = "Arhar, Tuvar",
            isArchived = false,
            createdAtMillis = 100000L,
            updatedAtMillis = 200000L
        )
        val zeroPurchaseProduct = Product(
            id = 2L,
            name = "Cardamom",
            brandOrGrade = "Bold 8mm",
            packSize = "1 kg",
            defaultUnit = PurchaseUnit.KILOGRAM,
            aliases = "Elaichi",
            isArchived = true,
            createdAtMillis = 300000L,
            updatedAtMillis = 400000L
        )
        val invalidatedPurchase = PurchaseRecord(
            id = 10L,
            productId = 1L,
            purchaseDateEpochDay = LocalDate.of(2026, 12, 1).toEpochDay(),
            costPaise = 11250L,
            unit = PurchaseUnit.KILOGRAM,
            supplierName = "Mahalaxmi Agro",
            invoiceRef = "INV-1",
            notes = "Line 1\nLine 2 \"quoted\"",
            isInvalidated = true,
            invalidationReason = "Wrong unit",
            invalidatedAtMillis = 999888L,
            createdAtMillis = 555666L
        )

        val json = FullBackupManager.exportFullBackup(
            products = listOf(prodWithHistory, zeroPurchaseProduct),
            purchases = listOf(invalidatedPurchase),
            appVersion = "1.0.0",
            exportedAtMillis = 777777L
        )

        val parsed = FullBackupManager.parseAndVerifyFullBackup(json)
        assertTrue(parsed is FullBackupParseResult.Valid)
        val data = (parsed as FullBackupParseResult.Valid).data
        assertEquals(2, data.products.size)
        assertEquals(1, data.purchases.size)
        assertEquals("Arhar, Tuvar", data.products[0].aliases)
        assertEquals(100000L, data.products[0].createdAtMillis)
        assertTrue(data.products[1].isArchived)
        assertEquals(999888L, data.purchases[0].invalidatedAtMillis)
        assertEquals(555666L, data.purchases[0].createdAtMillis)
        assertEquals("Line 1\nLine 2 \"quoted\"", data.purchases[0].notes)
    }

    @Test
    fun `tampered full backup fails sha256 integrity verification`() {
        val prod = Product(id = 1L, name = "Sugar")
        val json = FullBackupManager.exportFullBackup(listOf(prod), emptyList(), "1.0.0")
        val tampered = json.replace("Sugar", "Salt")

        val parsed = FullBackupManager.parseAndVerifyFullBackup(tampered)
        assertTrue(parsed is FullBackupParseResult.Invalid)
    }
}
