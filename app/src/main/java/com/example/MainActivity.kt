package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.OrderRepository
import com.example.model.NotificationImport
import com.example.model.NotificationImportStatus
import com.example.model.Order
import com.example.model.OrderDraft
import com.example.model.OrderStatus
import com.example.model.SellerProfile
import com.example.model.Shop
import com.example.model.ShopCustomer
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOut
import com.example.ui.components.EmptyStateView
import com.example.ui.components.WhatsAppInboxSheet
import com.example.ui.components.WhatsAppTemplateSheet
import com.example.ui.screens.CustomerCatalogueScreen
import com.example.ui.screens.CustomerOrdersScreen
import com.example.ui.screens.CustomerShopsScreen
import com.example.ui.screens.DeliveryTabScreen
import com.example.ui.screens.OrderDetailScreen
import com.example.ui.screens.OrderFormScreen
import com.example.ui.screens.OrdersTabScreen
import com.example.ui.screens.RoleSelectionScreen
import com.example.ui.screens.SellerCatalogueScreen
import com.example.ui.screens.ShopTabScreen
import com.example.ui.screens.UnpaidTabScreen
import com.example.ui.theme.MorisOrdersTheme
import com.example.ui.viewmodel.CustomerTab
import com.example.ui.viewmodel.OrdersViewModel
import com.example.ui.viewmodel.SellerTab
import com.example.ui.viewmodel.UiState
import com.example.util.AppPermissions
import com.example.util.WhatsAppCapturePrefs
import com.example.util.WhatsAppTemplate
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MorisOrdersTheme {
                AppContent()
            }
        }
    }
}

@Composable
private fun AppContent() {
    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            MorisOrdersHome(
                currentUserId = user.uid,
                userDisplayName = user.displayName.orEmpty(),
                userEmail = user.email.orEmpty()
            )
        }
    }
}

