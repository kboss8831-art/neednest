package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.model.*
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class NeednestRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in with Google before continuing.")
    }

    private fun <T> Flow<T>.wrapFirestoreFlowErrors(path: String): Flow<T> = this.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser != null) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
        }
        throw error
    }

    private fun <T> emptyOrRequireUid(block: (String) -> Flow<T>): Flow<T> = flow {
        val uid = requireUserId()
        emitAll(block(uid))
    }

    // --- ADMIN VERIFICATION ---

    suspend fun checkIsAdmin(uid: String): Boolean {
        if (uid.isBlank()) return false
        val user = auth.currentUser
        if (user != null && user.isEmailVerified && user.email == ADMIN_EMAIL) {
            return true
        }
        return try {
            val snap = db.collection("admins").document(uid).get().await()
            snap.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    // --- USER PROFILE & ROLES ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> {
        if (userId.isBlank()) return flow { emit(null) }
        val path = "users/$userId"
        return db.collection("users").document(userId)
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null
            }
            .wrapFirestoreFlowErrors(path)
    }

    suspend fun saveUserProfile(profile: UserProfile, isCreate: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val currentUser = auth.currentUser!!
            val docRef = db.collection("users").document(uid)
            if (isCreate) {
                val payload = mapOf(
                    "userId" to uid,
                    "fullName" to profile.fullName.trim().take(80),
                    "email" to (currentUser.email ?: profile.email).trim().take(120),
                    "emailVerified" to currentUser.isEmailVerified,
                    "mobileNumber" to profile.mobileNumber.trim().take(30),
                    "photoDataUri" to profile.photoDataUri,
                    "role" to profile.userRole.name,
                    "requestedRoles" to profile.requestedRoles,
                    "state" to profile.state.trim().take(60),
                    "district" to profile.district.trim().take(60),
                    "city" to profile.city.trim().take(60),
                    "area" to profile.area.trim().take(80),
                    "completeAddress" to profile.completeAddress.trim().take(250),
                    "pinCode" to profile.pinCode.trim().take(16),
                    "preferredCommunication" to profile.preferredCommunication.trim().take(40),
                    "notificationInAppEnabled" to profile.notificationInAppEnabled,
                    "notificationEmailEnabled" to profile.notificationEmailEnabled,
                    "suspended" to false,
                    "verified" to false,
                    "completedDeliveriesCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val payload = mapOf(
                    "fullName" to profile.fullName.trim().take(80),
                    "mobileNumber" to profile.mobileNumber.trim().take(30),
                    "photoDataUri" to profile.photoDataUri,
                    "role" to profile.userRole.name,
                    "requestedRoles" to profile.requestedRoles,
                    "state" to profile.state.trim().take(60),
                    "district" to profile.district.trim().take(60),
                    "city" to profile.city.trim().take(60),
                    "area" to profile.area.trim().take(80),
                    "completeAddress" to profile.completeAddress.trim().take(250),
                    "pinCode" to profile.pinCode.trim().take(16),
                    "preferredCommunication" to profile.preferredCommunication.trim().take(40),
                    "notificationInAppEnabled" to profile.notificationInAppEnabled,
                    "notificationEmailEnabled" to profile.notificationEmailEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun switchUserRole(role: UserRole): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "role" to role.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun requestAdditionalRole(requestedRole: UserRole): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "requestedRoles" to FieldValue.arrayUnion(requestedRole.name),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logActivity(uid, "ROLE_REQUEST", "USER", uid, "Requested additional role: ${requestedRole.label}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    // --- CATEGORIES ---

    fun observeCategories(): Flow<List<CategoryItem>> {
        val path = "categories"
        return db.collection(path)
            .orderBy("sortOrder", Query.Direction.ASCENDING)
            .snapshots()
            .map { snap -> snap.toObjects(CategoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .wrapFirestoreFlowErrors(path)
    }

    // --- DONATIONS ---

    fun observeAvailableDonations(): Flow<List<DonationItem>> = emptyOrRequireUid {
        val path = "donations"
        db.collection(path)
            .whereEqualTo("status", DonationStatus.AVAILABLE.name)
            .snapshots()
            .map { snap ->
                snap.toObjects(DonationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .wrapFirestoreFlowErrors(path)
    }

    fun observeDonorDonations(): Flow<List<DonationItem>> = emptyOrRequireUid { uid ->
        val path = "donations"
        db.collection(path)
            .whereEqualTo("donorId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(DonationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .wrapFirestoreFlowErrors(path)
    }

    suspend fun publishDonation(
        donation: DonationItem,
        exactPickupAddress: String,
        donorPhone: String
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("donations").document()
        val donationId = docRef.id
        return try {
            require(donation.itemName.trim().length >= 2) { "Item name must be at least 2 characters." }
            require(donation.description.trim().length >= 4) { "Description must be at least 4 characters." }
            require(donation.quantityAvailable in 1L..100000L) { "Quantity must be between 1 and 100,000." }
            require(exactPickupAddress.trim().length >= 4) { "Exact pickup address is required." }
            require(donorPhone.trim().length >= 4) { "Contact phone number is required." }
            require(donation.donorConfirmedAccuracy) { "Please confirm accuracy and right to donate." }

            val generalLocation = listOf(donation.pickupArea, donation.pickupCity, donation.pickupPinCode)
                .filter { it.isNotBlank() }
                .joinToString(", ")
                .ifBlank { donation.pickupCity.ifBlank { "Local Community Area" } }

            val safeDonorName = donation.donorName.trim()
                .ifBlank { auth.currentUser?.displayName?.trim().orEmpty() }
                .ifBlank { "Neednest Donor" }
                .take(80)

            val batch = db.batch()
            val donationPayload = mutableMapOf<String, Any?>(
                "donorId" to uid,
                "donorName" to safeDonorName,
                "itemName" to donation.itemName.trim().take(100),
                "category" to donation.category.trim().take(60),
                "customCategory" to donation.customCategory?.trim()?.take(60)?.takeIf { it.isNotBlank() },
                "description" to donation.description.trim().take(1000),
                "quantityAvailable" to donation.quantityAvailable,
                "quantityReserved" to 0L,
                "unit" to donation.unit.trim().ifBlank { "units" }.take(30),
                "condition" to donation.condition,
                "expiryDate" to donation.expiryDate?.trim()?.take(40)?.takeIf { it.isNotBlank() },
                "manufacturingInfo" to donation.manufacturingInfo?.trim()?.take(120)?.takeIf { it.isNotBlank() },
                "foodType" to donation.foodType?.trim()?.take(60)?.takeIf { it.isNotBlank() },
                "storageConditions" to donation.storageConditions?.trim()?.take(120)?.takeIf { it.isNotBlank() },
                "imageUrls" to donation.imageUrls.take(3),
                "pickupCity" to donation.pickupCity.trim().take(60),
                "pickupDistrict" to donation.pickupDistrict.trim().take(60),
                "pickupArea" to donation.pickupArea.trim().take(80),
                "pickupPinCode" to donation.pickupPinCode.trim().take(16),
                "pickupLocation" to generalLocation.take(140),
                "pickupAvailability" to donation.pickupAvailability?.trim()?.take(120)?.takeIf { it.isNotBlank() },
                "preferredPickupWindow" to donation.preferredPickupWindow?.trim()?.take(120)?.takeIf { it.isNotBlank() },
                "specialInstructions" to donation.specialInstructions?.trim()?.take(300)?.takeIf { it.isNotBlank() },
                "donorConfirmedAccuracy" to true,
                "status" to DonationStatus.AVAILABLE.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            batch.set(docRef, donationPayload)

            val privateRef = docRef.collection("privateDetails").document("contact")
            batch.set(
                privateRef,
                mapOf(
                    "donorId" to uid,
                    "exactPickupAddress" to exactPickupAddress.trim().take(250),
                    "donorPhone" to donorPhone.trim().take(30),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            addNotificationToBatch(
                batch = batch,
                recipientUserId = uid,
                senderId = uid,
                title = "Donation Published",
                message = "Your listing \"${donation.itemName.trim()}\" is now live in the Neednest marketplace.",
                relatedId = donationId,
                type = "DONATION_PUBLISHED"
            )

            batch.commit().await()
            Result.success(donationId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "donations/$donationId")
            Result.failure(e)
        }
    }

    suspend fun updateDonationDetails(
        donationId: String,
        itemName: String,
        description: String,
        quantityAvailable: Long,
        unit: String,
        specialInstructions: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "donations/$donationId"
        return try {
            require(itemName.trim().length >= 2) { "Item name must be at least 2 characters." }
            require(description.trim().length >= 4) { "Description must be at least 4 characters." }
            require(quantityAvailable >= 0L) { "Quantity cannot be negative." }
            val updates = mutableMapOf<String, Any>(
                "itemName" to itemName.trim().take(100),
                "description" to description.trim().take(1000),
                "quantityAvailable" to quantityAvailable,
                "unit" to unit.trim().take(30),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!specialInstructions.isNullOrBlank()) {
                updates["specialInstructions"] = specialInstructions.trim().take(300)
            }
            db.collection("donations").document(donationId).update(updates).await()
            logActivity(uid, "UPDATE_DONATION", "DONATION", donationId, "Updated listing details")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDonationStatus(donationId: String, newStatus: DonationStatus): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "donations/$donationId"
        return try {
            db.collection("donations").document(donationId).update(
                mapOf(
                    "status" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logActivity(uid, "STATUS_DONATION", "DONATION", donationId, "Changed status to ${newStatus.name}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- DONATION REQUESTS & SELF-PICKUP ---

    fun observeDonorRequests(): Flow<List<DonationRequest>> = emptyOrRequireUid { uid ->
        val path = "donationRequests"
        db.collection(path)
            .whereEqualTo("donorId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(DonationRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .wrapFirestoreFlowErrors(path)
    }

    fun observeMySubmittedRequests(): Flow<List<DonationRequest>> = emptyOrRequireUid { uid ->
        val path = "donationRequests"
        db.collection(path)
            .whereEqualTo("recipientId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(DonationRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .wrapFirestoreFlowErrors(path)
    }

    suspend fun submitDonationRequest(
        donation: DonationItem,
        recipientProfile: UserProfile,
        requestedQuantity: Long,
        reason: String,
        requiredDate: String,
        deliveryMethod: DeliveryMethod,
        recipientAddress: String,
        recipientContact: String,
        additionalInfo: String?
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val reqRef = db.collection("donationRequests").document()
        return try {
            require(donation.donorId != uid) { "You cannot request your own donation." }
            require(requestedQuantity in 1L..donation.quantityAvailable) {
                "Requested quantity must be between 1 and ${donation.quantityAvailable}."
            }
            require(reason.trim().length >= 3) { "Please provide a reason for requesting." }
            require(recipientAddress.trim().length >= 4) { "Delivery/contact address is required." }
            require(recipientContact.trim().length >= 4) { "Contact number is required." }

            // Prevent duplicate active requests for the same donation by the same recipient
            val existingReqs = db.collection("donationRequests")
                .whereEqualTo("recipientId", uid)
                .whereEqualTo("donationId", donation.id)
                .get()
                .await()
                .toObjects(DonationRequest::class.java)
            val hasActive = existingReqs.any {
                it.statusEnum in listOf(
                    RequestStatus.PENDING,
                    RequestStatus.APPROVED,
                    RequestStatus.AWAITING_VOLUNTEER,
                    RequestStatus.IN_PROGRESS
                )
            }
            if (hasActive) {
                return Result.failure(IllegalStateException("You already have an active request for this item."))
            }

            val generalArea = recipientProfile.generalArea.ifBlank {
                recipientAddress.trim().take(40)
            }
            val batch = db.batch()
            val payload = mutableMapOf<String, Any?>(
                "donationId" to donation.id,
                "donorId" to donation.donorId,
                "donorName" to donation.donorName,
                "recipientId" to uid,
                "recipientName" to recipientProfile.fullName.ifBlank { "Partner NGO" },
                "itemName" to donation.itemName,
                "category" to donation.displayCategory,
                "requestedQuantity" to requestedQuantity,
                "reason" to reason.trim().take(400),
                "requiredDate" to requiredDate.trim().take(40),
                "deliveryMethod" to deliveryMethod.name,
                "recipientAddress" to recipientAddress.trim().take(250),
                "generalDeliveryArea" to generalArea.take(140),
                "recipientContact" to recipientContact.trim().take(30),
                "additionalInfo" to additionalInfo?.trim()?.take(300)?.takeIf { it.isNotBlank() },
                "requestStatus" to RequestStatus.PENDING.name,
                "recipientConfirmed" to false,
                "donorConfirmed" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            batch.set(reqRef, payload)

            // Notify donor
            addNotificationToBatch(
                batch = batch,
                recipientUserId = donation.donorId,
                senderId = uid,
                title = "New Request for ${donation.itemName}",
                message = "${recipientProfile.fullName.ifBlank { "An NGO" }} requested $requestedQuantity ${donation.unit} via ${deliveryMethod.label}.",
                relatedId = reqRef.id,
                type = "REQUEST_RECEIVED"
            )
            // Notify recipient confirmation
            addNotificationToBatch(
                batch = batch,
                recipientUserId = uid,
                senderId = uid,
                title = "Request Sent",
                message = "Your request for $requestedQuantity ${donation.unit} of ${donation.itemName} was sent to ${donation.donorName}.",
                relatedId = reqRef.id,
                type = "REQUEST_SENT"
            )

            batch.commit().await()
            Result.success(reqRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "donationRequests/${reqRef.id}")
            Result.failure(e)
        }
    }

    suspend fun approveRequest(request: DonationRequest): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val reqRef = db.collection("donationRequests").document(request.id)
        val donationRef = db.collection("donations").document(request.donationId)
        val privateRef = donationRef.collection("privateDetails").document("contact")

        return try {
            val newDeliveryId = if (request.deliveryMethodEnum == DeliveryMethod.VOLUNTEER_DELIVERY) {
                db.collection("deliveries").document().id
            } else null

            db.runTransaction { tx ->
                val donationSnap = tx.get(donationRef)
                val reqSnap = tx.get(reqRef)
                val privateSnap = tx.get(privateRef)

                val currentAvail = donationSnap.getLong("quantityAvailable") ?: 0L
                val currentReserved = donationSnap.getLong("quantityReserved") ?: 0L
                val reqStatus = reqSnap.getString("requestStatus") ?: ""
                if (reqStatus != RequestStatus.PENDING.name) {
                    throw IllegalStateException("Request has already been processed.")
                }
                if (currentAvail < request.requestedQuantity) {
                    throw IllegalStateException("Insufficient remaining quantity available.")
                }

                val exactPickupAddress = privateSnap.getString("exactPickupAddress")
                    ?: donationSnap.getString("pickupLocation")
                    ?: "Contact donor"
                val donorPhone = privateSnap.getString("donorPhone") ?: ""
                val pickupGeneralArea = donationSnap.getString("pickupLocation") ?: "Local Area"
                val specialInstructions = donationSnap.getString("specialInstructions")

                val nextAvail = currentAvail - request.requestedQuantity
                val nextReserved = currentReserved + request.requestedQuantity
                val nextDonationStatus = if (nextAvail == 0L) DonationStatus.RESERVED.name else DonationStatus.AVAILABLE.name

                tx.update(
                    donationRef,
                    mapOf(
                        "quantityAvailable" to nextAvail,
                        "quantityReserved" to nextReserved,
                        "status" to nextDonationStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (request.deliveryMethodEnum == DeliveryMethod.SELF_PICKUP) {
                    tx.update(
                        reqRef,
                        mapOf(
                            "requestStatus" to RequestStatus.APPROVED.name,
                            "approvedPickupAddress" to exactPickupAddress,
                            "approvedDonorContact" to donorPhone,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.update(
                        reqRef,
                        mapOf(
                            "requestStatus" to RequestStatus.AWAITING_VOLUNTEER.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    val delRef = db.collection("deliveries").document(newDeliveryId!!)
                    val delPayload = mutableMapOf<String, Any?>(
                        "requestId" to request.id,
                        "donationId" to request.donationId,
                        "donorId" to uid,
                        "donorName" to request.donorName,
                        "recipientId" to request.recipientId,
                        "recipientName" to request.recipientName,
                        "volunteerId" to "",
                        "volunteerName" to "",
                        "itemName" to request.itemName,
                        "category" to request.category,
                        "quantity" to request.requestedQuantity,
                        "pickupLocation" to pickupGeneralArea,
                        "deliveryLocation" to request.generalDeliveryArea,
                        "preferredDate" to request.requiredDate,
                        "specialInstructions" to specialInstructions,
                        "deliveryStatus" to DeliveryStatus.AWAITING_VOLUNTEER.name,
                        "confirmationCode" to UUID.randomUUID().toString().take(6).uppercase(),
                        "recipientConfirmed" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null } as Map<String, Any>
                    tx.set(delRef, delPayload)

                    val authAddrRef = delRef.collection("authorizedAddresses").document("route")
                    tx.set(
                        authAddrRef,
                        mapOf(
                            "donorId" to uid,
                            "recipientId" to request.recipientId,
                            "exactPickupAddress" to exactPickupAddress,
                            "donorPhone" to donorPhone,
                            "exactDeliveryAddress" to request.recipientAddress,
                            "recipientPhone" to request.recipientContact,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()

            // Send notification to recipient (and donor confirmation for delivery task)
            val notifyBatch = db.batch()
            if (request.deliveryMethodEnum == DeliveryMethod.SELF_PICKUP) {
                addNotificationToBatch(
                    batch = notifyBatch,
                    recipientUserId = request.recipientId,
                    senderId = uid,
                    title = "Self-Pickup Approved!",
                    message = "Your request for ${request.itemName} was approved. Pickup address and contact are now unlocked.",
                    relatedId = request.id,
                    type = "REQUEST_APPROVED"
                )
            } else {
                addNotificationToBatch(
                    batch = notifyBatch,
                    recipientUserId = request.recipientId,
                    senderId = uid,
                    title = "Delivery Approved — Awaiting Volunteer",
                    message = "${request.donorName} approved your request for ${request.itemName}. A volunteer task is now open.",
                    relatedId = newDeliveryId ?: request.id,
                    type = "DELIVERY_AVAILABLE"
                )
            }
            notifyBatch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "donationRequests/${request.id}")
            Result.failure(e)
        }
    }

    suspend fun rejectRequest(request: DonationRequest): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            val batch = db.batch()
            batch.update(
                db.collection("donationRequests").document(request.id),
                mapOf(
                    "requestStatus" to RequestStatus.REJECTED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            addNotificationToBatch(
                batch = batch,
                recipientUserId = request.recipientId,
                senderId = uid,
                title = "Request Declined",
                message = "Your request for ${request.itemName} could not be fulfilled at this time.",
                relatedId = request.id,
                type = "REQUEST_REJECTED"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "donationRequests/${request.id}")
            Result.failure(e)
        }
    }

    suspend fun confirmSelfPickupCompletion(request: DonationRequest, asDonor: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val reqRef = db.collection("donationRequests").document(request.id)
        val donationRef = db.collection("donations").document(request.donationId)
        return try {
            var completedNow = false
            db.runTransaction { tx ->
                val reqSnap = tx.get(reqRef)
                val donationSnap = tx.get(donationRef)
                val donorDone = (reqSnap.getBoolean("donorConfirmed") ?: false) || asDonor
                val recipientDone = (reqSnap.getBoolean("recipientConfirmed") ?: false) || !asDonor
                completedNow = donorDone && recipientDone

                val reqUpdates = mutableMapOf<String, Any>(
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (asDonor) reqUpdates["donorConfirmed"] = true else reqUpdates["recipientConfirmed"] = true
                if (completedNow) {
                    reqUpdates["requestStatus"] = RequestStatus.COMPLETED.name
                }
                tx.update(reqRef, reqUpdates)

                if (completedNow) {
                    val avail = donationSnap.getLong("quantityAvailable") ?: 0L
                    val reserved = donationSnap.getLong("quantityReserved") ?: 0L
                    val nextReserved = (reserved - request.requestedQuantity).coerceAtLeast(0L)
                    val nextStatus = if (avail == 0L && nextReserved == 0L) {
                        DonationStatus.COMPLETED.name
                    } else if (avail > 0L) {
                        DonationStatus.AVAILABLE.name
                    } else {
                        DonationStatus.RESERVED.name
                    }
                    val donUpdates = mutableMapOf<String, Any>(
                        "quantityReserved" to nextReserved,
                        "status" to nextStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (!asDonor) {
                        donUpdates["lastCompletedRefId"] = request.id
                    }
                    tx.update(donationRef, donUpdates)
                }
            }.await()

            val otherUser = if (asDonor) request.recipientId else request.donorId
            val batch = db.batch()
            addNotificationToBatch(
                batch = batch,
                recipientUserId = otherUser,
                senderId = uid,
                title = if (completedNow) "Self-Pickup Completed" else "Pickup Confirmation Received",
                message = if (completedNow) {
                    "Both parties confirmed pickup of ${request.itemName}. Thank you for sharing with Neednest!"
                } else {
                    "One party confirmed pickup of ${request.itemName}. Please confirm completion on your dashboard."
                },
                relatedId = request.id,
                type = if (completedNow) "DELIVERY_COMPLETED" else "PICKUP_CONFIRMED"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "donationRequests/${request.id}")
            Result.failure(e)
        }
    }

    // --- VOLUNTEER DELIVERIES ---

    fun observeAvailableDeliveries(): Flow<List<DeliveryTask>> = emptyOrRequireUid {
        val path = "deliveries"
        db.collection(path)
            .whereEqualTo("deliveryStatus", DeliveryStatus.AWAITING_VOLUNTEER.name)
            .snapshots()
            .map { snap ->
                snap.toObjects(DeliveryTask::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .wrapFirestoreFlowErrors(path)
    }

    fun observeVolunteerDeliveries(): Flow<List<DeliveryTask>> = emptyOrRequireUid { uid ->
        val path = "deliveries"
        db.collection(path)
            .whereEqualTo("volunteerId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(DeliveryTask::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .wrapFirestoreFlowErrors(path)
    }

    fun observeDonorDeliveries(): Flow<List<DeliveryTask>> = emptyOrRequireUid { uid ->
        val path = "deliveries"
        db.collection(path)
            .whereEqualTo("donorId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(DeliveryTask::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .wrapFirestoreFlowErrors(path)
    }

    fun observeMyRequestedDeliveries(): Flow<List<DeliveryTask>> = emptyOrRequireUid { uid ->
        val path = "deliveries"
        db.collection(path)
            .whereEqualTo("recipientId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(DeliveryTask::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .wrapFirestoreFlowErrors(path)
    }

    suspend fun getAuthorizedDeliveryAddresses(deliveryId: String): Result<DeliveryAuthorizedAddresses> {
        val path = "deliveries/$deliveryId/authorizedAddresses/route"
        return try {
            val snap = db.collection("deliveries").document(deliveryId)
                .collection("authorizedAddresses").document("route")
                .get().await()
            val data = snap.toObject(DeliveryAuthorizedAddresses::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Authorized addresses unavailable"))
            Result.success(data)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun acceptDeliveryTask(delivery: DeliveryTask, volunteerName: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val delRef = db.collection("deliveries").document(delivery.id)
        return try {
            db.runTransaction { tx ->
                val snap = tx.get(delRef)
                val currentStatus = snap.getString("deliveryStatus") ?: ""
                val currentVol = snap.getString("volunteerId") ?: ""
                if (currentStatus != DeliveryStatus.AWAITING_VOLUNTEER.name || currentVol.isNotBlank()) {
                    throw IllegalStateException("This delivery task has already been accepted by another volunteer.")
                }
                tx.update(
                    delRef,
                    mapOf(
                        "volunteerId" to uid,
                        "volunteerName" to volunteerName.ifBlank { "Neednest Volunteer" }.take(80),
                        "deliveryStatus" to DeliveryStatus.VOLUNTEER_ASSIGNED.name,
                        "acceptedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            val batch = db.batch()
            val vName = volunteerName.ifBlank { "A Neednest volunteer" }
            addNotificationToBatch(
                batch = batch,
                recipientUserId = delivery.donorId,
                senderId = uid,
                title = "Volunteer Assigned",
                message = "$vName accepted the pickup for ${delivery.itemName}.",
                relatedId = delivery.id,
                type = "VOLUNTEER_ASSIGNED"
            )
            addNotificationToBatch(
                batch = batch,
                recipientUserId = delivery.recipientId,
                senderId = uid,
                title = "Volunteer Assigned",
                message = "$vName will pick up and deliver ${delivery.itemName} to you.",
                relatedId = delivery.id,
                type = "VOLUNTEER_ASSIGNED"
            )
            addNotificationToBatch(
                batch = batch,
                recipientUserId = uid,
                senderId = uid,
                title = "Delivery Accepted",
                message = "Pickup and delivery addresses for ${delivery.itemName} are now unlocked.",
                relatedId = delivery.id,
                type = "VOLUNTEER_ASSIGNED"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "deliveries/${delivery.id}")
            Result.failure(e)
        }
    }

    suspend fun updateDeliveryMilestone(
        delivery: DeliveryTask,
        nextStatus: DeliveryStatus,
        proofNote: String? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val delRef = db.collection("deliveries").document(delivery.id)
        return try {
            val updates = mutableMapOf<String, Any>(
                "deliveryStatus" to nextStatus.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (nextStatus == DeliveryStatus.PICKED_UP) {
                updates["pickedUpAt"] = FieldValue.serverTimestamp()
            }
            if (nextStatus == DeliveryStatus.DELIVERED) {
                updates["deliveredAt"] = FieldValue.serverTimestamp()
                if (!proofNote.isNullOrBlank()) {
                    updates["deliveryProofNote"] = proofNote.trim().take(250)
                }
            }
            delRef.update(updates).await()

            val (title, msg, type) = when (nextStatus) {
                DeliveryStatus.PICKUP_IN_PROGRESS -> Triple(
                    "Pickup in Progress",
                    "${delivery.volunteerName} is heading to pick up ${delivery.itemName}.",
                    "PICKUP_IN_PROGRESS"
                )
                DeliveryStatus.PICKED_UP -> Triple(
                    "Item Picked Up",
                    "${delivery.volunteerName} has collected ${delivery.itemName}.",
                    "PICKED_UP"
                )
                DeliveryStatus.OUT_FOR_DELIVERY -> Triple(
                    "Out for Delivery",
                    "${delivery.itemName} is out for delivery to ${delivery.recipientName}.",
                    "OUT_FOR_DELIVERY"
                )
                DeliveryStatus.DELIVERED -> Triple(
                    "Item Delivered — Please Confirm Receipt",
                    "${delivery.volunteerName} marked ${delivery.itemName} as delivered. Please confirm receipt.",
                    "DELIVERED"
                )
                else -> Triple("Delivery Updated", "Status updated to ${nextStatus.label}.", "DELIVERY_UPDATED")
            }

            val batch = db.batch()
            addNotificationToBatch(batch, delivery.donorId, uid, title, msg, delivery.id, type)
            addNotificationToBatch(batch, delivery.recipientId, uid, title, msg, delivery.id, type)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "deliveries/${delivery.id}")
            Result.failure(e)
        }
    }

    suspend fun confirmDeliveryReceipt(delivery: DeliveryTask): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val delRef = db.collection("deliveries").document(delivery.id)
        val reqRef = db.collection("donationRequests").document(delivery.requestId)
        val donationRef = db.collection("donations").document(delivery.donationId)
        return try {
            db.runTransaction { tx ->
                val delSnap = tx.get(delRef)
                val donSnap = tx.get(donationRef)
                if (delSnap.getString("deliveryStatus") != DeliveryStatus.DELIVERED.name) {
                    throw IllegalStateException("Delivery must be marked Delivered before confirming receipt.")
                }
                val avail = donSnap.getLong("quantityAvailable") ?: 0L
                val reserved = donSnap.getLong("quantityReserved") ?: 0L
                val nextReserved = (reserved - delivery.quantity).coerceAtLeast(0L)
                val nextDonStatus = if (avail == 0L && nextReserved == 0L) {
                    DonationStatus.COMPLETED.name
                } else if (avail > 0L) {
                    DonationStatus.AVAILABLE.name
                } else {
                    DonationStatus.RESERVED.name
                }

                tx.update(
                    delRef,
                    mapOf(
                        "deliveryStatus" to DeliveryStatus.COMPLETED.name,
                        "recipientConfirmed" to true,
                        "completedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    reqRef,
                    mapOf(
                        "requestStatus" to RequestStatus.COMPLETED.name,
                        "recipientConfirmed" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    donationRef,
                    mapOf(
                        "quantityReserved" to nextReserved,
                        "status" to nextDonStatus,
                        "lastCompletedRefId" to delivery.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            val batch = db.batch()
            addNotificationToBatch(
                batch, delivery.donorId, uid,
                "Delivery Completed",
                "${delivery.recipientName} confirmed receipt of ${delivery.itemName}.",
                delivery.id, "DELIVERY_COMPLETED"
            )
            if (delivery.volunteerId.isNotBlank()) {
                addNotificationToBatch(
                    batch, delivery.volunteerId, uid,
                    "Delivery Completed — Thank You!",
                    "${delivery.recipientName} confirmed receipt of ${delivery.itemName}.",
                    delivery.id, "DELIVERY_COMPLETED"
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "deliveries/${delivery.id}")
            Result.failure(e)
        }
    }

    suspend fun switchDeliveryToSelfPickup(delivery: DeliveryTask): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val delRef = db.collection("deliveries").document(delivery.id)
        val reqRef = db.collection("donationRequests").document(delivery.requestId)
        val authAddrRef = delRef.collection("authorizedAddresses").document("route")
        return try {
            val addrSnap = authAddrRef.get().await()
            val pickupAddr = addrSnap.getString("exactPickupAddress") ?: delivery.pickupLocation
            val donorPhone = addrSnap.getString("donorPhone") ?: ""

            val batch = db.batch()
            batch.update(
                delRef,
                mapOf(
                    "deliveryStatus" to DeliveryStatus.CANCELLED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                reqRef,
                mapOf(
                    "deliveryMethod" to DeliveryMethod.SELF_PICKUP.name,
                    "requestStatus" to RequestStatus.APPROVED.name,
                    "approvedPickupAddress" to pickupAddr,
                    "approvedDonorContact" to donorPhone,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            addNotificationToBatch(
                batch, delivery.donorId, uid,
                "Switched to Self-Pickup",
                "${delivery.recipientName} switched ${delivery.itemName} from Volunteer Delivery to Self-Pickup.",
                delivery.requestId, "SWITCHED_TO_SELF_PICKUP"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "deliveries/${delivery.id}")
            Result.failure(e)
        }
    }

    suspend fun notifyNoVolunteerAvailable(delivery: DeliveryTask): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            val batch = db.batch()
            addNotificationToBatch(
                batch, delivery.recipientId, uid,
                "No Volunteer Available Yet",
                "Your delivery for ${delivery.itemName} is still awaiting a volunteer. You can keep waiting or switch to Self-Pickup.",
                delivery.id, "NO_VOLUNTEER_AVAILABLE"
            )
            addNotificationToBatch(
                batch, delivery.donorId, uid,
                "Volunteer Assignment Delayed",
                "No volunteer has accepted ${delivery.itemName} yet. The task remains open for volunteers.",
                delivery.id, "NO_VOLUNTEER_AVAILABLE"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "notifications")
            Result.failure(e)
        }
    }

    suspend fun reportDisputeOnDelivery(delivery: DeliveryTask, reason: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            val batch = db.batch()
            batch.update(
                db.collection("deliveries").document(delivery.id),
                mapOf(
                    "deliveryStatus" to DeliveryStatus.DISPUTED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val repRef = db.collection("reports").document()
            batch.set(
                repRef,
                mapOf(
                    "reporterId" to uid,
                    "reporterName" to (auth.currentUser?.displayName ?: "Neednest User"),
                    "targetType" to ReportTargetType.DELIVERY.name,
                    "targetId" to delivery.id,
                    "subject" to "Delivery Dispute: ${delivery.itemName}",
                    "description" to reason.trim().take(800),
                    "status" to ReportStatus.OPEN.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            addNotificationToBatch(
                batch, delivery.donorId, uid,
                "Delivery Dispute Reported",
                "A dispute was logged for ${delivery.itemName} and queued for admin review.",
                delivery.id, "DISPUTE_REPORTED"
            )
            addNotificationToBatch(
                batch, delivery.recipientId, uid,
                "Delivery Dispute Reported",
                "A dispute was logged for ${delivery.itemName} and queued for admin review.",
                delivery.id, "DISPUTE_REPORTED"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "deliveries/${delivery.id}")
            Result.failure(e)
        }
    }

    // --- ORGANIZATIONS & NEEDS ---

    fun observeMyOrganization(): Flow<OrganizationProfile?> = emptyOrRequireUid { uid ->
        val path = "organizations"
        db.collection(path)
            .whereEqualTo("ownerId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(OrganizationProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .firstOrNull()
            }
            .wrapFirestoreFlowErrors(path)
    }

    fun observeOpenOrgNeeds(): Flow<List<OrgNeed>> = emptyOrRequireUid {
        val path = "orgNeeds"
        db.collection(path)
            .whereEqualTo("status", NeedStatus.OPEN.name)
            .snapshots()
            .map { snap ->
                snap.toObjects(OrgNeed::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .wrapFirestoreFlowErrors(path)
    }

    fun observeMyOrgNeeds(): Flow<List<OrgNeed>> = emptyOrRequireUid { uid ->
        val path = "orgNeeds"
        db.collection(path)
            .whereEqualTo("ownerId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(OrgNeed::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .wrapFirestoreFlowErrors(path)
    }

    suspend fun saveOrganization(org: OrganizationProfile): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            val isNew = org.id.isBlank()
            val docRef = if (isNew) db.collection("organizations").document() else db.collection("organizations").document(org.id)
            if (isNew) {
                val payload = mutableMapOf<String, Any?>(
                    "ownerId" to uid,
                    "organizationName" to org.organizationName.trim().take(120),
                    "officialEmail" to org.officialEmail.trim().take(120),
                    "contactNumber" to org.contactNumber.trim().take(30),
                    "address" to org.address.trim().take(250),
                    "organizationType" to org.organizationType.trim().take(60),
                    "registrationDetails" to org.registrationDetails?.trim()?.take(250)?.takeIf { it.isNotBlank() },
                    "authorizedRepresentative" to org.authorizedRepresentative.trim().take(80),
                    "verificationStatus" to VerificationStatus.PENDING.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "organizationName" to org.organizationName.trim().take(120),
                    "officialEmail" to org.officialEmail.trim().take(120),
                    "contactNumber" to org.contactNumber.trim().take(30),
                    "address" to org.address.trim().take(250),
                    "organizationType" to org.organizationType.trim().take(60),
                    "authorizedRepresentative" to org.authorizedRepresentative.trim().take(80),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!org.registrationDetails.isNullOrBlank()) {
                    updates["registrationDetails"] = org.registrationDetails.trim().take(250)
                }
                docRef.update(updates).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "organizations")
            Result.failure(e)
        }
    }

    suspend fun postOrgNeed(
        org: OrganizationProfile,
        title: String,
        category: String,
        quantityNeeded: Long,
        unit: String,
        city: String,
        description: String
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val ref = db.collection("orgNeeds").document()
        return try {
            val payload = mapOf(
                "orgId" to org.id,
                "ownerId" to uid,
                "organizationName" to org.organizationName,
                "verifiedOrg" to (org.verificationEnum == VerificationStatus.VERIFIED),
                "title" to title.trim().take(120),
                "category" to category.trim().take(60),
                "quantityNeeded" to quantityNeeded.coerceAtLeast(1L),
                "unit" to unit.trim().take(30),
                "city" to city.trim().take(60),
                "description" to description.trim().take(500),
                "status" to NeedStatus.OPEN.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "orgNeeds/${ref.id}")
            Result.failure(e)
        }
    }

    suspend fun updateOrgNeedStatus(needId: String, status: NeedStatus): Result<Unit> {
        return try {
            db.collection("orgNeeds").document(needId).update(
                mapOf("status" to status.name, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "orgNeeds/$needId")
            Result.failure(e)
        }
    }

    // --- NOTIFICATIONS ---

    fun observeNotifications(): Flow<List<AppNotification>> = emptyOrRequireUid { uid ->
        val path = "notifications"
        db.collection(path)
            .whereEqualTo("recipientUserId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.timestamp?.seconds ?: 0L }
            }
            .wrapFirestoreFlowErrors(path)
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        return try {
            db.collection("notifications").document(notificationId).update("read", true).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "notifications/$notificationId")
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(notifications: List<AppNotification>): Result<Unit> {
        return try {
            val unread = notifications.filter { !it.read && it.id.isNotBlank() }
            if (unread.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            unread.take(40).forEach { n ->
                batch.update(db.collection("notifications").document(n.id), "read", true)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "notifications")
            Result.failure(e)
        }
    }

    // --- REPORTS & RATINGS ---

    fun observeMyReports(): Flow<List<ReportItem>> = emptyOrRequireUid { uid ->
        val path = "reports"
        db.collection(path)
            .whereEqualTo("reporterId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(ReportItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .wrapFirestoreFlowErrors(path)
    }

    suspend fun submitReport(
        reporterName: String,
        targetType: ReportTargetType,
        targetId: String,
        subject: String,
        description: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val ref = db.collection("reports").document()
        return try {
            require(subject.trim().length >= 2) { "Subject is required." }
            require(description.trim().length >= 4) { "Description must be at least 4 characters." }
            ref.set(
                mapOf(
                    "reporterId" to uid,
                    "reporterName" to reporterName.ifBlank { "Neednest Member" }.take(80),
                    "targetType" to targetType.name,
                    "targetId" to targetId.ifBlank { "general" }.take(128),
                    "subject" to subject.trim().take(120),
                    "description" to description.trim().take(800),
                    "status" to ReportStatus.OPEN.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "reports/${ref.id}")
            Result.failure(e)
        }
    }

    fun observeMyRatings(): Flow<List<UserRating>> = emptyOrRequireUid { uid ->
        val path = "ratings"
        db.collection(path)
            .whereEqualTo("targetUserId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(UserRating::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .wrapFirestoreFlowErrors(path)
    }

    suspend fun submitRating(
        raterName: String,
        targetUserId: String,
        relatedId: String,
        score: Int,
        comment: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val ref = db.collection("ratings").document()
        return try {
            require(targetUserId != uid) { "Cannot rate yourself." }
            require(score in 1..5) { "Score must be between 1 and 5." }
            ref.set(
                mapOf(
                    "raterId" to uid,
                    "raterName" to raterName.ifBlank { "Neednest Member" }.take(80),
                    "targetUserId" to targetUserId,
                    "relatedId" to relatedId.take(128),
                    "score" to score.toLong(),
                    "comment" to comment.trim().take(300),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "ratings/${ref.id}")
            Result.failure(e)
        }
    }

    // --- ADMIN STREAMS & ACTIONS ---

    fun observeAllUsersAdmin(): Flow<List<UserProfile>> =
        db.collection("users").snapshots()
            .map { it.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .wrapFirestoreFlowErrors("users")

    fun observeAllDonationsAdmin(): Flow<List<DonationItem>> =
        db.collection("donations").snapshots()
            .map { snap ->
                snap.toObjects(DonationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .wrapFirestoreFlowErrors("donations")

    fun observeAllRequestsAdmin(): Flow<List<DonationRequest>> =
        db.collection("donationRequests").snapshots()
            .map { snap ->
                snap.toObjects(DonationRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .wrapFirestoreFlowErrors("donationRequests")

    fun observeAllDeliveriesAdmin(): Flow<List<DeliveryTask>> =
        db.collection("deliveries").snapshots()
            .map { snap ->
                snap.toObjects(DeliveryTask::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .wrapFirestoreFlowErrors("deliveries")

    fun observeAllOrganizationsAdmin(): Flow<List<OrganizationProfile>> =
        db.collection("organizations").snapshots()
            .map { snap ->
                snap.toObjects(OrganizationProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .wrapFirestoreFlowErrors("organizations")

    fun observeAllReportsAdmin(): Flow<List<ReportItem>> =
        db.collection("reports").snapshots()
            .map { snap ->
                snap.toObjects(ReportItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .wrapFirestoreFlowErrors("reports")

    fun observeActivityLogsAdmin(): Flow<List<ActivityLogItem>> =
        db.collection("activityLogs").snapshots()
            .map { snap ->
                snap.toObjects(ActivityLogItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.timestamp?.seconds ?: 0L }
            }
            .wrapFirestoreFlowErrors("activityLogs")

    suspend fun toggleUserSuspension(targetUid: String, suspendAccount: Boolean): Result<Unit> {
        val adminUid = requireUserId()
        return try {
            db.collection("users").document(targetUid).update(
                mapOf("suspended" to suspendAccount, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            logActivity(
                adminUid,
                if (suspendAccount) "SUSPEND_USER" else "REACTIVATE_USER",
                "USER",
                targetUid,
                if (suspendAccount) "Suspended user account" else "Reactivated user account"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$targetUid")
            Result.failure(e)
        }
    }

    suspend fun adminUpdateUserRole(targetUid: String, newRole: UserRole): Result<Unit> {
        val adminUid = requireUserId()
        return try {
            db.collection("users").document(targetUid).update(
                mapOf("role" to newRole.name, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            logActivity(adminUid, "CHANGE_USER_ROLE", "USER", targetUid, "Updated role to ${newRole.name}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$targetUid")
            Result.failure(e)
        }
    }

    suspend fun adminVerifyOrganization(org: OrganizationProfile, status: VerificationStatus): Result<Unit> {
        val adminUid = requireUserId()
        return try {
            val batch = db.batch()
            batch.update(
                db.collection("organizations").document(org.id),
                mapOf(
                    "verificationStatus" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            addNotificationToBatch(
                batch = batch,
                recipientUserId = org.ownerId,
                senderId = adminUid,
                title = "Organization ${status.label}",
                message = "${org.organizationName} verification status updated to ${status.label}.",
                relatedId = org.id,
                type = "ORG_VERIFICATION"
            )
            batch.commit().await()
            logActivity(adminUid, "VERIFY_ORGANIZATION", "ORGANIZATION", org.id, "Set status to ${status.name}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "organizations/${org.id}")
            Result.failure(e)
        }
    }

    suspend fun adminRemoveDonation(donationId: String, donorId: String, itemName: String): Result<Unit> {
        val adminUid = requireUserId()
        return try {
            val batch = db.batch()
            batch.update(
                db.collection("donations").document(donationId),
                mapOf("status" to DonationStatus.REMOVED.name, "updatedAt" to FieldValue.serverTimestamp())
            )
            addNotificationToBatch(
                batch, donorId, adminUid,
                "Listing Removed by Admin",
                "Your listing \"$itemName\" was removed by moderation review.",
                donationId, "DONATION_REMOVED"
            )
            batch.commit().await()
            logActivity(adminUid, "REMOVE_DONATION", "DONATION", donationId, "Removed listing: $itemName")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "donations/$donationId")
            Result.failure(e)
        }
    }

    suspend fun adminResolveDeliveryDispute(delivery: DeliveryTask, resolutionStatus: DeliveryStatus): Result<Unit> {
        val adminUid = requireUserId()
        return try {
            val batch = db.batch()
            batch.update(
                db.collection("deliveries").document(delivery.id),
                mapOf(
                    "deliveryStatus" to resolutionStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            addNotificationToBatch(
                batch, delivery.donorId, adminUid,
                "Dispute Resolved",
                "Admin resolved the dispute for ${delivery.itemName} as ${resolutionStatus.label}.",
                delivery.id, "DISPUTE_RESOLVED"
            )
            addNotificationToBatch(
                batch, delivery.recipientId, adminUid,
                "Dispute Resolved",
                "Admin resolved the dispute for ${delivery.itemName} as ${resolutionStatus.label}.",
                delivery.id, "DISPUTE_RESOLVED"
            )
            batch.commit().await()
            logActivity(adminUid, "RESOLVE_DISPUTE", "DELIVERY", delivery.id, "Resolved as ${resolutionStatus.name}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "deliveries/${delivery.id}")
            Result.failure(e)
        }
    }

    suspend fun adminRespondToReport(reportId: String, status: ReportStatus, responseText: String): Result<Unit> {
        val adminUid = requireUserId()
        return try {
            db.collection("reports").document(reportId).update(
                mapOf(
                    "status" to status.name,
                    "adminResponse" to responseText.trim().take(500),
                    "resolvedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logActivity(adminUid, "RESPOND_REPORT", "REPORT", reportId, "Status: ${status.name}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "reports/$reportId")
            Result.failure(e)
        }
    }

    suspend fun adminAddCategory(name: String, sortOrder: Long): Result<Unit> {
        val adminUid = requireUserId()
        val ref = db.collection("categories").document()
        return try {
            ref.set(
                mapOf(
                    "name" to name.trim().take(60),
                    "enabled" to true,
                    "sortOrder" to sortOrder,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logActivity(adminUid, "ADD_CATEGORY", "CATEGORY", ref.id, "Added category: $name")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "categories/${ref.id}")
            Result.failure(e)
        }
    }

    suspend fun adminToggleCategory(category: CategoryItem): Result<Unit> {
        val adminUid = requireUserId()
        return try {
            db.collection("categories").document(category.id).update(
                mapOf(
                    "enabled" to !category.enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logActivity(adminUid, "TOGGLE_CATEGORY", "CATEGORY", category.id, "Enabled=${!category.enabled}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "categories/${category.id}")
            Result.failure(e)
        }
    }

    // --- HELPERS ---

    private fun addNotificationToBatch(
        batch: com.google.firebase.firestore.WriteBatch,
        recipientUserId: String,
        senderId: String,
        title: String,
        message: String,
        relatedId: String,
        type: String
    ) {
        if (recipientUserId.isBlank()) return
        val notifRef = db.collection("notifications").document()
        batch.set(
            notifRef,
            mapOf(
                "recipientUserId" to recipientUserId,
                "senderId" to senderId,
                "title" to title.take(120),
                "message" to message.take(400),
                "relatedId" to relatedId.take(128),
                "type" to type.take(60),
                "read" to false,
                "timestamp" to FieldValue.serverTimestamp()
            )
        )
    }

    private suspend fun logActivity(
        actorId: String,
        action: String,
        targetType: String,
        targetId: String,
        details: String
    ) {
        runCatching {
            db.collection("activityLogs").document().set(
                mapOf(
                    "actorId" to actorId,
                    "action" to action.take(100),
                    "targetType" to targetType.take(60),
                    "targetId" to targetId.take(128),
                    "details" to details.take(400),
                    "timestamp" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    companion object {
        const val ADMIN_EMAIL = "kboss8831@gmail.com"
    }
}
