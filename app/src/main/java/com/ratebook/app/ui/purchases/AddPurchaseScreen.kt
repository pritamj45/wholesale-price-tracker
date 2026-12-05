package com.ratebook.app.ui.purchases

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ratebook.app.domain.models.Product
import com.ratebook.app.domain.models.ProductWithLatestPurchase
import com.ratebook.app.domain.models.PurchaseUnit
import com.ratebook.app.domain.usecases.PriceFormatter
import com.ratebook.app.domain.usecases.ProductSearchMatcher
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddPurchaseScreen(
    products: List<Product>,
    initialProductId: Long?,
    onBack: () -> Unit,
    onCreateProductAndSavePurchase: (
        product: Product,
        purchaseDateEpochDay: Long,
        costPaise: Long,
        unit: PurchaseUnit,
        supplierName: String,
        invoiceRef: String,
        notes: String
    ) -> Unit,
    onSavePurchase: (
        productId: Long,
        purchaseDateEpochDay: Long,
        costPaise: Long,
        unit: PurchaseUnit,
        supplierName: String,
        invoiceRef: String,
        notes: String
    ) -> Unit
) {
    val activeProducts = remember(products) { products.filter { !it.isArchived } }
    val initialProduct = remember(activeProducts, initialProductId) {
        activeProducts.firstOrNull { it.id == initialProductId }
    }

    var selectedProduct by remember(initialProduct) { mutableStateOf(initialProduct) }
    var itemQuery by remember(initialProduct) { mutableStateOf(initialProduct?.name.orEmpty()) }
    var forceNewProduct by remember { mutableStateOf(false) }

    var newProductBrand by remember { mutableStateOf("") }
    var newProductPack by remember { mutableStateOf("") }
    var newProductAliases by remember { mutableStateOf("") }

    var purchaseDateEpochDay by remember { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var costText by remember { mutableStateOf("") }
    var selectedUnit by remember(selectedProduct) {
        mutableStateOf(selectedProduct?.defaultUnit ?: PurchaseUnit.KILOGRAM)
    }
    var supplierName by remember { mutableStateOf("") }
    var invoiceRef by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val matchingSuggestions = remember(activeProducts, itemQuery, selectedProduct, forceNewProduct) {
        if (selectedProduct != null || forceNewProduct || itemQuery.isBlank()) {
            emptyList()
        } else {
            val wrapped = activeProducts.map { ProductWithLatestPurchase(it, null) }
            ProductSearchMatcher.filterAndRank(wrapped, itemQuery, includeArchived = false)
                .map { it.product }
                .take(5)
        }
    }

    val isCreatingNew = selectedProduct == null && (forceNewProduct || (itemQuery.isNotBlank() && matchingSuggestions.isEmpty()))

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Add / Update Purchase Price") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (selectedProduct != null) {
                val prod = selectedProduct!!
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                            Column {
                                Text(
                                    text = buildString {
                                        append(prod.name)
                                        if (prod.brandOrGrade.isNotBlank()) append(" · ${prod.brandOrGrade}")
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                if (prod.packSize.isNotBlank()) {
                                    Text(
                                        text = "Pack: ${prod.packSize}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                        TextButton(onClick = {
                            selectedProduct = null
                            itemQuery = ""
                            forceNewProduct = false
                        }) {
                            Text("Change")
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = itemQuery,
                    onValueChange = {
                        itemQuery = it
                        forceNewProduct = false
                    },
                    label = { Text("Item Name (type to search or add new) *") },
                    placeholder = { Text("e.g. Toor Dal or Arhar") },
                    trailingIcon = {
                        if (itemQuery.isNotEmpty()) {
                            IconButton(onClick = {
                                itemQuery = ""
                                forceNewProduct = false
                            }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (matchingSuggestions.isNotEmpty()) {
                    ElevatedCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column {
                            matchingSuggestions.forEachIndexed { idx, prod ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedProduct = prod
                                            selectedUnit = prod.defaultUnit
                                            itemQuery = prod.name
                                            forceNewProduct = false
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = buildString {
                                                append(prod.name)
                                                if (prod.brandOrGrade.isNotBlank()) append(" · ${prod.brandOrGrade}")
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        val detail = listOfNotNull(
                                            prod.packSize.takeIf { it.isNotBlank() },
                                            prod.aliases.takeIf { it.isNotBlank() }?.let { "Alias: $it" }
                                        ).joinToString(" · ")
                                        if (detail.isNotBlank()) {
                                            Text(
                                                text = detail,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Select",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (idx < matchingSuggestions.lastIndex) {
                                    HorizontalDivider()
                                }
                            }
                            HorizontalDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { forceNewProduct = true }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                                Text(
                                    text = "Create \"${itemQuery.trim()}\" as new item",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                if (isCreatingNew) {
                    Text(
                        text = "Adding new item \"${itemQuery.trim()}\"",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = newProductBrand,
                        onValueChange = { newProductBrand = it },
                        label = { Text("Brand / Grade (optional)") },
                        placeholder = { Text("e.g. Fatka Unpolished") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newProductPack,
                        onValueChange = { newProductPack = it },
                        label = { Text("Pack Size (optional)") },
                        placeholder = { Text("e.g. 30 kg bag") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newProductAliases,
                        onValueChange = { newProductAliases = it },
                        label = { Text("Local Aliases (comma-separated, optional)") },
                        placeholder = { Text("e.g. Arhar Dal, Toor") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            OutlinedButton(
                onClick = { showDatePicker = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.CalendarToday, contentDescription = null)
                Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                Text("Purchase Date: ${PriceFormatter.formatDate(purchaseDateEpochDay)}")
            }

            OutlinedTextField(
                value = costText,
                onValueChange = { costText = it },
                label = { Text("Purchase Cost (₹) *") },
                placeholder = { Text("e.g. 112.00") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text("Unit *", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PurchaseUnit.entries.forEach { unit ->
                    FilterChip(
                        selected = selectedUnit == unit,
                        onClick = { selectedUnit = unit },
                        label = { Text("${unit.displayName} (${unit.shortLabel})") }
                    )
                }
            }

            OutlinedTextField(
                value = supplierName,
                onValueChange = { supplierName = it },
                label = { Text("Supplier (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = invoiceRef,
                onValueChange = { invoiceRef = it },
                label = { Text("Invoice Reference (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                modifier = Modifier.fillMaxWidth()
            )

            if (errorText != null) {
                Text(
                    text = errorText!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    val costPaise = PriceFormatter.rupeesToPaise(costText)
                    if (costPaise == null) {
                        errorText = "Enter a valid purchase cost greater than 0."
                        return@Button
                    }
                    val existing = selectedProduct
                    if (existing != null) {
                        errorText = null
                        onSavePurchase(
                            existing.id,
                            purchaseDateEpochDay,
                            costPaise,
                            selectedUnit,
                            supplierName.trim(),
                            invoiceRef.trim(),
                            notes.trim()
                        )
                    } else {
                        val trimmedName = itemQuery.trim()
                        if (trimmedName.isEmpty()) {
                            errorText = "Enter or select an item name."
                            return@Button
                        }
                        errorText = null
                        onCreateProductAndSavePurchase(
                            Product(
                                name = trimmedName,
                                brandOrGrade = newProductBrand.trim(),
                                packSize = newProductPack.trim(),
                                defaultUnit = selectedUnit,
                                aliases = newProductAliases.trim()
                            ),
                            purchaseDateEpochDay,
                            costPaise,
                            selectedUnit,
                            supplierName.trim(),
                            invoiceRef.trim(),
                            notes.trim()
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (selectedProduct != null) "Save New Purchase Price" else "Create Item & Save Price")
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = LocalDate.ofEpochDay(purchaseDateEpochDay)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            purchaseDateEpochDay = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                                .toEpochDay()
                        }
                        showDatePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
