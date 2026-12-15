package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrganizationDashboardScreen(
    profile: UserProfile,
    categories: List<String>,
    myOrganizationState: UiState<OrganizationProfile?>,
    myOrgNeedsState: UiState<List<OrgNeed>>,
    availableDonationsState: UiState<List<DonationItem>>,
    myRequestsState: UiState<List<DonationRequest>>,
    myDeliveriesState: UiState<List<DeliveryTask>>,
    isBusy: Boolean,
    onSaveOrganization: (OrganizationProfile) -> Unit,
    onPostNeed: (OrganizationProfile, String, String, Long, String, String, String) -> Unit,
    onUpdateNeedStatus: (String, NeedStatus) -> Unit,
    onSubmitRequest: (
        DonationItem, Long, String, String, DeliveryMethod, String, String, String?, () -> Unit
    ) -> Unit,
    onConfirmSelfPickup: (DonationRequest) -> Unit,
    onConfirmDeliveryReceipt: (DeliveryTask) -> Unit,
    onSwitchToSelfPickup: (DeliveryTask) -> Unit,
    onReportDispute: (DeliveryTask, String) -> Unit,
    onSubmitReport: (ReportTargetType, String, String, String) -> Unit,
    onSubmitRating: (String, String, Int, String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var requestingDonation by remember { mutableStateOf<DonationItem?>(null) }
    var reportingDonation by remember { mutableStateOf<DonationItem?>(null) }
    var ratingTarget by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var disputeDelivery by remember { mutableStateOf<DeliveryTask?>(null) }

    val orgProfile = (myOrganizationState as? UiState.Success)?.data
    val myNeeds = (myOrgNeedsState as? UiState.Success)?.data ?: emptyList()
    val myRequests = (myRequestsState as? UiState.Success)?.data ?: emptyList()
    val myDeliveries = (myDeliveriesState as? UiState.Success)?.data ?: emptyList()

    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 12.dp) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("NGO Profile") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Post Needs (${myNeeds.size})") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Marketplace") })
            Tab(
                selected = selectedTab == 3,
                onClick = { selectedTab = 3 },
                text = { Text("Requests (${myRequests.size})") },
                modifier = Modifier.testTag("org_tab_requests")
            )
            Tab(selected = selectedTab == 4, onClick = { selectedTab = 4 }, text = { Text("Deliveries (${myDeliveries.size})") })
        }

        when (selectedTab) {
            0 -> OrgProfileTab(
                userProfile = profile,
                orgState = myOrganizationState,
                myNeeds = myNeeds,
                myRequests = myRequests,
                isBusy = isBusy,
                onSave = onSaveOrganization
            )
            1 -> OrgNeedsTab(
                orgProfile = orgProfile,
                categories = categories,
                myNeedsState = myOrgNeedsState,
                isBusy = isBusy,
                onPostNeed = onPostNeed,
                onUpdateNeedStatus = onUpdateNeedStatus
            )
            2 -> MarketplaceDiscoveryTab(
                categories = categories,
                availableDonationsState = availableDonationsState,
                currentUserId = profile.userId,
                onRequestItem = { requestingDonation = it },
                onReportItem = { reportingDonation = it }
            )
            3 -> OrgRequestsTab(
                state = myRequestsState,
                isBusy = isBusy,
                onConfirmSelfPickup = onConfirmSelfPickup,
                onRateUser = { uid, name, relatedId -> ratingTarget = Triple(uid, name, relatedId) }
            )
            4 -> OrgDeliveriesTab(
                state = myDeliveriesState,
                isBusy = isBusy,
                onConfirmReceipt = onConfirmDeliveryReceipt,
                onSwitchToSelfPickup = onSwitchToSelfPickup,
                onDispute = { disputeDelivery = it },
                onRateUser = { uid, name, relatedId -> ratingTarget = Triple(uid, name, relatedId) }
            )
        }
    }

    requestingDonation?.let { item ->
        RequestItemDialog(
            donation = item,
            profile = profile.copy(
                fullName = orgProfile?.organizationName ?: profile.fullName,
                completeAddress = orgProfile?.address ?: profile.completeAddress,
                mobileNumber = orgProfile?.contactNumber ?: profile.mobileNumber
            ),
            isBusy = isBusy,
            onSubmit = { qty, reason, date, method, addr, contact, info ->
                onSubmitRequest(item, qty, reason, date, method, addr, contact, info) {
                    requestingDonation = null
                    selectedTab = 3
                }
            },
            onDismiss = { requestingDonation = null }
        )
    }

    reportingDonation?.let { item ->
        SubmitReportDialog(
            initialTargetType = ReportTargetType.DONATION,
            initialTargetId = item.id,
            onSubmit = { type, id, subj, desc -> onSubmitReport(type, id, subj, desc) },
            onDismiss = { reportingDonation = null }
        )
    }

    ratingTarget?.let { (targetUid, targetName, relatedId) ->
        SubmitRatingDialog(
            targetName = targetName,
            onSubmit = { score, comment -> onSubmitRating(targetUid, relatedId, score, comment) },
            onDismiss = { ratingTarget = null }
        )
    }

    disputeDelivery?.let { del ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { disputeDelivery = null },
            title = { Text("Report Delivery Dispute") },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Describe the issue") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (reason.trim().length >= 4) {
                        onReportDispute(del, reason)
                        disputeDelivery = null
                    }
                }) { Text("Submit Dispute") }
            },
            dismissButton = {
                TextButton(onClick = { disputeDelivery = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun OrgProfileTab(
    userProfile: UserProfile,
    orgState: UiState<OrganizationProfile?>,
    myNeeds: List<OrgNeed>,
    myRequests: List<DonationRequest>,
    isBusy: Boolean,
    onSave: (OrganizationProfile) -> Unit
) {
    when (orgState) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        is UiState.Error -> Box(Modifier.fillMaxSize().padding(16.dp), Alignment.Center) { Text(orgState.message) }
        is UiState.Success -> {
            val existing = orgState.data
            var orgName by remember(existing) { mutableStateOf(existing?.organizationName ?: "") }
            var officialEmail by remember(existing) { mutableStateOf(existing?.officialEmail ?: userProfile.email) }
            var contactNumber by remember(existing) { mutableStateOf(existing?.contactNumber ?: userProfile.mobileNumber) }
            var address by remember(existing) { mutableStateOf(existing?.address ?: userProfile.completeAddress) }
            var orgType by remember(existing) { mutableStateOf(existing?.organizationType ?: "NGO / Charity Trust") }
            var regDetails by remember(existing) { mutableStateOf(existing?.registrationDetails ?: "") }
            var representative by remember(existing) { mutableStateOf(existing?.authorizedRepresentative ?: userProfile.fullName) }
            var error by remember { mutableStateOf<String?>(null) }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (existing != null) {
                    val isVerified = existing.verificationEnum == VerificationStatus.VERIFIED
                    Surface(
                        color = if (isVerified) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (isVerified) Icons.Default.Verified else Icons.Default.HourglassTop,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    "Verification Status: ${existing.verificationEnum.label}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    if (isVerified) "Your NGO is verified by Neednest Administrators."
                                    else "Pending administrator review. Verified badge unlocks once approved.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatMiniCard("Posted Drives", myNeeds.size.toString(), Icons.Default.Campaign, Modifier.weight(1f))
                        StatMiniCard("Fulfilled Claims", myRequests.count { it.statusEnum == RequestStatus.COMPLETED }.toString(), Icons.Default.Inventory, Modifier.weight(1f))
                    }
                }

                Text(
                    if (existing == null) "Register Your NGO / Organization" else "NGO Registration Details",
                    style = MaterialTheme.typography.titleLarge
                )
                OutlinedTextField(
                    value = orgName,
                    onValueChange = { orgName = it },
                    label = { Text("NGO / Organization Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("org_name_input")
                )
                OutlinedTextField(
                    value = officialEmail,
                    onValueChange = { officialEmail = it },
                    label = { Text("Official Email *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = contactNumber,
                    onValueChange = { contactNumber = it },
                    label = { Text("Contact Number *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("NGO Address *") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = orgType,
                    onValueChange = { orgType = it },
                    label = { Text("Type (NGO, Shelter, Food Bank) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = regDetails,
                    onValueChange = { regDetails = it },
                    label = { Text("Registration / Trust ID Details") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = representative,
                    onValueChange = { representative = it },
                    label = { Text("Authorized Representative *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = {
                        when {
                            orgName.trim().length < 2 -> error = "NGO name is required."
                            officialEmail.trim().length < 4 -> error = "Official email is required."
                            contactNumber.trim().length < 4 -> error = "Contact number is required."
                            address.trim().length < 4 -> error = "NGO address is required."
                            representative.trim().length < 2 -> error = "Authorized representative is required."
                            else -> {
                                error = null
                                onSave(
                                    OrganizationProfile(
                                        id = existing?.id ?: "",
                                        ownerId = userProfile.userId,
                                        organizationName = orgName.trim(),
                                        officialEmail = officialEmail.trim(),
                                        contactNumber = contactNumber.trim(),
                                        address = address.trim(),
                                        organizationType = orgType.trim(),
                                        registrationDetails = regDetails.trim().takeIf { it.isNotBlank() },
                                        authorizedRepresentative = representative.trim(),
                                        verificationStatus = existing?.verificationStatus ?: VerificationStatus.PENDING.name
                                    )
                                )
                            }
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_org_button")
                ) {
                    Text(if (existing == null) "Submit for Verification" else "Update NGO Details")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OrgNeedsTab(
    orgProfile: OrganizationProfile?,
    categories: List<String>,
    myNeedsState: UiState<List<OrgNeed>>,
    isBusy: Boolean,
    onPostNeed: (OrganizationProfile, String, String, Long, String, String, String) -> Unit,
    onUpdateNeedStatus: (String, NeedStatus) -> Unit
) {
    if (orgProfile == null) {
        Box(Modifier.padding(16.dp)) {
            EmptyStateCard(
                "Register NGO First",
                "Complete your NGO registration on the NGO Profile tab before posting donation drives."
            )
        }
        return
    }
    if (orgProfile.verificationEnum != VerificationStatus.VERIFIED) {
        Box(Modifier.padding(16.dp)) {
            EmptyStateCard(
                "Awaiting Admin Verification",
                "Your NGO is currently ${orgProfile.verificationEnum.label}. Once an administrator approves it, you can publish verified donation drives."
            )
        }
        return
    }

    var title by remember { mutableStateOf("") }
    var selectedCat by remember { mutableStateOf(categories.firstOrNull() ?: "Food and Groceries") }
    var catExpanded by remember { mutableStateOf(false) }
    var qty by remember { mutableStateOf("20") }
    var unit by remember { mutableStateOf("kits") }
    var city by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }

    val needs = (myNeedsState as? UiState.Success)?.data ?: emptyList()

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Post a Verified NGO Need", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Drive Title *") }, modifier = Modifier.fillMaxWidth())
                    ExposedDropdownMenuBox(expanded = catExpanded, onExpandedChange = { catExpanded = it }) {
                        OutlinedTextField(
                            value = selectedCat,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Category") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(catExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                            categories.forEach { cat ->
                                DropdownMenuItem(text = { Text(cat) }, onClick = { selectedCat = cat; catExpanded = false })
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = qty,
                            onValueChange = { qty = it.filter(Char::isDigit) },
                            label = { Text("Quantity Needed") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("Unit") }, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description *") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            if (title.trim().length >= 2 && city.trim().isNotBlank()) {
                                onPostNeed(orgProfile, title, selectedCat, qty.toLongOrNull() ?: 10L, unit, city, description)
                                title = ""
                                description = ""
                            }
                        },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Publish Requirement") }
                }
            }
        }
        items(needs, key = { it.id }) { need ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(need.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        StatusPill(need.statusEnum.label, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Text("${need.quantityNeeded} ${need.unit} • ${need.category} • ${need.city}", style = MaterialTheme.typography.bodySmall)
                    if (need.statusEnum == NeedStatus.OPEN) {
                        OutlinedButton(onClick = { onUpdateNeedStatus(need.id, NeedStatus.FULFILLED) }) {
                            Text("Mark Fulfilled")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrgRequestsTab(
    state: UiState<List<DonationRequest>>,
    isBusy: Boolean,
    onConfirmSelfPickup: (DonationRequest) -> Unit,
    onRateUser: (String, String, String) -> Unit
) {
    when (state) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        is UiState.Error -> Box(Modifier.fillMaxSize().padding(16.dp), Alignment.Center) { Text(state.message) }
        is UiState.Success -> {
            val list = state.data
            if (list.isEmpty()) {
                Box(Modifier.padding(16.dp)) {
                    EmptyStateCard("No Requests Yet", "Browse Marketplace to claim available donor listings for your NGO.")
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(list, key = { it.id }) { req ->
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(req.itemName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    StatusPill(req.statusEnum.label, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                                Text("Qty: ${req.requestedQuantity} • ${req.deliveryMethodEnum.label} • Donor: ${req.donorName}", style = MaterialTheme.typography.bodySmall)
                                if (req.deliveryMethodEnum == DeliveryMethod.SELF_PICKUP && !req.approvedPickupAddress.isNullOrBlank()) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text("Authorized Pickup Details", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                            Text("Address: ${req.approvedPickupAddress}", style = MaterialTheme.typography.bodySmall)
                                            if (!req.approvedDonorContact.isNullOrBlank()) {
                                                Text("Donor Contact: ${req.approvedDonorContact}", style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                    }
                                }
                                if (req.deliveryMethodEnum == DeliveryMethod.SELF_PICKUP &&
                                    req.statusEnum == RequestStatus.APPROVED && !req.recipientConfirmed
                                ) {
                                    Button(
                                        onClick = { onConfirmSelfPickup(req) },
                                        enabled = !isBusy,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Confirm Item Picked Up")
                                    }
                                }
                                if (req.statusEnum == RequestStatus.COMPLETED) {
                                    OutlinedButton(
                                        onClick = { onRateUser(req.donorId, req.donorName, req.id) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Rate Donor (${req.donorName})")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrgDeliveriesTab(
    state: UiState<List<DeliveryTask>>,
    isBusy: Boolean,
    onConfirmReceipt: (DeliveryTask) -> Unit,
    onSwitchToSelfPickup: (DeliveryTask) -> Unit,
    onDispute: (DeliveryTask) -> Unit,
    onRateUser: (String, String, String) -> Unit
) {
    when (state) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        is UiState.Error -> Box(Modifier.fillMaxSize().padding(16.dp), Alignment.Center) { Text(state.message) }
        is UiState.Success -> {
            val list = state.data
            if (list.isEmpty()) {
                Box(Modifier.padding(16.dp)) {
                    EmptyStateCard("No Active NGO Deliveries", "Approved volunteer deliveries bound for your NGO will appear here.")
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(list, key = { it.id }) { del ->
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("${del.itemName} (Qty: ${del.quantity})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("From: ${del.pickupLocation} -> ${del.deliveryLocation}", style = MaterialTheme.typography.bodySmall)
                                if (del.volunteerName.isNotBlank()) {
                                    Text("Volunteer: ${del.volunteerName}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                }
                                DeliveryProgressTimeline(del.statusEnum)

                                if (del.statusEnum == DeliveryStatus.AWAITING_VOLUNTEER) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            "No volunteer assigned yet. You can wait for a volunteer or switch to Self-Pickup right away.",
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { onSwitchToSelfPickup(del) },
                                        enabled = !isBusy,
                                        modifier = Modifier.fillMaxWidth().testTag("switch_self_pickup_${del.id}")
                                    ) {
                                        Text("Switch to Self-Pickup")
                                    }
                                }

                                if (del.statusEnum == DeliveryStatus.DELIVERED && !del.recipientConfirmed) {
                                    if (!del.deliveryProofNote.isNullOrBlank()) {
                                        Text("Delivery Note: ${del.deliveryProofNote}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Button(
                                        onClick = { onConfirmReceipt(del) },
                                        enabled = !isBusy,
                                        modifier = Modifier.fillMaxWidth().testTag("confirm_receipt_${del.id}")
                                    ) {
                                        Text("Confirm Receipt & Complete Delivery")
                                    }
                                }

                                if (del.statusEnum == DeliveryStatus.COMPLETED && del.volunteerId.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = { onRateUser(del.volunteerId, del.volunteerName, del.id) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Rate Volunteer (${del.volunteerName})")
                                    }
                                }

                                if (del.statusEnum !in listOf(DeliveryStatus.COMPLETED, DeliveryStatus.CANCELLED, DeliveryStatus.DISPUTED)) {
                                    TextButton(
                                        onClick = { onDispute(del) },
                                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                    ) {
                                        Text("Report Delivery Issue")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
