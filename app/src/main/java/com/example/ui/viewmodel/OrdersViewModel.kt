package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.OrderRepository
import com.example.model.CatalogueItem
import com.example.model.CatalogueItemDraft
import com.example.model.NotificationImport
import com.example.model.Order
import com.example.model.OrderDraft
import com.example.model.OrderStatus
import com.example.model.PaymentMethod
import com.example.model.SellerProfile
import com.example.model.Shop
import com.example.model.ShopCustomer
import com.example.model.UserProfile
import com.example.model.UserRole
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class SellerTab(val label: String) {
    ORDERS("Orders"),
    CATALOGUE("Items"),
    UNPAID("Unpaid"),
    DELIVERY("Delivery"),
    SHOP("Shop")
}

enum class CustomerTab(val label: String) {
    CATALOGUE("Shop"),
    MY_ORDERS("My Orders"),
    SHOPS("Shops")
}

@OptIn(ExperimentalCoroutinesApi::class)
class OrdersViewModel(
    private val repository: OrderRepository,
    private val currentUserId: String,
    private val userDisplayName: String
) : ViewModel() {

    val userProfileState: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catchFirestore("user profile")
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private val activeShopIdFlow: Flow<String?> = userProfileState
        .map { state ->
            val profile = (state as? UiState.Success)?.data ?: return@map null
            when (profile.parsedRole) {
                UserRole.SELLER -> profile.ownedShopId.ifBlank { null }
                UserRole.CUSTOMER -> profile.activeShopId.ifBlank { profile.followedShopIds.firstOrNull() }
            }
        }
        .distinctUntilChanged()

    val activeShopState: StateFlow<Shop?> = activeShopIdFlow
        .flatMapLatest { shopId ->
            if (shopId.isNullOrBlank()) flowOf(null)
            else repository.observeShop(shopId, currentUserId)
                .catch { error ->
                    val fe = unwrapFirestoreError(error)
                    if (fe == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing shop $shopId", fe ?: error)
                    emit(null)
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    private val _followedShops = MutableStateFlow<List<Shop>>(emptyList())
    val followedShops: StateFlow<List<Shop>> = _followedShops.asStateFlow()

    val sellerOrdersState: StateFlow<UiState<List<Order>>> = userProfileState
        .map { state ->
            val profile = (state as? UiState.Success)?.data
            if (profile?.parsedRole == UserRole.SELLER && profile.ownedShopId.isNotBlank()) {
                profile.ownedShopId
            } else null
        }
        .distinctUntilChanged()
        .flatMapLatest { shopId ->
            if (shopId == null) flowOf<UiState<List<Order>>>(UiState.Success(emptyList()))
            else repository.observeSellerOrders(shopId, currentUserId)
                .map<List<Order>, UiState<List<Order>>> { UiState.Success(it) }
                .catchFirestore("seller orders")
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val customerOrdersState: StateFlow<UiState<List<Order>>> = userProfileState
        .map { state ->
            val profile = (state as? UiState.Success)?.data
            val shopId = profile?.activeShopId?.ifBlank { profile.followedShopIds.firstOrNull().orEmpty() }
            if (profile?.parsedRole == UserRole.CUSTOMER && !shopId.isNullOrBlank() && shopId in profile.followedShopIds) {
                shopId
            } else null
        }
        .distinctUntilChanged()
        .flatMapLatest { shopId ->
            if (shopId == null) flowOf<UiState<List<Order>>>(UiState.Success(emptyList()))
            else repository.observeCustomerOrders(shopId, currentUserId)
                .map<List<Order>, UiState<List<Order>>> { UiState.Success(it) }
                .catchFirestore("customer orders")
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val itemsState: StateFlow<UiState<List<CatalogueItem>>> = activeShopIdFlow
        .flatMapLatest { shopId ->
            if (shopId.isNullOrBlank()) flowOf<UiState<List<CatalogueItem>>>(UiState.Success(emptyList()))
            else repository.observeItems(shopId, currentUserId)
                .map<List<CatalogueItem>, UiState<List<CatalogueItem>>> { UiState.Success(it) }
                .catchFirestore("catalogue items")
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val shopCustomersState: StateFlow<UiState<List<ShopCustomer>>> = userProfileState
        .map { state ->
            val profile = (state as? UiState.Success)?.data
            if (profile?.parsedRole == UserRole.SELLER && profile.ownedShopId.isNotBlank()) {
                profile.ownedShopId
            } else null
        }
        .distinctUntilChanged()
        .flatMapLatest { shopId ->
            if (shopId == null) flowOf<UiState<List<ShopCustomer>>>(UiState.Success(emptyList()))
            else repository.observeShopCustomers(shopId, currentUserId)
                .map<List<ShopCustomer>, UiState<List<ShopCustomer>>> { UiState.Success(it) }
                .catchFirestore("shop customers")
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val sellerProfileState: StateFlow<SellerProfile> = userProfileState
        .map { state ->
            val profile = (state as? UiState.Success)?.data
            if (profile?.parsedRole == UserRole.SELLER && profile.ownedShopId.isNotBlank()) {
                profile.ownedShopId
            } else null
        }
        .distinctUntilChanged()
        .flatMapLatest { shopId ->
            if (shopId == null) flowOf(SellerProfile())
            else repository.observeSellerProfile(shopId, currentUserId)
                .catch { error ->
                    val fe = unwrapFirestoreError(error)
                    if (fe == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing seller profile", fe ?: error)
                    emit(SellerProfile())
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = SellerProfile()
        )

    val notificationImportsState: StateFlow<UiState<List<NotificationImport>>> = userProfileState
        .map { state ->
            val profile = (state as? UiState.Success)?.data
            if (profile?.parsedRole == UserRole.SELLER && profile.ownedShopId.isNotBlank()) {
                profile.ownedShopId
            } else null
        }
        .distinctUntilChanged()
        .flatMapLatest { shopId ->
            if (shopId == null) flowOf<UiState<List<NotificationImport>>>(UiState.Success(emptyList()))
            else repository.observeNotificationImports(shopId, currentUserId)
                .map<List<NotificationImport>, UiState<List<NotificationImport>>> { UiState.Success(it) }
                .catchFirestore("WhatsApp inbox")
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    // Filter state preserved across config changes
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _statusFilter = MutableStateFlow<OrderStatus?>(null)
    val statusFilter: StateFlow<OrderStatus?> = _statusFilter.asStateFlow()

    private val _unpaidMethodFilter = MutableStateFlow<PaymentMethod?>(null)
    val unpaidMethodFilter: StateFlow<PaymentMethod?> = _unpaidMethodFilter.asStateFlow()

    private val _packedOnlyDelivery = MutableStateFlow(false)
    val packedOnlyDelivery: StateFlow<Boolean> = _packedOnlyDelivery.asStateFlow()

    // Customer cart state (itemId -> quantity) scoped to active shop
    private val _cart = MutableStateFlow<Map<String, Int>>(emptyMap())
    val cart: StateFlow<Map<String, Int>> = _cart.asStateFlow()

    init {
        viewModelScope.launch {
            userProfileState
                .map { (it as? UiState.Success)?.data?.followedShopIds.orEmpty() }
                .distinctUntilChanged()
                .collect { ids ->
                    _followedShops.value = if (ids.isEmpty()) emptyList() else repository.fetchShopsByIds(ids)
                }
        }
    }

    fun updateSearchQuery(query: String) { _searchQuery.value = query }
    fun updateStatusFilter(status: OrderStatus?) { _statusFilter.value = status }
    fun updateUnpaidMethodFilter(method: PaymentMethod?) { _unpaidMethodFilter.value = method }
    fun togglePackedOnlyDelivery(packedOnly: Boolean) { _packedOnlyDelivery.value = packedOnly }

    fun updateCartQuantity(itemId: String, delta: Int) {
        val current = _cart.value.toMutableMap()
        val next = (current[itemId] ?: 0) + delta
        if (next <= 0) current.remove(itemId) else current[itemId] = next.coerceAtMost(99)
        _cart.value = current
    }

    fun clearCart() {
        _cart.value = emptyMap()
    }

    // ─── Onboarding / Role & Shop Actions ────────────────────────────────────────

    fun createShop(
        shopName: String,
        sellerPhone: String,
        juiceNumber: String,
        onError: (String) -> Unit = {}
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            repository.createShop(currentUserId, userDisplayName, shopName, sellerPhone, juiceNumber)
                .onSuccess { shop ->
                    _snackbarMessages.tryEmit("Shop created! Code: ${shop.referenceCode}")
                }
                .onFailure { err ->
                    val msg = err.message ?: "Could not create shop."
                    onError(msg)
                    _snackbarMessages.tryEmit(msg)
                }
            _isSaving.value = false
        }
    }

    fun joinShopByCode(
        code: String,
        onSuccess: (String) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            repository.joinShopByCode(currentUserId, userDisplayName, code)
                .onSuccess { shopName ->
                    clearCart()
                    _snackbarMessages.tryEmit("Joined $shopName!")
                    onSuccess(shopName)
                }
                .onFailure { err ->
                    val msg = err.message ?: "Could not find shop for that code."
                    onError(msg)
                    _snackbarMessages.tryEmit(msg)
                }
            _isSaving.value = false
        }
    }

    fun switchActiveShop(shopId: String) {
        viewModelScope.launch {
            clearCart()
            repository.switchActiveShop(currentUserId, shopId)
                .onFailure { _snackbarMessages.tryEmit("Could not switch shop.") }
        }
    }

    fun leaveShop(shop: Shop) {
        val currentFollowed = (userProfileState.value as? UiState.Success)?.data?.followedShopIds.orEmpty()
        viewModelScope.launch {
            clearCart()
            repository.leaveShop(currentUserId, shop.id, currentFollowed)
                .onSuccess { _snackbarMessages.tryEmit("Left ${shop.shopName}") }
                .onFailure { _snackbarMessages.tryEmit("Could not leave shop.") }
        }
    }

    fun switchRole(role: UserRole) {
        viewModelScope.launch {
            repository.switchRole(currentUserId, role)
                .onFailure { _snackbarMessages.tryEmit("Could not switch mode.") }
        }
    }

    // ─── Seller (Admin) Actions ──────────────────────────────────────────────────

    fun saveOrder(draft: OrderDraft, onSuccess: () -> Unit) {
        val shopId = activeShopState.value?.id ?: return
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val result = if (draft.id.isNullOrBlank()) {
                repository.createSellerOrder(currentUserId, shopId, draft)
            } else {
                repository.updateOrder(currentUserId, shopId, draft.id, draft)
            }
            _isSaving.value = false
            result.onSuccess {
                _snackbarMessages.tryEmit(if (draft.id.isNullOrBlank()) "Order added" else "Order updated")
                onSuccess()
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.message ?: "Could not save order.")
            }
        }
    }

    fun updateOrderStatus(order: Order, newStatus: OrderStatus) {
        val shopId = activeShopState.value?.id ?: return
        viewModelScope.launch {
            repository.updateOrderStatus(currentUserId, shopId, order, newStatus)
                .onSuccess { _snackbarMessages.tryEmit("${order.customerName} marked ${newStatus.label}") }
                .onFailure { err -> _snackbarMessages.tryEmit(err.message ?: "Could not update status.") }
        }
    }

    fun markOrderPaidInFull(order: Order) {
        val shopId = activeShopState.value?.id ?: return
        viewModelScope.launch {
            repository.recordPayment(currentUserId, shopId, order, order.amountRs)
                .onSuccess { _snackbarMessages.tryEmit("${order.customerName} marked Paid in full") }
                .onFailure { err -> _snackbarMessages.tryEmit(err.message ?: "Could not record payment.") }
        }
    }

    fun recordPartialPayment(order: Order, paidAmountRs: Long) {
        val shopId = activeShopState.value?.id ?: return
        viewModelScope.launch {
            repository.recordPayment(currentUserId, shopId, order, paidAmountRs)
                .onSuccess { _snackbarMessages.tryEmit("Payment updated for ${order.customerName}") }
                .onFailure { err -> _snackbarMessages.tryEmit(err.message ?: "Could not update payment.") }
        }
    }

    fun deleteOrder(order: Order, onDeleted: () -> Unit = {}) {
        val shopId = activeShopState.value?.id ?: return
        viewModelScope.launch {
            repository.deleteOrder(currentUserId, shopId, order.id)
                .onSuccess {
                    _snackbarMessages.tryEmit("Order deleted")
                    onDeleted()
                }
                .onFailure { err -> _snackbarMessages.tryEmit(err.message ?: "Could not delete order.") }
        }
    }

    fun saveShopSettings(shopName: String, sellerPhone: String, juiceNumber: String) {
        val shop = activeShopState.value ?: return
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            repository.saveShopSettings(currentUserId, shop, shopName, sellerPhone, juiceNumber)
                .onSuccess { _snackbarMessages.tryEmit("Shop details saved") }
                .onFailure { err -> _snackbarMessages.tryEmit(err.message ?: "Could not save shop details.") }
            _isSaving.value = false
        }
    }

    fun saveCatalogueItem(draft: CatalogueItemDraft, onSuccess: () -> Unit) {
        val shopId = activeShopState.value?.id ?: return
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            repository.saveItem(currentUserId, shopId, draft)
                .onSuccess {
                    _snackbarMessages.tryEmit(if (draft.id.isNullOrBlank()) "Item added to catalogue" else "Item updated")
                    onSuccess()
                }
                .onFailure { err -> _snackbarMessages.tryEmit(err.message ?: "Could not save item.") }
            _isSaving.value = false
        }
    }

    fun toggleItemStock(item: CatalogueItem) {
        val shopId = activeShopState.value?.id ?: return
        viewModelScope.launch {
            repository.toggleItemStock(currentUserId, shopId, item)
                .onFailure { _snackbarMessages.tryEmit("Could not update stock status.") }
        }
    }

    fun deleteItem(item: CatalogueItem) {
        val shopId = activeShopState.value?.id ?: return
        viewModelScope.launch {
            repository.deleteItem(currentUserId, shopId, item.id)
                .onSuccess { _snackbarMessages.tryEmit("Item removed") }
                .onFailure { _snackbarMessages.tryEmit("Could not remove item.") }
        }
    }

    fun removeCustomer(customer: ShopCustomer) {
        val shopId = activeShopState.value?.id ?: return
        viewModelScope.launch {
            repository.removeCustomer(currentUserId, shopId, customer.customerUid)
                .onSuccess { _snackbarMessages.tryEmit("Removed ${customer.displayName} from shop") }
                .onFailure { _snackbarMessages.tryEmit("Could not remove customer.") }
        }
    }

    fun approveNotificationImport(
        importItem: NotificationImport,
        draft: OrderDraft,
        onSuccess: () -> Unit
    ) {
        val shopId = activeShopState.value?.id ?: return
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            repository.approveNotificationImport(currentUserId, shopId, importItem, draft)
                .onSuccess {
                    _snackbarMessages.tryEmit("Approved ${draft.customerName} into Orders!")
                    onSuccess()
                }
                .onFailure { err ->
                    _snackbarMessages.tryEmit(err.message ?: "Could not approve WhatsApp draft.")
                }
            _isSaving.value = false
        }
    }

    fun dismissNotificationImport(importItem: NotificationImport) {
        val shopId = activeShopState.value?.id ?: return
        viewModelScope.launch {
            repository.dismissNotificationImport(currentUserId, shopId, importItem.id)
                .onSuccess { _snackbarMessages.tryEmit("Draft dismissed") }
                .onFailure { err -> _snackbarMessages.tryEmit(err.message ?: "Could not dismiss draft.") }
        }
    }

    // ─── Customer Order Placement ────────────────────────────────────────────────

    fun placeCustomerOrder(
        customerName: String,
        phone: String,
        address: String,
        area: String,
        itemsSummary: String,
        totalRs: Long,
        paymentMethod: PaymentMethod,
        notes: String,
        onSuccess: () -> Unit
    ) {
        val shop = activeShopState.value ?: return
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            repository.placeCustomerOrder(
                customerUid = currentUserId,
                shop = shop,
                customerName = customerName,
                phone = phone,
                address = address,
                area = area,
                itemsSummary = itemsSummary,
                totalRs = totalRs,
                paymentMethod = paymentMethod,
                notes = notes
            ).onSuccess {
                clearCart()
                _snackbarMessages.tryEmit("Order sent to ${shop.shopName}!")
                onSuccess()
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.message ?: "Could not send order.")
            }
            _isSaving.value = false
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private fun <T> Flow<UiState<T>>.catchFirestore(label: String): Flow<UiState<T>> =
        catch { error ->
            val firestoreError = unwrapFirestoreError(error)
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing $label", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $label."))
        }

    private companion object {
        const val TAG = "OrdersVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
