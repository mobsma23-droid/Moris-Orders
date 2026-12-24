package com.example.data

import com.example.model.CatalogueItem
import com.example.model.CatalogueItemDraft
import com.example.model.NotificationImport
import com.example.model.NotificationImportStatus
import com.example.model.Order
import com.example.model.OrderDraft
import com.example.model.OrderStatus
import com.example.model.PaymentMethod
import com.example.model.SalesChannel
import com.example.model.SellerProfile
import com.example.model.Shop
import com.example.model.ShopCustomer
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.util.MauritiusFormatters
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class OrderRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google first.")
        check(uid == expectedUserId) { "Signed-in account changed; refusing cross-user operation." }
        return uid
    }

    // ─── User Role & Membership Profile ──────────────────────────────────────────

    fun observeUserProfile(userId: String): Flow<UserProfile?> {
        val docRef = db.collection("users").document(userId)
        return docRef.snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else {
                    null
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, docRef.path)
                }
                throw error
            }
    }

    // ─── Multi-Tenant Shop Creation & Reference Code Membership ──────────────────

    suspend fun createShop(
        userId: String,
        displayName: String,
        shopName: String,
        sellerPhone: String,
        juiceNumber: String
    ): Result<Shop> {
        val cleanShopName = shopName.trim().take(80)
        val cleanDisplay = displayName.trim().take(100)
        val cleanPhone = sellerPhone.trim().take(30)
        val cleanJuice = juiceNumber.trim().take(30)
        return try {
            requireUserId(userId)
            require(cleanShopName.isNotEmpty()) { "Please enter your shop name." }

            var chosenCode: String? = null
            for (attempt in 0 until 6) {
                val candidate = MauritiusFormatters.generateReferenceCode(cleanShopName)
                val existingCode = db.collection("shopCodes").document(candidate).get().await()
                if (!existingCode.exists()) {
                    chosenCode = candidate
                    break
                }
            }
            val code = chosenCode ?: error("Could not reserve a unique shop code. Please try again.")

            val shopRef = db.collection("shops").document()
            val shopId = shopRef.id
            val codeRef = db.collection("shopCodes").document(code)
            val profileRef = shopRef.collection("settings").document("profile")
            val userRef = db.collection("users").document(userId)
            val existingUserSnap = userRef.get().await()

            val batch = db.batch()
            batch.set(
                shopRef,
                mapOf(
                    "ownerUid" to userId,
                    "shopName" to cleanShopName,
                    "referenceCode" to code,
                    "sellerPhone" to cleanPhone,
                    "juiceNumber" to cleanJuice,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                codeRef,
                mapOf(
                    "shopId" to shopId,
                    "ownerUid" to userId,
                    "shopName" to cleanShopName,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                profileRef,
                mapOf(
                    "ownerUid" to userId,
                    "shopName" to cleanShopName,
                    "sellerPhone" to cleanPhone,
                    "juiceNumber" to cleanJuice,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (existingUserSnap.exists()) {
                batch.update(
                    userRef,
                    mapOf(
                        "role" to UserRole.SELLER.name,
                        "displayName" to cleanDisplay.ifBlank { existingUserSnap.getString("displayName").orEmpty() },
                        "ownedShopId" to shopId,
                        "activeShopId" to shopId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    userRef,
                    mapOf(
                        "role" to UserRole.SELLER.name,
                        "displayName" to cleanDisplay,
                        "ownedShopId" to shopId,
                        "followedShopIds" to emptyList<String>(),
                        "activeShopId" to shopId,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(
                Shop(
                    id = shopId,
                    ownerUid = userId,
                    shopName = cleanShopName,
                    referenceCode = code,
                    sellerPhone = cleanPhone,
                    juiceNumber = cleanJuice
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "shops")
            Result.failure(e)
        }
    }

    /**
     * Validates referenceCode via `shopCodes/{code}`, registers customer in
     * `shops/{shopId}/customers/{userId}`, and updates `users/{userId}.followedShopIds` atomically.
     */
    suspend fun joinShopByCode(
        userId: String,
        displayName: String,
        rawCode: String
    ): Result<String> {
        val code = MauritiusFormatters.normalizeReferenceCode(rawCode)
        return try {
            requireUserId(userId)
            require(code.matches(Regex("^[A-Z0-9]{2,6}-[A-Z0-9]{3,6}$"))) {
                "Enter a valid code like MOR-4821."
            }
            val codeSnap = db.collection("shopCodes").document(code).get().await()
            if (!codeSnap.exists()) {
                return Result.failure(IllegalArgumentException("No shop found for code $code."))
            }
            val shopId = codeSnap.getString("shopId").orEmpty()
            val shopName = codeSnap.getString("shopName").orEmpty().ifBlank { "Shop" }
            if (shopId.isBlank()) {
                return Result.failure(IllegalStateException("Shop code record is incomplete."))
            }

            val cleanDisplay = displayName.trim().take(100)
            val customerDocRef = db.collection("shops").document(shopId)
                .collection("customers").document(userId)
            val userRef = db.collection("users").document(userId)
            val existingUser = userRef.get().await()

            val batch = db.batch()
            batch.set(
                customerDocRef,
                mapOf(
                    "customerUid" to userId,
                    "displayName" to cleanDisplay.ifBlank { "Customer" },
                    "referenceCode" to code,
                    "joinedAt" to FieldValue.serverTimestamp()
                )
            )
            if (existingUser.exists()) {
                val currentList = (existingUser.get("followedShopIds") as? List<*>)
                    ?.filterIsInstance<String>()
                    .orEmpty()
                val updatedList = (currentList + shopId).distinct().take(30)
                batch.update(
                    userRef,
                    mapOf(
                        "followedShopIds" to updatedList,
                        "activeShopId" to shopId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    userRef,
                    mapOf(
                        "role" to UserRole.CUSTOMER.name,
                        "displayName" to cleanDisplay,
                        "followedShopIds" to listOf(shopId),
                        "activeShopId" to shopId,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(shopName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "shopCodes/$code")
            Result.failure(e)
        }
    }

    suspend fun switchActiveShop(userId: String, shopId: String): Result<Unit> =
        try {
            requireUserId(userId)
            db.collection("users").document(userId).update(
                mapOf(
                    "activeShopId" to shopId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$userId")
            Result.failure(e)
        }

    suspend fun leaveShop(userId: String, shopId: String, currentFollowed: List<String>): Result<Unit> =
        try {
            requireUserId(userId)
            val nextList = currentFollowed.filter { it != shopId }
            val nextActive = nextList.firstOrNull()
            val batch = db.batch()
            batch.delete(
                db.collection("shops").document(shopId).collection("customers").document(userId)
            )
            val updates = mutableMapOf<String, Any>(
                "followedShopIds" to nextList,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (nextActive != null) {
                updates["activeShopId"] = nextActive
            }
            batch.update(db.collection("users").document(userId), updates)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "shops/$shopId/customers/$userId")
            Result.failure(e)
        }

    suspend fun switchRole(userId: String, role: UserRole): Result<Unit> =
        try {
            requireUserId(userId)
            db.collection("users").document(userId).update(
                mapOf(
                    "role" to role.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$userId")
            Result.failure(e)
        }

    suspend fun fetchShopsByIds(shopIds: List<String>): List<Shop> {
        val unique = shopIds.filter { it.isNotBlank() }.distinct()
        val result = mutableListOf<Shop>()
        for (shopId in unique) {
            try {
                val snap = db.collection("shops").document(shopId).get().await()
                val shop = snap.toObject(Shop::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (shop != null) result.add(shop)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.GET, "shops/$shopId")
            }
        }
        return result
    }

    fun observeShop(shopId: String, currentUserId: String): Flow<Shop?> {
        val docRef = db.collection("shops").document(shopId)
        return docRef.snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(Shop::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else {
                    null
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == currentUserId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, docRef.path)
                }
                throw error
            }
    }

    // ─── Shop Customers Registry (Admin Only) ────────────────────────────────────

    fun observeShopCustomers(shopId: String, sellerUid: String): Flow<List<ShopCustomer>> {
        val path = "shops/$shopId/customers"
        return db.collection("shops").document(shopId).collection("customers")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(ShopCustomer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.joinedAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == sellerUid) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    suspend fun removeCustomer(sellerUid: String, shopId: String, customerUid: String): Result<Unit> {
        val docRef = db.collection("shops").document(shopId).collection("customers").document(customerUid)
        return try {
            requireUserId(sellerUid)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // ─── Shop Settings (Admin Private) ───────────────────────────────────────────

    fun observeSellerProfile(shopId: String, sellerUid: String): Flow<SellerProfile> {
        val docRef = db.collection("shops").document(shopId).collection("settings").document("profile")
        return docRef.snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(SellerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: SellerProfile()
                } else {
                    SellerProfile()
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == sellerUid) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, docRef.path)
                }
                throw error
            }
    }

    suspend fun saveShopSettings(
        userId: String,
        shop: Shop,
        shopName: String,
        sellerPhone: String,
        juiceNumber: String
    ): Result<Unit> {
        val cleanName = shopName.trim().take(80).ifBlank { shop.shopName }
        val cleanPhone = sellerPhone.trim().take(30)
        val cleanJuice = juiceNumber.trim().take(30)
        val shopRef = db.collection("shops").document(shop.id)
        val profileRef = shopRef.collection("settings").document("profile")
        val codeRef = db.collection("shopCodes").document(shop.referenceCode)
        return try {
            requireUserId(userId)
            val batch = db.batch()
            batch.update(
                profileRef,
                mapOf(
                    "shopName" to cleanName,
                    "sellerPhone" to cleanPhone,
                    "juiceNumber" to cleanJuice,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                shopRef,
                mapOf(
                    "shopName" to cleanName,
                    "sellerPhone" to cleanPhone,
                    "juiceNumber" to cleanJuice,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (shop.referenceCode.isNotBlank()) {
                batch.update(codeRef, mapOf("shopName" to cleanName))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, profileRef.path)
            Result.failure(e)
        }
    }

    // ─── Product Catalogue (shops/{shopId}/items) ────────────────────────────────

    fun observeItems(shopId: String, currentUserId: String): Flow<List<CatalogueItem>> {
        val path = "shops/$shopId/items"
        return db.collection("shops").document(shopId).collection("items")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(CatalogueItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(compareByDescending<CatalogueItem> { it.inStock }.thenBy { it.name.lowercase() })
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == currentUserId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    suspend fun saveItem(
        userId: String,
        shopId: String,
        draft: CatalogueItemDraft
    ): Result<Unit> {
        val itemsCol = db.collection("shops").document(shopId).collection("items")
        val docRef = if (draft.id.isNullOrBlank()) itemsCol.document() else itemsCol.document(draft.id)
        return try {
            requireUserId(userId)
            val name = draft.name.trim()
            val description = draft.description.trim()
            val category = draft.category.trim()
            require(name.length in 1..100) { "Item name must be 1 to 100 characters." }
            require(description.length <= 400) { "Description must be 400 characters or fewer." }
            require(category.length <= 60) { "Category must be 60 characters or fewer." }
            require(draft.priceRs in 0L..10_000_000L) { "Price must be between Rs 0 and Rs 10,000,000." }

            if (draft.id.isNullOrBlank()) {
                val payload = mutableMapOf<String, Any>(
                    "ownerUid" to userId,
                    "name" to name,
                    "priceRs" to draft.priceRs,
                    "inStock" to draft.inStock,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (description.isNotEmpty()) payload["description"] = description
                if (category.isNotEmpty()) payload["category"] = category
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf<String, Any>(
                        "name" to name,
                        "description" to description,
                        "priceRs" to draft.priceRs,
                        "category" to category,
                        "inStock" to draft.inStock,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleItemStock(userId: String, shopId: String, item: CatalogueItem): Result<Unit> {
        val docRef = db.collection("shops").document(shopId).collection("items").document(item.id)
        return try {
            requireUserId(userId)
            docRef.update(
                mapOf(
                    "inStock" to !item.inStock,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteItem(userId: String, shopId: String, itemId: String): Result<Unit> {
        val docRef = db.collection("shops").document(shopId).collection("items").document(itemId)
        return try {
            requireUserId(userId)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // ─── Orders (shops/{shopId}/orders) ──────────────────────────────────────────

    fun observeSellerOrders(shopId: String, sellerUid: String): Flow<List<Order>> {
        val path = "shops/$shopId/orders"
        return db.collection("shops").document(shopId).collection("orders")
            .whereEqualTo("ownerUid", sellerUid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(Order::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == sellerUid) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    fun observeCustomerOrders(shopId: String, customerUid: String): Flow<List<Order>> {
        val path = "shops/$shopId/orders"
        return db.collection("shops").document(shopId).collection("orders")
            .whereEqualTo("customerUid", customerUid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(Order::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == customerUid) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    suspend fun createSellerOrder(sellerUid: String, shopId: String, draft: OrderDraft): Result<Unit> {
        val docRef = db.collection("shops").document(shopId).collection("orders").document()
        return try {
            requireUserId(sellerUid)
            val sanitized = validateDraft(draft)
            val payload = mutableMapOf<String, Any>(
                "shopId" to shopId,
                "ownerUid" to sellerUid,
                "customerUid" to "",
                "customerName" to sanitized.customerName,
                "phone" to sanitized.phone,
                "address" to sanitized.address,
                "area" to sanitized.area,
                "items" to sanitized.items,
                "amountRs" to sanitized.amountRs,
                "amountPaidRs" to sanitized.amountPaidRs,
                "status" to sanitized.status.name,
                "paymentMethod" to sanitized.paymentMethod.name,
                "source" to sanitized.source.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (sanitized.notes.isNotEmpty()) payload["notes"] = sanitized.notes
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun placeCustomerOrder(
        customerUid: String,
        shop: Shop,
        customerName: String,
        phone: String,
        address: String,
        area: String,
        itemsSummary: String,
        totalRs: Long,
        paymentMethod: PaymentMethod,
        notes: String
    ): Result<Unit> {
        val docRef = db.collection("shops").document(shop.id).collection("orders").document()
        return try {
            requireUserId(customerUid)
            val draft = validateDraft(
                OrderDraft(
                    customerName = customerName,
                    phone = phone,
                    address = address,
                    area = area,
                    items = itemsSummary,
                    amountRs = totalRs,
                    amountPaidRs = 0L,
                    status = OrderStatus.NEW,
                    paymentMethod = paymentMethod,
                    source = SalesChannel.CATALOGUE,
                    notes = notes
                )
            )
            val payload = mutableMapOf<String, Any>(
                "shopId" to shop.id,
                "ownerUid" to shop.ownerUid,
                "customerUid" to customerUid,
                "customerName" to draft.customerName,
                "phone" to draft.phone,
                "address" to draft.address,
                "area" to draft.area,
                "items" to draft.items,
                "amountRs" to draft.amountRs,
                "amountPaidRs" to 0L,
                "status" to OrderStatus.NEW.name,
                "paymentMethod" to draft.paymentMethod.name,
                "source" to SalesChannel.CATALOGUE.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (draft.notes.isNotEmpty()) payload["notes"] = draft.notes
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateOrder(
        sellerUid: String,
        shopId: String,
        orderId: String,
        draft: OrderDraft
    ): Result<Unit> {
        val docRef = db.collection("shops").document(shopId).collection("orders").document(orderId)
        return try {
            requireUserId(sellerUid)
            val sanitized = validateDraft(draft)
            docRef.update(
                mapOf<String, Any>(
                    "customerName" to sanitized.customerName,
                    "phone" to sanitized.phone,
                    "address" to sanitized.address,
                    "area" to sanitized.area,
                    "items" to sanitized.items,
                    "amountRs" to sanitized.amountRs,
                    "amountPaidRs" to sanitized.amountPaidRs,
                    "status" to sanitized.status.name,
                    "paymentMethod" to sanitized.paymentMethod.name,
                    "source" to sanitized.source.name,
                    "notes" to sanitized.notes,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateOrderStatus(
        sellerUid: String,
        shopId: String,
        order: Order,
        newStatus: OrderStatus
    ): Result<Unit> {
        val docRef = db.collection("shops").document(shopId).collection("orders").document(order.id)
        return try {
            requireUserId(sellerUid)
            val updates = mutableMapOf<String, Any>(
                "status" to newStatus.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (newStatus == OrderStatus.PAID && order.amountPaidRs < order.amountRs) {
                updates["amountPaidRs"] = order.amountRs
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun recordPayment(
        sellerUid: String,
        shopId: String,
        order: Order,
        newAmountPaidRs: Long
    ): Result<Unit> {
        val docRef = db.collection("shops").document(shopId).collection("orders").document(order.id)
        return try {
            requireUserId(sellerUid)
            val clamped = newAmountPaidRs.coerceIn(0L, order.amountRs)
            val updates = mutableMapOf<String, Any>(
                "amountPaidRs" to clamped,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (clamped >= order.amountRs && order.parsedStatus == OrderStatus.NEW) {
                updates["status"] = OrderStatus.PAID.name
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteOrder(sellerUid: String, shopId: String, orderId: String): Result<Unit> {
        val docRef = db.collection("shops").document(shopId).collection("orders").document(orderId)
        return try {
            requireUserId(sellerUid)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // ─── WhatsApp Notification Imports (Admin Private) ───────────────────────────

    fun observeNotificationImports(shopId: String, sellerUid: String): Flow<List<NotificationImport>> {
        val path = "shops/$shopId/notificationImports"
        return db.collection("shops").document(shopId).collection("notificationImports")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(NotificationImport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.receivedAtMillis }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == sellerUid) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    suspend fun approveNotificationImport(
        sellerUid: String,
        shopId: String,
        importItem: NotificationImport,
        draft: OrderDraft
    ): Result<Unit> {
        val importRef = db.collection("shops").document(shopId)
            .collection("notificationImports").document(importItem.id)
        val orderRef = db.collection("shops").document(shopId)
            .collection("orders").document()
        return try {
            requireUserId(sellerUid)
            val sanitized = validateDraft(draft.copy(source = SalesChannel.WHATSAPP))
            val orderPayload = mutableMapOf<String, Any>(
                "shopId" to shopId,
                "ownerUid" to sellerUid,
                "customerUid" to "",
                "customerName" to sanitized.customerName,
                "phone" to sanitized.phone,
                "address" to sanitized.address,
                "area" to sanitized.area,
                "items" to sanitized.items,
                "amountRs" to sanitized.amountRs,
                "amountPaidRs" to sanitized.amountPaidRs,
                "status" to sanitized.status.name,
                "paymentMethod" to sanitized.paymentMethod.name,
                "source" to SalesChannel.WHATSAPP.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (sanitized.notes.isNotEmpty()) orderPayload["notes"] = sanitized.notes

            val batch = db.batch()
            batch.set(orderRef, orderPayload)
            batch.update(
                importRef,
                mapOf(
                    "status" to NotificationImportStatus.APPROVED.name,
                    "senderName" to sanitized.customerName.take(100),
                    "parsedPhone" to sanitized.phone.take(30),
                    "parsedArea" to sanitized.area.take(80),
                    "parsedItems" to sanitized.items.take(500),
                    "parsedAmountRs" to sanitized.amountRs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, importRef.path)
            Result.failure(e)
        }
    }

    suspend fun dismissNotificationImport(
        sellerUid: String,
        shopId: String,
        importId: String
    ): Result<Unit> {
        val importRef = db.collection("shops").document(shopId)
            .collection("notificationImports").document(importId)
        return try {
            requireUserId(sellerUid)
            importRef.update(
                mapOf(
                    "status" to NotificationImportStatus.DISMISSED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, importRef.path)
            Result.failure(e)
        }
    }

    private fun validateDraft(draft: OrderDraft): OrderDraft {
        val name = draft.customerName.trim()
        val phone = draft.phone.trim()
        val address = draft.address.trim()
        val area = draft.area.trim()
        val items = draft.items.trim()
        val notes = draft.notes.trim()

        require(name.length in 1..100) { "Customer name must be 1 to 100 characters." }
        require(phone.length in 4..30) { "Phone number must be 4 to 30 characters." }
        require(address.length in 1..300) { "Delivery address must be 1 to 300 characters." }
        require(area.length in 1..80) { "Area must be 1 to 80 characters." }
        require(items.length in 1..500) { "Items description must be 1 to 500 characters." }
        require(draft.amountRs in 0L..10_000_000L) { "Amount must be between Rs 0 and Rs 10,000,000." }
        require(notes.length <= 300) { "Notes must be 300 characters or fewer." }

        val paid = if (draft.status == OrderStatus.PAID && draft.amountPaidRs < draft.amountRs) {
            draft.amountRs
        } else {
            draft.amountPaidRs.coerceIn(0L, draft.amountRs)
        }

        return draft.copy(
            customerName = name,
            phone = phone,
            address = address,
            area = area,
            items = items,
            amountPaidRs = paid,
            notes = notes
        )
    }
}
