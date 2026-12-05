package com.ratebook.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ratebook.app.BuildConfig
import com.ratebook.app.commercial.ReleaseMetadata
import com.ratebook.app.data.backup.FullBackupData
import com.ratebook.app.data.backup.FullBackupManager
import com.ratebook.app.data.backup.FullBackupParseResult
import com.ratebook.app.data.csv.CsvBackupManager
import com.ratebook.app.data.database.RateBookDatabase
import com.ratebook.app.data.repository.RateBookRepository
import com.ratebook.app.data.repository.SettingsPreferences
import com.ratebook.app.domain.models.CsvImportPreview
import com.ratebook.app.domain.models.Product
import com.ratebook.app.domain.models.ProductWithLatestPurchase
import com.ratebook.app.domain.models.PurchaseRecord
import com.ratebook.app.domain.models.PurchaseUnit
import com.ratebook.app.domain.usecases.ProductSearchMatcher
import com.ratebook.app.licensing.DeviceKeyManager
import com.ratebook.app.licensing.LicenseStore
import com.ratebook.app.licensing.LicenseVerificationResult
import com.ratebook.app.licensing.LicenseVerifier
import com.ratebook.app.licensing.VerifiedEntitlement
import com.ratebook.app.ui.theme.RateBookThemeStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RateBookViewModel(application: Application) : AndroidViewModel(application) {

    private val db = RateBookDatabase.getInstance(application)
    private val repository = RateBookRepository(db)
    private val prefs = SettingsPreferences(application)
    private val licenseStore = LicenseStore(application)

    val releaseMetadata: ReleaseMetadata = ReleaseMetadata.create(
        versionName = BuildConfig.VERSION_NAME,
        buildNumber = BuildConfig.VERSION_CODE,
        buildDateUtc = BuildConfig.BUILD_DATE_UTC,
        rawReleaseDate = BuildConfig.RELEASE_DATE,
        commitSha = BuildConfig.GIT_COMMIT_SHA,
        isDebugBuild = BuildConfig.DEBUG
    )

    private val deviceCodeResult: Result<String> = runCatching {
        DeviceKeyManager.getOrCreateDeviceCode()
    }
    val deviceCode: String = deviceCodeResult.getOrElse { "KEYSTORE-UNAVAILABLE" }

    private val _verifiedEntitlement = MutableStateFlow<VerifiedEntitlement?>(null)
    val verifiedEntitlement: StateFlow<VerifiedEntitlement?> = _verifiedEntitlement.asStateFlow()

    private val _activationError = MutableStateFlow<String?>(null)
    val activationError: StateFlow<String?> = _activationError.asStateFlow()

    private val _fullBackupPreview = MutableStateFlow<FullBackupData?>(null)
    val fullBackupPreview: StateFlow<FullBackupData?> = _fullBackupPreview.asStateFlow()

    init {
        if (deviceCodeResult.isFailure) {
            _activationError.value =
                "Device security keystore unavailable. Restart your phone or contact NEXOLVE."
        } else {
            val savedToken = licenseStore.getSavedToken()
            if (!savedToken.isNullOrBlank()) {
                when (val result = LicenseVerifier.verify(savedToken, deviceCode)) {
                    is LicenseVerificationResult.Valid -> _verifiedEntitlement.value = result.entitlement
                    is LicenseVerificationResult.Invalid -> _activationError.value = result.reason
                }
            }
        }
    }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _showArchivedInProducts = MutableStateFlow(false)
    val showArchivedInProducts: StateFlow<Boolean> = _showArchivedInProducts.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _csvImportPreview = MutableStateFlow<CsvImportPreview?>(null)
    val csvImportPreview: StateFlow<CsvImportPreview?> = _csvImportPreview.asStateFlow()

    val allProductsWithLatest: StateFlow<List<ProductWithLatestPurchase>> =
        repository.observeProductsWithLatestPurchase()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val searchResults: StateFlow<List<ProductWithLatestPurchase>> =
        combine(allProductsWithLatest, _searchQuery) { items, query ->
            ProductSearchMatcher.filterAndRank(items, query, includeArchived = false)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val managedProducts: StateFlow<List<ProductWithLatestPurchase>> =
        combine(allProductsWithLatest, _showArchivedInProducts) { items, includeArchived ->
            if (includeArchived) items else items.filter { !it.product.isArchived }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val hasDemoData: StateFlow<Boolean> = repository.observeHasDemoData()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val lastBackupMillis: StateFlow<Long> = prefs.lastBackupMillis
    val appLockEnabled: StateFlow<Boolean> = prefs.appLockEnabled
    val themeStyle: StateFlow<RateBookThemeStyle> = prefs.themeStyle
    val hasSeenWelcome: StateFlow<Boolean> = prefs.hasSeenWelcome

    fun markWelcomeSeen() {
        prefs.markWelcomeSeen()
    }

    fun activateWithKey(rawKey: String) {
        if (deviceCodeResult.isFailure) {
            _activationError.value =
                "Device security keystore unavailable. Cannot bind licence on this device."
            return
        }
        when (val result = LicenseVerifier.verify(rawKey, deviceCode)) {
            is LicenseVerificationResult.Valid -> {
                licenseStore.saveToken(rawKey)
                _verifiedEntitlement.value = result.entitlement
                _activationError.value = null
                _statusMessage.value = "RateBook activated (${result.entitlement.planId.uppercase()})"
            }
            is LicenseVerificationResult.Invalid -> {
                _activationError.value = result.reason
            }
        }
    }

    fun notifyMessage(message: String) {
        _statusMessage.value = message
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleShowArchivedProducts(show: Boolean) {
        _showArchivedInProducts.value = show
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun observeProductHistory(productId: Long): Flow<List<PurchaseRecord>> =
        repository.observePurchasesForProduct(productId)

    fun saveProduct(product: Product, onSaved: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val id = repository.saveProduct(product)
            _statusMessage.value = if (product.id == 0L) "Product added" else "Product updated"
            onSaved(id)
        }
    }

    fun setProductArchived(productId: Long, archived: Boolean) {
        viewModelScope.launch {
            repository.setProductArchived(productId, archived)
            _statusMessage.value = if (archived) "Product archived" else "Product restored"
        }
    }

    fun addPurchase(
        productId: Long,
        purchaseDateEpochDay: Long,
        costPaise: Long,
        unit: PurchaseUnit,
        supplierName: String,
        invoiceRef: String,
        notes: String,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.addPurchase(
                productId = productId,
                purchaseDateEpochDay = purchaseDateEpochDay,
                costPaise = costPaise,
                unit = unit,
                supplierName = supplierName,
                invoiceRef = invoiceRef,
                notes = notes
            )
            _statusMessage.value = "Purchase recorded"
            onSaved()
        }
    }

    fun createProductAndAddPurchase(
        product: Product,
        purchaseDateEpochDay: Long,
        costPaise: Long,
        unit: PurchaseUnit,
        supplierName: String,
        invoiceRef: String,
        notes: String,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.createProductAndAddPurchase(
                product = product,
                purchaseDateEpochDay = purchaseDateEpochDay,
                costPaise = costPaise,
                unit = unit,
                supplierName = supplierName,
                invoiceRef = invoiceRef,
                notes = notes
            )
            _statusMessage.value = "Product & purchase recorded"
            onSaved()
        }
    }

    fun invalidatePurchase(recordId: Long, reason: String) {
        viewModelScope.launch {
            repository.invalidatePurchase(recordId, reason)
            _statusMessage.value = "Marked incorrect (history preserved)"
        }
    }

    fun loadDemoData() {
        viewModelScope.launch {
            repository.loadDemoDataset()
            _statusMessage.value = "Loaded 20 illustrative demo products"
        }
    }

    fun clearDemoData() {
        viewModelScope.launch {
            repository.clearDemoDataset()
            _statusMessage.value = "Demo data removed"
        }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        prefs.setAppLockEnabled(enabled)
    }

    fun setThemeStyle(style: RateBookThemeStyle) {
        prefs.setThemeStyle(style)
    }

    fun buildMerchantTemplateCsv(): String = CsvBackupManager.exportMerchantTemplateCsv()

    fun notifyTemplateExported() {
        _statusMessage.value = "Sample Excel/CSV template exported"
    }

    suspend fun buildFullBackupJson(): String =
        repository.exportFullBackup(releaseMetadata.versionName)

    fun previewFullBackupRestore(rawContent: String) {
        when (val parsed = FullBackupManager.parseAndVerifyFullBackup(rawContent)) {
            is FullBackupParseResult.Valid -> _fullBackupPreview.value = parsed.data
            is FullBackupParseResult.Invalid -> _statusMessage.value = parsed.reason
        }
    }

    fun dismissFullBackupPreview() {
        _fullBackupPreview.value = null
    }

    fun confirmFullBackupRestore() {
        val data = _fullBackupPreview.value ?: return
        viewModelScope.launch {
            val summary = repository.restoreFullBackup(data)
            _fullBackupPreview.value = null
            _statusMessage.value =
                "Restored ${summary.restoredProducts} products & ${summary.restoredPurchases} purchases"
        }
    }

    suspend fun buildProductsCsv(): String = repository.exportProductsCsv()

    suspend fun buildPurchasesCsv(): String = repository.exportPurchasesCsv()

    fun notifyBackupSuccess(label: String) {
        prefs.recordBackupNow()
        _statusMessage.value = "$label exported"
    }

    fun previewCsvImport(csvContent: String) {
        viewModelScope.launch {
            _csvImportPreview.value = repository.previewPurchasesCsvImport(csvContent)
        }
    }

    fun dismissCsvPreview() {
        _csvImportPreview.value = null
    }

    fun confirmCsvImport() {
        val preview = _csvImportPreview.value ?: return
        viewModelScope.launch {
            val result = repository.commitPurchasesCsvImport(preview)
            _csvImportPreview.value = null
            _statusMessage.value =
                "Imported ${result.importedPurchases} purchases (${result.skippedDuplicates} duplicates skipped)"
        }
    }
}