@Composable
private fun MorisOrdersHome(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String
) {
    val viewModel: OrdersViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                OrdersViewModel(OrderRepository(db), currentUserId, userDisplayName)
            }
        }
    )

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val userProfileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val activeShop by viewModel.activeShopState.collectAsStateWithLifecycle()
    val followedShops by viewModel.followedShops.collectAsStateWithLifecycle()
    val sellerOrdersState by viewModel.sellerOrdersState.collectAsStateWithLifecycle()
    val customerOrdersState by viewModel.customerOrdersState.collectAsStateWithLifecycle()
    val itemsState by viewModel.itemsState.collectAsStateWithLifecycle()
    val customersState by viewModel.shopCustomersState.collectAsStateWithLifecycle()
    val notificationImportsState by viewModel.notificationImportsState.collectAsStateWithLifecycle()
    val sellerProfile by viewModel.sellerProfileState.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val statusFilter by viewModel.statusFilter.collectAsStateWithLifecycle()
    val unpaidMethodFilter by viewModel.unpaidMethodFilter.collectAsStateWithLifecycle()
    val packedOnlyDelivery by viewModel.packedOnlyDelivery.collectAsStateWithLifecycle()
    val cart by viewModel.cart.collectAsStateWithLifecycle()

    val loadedUserProfile = (userProfileState as? UiState.Success)?.data
    LaunchedEffect(loadedUserProfile, currentUserId) {
        val isSeller = loadedUserProfile?.parsedRole == UserRole.SELLER &&
            !loadedUserProfile.ownedShopId.isBlank()
        WhatsAppCapturePrefs.syncSellerSession(
            context = context,
            isSeller = isSeller,
            ownerUid = currentUserId,
            activeShopId = if (isSeller) loadedUserProfile?.ownedShopId.orEmpty() else ""
        )
    }

    var showCreateShopModal by rememberSaveable { mutableStateOf(false) }
    var promptedPermissions by rememberSaveable { mutableStateOf(false) }
    val missingPermissions = remember(context, promptedPermissions) {
        AppPermissions.missingRuntimePermissions(context)
    }
    val showPermissionsDialog = !promptedPermissions && missingPermissions.isNotEmpty()
    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        promptedPermissions = true
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val doSignOut: () -> Unit = {
        WhatsAppCapturePrefs.clearSession(context)
        signOut(credentialManager, scope)
    }

    if (showPermissionsDialog) {
        AlertDialog(
            onDismissRequest = { promptedPermissions = true },
            title = { Text("Allow phone permissions") },
            text = {
                Text(
                    buildString {
                        append("Moris Orders needs permission to ")
                        if (AppPermissions.needsLegacyStorageWritePermission()) {
                            append("write exported delivery lists and CSV backups to your phone, and ")
                        }
                        append("show notifications when files are saved or orders update. ")
                        if (!AppPermissions.needsLegacyStorageWritePermission()) {
                            append("When saving files, Android will also ask you to choose a folder safely.")
                        }
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val toRequest = AppPermissions.missingRuntimePermissions(context)
                        if (toRequest.isNotEmpty()) {
                            permissionsLauncher.launch(toRequest.toTypedArray())
                        } else {
                            promptedPermissions = true
                        }
                    },
                    modifier = Modifier.testTag("grant_permissions_button")
                ) {
                    Text("Allow")
                }
            },
            dismissButton = {
                TextButton(onClick = { promptedPermissions = true }) {
                    Text("Not now")
                }
            }
        )
    }

    when (val profileState = userProfileState) {
        UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        is UiState.Error -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyStateView(
                    title = "Could not load your account",
                    subtitle = profileState.message,
                    actionLabel = stringResource(R.string.action_sign_out),
                    onAction = doSignOut
                )
            }
        }

        is UiState.Success -> {
            val userProfile = profileState.data
            val needsRoleSetup = userProfile == null ||
                (userProfile.parsedRole == UserRole.SELLER && userProfile.ownedShopId.isBlank()) ||
                (userProfile.parsedRole == UserRole.CUSTOMER && userProfile.followedShopIds.isEmpty())

            if (showCreateShopModal) {
                LaunchedEffect(userProfile?.ownedShopId) {
                    if (!userProfile?.ownedShopId.isNullOrBlank()) {
                        showCreateShopModal = false
                    }
                }
                BackHandler { showCreateShopModal = false }
                RoleSelectionScreen(
                    userDisplayName = userDisplayName,
                    isSaving = isSaving,
                    initialMode = "SELLER",
                    onCreateShop = { name, phone, juice, onError ->
                        viewModel.createShop(name, phone, juice) { msg ->
                            onError(msg)
                        }
                    },
                    onJoinShop = { code, onError ->
                        viewModel.joinShopByCode(
                            code = code,
                            onSuccess = { showCreateShopModal = false },
                            onError = onError
                        )
                    },
                    onSignOut = doSignOut
                )
            } else if (needsRoleSetup) {
                RoleSelectionScreen(
                    userDisplayName = userDisplayName,
                    isSaving = isSaving,
                    initialMode = if (userProfile?.parsedRole == UserRole.SELLER) "SELLER" else null,
                    onCreateShop = { name, phone, juice, onError ->
                        viewModel.createShop(name, phone, juice, onError)
                    },
                    onJoinShop = { code, onError ->
                        viewModel.joinShopByCode(code = code, onError = onError)
                    },
                    onSignOut = doSignOut
                )
            } else if (userProfile.parsedRole == UserRole.SELLER) {
                SellerShell(
                    userDisplayName = userDisplayName,
                    userEmail = userEmail,
                    activeShop = activeShop,
                    sellerProfile = sellerProfile,
                    ordersState = sellerOrdersState,
                    itemsState = itemsState,
                    customersState = customersState,
                    notificationImportsState = notificationImportsState,
                    isSaving = isSaving,
                    searchQuery = searchQuery,
                    statusFilter = statusFilter,
                    unpaidMethodFilter = unpaidMethodFilter,
                    packedOnlyDelivery = packedOnlyDelivery,
                    snackbarHostState = snackbarHostState,
                    onSearchChange = viewModel::updateSearchQuery,
                    onStatusFilterChange = viewModel::updateStatusFilter,
                    onUnpaidMethodFilterChange = viewModel::updateUnpaidMethodFilter,
                    onTogglePackedOnly = viewModel::togglePackedOnlyDelivery,
                    onSaveOrder = viewModel::saveOrder,
                    onUpdateOrderStatus = viewModel::updateOrderStatus,
                    onMarkPaidInFull = viewModel::markOrderPaidInFull,
                    onRecordPartialPayment = viewModel::recordPartialPayment,
                    onDeleteOrder = viewModel::deleteOrder,
                    onSaveShopSettings = viewModel::saveShopSettings,
                    onSaveCatalogueItem = viewModel::saveCatalogueItem,
                    onToggleItemStock = viewModel::toggleItemStock,
                    onDeleteItem = viewModel::deleteItem,
                    onRemoveCustomer = viewModel::removeCustomer,
                    onApproveImport = viewModel::approveNotificationImport,
                    onDismissImport = viewModel::dismissNotificationImport,
                    onSwitchToCustomer = { viewModel.switchRole(UserRole.CUSTOMER) },
                    onSignOut = doSignOut
                )
            } else {
                CustomerShell(
                    userProfile = userProfile,
                    activeShop = activeShop,
                    followedShops = followedShops,
                    itemsState = itemsState,
                    customerOrdersState = customerOrdersState,
                    cart = cart,
                    userDisplayName = userDisplayName,
                    isSaving = isSaving,
                    snackbarHostState = snackbarHostState,
                    onUpdateCart = viewModel::updateCartQuantity,
                    onPlaceOrder = viewModel::placeCustomerOrder,
                    onSelectShop = viewModel::switchActiveShop,
                    onJoinShop = { code, onError ->
                        viewModel.joinShopByCode(code = code, onError = onError)
                    },
                    onLeaveShop = viewModel::leaveShop,
                    onSwitchToSeller = {
                        if (userProfile.ownedShopId.isNotBlank()) {
                            viewModel.switchRole(UserRole.SELLER)
                        } else {
                            showCreateShopModal = true
                        }
                    },
                    onSignOut = doSignOut
                )
            }
        }
    }
}

