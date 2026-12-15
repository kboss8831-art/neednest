package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class UserRole(val label: String, val subtitle: String) {
    DONOR("Donor", "Share surplus food, clothes, books, and essentials"),
    VOLUNTEER("Volunteer", "Pick up and deliver donations to partner NGOs"),
    ORGANIZATION("NGO / Organization", "Coordinate charity drives and request bulk community aid")
}

enum class DonationCondition(val label: String) {
    BRAND_NEW("Brand New"),
    LIKE_NEW("Like New"),
    GOOD_CONDITION("Good Condition"),
    USABLE_CONDITION("Usable Condition")
}

enum class DonationStatus(val label: String) {
    AVAILABLE("Available"),
    PAUSED("Paused"),
    RESERVED("Reserved"),
    COMPLETED("Completed"),
    WITHDRAWN("Withdrawn"),
    EXPIRED("Expired"),
    REMOVED("Removed")
}

enum class DeliveryMethod(val label: String) {
    SELF_PICKUP("Self Pickup"),
    VOLUNTEER_DELIVERY("Volunteer Delivery")
}

enum class RequestStatus(val label: String) {
    PENDING("Request Pending"),
    APPROVED("Approved"),
    REJECTED("Rejected"),
    AWAITING_VOLUNTEER("Awaiting Volunteer"),
    IN_PROGRESS("In Progress"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled"),
    DISPUTED("Disputed")
}

enum class DeliveryStatus(val label: String) {
    AWAITING_VOLUNTEER("Awaiting Volunteer"),
    VOLUNTEER_ASSIGNED("Volunteer Assigned"),
    PICKUP_IN_PROGRESS("Pickup in Progress"),
    PICKED_UP("Picked Up"),
    OUT_FOR_DELIVERY("Out for Delivery"),
    DELIVERED("Delivered"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled"),
    DISPUTED("Disputed")
}

enum class VerificationStatus(val label: String) {
    PENDING("Pending Review"),
    VERIFIED("Verified"),
    REJECTED("Rejected")
}

enum class NeedStatus(val label: String) {
    OPEN("Open"),
    FULFILLED("Fulfilled"),
    CLOSED("Closed")
}

enum class ReportTargetType(val label: String) {
    DONATION("Donation Listing"),
    DELIVERY("Delivery Task"),
    USER("User Account"),
    GENERAL("General Feedback")
}

enum class ReportStatus(val label: String) {
    OPEN("Open"),
    IN_REVIEW("In Review"),
    RESOLVED("Resolved"),
    DISMISSED("Dismissed")
}

inline fun <reified T : Enum<T>> safeEnum(raw: String?, default: T): T {
    return enumValues<T>().firstOrNull { it.name == raw } ?: default
}

val DEFAULT_NEEDNEST_CATEGORIES = listOf(
    "Food and Groceries",
    "Clothing",
    "Books and Education",
    "Electronics",
    "Furniture",
    "Medicines and Medical Supplies",
    "Toys",
    "Household Items",
    "School Supplies",
    "Hygiene Products",
    "Appliances",
    "Other"
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val email: String = "",
    val emailVerified: Boolean = false,
    val mobileNumber: String = "",
    val photoDataUri: String = "",
    val role: String = UserRole.DONOR.name,
    val requestedRoles: List<String> = emptyList(),
    val state: String = "",
    val district: String = "",
    val city: String = "",
    val area: String = "",
    val completeAddress: String = "",
    val pinCode: String = "",
    val preferredCommunication: String = "In-App & Phone",
    val notificationInAppEnabled: Boolean = true,
    val notificationEmailEnabled: Boolean = true,
    val suspended: Boolean = false,
    val verified: Boolean = false,
    val completedDeliveriesCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val userRole: UserRole get() = safeEnum(role, UserRole.DONOR)
    val generalArea: String
        get() = listOf(area, city, pinCode).filter { it.isNotBlank() }.joinToString(", ")
            .ifBlank { "Community Member" }
}

@Keep
@IgnoreExtraProperties
data class CategoryItem(
    @DocumentId val id: String = "",
    val name: String = "",
    val enabled: Boolean = true,
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DonationItem(
    @DocumentId val id: String = "",
    val donorId: String = "",
    val donorName: String = "",
    val itemName: String = "",
    val category: String = "",
    val customCategory: String? = null,
    val description: String = "",
    val quantityAvailable: Long = 0L,
    val quantityReserved: Long = 0L,
    val unit: String = "units",
    val condition: String = DonationCondition.GOOD_CONDITION.name,
    val expiryDate: String? = null,
    val manufacturingInfo: String? = null,
    val foodType: String? = null,
    val storageConditions: String? = null,
    val imageUrls: List<String> = emptyList(),
    val pickupCity: String = "",
    val pickupDistrict: String = "",
    val pickupArea: String = "",
    val pickupPinCode: String = "",
    val pickupLocation: String = "",
    val pickupAvailability: String? = null,
    val preferredPickupWindow: String? = null,
    val specialInstructions: String? = null,
    val lastCompletedRefId: String? = null,
    val donorConfirmedAccuracy: Boolean = true,
    val status: String = DonationStatus.AVAILABLE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val conditionEnum: DonationCondition get() = safeEnum(condition, DonationCondition.GOOD_CONDITION)
    val statusEnum: DonationStatus get() = safeEnum(status, DonationStatus.AVAILABLE)
    val displayCategory: String
        get() = if (category == "Other" && !customCategory.isNullOrBlank()) customCategory else category
}

@Keep
@IgnoreExtraProperties
data class DonationPrivateDetails(
    @DocumentId val id: String = "",
    val donorId: String = "",
    val exactPickupAddress: String = "",
    val donorPhone: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DonationRequest(
    @DocumentId val id: String = "",
    val donationId: String = "",
    val donorId: String = "",
    val donorName: String = "",
    val recipientId: String = "",
    val recipientName: String = "",
    val itemName: String = "",
    val category: String = "",
    val requestedQuantity: Long = 1L,
    val reason: String = "",
    val requiredDate: String = "",
    val deliveryMethod: String = DeliveryMethod.SELF_PICKUP.name,
    val recipientAddress: String = "",
    val generalDeliveryArea: String = "",
    val recipientContact: String = "",
    val additionalInfo: String? = null,
    val requestStatus: String = RequestStatus.PENDING.name,
    val approvedPickupAddress: String? = null,
    val approvedDonorContact: String? = null,
    val recipientConfirmed: Boolean = false,
    val donorConfirmed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val deliveryMethodEnum: DeliveryMethod get() = safeEnum(deliveryMethod, DeliveryMethod.SELF_PICKUP)
    val statusEnum: RequestStatus get() = safeEnum(requestStatus, RequestStatus.PENDING)
}

@Keep
@IgnoreExtraProperties
data class DeliveryTask(
    @DocumentId val id: String = "",
    val requestId: String = "",
    val donationId: String = "",
    val donorId: String = "",
    val donorName: String = "",
    val recipientId: String = "",
    val recipientName: String = "",
    val volunteerId: String = "",
    val volunteerName: String = "",
    val itemName: String = "",
    val category: String = "",
    val quantity: Long = 1L,
    val pickupLocation: String = "",
    val deliveryLocation: String = "",
    val preferredDate: String? = null,
    val specialInstructions: String? = null,
    val deliveryStatus: String = DeliveryStatus.AWAITING_VOLUNTEER.name,
    val deliveryProofNote: String? = null,
    val confirmationCode: String? = null,
    val recipientConfirmed: Boolean = false,
    @ServerTimestamp val acceptedAt: Timestamp? = null,
    @ServerTimestamp val pickedUpAt: Timestamp? = null,
    @ServerTimestamp val deliveredAt: Timestamp? = null,
    @ServerTimestamp val completedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: DeliveryStatus get() = safeEnum(deliveryStatus, DeliveryStatus.AWAITING_VOLUNTEER)
}

@Keep
@IgnoreExtraProperties
data class DeliveryAuthorizedAddresses(
    @DocumentId val id: String = "",
    val donorId: String = "",
    val recipientId: String = "",
    val exactPickupAddress: String = "",
    val donorPhone: String = "",
    val exactDeliveryAddress: String = "",
    val recipientPhone: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OrganizationProfile(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val organizationName: String = "",
    val officialEmail: String = "",
    val contactNumber: String = "",
    val address: String = "",
    val organizationType: String = "",
    val registrationDetails: String? = null,
    val authorizedRepresentative: String = "",
    val verificationStatus: String = VerificationStatus.PENDING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val verificationEnum: VerificationStatus
        get() = safeEnum(verificationStatus, VerificationStatus.PENDING)
}

@Keep
@IgnoreExtraProperties
data class OrgNeed(
    @DocumentId val id: String = "",
    val orgId: String = "",
    val ownerId: String = "",
    val organizationName: String = "",
    val verifiedOrg: Boolean = false,
    val title: String = "",
    val category: String = "",
    val quantityNeeded: Long = 1L,
    val unit: String = "units",
    val city: String = "",
    val description: String = "",
    val status: String = NeedStatus.OPEN.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: NeedStatus get() = safeEnum(status, NeedStatus.OPEN)
}

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val recipientUserId: String = "",
    val senderId: String = "",
    val title: String = "",
    val message: String = "",
    val relatedId: String = "",
    val type: String = "",
    val read: Boolean = false,
    @ServerTimestamp val timestamp: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReportItem(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val reporterName: String = "",
    val targetType: String = ReportTargetType.GENERAL.name,
    val targetId: String = "",
    val subject: String = "",
    val description: String = "",
    val status: String = ReportStatus.OPEN.name,
    val adminResponse: String? = null,
    val resolvedBy: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: ReportStatus get() = safeEnum(status, ReportStatus.OPEN)
    val targetTypeEnum: ReportTargetType get() = safeEnum(targetType, ReportTargetType.GENERAL)
}

@Keep
@IgnoreExtraProperties
data class UserRating(
    @DocumentId val id: String = "",
    val raterId: String = "",
    val raterName: String = "",
    val targetUserId: String = "",
    val relatedId: String = "",
    val score: Long = 5L,
    val comment: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ActivityLogItem(
    @DocumentId val id: String = "",
    val actorId: String = "",
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val details: String = "",
    @ServerTimestamp val timestamp: Timestamp? = null
)
