package com.ratebook.app.domain.usecases

import com.ratebook.app.domain.models.Product
import com.ratebook.app.domain.models.ProductWithLatestPurchase

object ProductSearchMatcher {

    fun filterAndRank(
        items: List<ProductWithLatestPurchase>,
        query: String,
        includeArchived: Boolean = false
    ): List<ProductWithLatestPurchase> {
        val visible = if (includeArchived) items else items.filter { !it.product.isArchived }
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) {
            return visible.sortedBy { it.product.name.lowercase() }
        }

        val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }

        return visible.mapNotNull { item ->
            val score = matchScore(item.product, trimmed, tokens)
            if (score > 0) item to score else null
        }
            .sortedWith(
                compareByDescending<Pair<ProductWithLatestPurchase, Int>> { it.second }
                    .thenBy { it.first.product.name.lowercase() }
            )
            .map { it.first }
    }

    private fun matchScore(product: Product, fullQuery: String, tokens: List<String>): Int {
        val nameLower = product.name.lowercase()
        val brandLower = product.brandOrGrade.lowercase()
        val packLower = product.packSize.lowercase()
        val aliasesLower = product.aliasList().map { it.lowercase() }
        val combined = "$nameLower $brandLower $packLower ${aliasesLower.joinToString(" ")}"

        if (!tokens.all { token -> combined.contains(token) }) {
            return 0
        }

        return when {
            nameLower == fullQuery -> 100
            aliasesLower.any { it == fullQuery } -> 95
            nameLower.startsWith(fullQuery) -> 85
            aliasesLower.any { it.startsWith(fullQuery) } -> 80
            nameLower.contains(fullQuery) -> 70
            aliasesLower.any { it.contains(fullQuery) } -> 65
            brandLower.contains(fullQuery) -> 55
            else -> 40
        }
    }
}
