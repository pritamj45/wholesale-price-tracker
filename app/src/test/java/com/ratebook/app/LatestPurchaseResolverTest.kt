package com.ratebook.app

import com.ratebook.app.domain.models.PurchaseRecord
import com.ratebook.app.domain.models.PurchaseUnit
import com.ratebook.app.domain.usecases.LatestPurchaseResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class LatestPurchaseResolverTest {

    @Test
    fun `backdated purchase does not displace newer actual purchase date`() {
        val dec3 = LocalDate.of(2026, 12, 3).toEpochDay()
        val dec2 = LocalDate.of(2026, 12, 2).toEpochDay()

        val newerPurchaseEnteredEarlier = PurchaseRecord(
            id = 1L,
            productId = 10L,
            purchaseDateEpochDay = dec3,
            costPaise = 11200L,
            unit = PurchaseUnit.KILOGRAM,
            supplierName = "Supplier A",
            createdAtMillis = 1000L
        )
        val backdatedPurchaseEnteredLater = PurchaseRecord(
            id = 2L,
            productId = 10L,
            purchaseDateEpochDay = dec2,
            costPaise = 10800L,
            unit = PurchaseUnit.KILOGRAM,
            supplierName = "Supplier B",
            createdAtMillis = 5000L
        )

        val latest = LatestPurchaseResolver.resolveLatest(
            listOf(newerPurchaseEnteredEarlier, backdatedPurchaseEnteredLater)
        )
        assertNotNull(latest)
        assertEquals(1L, latest!!.id)
        assertEquals(11200L, latest.costPaise)

        val sorted = LatestPurchaseResolver.sortHistory(
            listOf(backdatedPurchaseEnteredLater, newerPurchaseEnteredEarlier)
        )
        assertEquals(listOf(1L, 2L), sorted.map { it.id })
    }

    @Test
    fun `invalidated latest record is excluded and falls back to previous valid purchase`() {
        val oct18 = LocalDate.of(2026, 10, 18).toEpochDay()
        val oct10 = LocalDate.of(2026, 10, 10).toEpochDay()

        val badLatest = PurchaseRecord(
            id = 2L,
            productId = 10L,
            purchaseDateEpochDay = oct18,
            costPaise = 99900L,
            unit = PurchaseUnit.KILOGRAM,
            isInvalidated = true,
            invalidationReason = "Typo in rate",
            createdAtMillis = 2000L
        )
        val validPrevious = PurchaseRecord(
            id = 1L,
            productId = 10L,
            purchaseDateEpochDay = oct10,
            costPaise = 10800L,
            unit = PurchaseUnit.KILOGRAM,
            createdAtMillis = 1000L
        )

        val latest = LatestPurchaseResolver.resolveLatest(listOf(badLatest, validPrevious))
        assertNotNull(latest)
        assertEquals(1L, latest!!.id)
        assertEquals(10800L, latest.costPaise)

        // Both records remain in full audit history
        val history = LatestPurchaseResolver.sortHistory(listOf(validPrevious, badLatest))
        assertEquals(2, history.size)
    }

    @Test
    fun `unchanged price new purchase is retained and becomes latest by date`() {
        val oct10 = LocalDate.of(2026, 10, 10).toEpochDay()
        val oct18 = LocalDate.of(2026, 10, 18).toEpochDay()

        val first = PurchaseRecord(
            id = 1L,
            productId = 10L,
            purchaseDateEpochDay = oct10,
            costPaise = 11200L,
            unit = PurchaseUnit.KILOGRAM,
            createdAtMillis = 1000L
        )
        val secondSamePrice = PurchaseRecord(
            id = 2L,
            productId = 10L,
            purchaseDateEpochDay = oct18,
            costPaise = 11200L,
            unit = PurchaseUnit.KILOGRAM,
            createdAtMillis = 2000L
        )

        val latest = LatestPurchaseResolver.resolveLatest(listOf(first, secondSamePrice))
        assertEquals(2L, latest?.id)
        assertEquals(2, LatestPurchaseResolver.sortHistory(listOf(first, secondSamePrice)).size)
    }

    @Test
    fun `all invalidated returns null latest`() {
        val rec = PurchaseRecord(
            id = 1L,
            productId = 10L,
            purchaseDateEpochDay = 20000L,
            costPaise = 5000L,
            unit = PurchaseUnit.KILOGRAM,
            isInvalidated = true,
            invalidationReason = "Test"
        )
        assertNull(LatestPurchaseResolver.resolveLatest(listOf(rec)))
    }
}
