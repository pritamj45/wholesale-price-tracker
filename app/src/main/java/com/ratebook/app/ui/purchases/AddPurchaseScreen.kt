package com.ratebook.app.ui.purchases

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ratebook.app.domain.models.Product
import com.ratebook.app.domain.models.PurchaseUnit
import com.ratebook.app.domain.usecases.PriceFormatter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddPurchaseScreen(
    products: List<Product>,
    initialProductId: Long?,
    onBack: () -> Unit,
    onCreateProductInline: (Product, (Long) -> Unit) -> Unit,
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
    var selectedProduct by remember(activeProducts, initialProductId) {
        mutableStateOf(
            activeProducts.firstOrNull { it.id == initialProductId } ?: activeProducts.firstOrNull()
        )
    }
    var productDropdownExpanded by remember { mutableStateOf(false) }
    var creatingNewProduct by remember(activeProducts) { mutableStateOf(activeProducts.isEmpty()) }

    var newProductName by remember { mutableStateOf("") }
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Add Purchase") },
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !creatingNewProduct,
                    onClick = { if (activeProducts.isNotEmpty()) creatingNewProduct = false },
                    label = { Text("Existing Product") },
                    enabled = activeProducts.isNotEmpty()
                )
                FilterChip(
                    selected = creatingNewProduct,
                    onClick = { creatingNewProduct = true },
                    label = { Text("New Product") }
                )
            }

            if (!creatingNewProduct) {
                ExposedDropdownMenuBox(
                    expanded = productDropdownExpanded,
                    onExpandedChange = { productDropdownExpanded = !productDropdownExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedProduct?.let { p ->
                            buildString {
                                append(p.name)
                                if (p.brandOrGrade.isNotBlank()) append(" · ${p.brandOrGrade}")
                            }
                        } ?: "Select product",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Product") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = productDropdownExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = productDropdownExpanded,
                        onDismissRequest = { productDropdownExpanded = false }
                    ) {
                        activeProducts.forEach { prod ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        buildString {
                                            append(prod.name)
                                            if (prod.brandOrGrade.isNotBlank()) append(" · ${prod.brandOrGrade}")
                                            if (prod.packSize.isNotBlank()) append(" (${prod.packSize})")
                                        }
                                    )
                                },
                                onClick = {
                                    selectedProduct = prod
                                    selectedUnit = prod.defaultUnit
                                    productDropdownExpanded = false
                                }
                            )
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = newProductName,
                    onValueChange = { newProductName = it },
                    label = { Text("Product Name *") },
                    placeholder = { Text("e.g. Toor Dal") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newProductBrand,
                    onValueChange = { newProductBrand = it },
                    label = { Text("Brand / Grade") },
                    placeholder = { Text("e.g. Fatka Unpolished") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newProductPack,
                    onValueChange = { newProductPack = it },
                    label = { Text("Pack Size") },
                    placeholder = { Text("e.g. 30 kg bag") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newProductAliases,
                    onValueChange = { newProductAliases = it },
                    label = { Text("Local Aliases (comma-separated)") },
                    placeholder = { Text("e.g. Arhar Dal, Toor") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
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
                    if (creatingNewProduct) {
                        val trimmedName = newProductName.trim()
                        if (trimmedName.isEmpty()) {
                            errorText = "Enter a product name."
                            return@Button
                        }
                        errorText = null
                        onCreateProductInline(
                            Product(
                                name = trimmedName,
                                brandOrGrade = newProductBrand.trim(),
                                packSize = newProductPack.trim(),
                                defaultUnit = selectedUnit,
                                aliases = newProductAliases.trim()
                            )
                        ) { newId ->
                            onSavePurchase(
                                newId,
                                purchaseDateEpochDay,
                                costPaise,
                                selectedUnit,
                                supplierName.trim(),
                                invoiceRef.trim(),
                                notes.trim()
                            )
                        }
                    } else {
                        val prod = selectedProduct
                        if (prod == null) {
                            errorText = "Select or create a product."
                            return@Button
                        }
                        errorText = null
                        onSavePurchase(
                            prod.id,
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
                Text("Save Purchase Record")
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
