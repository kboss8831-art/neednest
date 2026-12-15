package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.*
import com.example.data.remote.NeednestRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class AdminDashboardData(
    val users: List<UserProfile> = emptyList(),
    val donations: List<DonationItem> = emptyList(),
    val requests: List<DonationRequest> = emptyList(),
    val deliveries: List<DeliveryTask> = emptyList(),
    val organizations: List<OrganizationProfile> = emptyList(),
    val reports: List<ReportItem> = emptyList(),
    val logs: List<ActivityLogItem> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class NeednestViewModel(
    private val repository: NeednestRepository,
    val currentUserId: String
) : ViewModel() {

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _adminModeActive = MutableStateFlow(false)
    val adminModeActive: StateFlow<Boolean> = _adminModeActive.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _feedback = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val feedback: SharedFlow<String> = _feedback.asSharedFlow()

    private val _authorizedAddresses = MutableStateFlow<Map<String, DeliveryAuthorizedAddresses>>(emptyMap())
    val authorizedAddresses: StateFlow<Map<String, DeliveryAuthorizedAddresses>> = _authorizedAddresses.asStateFlow()

    init {
        viewModelScope.launch {
            _isAdmin.value = repository.checkIsAdmin(currentUserId)
        }
    }

    private fun <T> Flow<T>.toUiState(tag: String, fallbackError: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w("NeednestVM-$tag", fallbackError, rootError)
                emit(UiState.Error(rootError.message ?: fallbackError))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .toUiState("Profile", "Unable to load your profile")

    val categoriesState: StateFlow<List<String>> =
        repository.observeCategories()
            .map { list ->
                val active = list.filter { it.enabled }.map { it.name }
                if (active.isNotEmpty()) active else DEFAULT_NEEDNEST_CATEGORIES
            }
            .catch { emit(DEFAULT_NEEDNEST_CATEGORIES) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), DEFAULT_NEEDNEST_CATEGORIES)

    val allCategoriesAdminState: StateFlow<List<CategoryItem>> =
        repository.observeCategories()
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val availableDonationsState: StateFlow<UiState<List<DonationItem>>> =
        repository.observeAvailableDonations()
            .toUiState("Marketplace", "Failed to load available donations")

    val donorDonationsState: StateFlow<UiState<List<DonationItem>>> =
        repository.observeDonorDonations()
            .toUiState("DonorDonations", "Failed to load your donations")

    val donorRequestsState: StateFlow<UiState<List<DonationRequest>>> =
        repository.observeDonorRequests()
            .toUiState("DonorRequests", "Failed to load incoming requests")

    val orgRequestsState: StateFlow<UiState<List<DonationRequest>>> =
        repository.observeMySubmittedRequests()
            .toUiState("OrgRequests", "Failed to load your organization requests")

    val availableDeliveriesState: StateFlow<UiState<List<DeliveryTask>>> =
        repository.observeAvailableDeliveries()
            .toUiState("AvailableDeliveries", "Failed to load available deliveries")

    val volunteerDeliveriesState: StateFlow<UiState<List<DeliveryTask>>> =
        repository.observeVolunteerDeliveries()
            .toUiState("VolunteerDeliveries", "Failed to load your deliveries")

    val donorDeliveriesState: StateFlow<UiState<List<DeliveryTask>>> =
        repository.observeDonorDeliveries()
            .toUiState("DonorDeliveries", "Failed to load delivery updates")

    val orgDeliveriesState: StateFlow<UiState<List<DeliveryTask>>> =
        repository.observeMyRequestedDeliveries()
            .toUiState("OrgDeliveries", "Failed to load your organization deliveries")

    val myOrganizationState: StateFlow<UiState<OrganizationProfile?>> =
        repository.observeMyOrganization()
            .toUiState("MyOrg", "Failed to load organization details")

    val openOrgNeedsState: StateFlow<UiState<List<OrgNeed>>> =
        repository.observeOpenOrgNeeds()
            .toUiState("OrgNeeds", "Failed to load organization drives")

    val myOrgNeedsState: StateFlow<UiState<List<OrgNeed>>> =
        repository.observeMyOrgNeeds()
            .toUiState("MyOrgNeeds", "Failed to load your organization needs")

    val notificationsState: StateFlow<UiState<List<AppNotification>>> =
        repository.observeNotifications()
            .toUiState("Notifications", "Failed to load notifications")

    val myReportsState: StateFlow<UiState<List<ReportItem>>> =
        repository.observeMyReports()
            .toUiState("MyReports", "Failed to load reports")

    val myRatingsState: StateFlow<UiState<List<UserRating>>> =
        repository.observeMyRatings()
            .toUiState("MyRatings", "Failed to load ratings")

    val adminDataState: StateFlow<UiState<AdminDashboardData>> =
        _isAdmin.flatMapLatest { admin ->
            if (!admin) {
                flowOf(UiState.Success(AdminDashboardData()))
            } else {
                val baseStreams = combine(
                    repository.observeAllUsersAdmin(),
                    repository.observeAllDonationsAdmin(),
                    repository.observeAllRequestsAdmin(),
                    repository.observeAllDeliveriesAdmin(),
                    repository.observeAllOrganizationsAdmin()
                ) { users, donations, requests, deliveries, orgs ->
                    AdminDashboardData(
                        users = users,
                        donations = donations,
                        requests = requests,
                        deliveries = deliveries,
                        organizations = orgs
                    )
                }
                combine(
                    baseStreams,
                    repository.observeAllReportsAdmin(),
                    repository.observeActivityLogsAdmin()
                ) { base, reports, logs ->
                    base.copy(reports = reports, logs = logs)
                }.toUiState("Admin", "Failed to load administrator data")
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    fun setAdminMode(active: Boolean) {
        if (_isAdmin.value) {
            _adminModeActive.value = active
        }
    }

    private fun launchMutation(successMessage: String? = null, block: suspend () -> Result<*>) {
        viewModelScope.launch {
            _busy.value = true
            val result = block()
            _busy.value = false
            result.fold(
                onSuccess = {
                    if (!successMessage.isNullOrBlank()) {
                        _feedback.tryEmit(successMessage)
                    }
                },
                onFailure = { err ->
                    _feedback.tryEmit(err.message ?: "Action failed. Please try again.")
                }
            )
        }
    }

    fun saveProfile(profile: UserProfile, isCreate: Boolean) =
        launchMutation(if (isCreate) "Welcome to Neednest!" else "Profile updated") {
            repository.saveUserProfile(profile, isCreate)
        }

    fun switchRole(role: UserRole) {
        _adminModeActive.value = false
        launchMutation("Switched active dashboard to ${role.label}") {
            repository.switchUserRole(role)
        }
    }

    fun requestAdditionalRole(role: UserRole) =
        launchMutation("Requested ${role.label} role access") {
            repository.requestAdditionalRole(role)
        }

    fun publishDonation(
        donation: DonationItem,
        exactPickupAddress: String,
        donorPhone: String,
        onPublished: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _busy.value = true
            val result = repository.publishDonation(donation, exactPickupAddress, donorPhone)
            _busy.value = false
            result.fold(
                onSuccess = {
                    _feedback.tryEmit("Donation published to marketplace!")
                    onPublished()
                },
                onFailure = { err ->
                    _feedback.tryEmit(err.message ?: "Unable to publish donation.")
                }
            )
        }
    }

    fun updateDonationDetails(
        donationId: String,
        itemName: String,
        description: String,
        quantityAvailable: Long,
        unit: String,
        specialInstructions: String?
    ) = launchMutation("Donation updated") {
        repository.updateDonationDetails(donationId, itemName, description, quantityAvailable, unit, specialInstructions)
    }

    fun updateDonationStatus(donationId: String, status: DonationStatus) =
        launchMutation("Donation marked ${status.label}") {
            repository.updateDonationStatus(donationId, status)
        }

    fun submitDonationRequest(
        donation: DonationItem,
        recipientProfile: UserProfile,
        requestedQuantity: Long,
        reason: String,
        requiredDate: String,
        deliveryMethod: DeliveryMethod,
        recipientAddress: String,
        recipientContact: String,
        additionalInfo: String?,
        onSubmitted: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _busy.value = true
            val result = repository.submitDonationRequest(
                donation, recipientProfile, requestedQuantity, reason, requiredDate,
                deliveryMethod, recipientAddress, recipientContact, additionalInfo
            )
            _busy.value = false
            result.fold(
                onSuccess = {
                    _feedback.tryEmit("Request submitted to ${donation.donorName}!")
                    onSubmitted()
                },
                onFailure = { err ->
                    _feedback.tryEmit(err.message ?: "Could not submit request.")
                }
            )
        }
    }

    fun approveRequest(request: DonationRequest) =
        launchMutation("Request approved!") {
            repository.approveRequest(request)
        }

    fun rejectRequest(request: DonationRequest) =
        launchMutation("Request declined") {
            repository.rejectRequest(request)
        }

    fun confirmSelfPickupCompletion(request: DonationRequest, asDonor: Boolean) =
        launchMutation("Pickup confirmation recorded") {
            repository.confirmSelfPickupCompletion(request, asDonor)
        }

    fun acceptDeliveryTask(delivery: DeliveryTask, volunteerName: String) =
        launchMutation("Delivery assigned to you! Exact addresses unlocked.") {
            repository.acceptDeliveryTask(delivery, volunteerName)
        }

    fun updateDeliveryMilestone(delivery: DeliveryTask, nextStatus: DeliveryStatus, proofNote: String? = null) =
        launchMutation("Delivery updated to ${nextStatus.label}") {
            repository.updateDeliveryMilestone(delivery, nextStatus, proofNote)
        }

    fun confirmDeliveryReceipt(delivery: DeliveryTask) =
        launchMutation("Delivery completed! Thank you for confirming.") {
            repository.confirmDeliveryReceipt(delivery)
        }

    fun switchDeliveryToSelfPickup(delivery: DeliveryTask) =
        launchMutation("Switched to Self-Pickup. Pickup address unlocked in My Requests.") {
            repository.switchDeliveryToSelfPickup(delivery)
        }

    fun notifyNoVolunteerAvailable(delivery: DeliveryTask) =
        launchMutation("Delay notification sent to donor and NGO") {
            repository.notifyNoVolunteerAvailable(delivery)
        }

    fun reportDisputeOnDelivery(delivery: DeliveryTask, reason: String) =
        launchMutation("Dispute logged for admin review") {
            repository.reportDisputeOnDelivery(delivery, reason)
        }

    fun loadAuthorizedAddresses(deliveryId: String) {
        if (_authorizedAddresses.value.containsKey(deliveryId)) return
        viewModelScope.launch {
            repository.getAuthorizedDeliveryAddresses(deliveryId).onSuccess { addr ->
                _authorizedAddresses.value = _authorizedAddresses.value + (deliveryId to addr)
            }
        }
    }

    fun saveOrganization(org: OrganizationProfile) =
        launchMutation("Organization details saved") {
            repository.saveOrganization(org)
        }

    fun postOrgNeed(
        org: OrganizationProfile,
        title: String,
        category: String,
        quantityNeeded: Long,
        unit: String,
        city: String,
        description: String
    ) = launchMutation("Donation drive published") {
        repository.postOrgNeed(org, title, category, quantityNeeded, unit, city, description)
    }

    fun updateOrgNeedStatus(needId: String, status: NeedStatus) =
        launchMutation("Drive updated") {
            repository.updateOrgNeedStatus(needId, status)
        }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { repository.markNotificationRead(id) }
    }

    fun markAllNotificationsRead(list: List<AppNotification>) {
        viewModelScope.launch { repository.markAllNotificationsRead(list) }
    }

    fun submitReport(
        reporterName: String,
        targetType: ReportTargetType,
        targetId: String,
        subject: String,
        description: String
    ) = launchMutation("Report submitted. Thank you for helping keep Neednest safe.") {
        repository.submitReport(reporterName, targetType, targetId, subject, description)
    }

    fun submitRating(
        raterName: String,
        targetUserId: String,
        relatedId: String,
        score: Int,
        comment: String
    ) = launchMutation("Thank you for your rating!") {
        repository.submitRating(raterName, targetUserId, relatedId, score, comment)
    }

    // --- ADMIN ACTIONS ---

    fun adminToggleSuspension(uid: String, suspend: Boolean) =
        launchMutation(if (suspend) "Account suspended" else "Account reactivated") {
            repository.toggleUserSuspension(uid, suspend)
        }

    fun adminUpdateUserRole(uid: String, role: UserRole) =
        launchMutation("User role updated to ${role.label}") {
            repository.adminUpdateUserRole(uid, role)
        }

    fun adminVerifyOrganization(org: OrganizationProfile, status: VerificationStatus) =
        launchMutation("Organization marked ${status.label}") {
            repository.adminVerifyOrganization(org, status)
        }

    fun adminRemoveDonation(donationId: String, donorId: String, itemName: String) =
        launchMutation("Listing removed") {
            repository.adminRemoveDonation(donationId, donorId, itemName)
        }

    fun adminResolveDispute(delivery: DeliveryTask, resolutionStatus: DeliveryStatus) =
        launchMutation("Dispute resolved as ${resolutionStatus.label}") {
            repository.adminResolveDeliveryDispute(delivery, resolutionStatus)
        }

    fun adminRespondToReport(reportId: String, status: ReportStatus, responseText: String) =
        launchMutation("Report updated") {
            repository.adminRespondToReport(reportId, status, responseText)
        }

    fun adminAddCategory(name: String, sortOrder: Long) =
        launchMutation("Category added") {
            repository.adminAddCategory(name, sortOrder)
        }

    fun adminToggleCategory(cat: CategoryItem) =
        launchMutation("Category visibility updated") {
            repository.adminToggleCategory(cat)
        }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
