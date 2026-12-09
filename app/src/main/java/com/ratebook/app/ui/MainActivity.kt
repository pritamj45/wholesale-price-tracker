package com.ratebook.app.ui

import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import com.ratebook.app.business.BusinessEditionProvider
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ratebook.app.ui.commercial.AboutScreen
import com.ratebook.app.ui.commercial.ActivationScreen
import com.ratebook.app.ui.commercial.PlansScreen
import com.ratebook.app.ui.commercial.WelcomeScreen
import com.ratebook.app.ui.products.ProductsScreen
import com.ratebook.app.ui.purchases.AddPurchaseScreen
import com.ratebook.app.ui.purchases.PurchaseHistoryScreen
import com.ratebook.app.ui.search.SearchScreen
import com.ratebook.app.ui.settings.SettingsScreen
import com.ratebook.app.ui.theme.RateBookTheme
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val rootViewModel: RateBookViewModel = viewModel()
            val themeStyle by rootViewModel.themeStyle.collectAsState()
            RateBookTheme(themeStyle = themeStyle) {
                RateBookRoot(activity = this, viewModel = rootViewModel)
            }
        }
    }
}

private object Routes {
    const val SEARCH = "search"
    const val PRODUCTS = "products"
    const val SETTINGS = "settings"
    const val HISTORY = "history/{productId}"
    const val ADD_PURCHASE = "add_purchase?productId={productId}"
    const val PLANS = "plans"
    const val ABOUT = "about"
    const val WELCOME = "welcome"
    const val BUSINESS = "business"
}

