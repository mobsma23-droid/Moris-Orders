package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole {
    SELLER,
    CUSTOMER;

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name == raw } ?: CUSTOMER
    }
}

enum class OrderStatus(val label: String) {
    NEW("New"),
    PAID("Paid"),
    PACKED("Packed"),
    DELIVERED("Delivered"),
    CANCELLED("Cancelled");

    fun nextAction(): OrderStatus? = when (this) {
        NEW -> PAID
        PAID -> PACKED
        PACKED -> DELIVERED
        DELIVERED -> null
        CANCELLED -> null
    }

    fun nextActionLabel(): String? = when (this) {
        NEW -> "Mark Paid"
        PAID -> "Mark Packed"
        PACKED -> "Mark Delivered"
        DELIVERED -> null
        CANCELLED -> null
    }

    companion object {
        fun fromRaw(raw: String?): OrderStatus =
            entries.firstOrNull { it.name == raw } ?: NEW
    }
}

enum class PaymentMethod(val label: String, val shortLabel: String) {
    COD("Cash on Delivery", "COD"),
    JUICE("Juice", "Juice"),
    BANK_TRANSFER("Bank Transfer", "Bank");

    companion object {
        fun fromRaw(raw: String?): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: COD
    }
}

enum class SalesChannel(val label: String, val shortLabel: String) {
    WHATSAPP("WhatsApp", "WA"),
    FACEBOOK("Facebook", "FB"),
    INSTAGRAM("Instagram", "IG"),
    TIKTOK("TikTok", "TT"),
    CATALOGUE("Catalogue", "Shop"),
    OTHER("Other", "Other");

    companion object {
        fun fromRaw(raw: String?): SalesChannel =
            entries.firstOrNull { it.name == raw } ?: WHATSAPP
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val uid: String = "",
    val role: String = UserRole.CUSTOMER.name,
    val displayName: String = "",
    val ownedShopId: String = "",
    val followedShopIds: List<String> = emptyList(),
    val activeShopId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedRole: UserRole get() = UserRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class Shop(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val shopName: String = "",
    val referenceCode: String = "",
    val sellerPhone: String = "",
    val juiceNumber: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ShopCustomer(
    @DocumentId val id: String = "",
    val customerUid: String = "",
    val displayName: String = "",
    val referenceCode: String = "",
    @ServerTimestamp val joinedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CatalogueItem(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val name: String = "",
    val description: String = "",
    val priceRs: Long = 0L,
    val category: String = "",
    val inStock: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Order(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerUid: String = "",
    val customerUid: String = "",
    val customerName: String = "",
    val phone: String = "",
    val address: String = "",
    val area: String = "",
    val items: String = "",
    val amountRs: Long = 0L,
    val amountPaidRs: Long = 0L,
    val status: String = OrderStatus.NEW.name,
    val paymentMethod: String = PaymentMethod.COD.name,
    val source: String = SalesChannel.WHATSAPP.name,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: OrderStatus get() = OrderStatus.fromRaw(status)
    val parsedPaymentMethod: PaymentMethod get() = PaymentMethod.fromRaw(paymentMethod)
    val parsedSource: SalesChannel get() = SalesChannel.fromRaw(source)

    val amountOwedRs: Long
        get() = if (parsedStatus == OrderStatus.CANCELLED) 0L else maxOf(0L, amountRs - amountPaidRs)
}

@Keep
@IgnoreExtraProperties
data class SellerProfile(
    val ownerUid: String = "",
    val shopName: String = "",
    val sellerPhone: String = "",
    val juiceNumber: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class NotificationImportStatus(val label: String) {
    DRAFT_REVIEW("Needs Review"),
    APPROVED("Approved"),
    DISMISSED("Dismissed");

    companion object {
        fun fromRaw(raw: String?): NotificationImportStatus =
            entries.firstOrNull { it.name == raw } ?: DRAFT_REVIEW
    }
}

@Keep
@IgnoreExtraProperties
data class NotificationImport(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerUid: String = "",
    val sourcePackage: String = "com.whatsapp",
    val dedupHash: String = "",
    val senderName: String = "",
    val rawMessage: String = "",
    val parsedPhone: String = "",
    val parsedArea: String = "",
    val parsedItems: String = "",
    val parsedAmountRs: Long = 0L,
    val orderSignalScore: Int = 0,
    val signalReasons: List<String> = emptyList(),
    val status: String = NotificationImportStatus.DRAFT_REVIEW.name,
    val source: String = "whatsapp_notification",
    val receivedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: NotificationImportStatus get() = NotificationImportStatus.fromRaw(status)
    val isBusinessWhatsApp: Boolean get() = sourcePackage == "com.whatsapp.w4b"
}

data class OrderDraft(
    val id: String? = null,
    val customerName: String = "",
    val phone: String = "",
    val address: String = "",
    val area: String = "",
    val items: String = "",
    val amountRs: Long = 0L,
    val amountPaidRs: Long = 0L,
    val status: OrderStatus = OrderStatus.NEW,
    val paymentMethod: PaymentMethod = PaymentMethod.COD,
    val source: SalesChannel = SalesChannel.WHATSAPP,
    val notes: String = ""
)

data class CatalogueItemDraft(
    val id: String? = null,
    val name: String = "",
    val description: String = "",
    val priceRs: Long = 0L,
    val category: String = "",
    val inStock: Boolean = true
)

object MauritiusLocations {
    val popularAreas: List<String> = listOf(
        "Port Louis",
        "Quatre Bornes",
        "Rose Hill",
        "Beau Bassin",
        "Curepipe",
        "Vacoas",
        "Phoenix",
        "Grand Baie",
        "Triolet",
        "Goodlands",
        "Flacq",
        "Moka",
        "Flic en Flac",
        "Bambous",
        "Mahébourg",
        "Rose Belle",
        "Rivière du Rempart",
        "Pamplemousses",
        "Plaine Magnien",
        "Souillac"
    )
}