@Composable
private fun SellerShell(
    userDisplayName: String,
    userEmail: String,
    activeShop: Shop?,
    sellerProfile: SellerProfile,
    ordersState: UiState<List<Order>>,
    itemsState: UiState<List<com.example.model.CatalogueItem>>,
    customersState: UiState<List<ShopCustomer>>,
    notificationImportsState: UiState<List<NotificationImport>>,
    isSaving: Boolean,
    searchQuery: String,
    statusFilter: OrderStatus?,
    unpaidMethodFilter: com.example.model.PaymentMethod?,
    packedOnlyDelivery: Boolean,
    snackbarHostState: SnackbarHostState,
    onSearchChange: (String) -> Unit,
    onStatusFilterChange: (OrderStatus?) -> Unit,
    onUnpaidMethodFilterChange: (com.example.model.PaymentMethod?) -> Unit,
    onTogglePackedOnly: (Boolean) -> Unit,
    onSaveOrder: (OrderDraft, () -> Unit) -> Unit,
    onUpdateOrderStatus: (Order, OrderStatus) -> Unit,
    onMarkPaidInFull: (Order) -> Unit,
    onRecordPartialPayment: (Order, Long) -> Unit,
    onDeleteOrder: (Order, () -> Unit) -> Unit,
    onSaveShopSettings: (String, String, String) -> Unit,
    onSaveCatalogueItem: (com.example.model.CatalogueItemDraft, () -> Unit) -> Unit,
    onToggleItemStock: (com.example.model.CatalogueItem) -> Unit,
    onDeleteItem: (com.example.model.CatalogueItem) -> Unit,
    onRemoveCustomer: (ShopCustomer) -> Unit,
    onApproveImport: (NotificationImport, OrderDraft, () -> Unit) -> Unit,
    onDismissImport: (NotificationImport) -> Unit,
    onSwitchToCustomer: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var currentTabName by rememberSaveable { mutableStateOf(SellerTab.ORDERS.name) }
    val currentTab = SellerTab.entries.firstOrNull { it.name == currentTabName } ?: SellerTab.ORDERS

    var activeDetailOrderId by rememberSaveable { mutableStateOf<String?>(null) }
    var formDraft by remember { mutableStateOf<OrderDraft?>(null) }
    var whatsAppSheetTarget by remember { mutableStateOf<Pair<Order, WhatsAppTemplate>?>(null) }
    var showWhatsAppInbox by rememberSaveable { mutableStateOf(false) }
    var isListenerEnabled by remember { mutableStateOf(WhatsAppCapturePrefs.isNotificationListenerEnabled(context)) }
    var isCapturePaused by remember { mutableStateOf(WhatsAppCapturePrefs.isPaused(context)) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isListenerEnabled = WhatsAppCapturePrefs.isNotificationListenerEnabled(context)
                isCapturePaused = WhatsAppCapturePrefs.isPaused(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val openWhatsAppInbox: () -> Unit = {
        isListenerEnabled = WhatsAppCapturePrefs.isNotificationListenerEnabled(context)
        isCapturePaused = WhatsAppCapturePrefs.isPaused(context)
        showWhatsAppInbox = true
    }

    val effectiveProfile = remember(sellerProfile, activeShop) {
        SellerProfile(
            ownerUid = sellerProfile.ownerUid.ifBlank { activeShop?.ownerUid.orEmpty() },
            shopName = sellerProfile.shopName.ifBlank { activeShop?.shopName.orEmpty() },
            sellerPhone = sellerProfile.sellerPhone.ifBlank { activeShop?.sellerPhone.orEmpty() },
            juiceNumber = sellerProfile.juiceNumber.ifBlank { activeShop?.juiceNumber.orEmpty() }
        )
    }

    val allOrders = (ordersState as? UiState.Success)?.data.orEmpty()
    val allCatalogueItems = (itemsState as? UiState.Success)?.data.orEmpty()
    val allImports = (notificationImportsState as? UiState.Success)?.data.orEmpty()
    val pendingImportsCount = allImports.count { it.parsedStatus == NotificationImportStatus.DRAFT_REVIEW }
    val unpaidCount = allOrders.count { it.amountOwedRs > 0L }
    val deliveryCount = allOrders.count {
        it.parsedStatus != OrderStatus.DELIVERED && it.parsedStatus != OrderStatus.CANCELLED
    }
    val detailOrder = activeDetailOrderId?.let { id -> allOrders.firstOrNull { it.id == id } }

    when {
        formDraft != null -> {
            OrderFormScreen(
                initialDraft = formDraft!!,
                isSaving = isSaving,
                onSave = { draft ->
                    onSaveOrder(draft) { formDraft = null }
                },
                onBack = { formDraft = null }
            )
        }

        detailOrder != null -> {
            OrderDetailScreen(
                order = detailOrder,
                onBack = { activeDetailOrderId = null },
                onEdit = {
                    formDraft = OrderDraft(
                        id = detailOrder.id,
                        customerName = detailOrder.customerName,
                        phone = detailOrder.phone,
                        address = detailOrder.address,
                        area = detailOrder.area,
                        items = detailOrder.items,
                        amountRs = detailOrder.amountRs,
                        amountPaidRs = detailOrder.amountPaidRs,
                        status = detailOrder.parsedStatus,
                        paymentMethod = detailOrder.parsedPaymentMethod,
                        source = detailOrder.parsedSource,
                        notes = detailOrder.notes
                    )
                },
                onDelete = {
                    onDeleteOrder(detailOrder) { activeDetailOrderId = null }
                },
                onStatusChange = { status -> onUpdateOrderStatus(detailOrder, status) },
                onMarkPaid = { onMarkPaidInFull(detailOrder) },
                onRecordPartial = { paid -> onRecordPartialPayment(detailOrder, paid) },
                onWhatsAppClick = {
                    whatsAppSheetTarget = detailOrder to defaultTemplateFor(detailOrder)
                }
            )
        }

        else -> {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    floatingActionButton = {
                        if (currentTab == SellerTab.ORDERS || currentTab == SellerTab.UNPAID) {
                            ExtendedFloatingActionButton(
                                onClick = { formDraft = OrderDraft() },
                                shape = RoundedCornerShape(18.dp),
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                                text = { Text(stringResource(R.string.action_new_order)) },
                                modifier = Modifier.testTag("fab_new_order")
                            )
                        }
                    },
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 3.dp
                            ) {
                                SellerTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    val badgeCount = when (tab) {
                                        SellerTab.ORDERS -> pendingImportsCount
                                        SellerTab.UNPAID -> unpaidCount
                                        SellerTab.DELIVERY -> deliveryCount
                                        else -> 0
                                    }
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentTabName = tab.name },
                                        icon = { SellerTabIcon(tab, selected, badgeCount) },
                                        label = { Text(tab.label, maxLines = 1) },
                                        colors = NavigationBarItemDefaults.colors(
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            selectedTextColor = MaterialTheme.colorScheme.primary
                                        ),
                                        modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                            ) {
                                SellerTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    val badgeCount = when (tab) {
                                        SellerTab.ORDERS -> pendingImportsCount
                                        SellerTab.UNPAID -> unpaidCount
                                        SellerTab.DELIVERY -> deliveryCount
                                        else -> 0
                                    }
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { currentTabName = tab.name },
                                        icon = { SellerTabIcon(tab, selected, badgeCount) },
                                        label = { Text(tab.label) },
                                        modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            when (currentTab) {
                                SellerTab.ORDERS -> OrdersTabScreen(
                                    ordersState = ordersState,
                                    profile = effectiveProfile,
                                    activeShop = activeShop,
                                    searchQuery = searchQuery,
                                    statusFilter = statusFilter,
                                    pendingImportsCount = pendingImportsCount,
                                    onOpenWhatsAppInbox = openWhatsAppInbox,
                                    onSearchChange = onSearchChange,
                                    onStatusFilterChange = onStatusFilterChange,
                                    onOrderClick = { activeDetailOrderId = it.id },
                                    onWhatsAppClick = { order ->
                                        whatsAppSheetTarget = order to defaultTemplateFor(order)
                                    },
                                    onAdvanceStatus = onUpdateOrderStatus,
                                    onAddOrderClick = { formDraft = OrderDraft() }
                                )

                                SellerTab.CATALOGUE -> SellerCatalogueScreen(
                                    itemsState = itemsState,
                                    isSaving = isSaving,
                                    onSaveItem = onSaveCatalogueItem,
                                    onToggleStock = onToggleItemStock,
                                    onDeleteItem = onDeleteItem
                                )

                                SellerTab.UNPAID -> UnpaidTabScreen(
                                    ordersState = ordersState,
                                    methodFilter = unpaidMethodFilter,
                                    onMethodFilterChange = onUnpaidMethodFilterChange,
                                    onOrderClick = { activeDetailOrderId = it.id },
                                    onMarkPaid = onMarkPaidInFull,
                                    onRecordPartial = onRecordPartialPayment,
                                    onSendReminder = { order ->
                                        whatsAppSheetTarget = order to WhatsAppTemplate.PAYMENT_REMINDER
                                    }
                                )

                                SellerTab.DELIVERY -> DeliveryTabScreen(
                                    ordersState = ordersState,
                                    profile = effectiveProfile,
                                    packedOnly = packedOnlyDelivery,
                                    onTogglePackedOnly = onTogglePackedOnly,
                                    onOrderClick = { activeDetailOrderId = it.id },
                                    onMarkDelivered = { order ->
                                        onUpdateOrderStatus(order, OrderStatus.DELIVERED)
                                    },
                                    onWhatsAppOnTheWay = { order ->
                                        whatsAppSheetTarget = order to WhatsAppTemplate.ON_THE_WAY
                                    }
                                )

                                SellerTab.SHOP -> ShopTabScreen(
                                    userDisplayName = userDisplayName,
                                    userEmail = userEmail,
                                    profile = effectiveProfile,
                                    activeShop = activeShop,
                                    orders = allOrders,
                                    customersState = customersState,
                                    pendingImportsCount = pendingImportsCount,
                                    isSaving = isSaving,
                                    onOpenWhatsAppInbox = openWhatsAppInbox,
                                    onSaveProfile = onSaveShopSettings,
                                    onRemoveCustomer = onRemoveCustomer,
                                    onSwitchToCustomer = onSwitchToCustomer,
                                    onSignOutClick = onSignOut
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    whatsAppSheetTarget?.let { (order, template) ->
        WhatsAppTemplateSheet(
            order = order,
            profile = effectiveProfile,
            initialTemplate = template,
            onDismiss = { whatsAppSheetTarget = null }
        )
    }

    if (showWhatsAppInbox) {
        WhatsAppInboxSheet(
            imports = allImports,
            catalogueItems = allCatalogueItems,
            isSaving = isSaving,
            isListenerEnabled = isListenerEnabled,
            isCapturePaused = isCapturePaused,
            onOpenSettings = { WhatsAppCapturePrefs.openNotificationListenerSettings(context) },
            onApprove = onApproveImport,
            onDismissDraft = onDismissImport,
            onDismissSheet = { showWhatsAppInbox = false }
        )
    }
}

@Composable
private fun CustomerShell(
    userProfile: UserProfile,
    activeShop: Shop?,
    followedShops: List<Shop>,
    itemsState: UiState<List<com.example.model.CatalogueItem>>,
    customerOrdersState: UiState<List<Order>>,
    cart: Map<String, Int>,
    userDisplayName: String,
    isSaving: Boolean,
    snackbarHostState: SnackbarHostState,
    onUpdateCart: (String, Int) -> Unit,
    onPlaceOrder: (
        customerName: String,
        phone: String,
        address: String,
        area: String,
        itemsSummary: String,
        totalRs: Long,
        paymentMethod: com.example.model.PaymentMethod,
        notes: String,
        onSuccess: () -> Unit
    ) -> Unit,
    onSelectShop: (String) -> Unit,
    onJoinShop: (String, onError: (String) -> Unit) -> Unit,
    onLeaveShop: (Shop) -> Unit,
    onSwitchToSeller: () -> Unit,
    onSignOut: () -> Unit
) {
    var currentTabName by rememberSaveable { mutableStateOf(CustomerTab.CATALOGUE.name) }
    val currentTab = CustomerTab.entries.firstOrNull { it.name == currentTabName } ?: CustomerTab.CATALOGUE
    val myOrdersCount = (customerOrdersState as? UiState.Success)?.data?.count {
        it.parsedStatus != OrderStatus.DELIVERED && it.parsedStatus != OrderStatus.CANCELLED
    } ?: 0

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp
                    ) {
                        CustomerTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            val badge = if (tab == CustomerTab.MY_ORDERS) myOrdersCount else 0
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTabName = tab.name },
                                icon = { CustomerTabIcon(tab, selected, badge) },
                                label = { Text(tab.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.testTag("customer_nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                    ) {
                        CustomerTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            val badge = if (tab == CustomerTab.MY_ORDERS) myOrdersCount else 0
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTabName = tab.name },
                                icon = { CustomerTabIcon(tab, selected, badge) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("customer_nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentTab) {
                        CustomerTab.CATALOGUE -> CustomerCatalogueScreen(
                            activeShop = activeShop,
                            itemsState = itemsState,
                            cart = cart,
                            userDisplayName = userDisplayName,
                            isSaving = isSaving,
                            onUpdateCart = onUpdateCart,
                            onPlaceOrder = onPlaceOrder,
                            onGoToShops = { currentTabName = CustomerTab.SHOPS.name }
                        )

                        CustomerTab.MY_ORDERS -> CustomerOrdersScreen(
                            activeShop = activeShop,
                            ordersState = customerOrdersState
                        )

                        CustomerTab.SHOPS -> CustomerShopsScreen(
                            followedShops = followedShops,
                            activeShopId = activeShop?.id ?: userProfile.activeShopId,
                            isSaving = isSaving,
                            hasOwnedShop = userProfile.ownedShopId.isNotBlank(),
                            onSelectShop = { shopId ->
                                onSelectShop(shopId)
                                currentTabName = CustomerTab.CATALOGUE.name
                            },
                            onJoinShop = onJoinShop,
                            onLeaveShop = onLeaveShop,
                            onSwitchToSeller = onSwitchToSeller,
                            onSignOut = onSignOut
                        )
                    }
                }
            }
        }
    }
}

private fun defaultTemplateFor(order: Order): WhatsAppTemplate = when (order.parsedStatus) {
    OrderStatus.NEW -> if (order.amountOwedRs > 0L) WhatsAppTemplate.ORDER_CONFIRMED else WhatsAppTemplate.PACKED_READY
    OrderStatus.PAID -> WhatsAppTemplate.PACKED_READY
    OrderStatus.PACKED -> WhatsAppTemplate.ON_THE_WAY
    OrderStatus.DELIVERED -> WhatsAppTemplate.DELIVERED_THANKS
    OrderStatus.CANCELLED -> WhatsAppTemplate.ORDER_CONFIRMED
}

@Composable
private fun SellerTabIcon(
    tab: SellerTab,
    selected: Boolean,
    badgeCount: Int
) {
    val icon = when (tab) {
        SellerTab.ORDERS -> if (selected) Icons.Filled.ReceiptLong else Icons.Outlined.ReceiptLong
        SellerTab.CATALOGUE -> if (selected) Icons.Filled.Inventory2 else Icons.Outlined.Inventory2
        SellerTab.UNPAID -> if (selected) Icons.Filled.AccountBalanceWallet else Icons.Outlined.AccountBalanceWallet
        SellerTab.DELIVERY -> if (selected) Icons.Filled.LocalShipping else Icons.Outlined.LocalShipping
        SellerTab.SHOP -> if (selected) Icons.Filled.Storefront else Icons.Outlined.Storefront
    }
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = if (tab == SellerTab.UNPAID) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                ) {
                    Text(if (badgeCount > 99) "99+" else badgeCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = tab.label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = tab.label)
    }
}

@Composable
private fun CustomerTabIcon(
    tab: CustomerTab,
    selected: Boolean,
    badgeCount: Int
) {
    val icon = when (tab) {
        CustomerTab.CATALOGUE -> if (selected) Icons.Filled.ShoppingBag else Icons.Outlined.ShoppingBag
        CustomerTab.MY_ORDERS -> if (selected) Icons.Filled.ReceiptLong else Icons.Outlined.ReceiptLong
        CustomerTab.SHOPS -> if (selected) Icons.Filled.Storefront else Icons.Outlined.Storefront
    }
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge(containerColor = MaterialTheme.colorScheme.primary) {
                    Text(if (badgeCount > 99) "99+" else badgeCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = tab.label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = tab.label)
    }
}