@Composable
private fun RateBookRoot(
    activity: FragmentActivity,
    viewModel: RateBookViewModel = viewModel()
) {
    val hasSeenWelcome by viewModel.hasSeenWelcome.collectAsState()
    val verifiedEntitlement by viewModel.verifiedEntitlement.collectAsState()
    val activationError by viewModel.activationError.collectAsState()
    val appLockEnabled by viewModel.appLockEnabled.collectAsState()

    var showPlansOverlay by remember { mutableStateOf(false) }
    var isUnlocked by remember { mutableStateOf(!appLockEnabled) }

    LaunchedEffect(appLockEnabled) {
        if (!appLockEnabled) {
            isUnlocked = true
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val statusMessage by viewModel.statusMessage.collectAsState()

    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    if (showPlansOverlay) {
        Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
            Box(modifier = Modifier.padding(padding)) {
                PlansScreen(
                    releaseMetadata = viewModel.releaseMetadata,
                    onBack = { showPlansOverlay = false },
                    onSummaryCopied = { viewModel.notifyMessage("Enquiry summary copied") }
                )
            }
        }
        return
    }

    // 1. First-launch commercial welcome (shown once, revisitable later from About/Settings)
    if (!hasSeenWelcome) {
        WelcomeScreen(
            onGetStarted = { viewModel.markWelcomeSeen() },
            onExplorePlans = {
                viewModel.markWelcomeSeen()
                showPlansOverlay = true
            }
        )
        return
    }

    // 2. Offline ECDSA device-bound activation gate
    if (verifiedEntitlement == null) {
        Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
            ActivationScreen(
                deviceCode = viewModel.deviceCode,
                errorMessage = activationError,
                onActivate = viewModel::activateWithKey,
                onExplorePlans = { showPlansOverlay = true },
                onDeviceCodeCopied = { viewModel.notifyMessage("Device code copied") },
                modifier = Modifier.padding(padding)
            )
        }
        return
    }

    // 3. Optional local biometric/device-credential app lock
    if (appLockEnabled && !isUnlocked) {
        LaunchedEffect(Unit) {
            promptDeviceUnlock(activity) { success ->
                if (success) isUnlocked = true
            }
        }
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("RateBook is locked")
                Button(onClick = {
                    promptDeviceUnlock(activity) { success ->
                        if (success) isUnlocked = true
                    }
                }) {
                    Text("Unlock")
                }
            }
        }
        return
    }

    val navController = rememberNavController()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val exportFullBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val payload = viewModel.buildFullBackupJson()
                val written = writeTextToUriSafely(context, uri, payload)
                if (written) {
                    viewModel.notifyBackupSuccess("Full backup (.ratebook)")
                } else {
                    viewModel.notifyMessage("Backup failed: could not write file")
                }
            }
        }
    }

    val restoreFullBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    input.bufferedReader(Charsets.UTF_8).readText()
                }
            }.getOrNull().orEmpty()
            viewModel.previewFullBackupRestore(content)
        }
    }

    val exportProductsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val csv = viewModel.buildProductsCsv()
                val written = writeTextToUriSafely(context, uri, csv)
                if (written) {
                    viewModel.notifyBackupSuccess("Products CSV")
                } else {
                    viewModel.notifyMessage("Export failed: could not write file")
                }
            }
        }
    }

    val exportPurchasesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val csv = viewModel.buildPurchasesCsv()
                val written = writeTextToUriSafely(context, uri, csv)
                if (written) {
                    viewModel.notifyBackupSuccess("Purchase history CSV")
                } else {
                    viewModel.notifyMessage("Export failed: could not write file")
                }
            }
        }
    }

    val downloadTemplateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            val csv = viewModel.buildMerchantTemplateCsv()
            if (writeTextToUriSafely(context, uri, csv)) {
                viewModel.notifyTemplateExported()
            } else {
                viewModel.notifyMessage("Template export failed")
            }
        }
    }

    val importPurchasesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val content = context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            }.orEmpty()
            viewModel.previewCsvImport(content)
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in listOf(Routes.SEARCH, Routes.PRODUCTS, Routes.SETTINGS)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentRoute == Routes.SEARCH,
                        onClick = {
                            navController.navigate(Routes.SEARCH) {
                                popUpTo(Routes.SEARCH) { inclusive = true }
                            }
                        },
                        icon = { Icon(Icons.Default.Search, contentDescription = null) },
                        label = { Text("Search") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.PRODUCTS,
                        onClick = {
                            navController.navigate(Routes.PRODUCTS) {
                                popUpTo(Routes.SEARCH)
                            }
                        },
                        icon = { Icon(Icons.Default.Inventory2, contentDescription = null) },
                        label = { Text("Products") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.SETTINGS,
                        onClick = {
                            navController.navigate(Routes.SETTINGS) {
                                popUpTo(Routes.SEARCH)
                            }
                        },
                        icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                        label = { Text("Settings") }
                    )
                    if (BusinessEditionProvider.bridge.isBusinessAvailable) {
                        NavigationBarItem(
                            selected = currentRoute == Routes.BUSINESS,
                            onClick = {
                                navController.navigate(Routes.BUSINESS) {
                                    popUpTo(Routes.SEARCH)
                                }
                            },
                            icon = { Icon(Icons.Default.Sync, contentDescription = null) },
                            label = { Text("Business") }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.SEARCH,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Routes.SEARCH) {
                val query by viewModel.searchQuery.collectAsState()
                val results by viewModel.searchResults.collectAsState()
                SearchScreen(
                    query = query,
                    results = results,
                    onQueryChange = viewModel::updateSearchQuery,
                    onProductClick = { productId ->
                        navController.navigate("history/$productId")
                    },
                    onAddPurchaseClick = { productId ->
                        val suffix = productId?.let { "?productId=$it" } ?: ""
                        navController.navigate("add_purchase$suffix")
                    },
                    onOpenSettingsClick = {
                        navController.navigate(Routes.SETTINGS) {
                            popUpTo(Routes.SEARCH)
                        }
                    }
                )
            }

            composable(Routes.PRODUCTS) {
                val products by viewModel.managedProducts.collectAsState()
                val showArchived by viewModel.showArchivedInProducts.collectAsState()
                ProductsScreen(
                    products = products,
                    showArchived = showArchived,
                    onToggleShowArchived = viewModel::toggleShowArchivedProducts,
                    onSaveProduct = { prod ->
                        if (BusinessEditionProvider.bridge.isBusinessAvailable) {
                            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                val res = BusinessEditionProvider.bridge.submitProductOnline(context, prod)
                                res.onSuccess {
                                    viewModel.notifyMessage("Saved to Business server. Tap Refresh to sync.")
                                }.onFailure { err ->
                                    viewModel.notifyMessage("Business write rejected: ${err.message}")
                                }
                            }
                        } else {
                            viewModel.saveProduct(prod)
                        }
                    },
                    onSetArchived = { productId, archived ->
                        if (BusinessEditionProvider.bridge.isBusinessAvailable) {
                            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                val res = BusinessEditionProvider.bridge.setProductArchivedOnline(context, productId, archived)
                                res.onSuccess {
                                    viewModel.notifyMessage("Archive updated on Business server. Tap Refresh to sync.")
                                }.onFailure { err ->
                                    viewModel.notifyMessage("Business archive rejected: ${err.message}")
                                }
                            }
                        } else {
                            viewModel.setProductArchived(productId, archived)
                        }
                    },
                    onProductClick = { productId ->
                        navController.navigate("history/$productId")
                    }
                )
            }

            composable(Routes.BUSINESS) {
                BusinessEditionProvider.bridge.BusinessTabContent(
                    onStatusMessage = viewModel::notifyMessage
                )
            }

            composable(Routes.SETTINGS) {
                val lastBackupMillis by viewModel.lastBackupMillis.collectAsState()
                val hasDemoData by viewModel.hasDemoData.collectAsState()
                val csvPreview by viewModel.csvImportPreview.collectAsState()
                val fullBackupPreview by viewModel.fullBackupPreview.collectAsState()
                val themeStyle by viewModel.themeStyle.collectAsState()
                val licenceLabel = verifiedEntitlement?.let {
                    "${it.planId.uppercase()} (${it.licenceId})"
                }
                SettingsScreen(
                    lastBackupMillis = lastBackupMillis,
                    appLockEnabled = appLockEnabled,
                    themeStyle = themeStyle,
                    hasDemoData = hasDemoData,
                    deviceCode = viewModel.deviceCode,
                    licencePlanLabel = licenceLabel,
                    csvPreview = csvPreview,
                    fullBackupPreview = fullBackupPreview,
                    onOpenPlans = { navController.navigate(Routes.PLANS) },
                    onOpenAbout = { navController.navigate(Routes.ABOUT) },
                    onExportFullBackup = {
                        exportFullBackupLauncher.launch("ratebook-backup.ratebook")
                    },
                    onRestoreFullBackup = {
                        restoreFullBackupLauncher.launch(arrayOf("*/*"))
                    },
                    onConfirmFullBackupRestore = viewModel::confirmFullBackupRestore,
                    onDismissFullBackupPreview = viewModel::dismissFullBackupPreview,
                    onExportProductsCsv = { exportProductsLauncher.launch("ratebook-products.csv") },
                    onExportPurchasesCsv = { exportPurchasesLauncher.launch("ratebook-purchases.csv") },
                    onDownloadMerchantTemplateCsv = {
                        downloadTemplateLauncher.launch("ratebook-merchant-import-template.csv")
                    },
                    onImportPurchasesCsv = {
                        importPurchasesLauncher.launch(
                            arrayOf(
                                "text/*",
                                "text/csv",
                                "text/comma-separated-values",
                                "application/csv",
                                "application/vnd.ms-excel",
                                "*/*"
                            )
                        )
                    },
                    onConfirmCsvImport = viewModel::confirmCsvImport,
                    onDismissCsvPreview = viewModel::dismissCsvPreview,
                    onSelectThemeStyle = viewModel::setThemeStyle,
                    onToggleAppLock = viewModel::setAppLockEnabled,
                    onLoadDemoData = viewModel::loadDemoData,
                    onClearDemoData = viewModel::clearDemoData
                )
            }

            composable(Routes.PLANS) {
                PlansScreen(
                    releaseMetadata = viewModel.releaseMetadata,
                    onBack = { navController.popBackStack() },
                    onSummaryCopied = { viewModel.notifyMessage("Enquiry summary copied") }
                )
            }

            composable(Routes.ABOUT) {
                val licenceLabel = verifiedEntitlement?.let {
                    "${it.planId.uppercase()} (${it.licenceId})"
                }
                AboutScreen(
                    releaseMetadata = viewModel.releaseMetadata,
                    licencePlanLabel = licenceLabel,
                    onBack = { navController.popBackStack() },
                    onOpenPlans = { navController.navigate(Routes.PLANS) },
                    onRevisitWelcome = { navController.navigate(Routes.WELCOME) }
                )
            }

            composable(Routes.WELCOME) {
                WelcomeScreen(
                    onGetStarted = { navController.popBackStack() },
                    onExplorePlans = {
                        navController.popBackStack()
                        navController.navigate(Routes.PLANS)
                    }
                )
            }

            composable(
                route = Routes.HISTORY,
                arguments = listOf(navArgument("productId") { type = NavType.LongType })
            ) { entry ->
                val productId = entry.arguments?.getLong("productId") ?: 0L
                val allProducts by viewModel.allProductsWithLatest.collectAsState()
                val product = allProducts.firstOrNull { it.product.id == productId }?.product
                val history by viewModel.observeProductHistory(productId)
                    .collectAsState(initial = emptyList())
                PurchaseHistoryScreen(
                    product = product,
                    history = history,
                    onBack = { navController.popBackStack() },
                    onAddPurchase = { id ->
                        navController.navigate("add_purchase?productId=$id")
                    },
                    onInvalidatePurchase = { purchaseId, reason ->
                        if (BusinessEditionProvider.bridge.isBusinessAvailable) {
                            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                val res = BusinessEditionProvider.bridge.invalidatePurchaseOnline(context, purchaseId, reason)
                                res.onSuccess {
                                    viewModel.notifyMessage("Invalidated on Business server. Tap Refresh to sync.")
                                }.onFailure { err ->
                                    viewModel.notifyMessage("Business invalidation rejected: ${err.message}")
                                }
                            }
                        } else {
                            viewModel.invalidatePurchase(purchaseId, reason)
                        }
                    }
                )
            }

            composable(
                route = Routes.ADD_PURCHASE,
                arguments = listOf(
                    navArgument("productId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    }
                )
            ) { entry ->
                val argId = entry.arguments?.getLong("productId") ?: -1L
                val allProducts by viewModel.allProductsWithLatest.collectAsState()
                var pendingIdempotencyKey by remember { mutableStateOf(java.util.UUID.randomUUID().toString()) }
                AddPurchaseScreen(
                    products = allProducts.map { it.product },
                    initialProductId = if (argId > 0L) argId else null,
                    onBack = { navController.popBackStack() },
                    onCreateProductAndSavePurchase = { prod, dateEpochDay, costPaise, unit, supplier, invoice, notes ->
                        if (BusinessEditionProvider.bridge.isBusinessAvailable) {
                            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                val res = BusinessEditionProvider.bridge.createProductAndPurchaseOnline(
                                    context, prod, dateEpochDay, costPaise, unit, supplier, invoice, notes, pendingIdempotencyKey
                                )
                                res.onSuccess {
                                    pendingIdempotencyKey = java.util.UUID.randomUUID().toString()
                                    viewModel.notifyMessage("Saved to Business server. Tap Refresh to sync.")
                                    scope.launch(kotlinx.coroutines.Dispatchers.Main) { navController.popBackStack() }
                                }.onFailure { err ->
                                    viewModel.notifyMessage("Business write rejected (retry keeps same key): ${err.message}")
                                }
                            }
                        } else {
                            viewModel.createProductAndAddPurchase(
                                product = prod,
                                purchaseDateEpochDay = dateEpochDay,
                                costPaise = costPaise,
                                unit = unit,
                                supplierName = supplier,
                                invoiceRef = invoice,
                                notes = notes,
                                onSaved = { navController.popBackStack() }
                            )
                        }
                    },
                    onSavePurchase = { productId, dateEpochDay, costPaise, unit, supplier, invoice, notes ->
                        if (BusinessEditionProvider.bridge.isBusinessAvailable) {
                            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                val res = BusinessEditionProvider.bridge.submitPurchaseOnline(
                                    context, productId, dateEpochDay, costPaise, unit, supplier, invoice, notes, pendingIdempotencyKey
                                )
                                res.onSuccess {
                                    pendingIdempotencyKey = java.util.UUID.randomUUID().toString()
                                    viewModel.notifyMessage("Saved to Business server. Tap Refresh to sync.")
                                    scope.launch(kotlinx.coroutines.Dispatchers.Main) { navController.popBackStack() }
                                }.onFailure { err ->
                                    viewModel.notifyMessage("Business write rejected (retry keeps same key): ${err.message}")
                                }
                            }
                        } else {
                            viewModel.addPurchase(
                                productId = productId,
                                purchaseDateEpochDay = dateEpochDay,
                                costPaise = costPaise,
                                unit = unit,
                                supplierName = supplier,
                                invoiceRef = invoice,
                                notes = notes,
                                onSaved = { navController.popBackStack() }
                            )
                        }
                    }
                )
            }
        }
    }
}

private fun promptDeviceUnlock(
    activity: FragmentActivity,
    onResult: (Boolean) -> Unit
) {
    val manager = BiometricManager.from(activity)
    val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
        BiometricManager.Authenticators.DEVICE_CREDENTIAL
    if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
        onResult(true)
        return
    }
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onResult(true)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                onResult(false)
            }
        }
    )
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Unlock RateBook")
        .setSubtitle("Verify your identity to view purchase costs")
        .setAllowedAuthenticators(authenticators)
        .build()
    prompt.authenticate(info)
}

private fun writeTextToUriSafely(
    context: android.content.Context,
    uri: android.net.Uri,
    content: String
): Boolean = try {
    val stream = context.contentResolver.openOutputStream(uri) ?: return false
    stream.use { out ->
        out.write(content.toByteArray(Charsets.UTF_8))
        out.flush()
    }
    true
} catch (_: Exception) {
    false
}
