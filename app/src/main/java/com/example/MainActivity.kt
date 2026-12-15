package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.AuthScreen
import com.example.auth.RoleAndProfileSetupScreen
import com.example.auth.authStateFlow
import com.example.auth.signOutUser
import com.example.data.model.*
import com.example.data.remote.NeednestRepository
import com.example.ui.components.*
import com.example.ui.screens.*
import com.example.ui.theme.NeednestTheme
import com.example.ui.viewmodel.NeednestViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NeednestTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var showLegalDialog by remember { mutableStateOf(false) }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = {},
            onShowPrivacyPolicy = { showLegalDialog = true }
        )
    } else {
        key(user.uid) {
            AuthenticatedNeednestApp(
                currentUserId = user.uid,
                onOpenLegalSupport = { showLegalDialog = true }
            )
        }
    }

    if (showLegalDialog) {
        LegalAndSupportDialog(onDismiss = { showLegalDialog = false })
    }
}

@Composable
private fun AuthenticatedNeednestApp(
    currentUserId: String,
    onOpenLegalSupport: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: NeednestViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                NeednestViewModel(NeednestRepository(db), currentUserId)
            }
        }
    )

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.feedback.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val adminModeActive by viewModel.adminModeActive.collectAsStateWithLifecycle()
    val isBusy by viewModel.busy.collectAsStateWithLifecycle()

    var editingProfile by remember { mutableStateOf(false) }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var showProfileMenu by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = editingProfile || adminModeActive) {
        when {
            editingProfile -> editingProfile = false
            adminModeActive -> viewModel.setAdminMode(false)
        }
    }

    when (val pState = profileState) {
        is UiState.Loading -> {
            Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { padding ->
                Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Loading Neednest workspace...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        is UiState.Error -> {
            Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { padding ->
                Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Unable to connect to Neednest", style = MaterialTheme.typography.titleLarge)
                        Text(pState.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        Button(onClick = { signOutUser(credentialManager, scope) }) {
                            Text("Sign Out & Retry")
                        }
                    }
                }
            }
        }
        is UiState.Success -> {
            val profile = pState.data
            if (profile == null || editingProfile) {
                RoleAndProfileSetupScreen(
                    existingProfile = profile,
                    isAdmin = isAdmin,
                    isBusy = isBusy,
                    onSaveProfile = { updated, isCreate ->
                        viewModel.saveProfile(updated, isCreate)
                        editingProfile = false
                    },
                    onOpenAdminDashboard = {
                        editingProfile = false
                        viewModel.setAdminMode(true)
                    },
                    onSignOut = { signOutUser(credentialManager, scope) }
                )
            } else if (profile.suspended && !isAdmin) {
                Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Account Suspended", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.error)
                            Text(
                                "Your Neednest account has been suspended by an administrator. Contact support@neednest.org for assistance.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Button(onClick = { signOutUser(credentialManager, scope) }) { Text("Sign Out") }
                        }
                    }
                }
            } else {
                val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
                val unreadCount = (notificationsState as? UiState.Success)?.data?.count { !it.read } ?: 0
                val ratingsState by viewModel.myRatingsState.collectAsStateWithLifecycle()
                val myRatings = (ratingsState as? UiState.Success)?.data ?: emptyList()

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        NeednestTopBar(
                            profile = profile,
                            isAdmin = isAdmin,
                            adminModeActive = adminModeActive,
                            unreadCount = unreadCount,
                            onOpenNotifications = { showNotificationsSheet = true },
                            onOpenProfileMenu = { showProfileMenu = true },
                            onToggleAdminMode = { viewModel.setAdminMode(!adminModeActive) }
                        )
                    },
                    contentWindowInsets = WindowInsets.safeDrawing
                ) { padding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                    ) {
                        val categories by viewModel.categoriesState.collectAsStateWithLifecycle()

                        if (adminModeActive && isAdmin) {
                            val adminDataState by viewModel.adminDataState.collectAsStateWithLifecycle()
                            val adminCategories by viewModel.allCategoriesAdminState.collectAsStateWithLifecycle()
                            AdminDashboardScreen(
                                adminState = adminDataState,
                                categories = adminCategories,
                                isBusy = isBusy,
                                onToggleSuspension = viewModel::adminToggleSuspension,
                                onChangeUserRole = viewModel::adminUpdateUserRole,
                                onVerifyOrg = viewModel::adminVerifyOrganization,
                                onRemoveDonation = viewModel::adminRemoveDonation,
                                onResolveDispute = viewModel::adminResolveDispute,
                                onAddCategory = viewModel::adminAddCategory,
                                onToggleCategory = viewModel::adminToggleCategory,
                                onRespondReport = viewModel::adminRespondToReport
                            )
                        } else {
                            when (profile.userRole) {
                                UserRole.DONOR -> {
                                    val donorDonations by viewModel.donorDonationsState.collectAsStateWithLifecycle()
                                    val donorRequests by viewModel.donorRequestsState.collectAsStateWithLifecycle()
                                    val donorDeliveries by viewModel.donorDeliveriesState.collectAsStateWithLifecycle()
                                    val openOrgNeeds by viewModel.openOrgNeedsState.collectAsStateWithLifecycle()
                                    DonorDashboardScreen(
                                        profile = profile,
                                        categories = categories,
                                        myDonationsState = donorDonations,
                                        incomingRequestsState = donorRequests,
                                        donorDeliveriesState = donorDeliveries,
                                        openOrgNeedsState = openOrgNeeds,
                                        isBusy = isBusy,
                                        onPublishDonation = viewModel::publishDonation,
                                        onUpdateDonationDetails = viewModel::updateDonationDetails,
                                        onUpdateDonationStatus = viewModel::updateDonationStatus,
                                        onApproveRequest = viewModel::approveRequest,
                                        onRejectRequest = viewModel::rejectRequest,
                                        onConfirmSelfPickup = { req -> viewModel.confirmSelfPickupCompletion(req, asDonor = true) },
                                        onNotifyNoVolunteer = viewModel::notifyNoVolunteerAvailable,
                                        onReportDispute = viewModel::reportDisputeOnDelivery
                                    )
                                }
                                UserRole.VOLUNTEER -> {
                                    val availableDeliveries by viewModel.availableDeliveriesState.collectAsStateWithLifecycle()
                                    val volunteerDeliveries by viewModel.volunteerDeliveriesState.collectAsStateWithLifecycle()
                                    val authAddresses by viewModel.authorizedAddresses.collectAsStateWithLifecycle()
                                    VolunteerDashboardScreen(
                                        profile = profile,
                                        availableDeliveriesState = availableDeliveries,
                                        myDeliveriesState = volunteerDeliveries,
                                        authorizedAddressesMap = authAddresses,
                                        isBusy = isBusy,
                                        onAcceptDelivery = { task -> viewModel.acceptDeliveryTask(task, profile.fullName) },
                                        onLoadAuthorizedAddresses = viewModel::loadAuthorizedAddresses,
                                        onUpdateMilestone = viewModel::updateDeliveryMilestone,
                                        onReportDispute = viewModel::reportDisputeOnDelivery
                                    )
                                }
                                UserRole.ORGANIZATION -> {
                                    val myOrg by viewModel.myOrganizationState.collectAsStateWithLifecycle()
                                    val myOrgNeeds by viewModel.myOrgNeedsState.collectAsStateWithLifecycle()
                                    val availableDonations by viewModel.availableDonationsState.collectAsStateWithLifecycle()
                                    val orgRequests by viewModel.orgRequestsState.collectAsStateWithLifecycle()
                                    val orgDeliveries by viewModel.orgDeliveriesState.collectAsStateWithLifecycle()
                                    OrganizationDashboardScreen(
                                        profile = profile,
                                        categories = categories,
                                        myOrganizationState = myOrg,
                                        myOrgNeedsState = myOrgNeeds,
                                        availableDonationsState = availableDonations,
                                        myRequestsState = orgRequests,
                                        myDeliveriesState = orgDeliveries,
                                        isBusy = isBusy,
                                        onSaveOrganization = viewModel::saveOrganization,
                                        onPostNeed = viewModel::postOrgNeed,
                                        onUpdateNeedStatus = viewModel::updateOrgNeedStatus,
                                        onSubmitRequest = { don, qty, reason, date, method, addr, contact, info, done ->
                                            viewModel.submitDonationRequest(
                                                don, profile, qty, reason, date, method, addr, contact, info, done
                                            )
                                        },
                                        onConfirmSelfPickup = { req -> viewModel.confirmSelfPickupCompletion(req, asDonor = false) },
                                        onConfirmDeliveryReceipt = viewModel::confirmDeliveryReceipt,
                                        onSwitchToSelfPickup = viewModel::switchDeliveryToSelfPickup,
                                        onReportDispute = viewModel::reportDisputeOnDelivery,
                                        onSubmitReport = { type, id, subj, desc ->
                                            viewModel.submitReport(profile.fullName, type, id, subj, desc)
                                        },
                                        onSubmitRating = { targetUid, relatedId, score, comment ->
                                            viewModel.submitRating(profile.fullName, targetUid, relatedId, score, comment)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                if (showNotificationsSheet) {
                    NotificationsSheet(
                        notificationsState = notificationsState,
                        onMarkRead = viewModel::markNotificationRead,
                        onMarkAllRead = viewModel::markAllNotificationsRead,
                        onDismiss = { showNotificationsSheet = false }
                    )
                }

                if (showProfileMenu) {
                    ProfileAndSettingsSheet(
                        profile = profile,
                        ratings = myRatings,
                        onSwitchRole = { role ->
                            viewModel.switchRole(role)
                            showProfileMenu = false
                        },
                        onRequestRole = viewModel::requestAdditionalRole,
                        onEditProfile = { editingProfile = true },
                        onUpdateNotificationPrefs = { inApp, emailPref ->
                            viewModel.saveProfile(
                                profile.copy(
                                    notificationInAppEnabled = inApp,
                                    notificationEmailEnabled = emailPref
                                ),
                                isCreate = false
                            )
                        },
                        onOpenReport = { showReportDialog = true },
                        onOpenLegalSupport = onOpenLegalSupport,
                        onSignOut = { signOutUser(credentialManager, scope) },
                        onDismiss = { showProfileMenu = false }
                    )
                }

                if (showReportDialog) {
                    SubmitReportDialog(
                        onSubmit = { type, id, subj, desc ->
                            viewModel.submitReport(profile.fullName, type, id, subj, desc)
                        },
                        onDismiss = { showReportDialog = false }
                    )
                }
            }
        }
    }
}
