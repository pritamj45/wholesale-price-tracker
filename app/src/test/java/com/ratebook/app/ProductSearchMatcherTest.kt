package com.ratebook.app

import com.ratebook.app.domain.models.Product
import com.ratebook.app.domain.models.ProductWithLatestPurchase
import com.ratebook.app.domain.models.PurchaseUnit
import com.ratebook.app.domain.usecases.ProductSearchMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductSearchMatcherTest {

    private val toor = ProductWithLatestPurchase(
        product = Product(
            id = 1L,
            name = "Toor Dal",
            brandOrGrade = "Fatka Unpolished",
            packSize = "30 kg bag",
            defaultUnit = PurchaseUnit.KILOGRAM,
            aliases = "Arhar Dal, Toor, Tuvar"
        ),
        latestPurchase = null
    )

    private val moong = ProductWithLatestPurchase(
        product = Product(
            id = 2L,
            name = "Moong Dal",
            brandOrGrade = "Mogar Grade A",
            packSize = "30 kg bag",
            defaultUnit = PurchaseUnit.KILOGRAM,
            aliases = "Moong, Green Gram"
        ),
        latestPurchase = null
    )

    private val archivedOil = ProductWithLatestPurchase(
        product = Product(
            id = 3L,
            name = "Groundnut Oil",
            aliases = "Singtel",
            isArchived = true
        ),
        latestPurchase = null
    )

    @Test
    fun `searching alias Arhar resolves to canonical Toor Dal`() {
        val results = ProductSearchMatcher.filterAndRank(listOf(toor, moong, archivedOil), "Arhar")
        assertEquals(1, results.size)
        assertEquals(1L, results.first().product.id)
    }

    @Test
    fun `archived products are excluded from counter search`() {
        val results = ProductSearchMatcher.filterAndRank(listOf(toor, moong, archivedOil), "Groundnut")
        assertTrue(results.isEmpty())
    }

    @Test
    fun `search completes under 300ms on 1000 products`() {
        val largeList = (1..1000).map { idx ->
            ProductWithLatestPurchase(
                product = Product(
                    id = idx.toLong(),
                    name = "Wholesale Item $idx",
                    brandOrGrade = "Grade $idx",
                    packSize = "25 kg bag",
                    aliases = if (idx == 777) "Arhar Dal, Special" else "Alias $idx"
                ),
                latestPurchase = null
            )
        }

        val startNanos = System.nanoTime()
        val results = ProductSearchMatcher.filterAndRank(largeList, "Arhar")
        val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L

        assertEquals(1, results.size)
        assertEquals(777L, results.first().product.id)
        assertTrue("Search took ${elapsedMs}ms (limit 300ms)", elapsedMs < 300L)
    }
}
