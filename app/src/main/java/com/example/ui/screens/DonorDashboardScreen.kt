package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.*
import com.example.util.ImageUtils
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DonorDashboardScreen(
    profile: UserProfile,
    categories: List<String>,
    myDonationsState: UiState<List<DonationItem>>,
    incomingRequestsState: UiState<List<DonationRequest>>,
    donorDeliveriesState: UiState<List<DeliveryTask>>,
    openOrgNeedsState: UiState<List<OrgNeed>>,
    isBusy: Boolean,
    onPublishDonation: (DonationItem, String, String, () -> Unit) -> Unit,
    onUpdateDonationDetails: (String, String, String, Long, String, String?) -> Unit,
    onUpdateDonationStatus: (String, DonationStatus) -> Unit,
    onApproveRequest: (DonationRequest) -> Unit,
    onRejectRequest: (DonationRequest) -> Unit,
    onConfirmSelfPickup: (DonationRequest) -> Unit,
    onNotifyNoVolunteer: (DeliveryTask) -> Unit,
    onReportDispute: (DeliveryTask, String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var editingDonation by remember { mutableStateOf<DonationItem?>(null) }
    var confirmWithdrawDonation by remember { mutableStateOf<DonationItem?>(null) }
    var disputeDelivery by remember { mutableStateOf<DeliveryTask?>(null) }

    val myDonations = (myDonationsState as? UiState.Success)?.data ?: emptyList()
    val requests = (incomingRequestsState as? UiState.Success)?.data ?: emptyList()
    val deliveries = (donorDeliveriesState as? UiState.Success)?.data ?: emptyList()
    val pendingCount = requests.count { it.statusEnum == RequestStatus.PENDING }

    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 12.dp) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Overview") })
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Add Donation") },
                modifier = Modifier.testTag("donor_tab_add")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("My Listings (${myDonations.size})") }
            )
            Tab(
                selected = selectedTab == 3,
                onClick = { selectedTab = 3 },
                text = { Text("Requests ($pendingCount)") }
            )
            Tab(
                selected = selectedTab == 4,
                onClick = { selectedTab = 4 },
                text = { Text("Deliveries (${deliveries.size})") }
            )
            Tab(
                selected = selectedTab == 5,
                onClick = { selectedTab = 5 },
                text = { Text("NGO Drives") }
            )
        }

        when (selectedTab) {
            0 -> DonorOverviewTab(
                profile = profile,
                donations = myDonations,
                requests = requests,
                deliveries = deliveries,
                onNavigateAdd = { selectedTab = 1 },
                onNavigateRequests = { selectedTab = 3 }
            )
            1 -> AddDonationForm(
                profile = profile,
                categories = categories,
                isBusy = isBusy,
                onPublish = { item, addr, phone ->
                    onPublishDonation(item, addr, phone) { selectedTab = 2 }
                }
            )
            2 -> DonorListingsTab(
                state = myDonationsState,
                onEdit = { editingDonation = it },
                onPauseToggle = { d ->
                    val next = if (d.statusEnum == DonationStatus.PAUSED) DonationStatus.AVAILABLE else DonationStatus.PAUSED
                    onUpdateDonationStatus(d.id, next)
                },
                onWithdraw = { confirmWithdrawDonation = it }
            )
            3 -> DonorRequestsTab(
                state = incomingRequestsState,
                isBusy = isBusy,
                onApprove = onApproveRequest,
                onReject = onRejectRequest,
                onConfirmSelfPickup = onConfirmSelfPickup
            )
            4 -> DonorDeliveriesTab(
                state = donorDeliveriesState,
                onNotifyNoVolunteer = onNotifyNoVolunteer,
                onDispute = { disputeDelivery = it }
            )
            5 -> OpenOrgDrivesTab(openOrgNeedsState)
        }
    }

    editingDonation?.let { item ->
        EditDonationDialog(
            donation = item,
            onSave = { name, desc, qty, unit, inst ->
                onUpdateDonationDetails(item.id, name, desc, qty, unit, inst)
                editingDonation = null
            },
            onDismiss = { editingDonation = null }
        )
    }

    confirmWithdrawDonation?.let { item ->
        AlertDialog(
            onDismissRequest = { confirmWithdrawDonation = null },
            title = { Text("Withdraw Donation?") },
            text = { Text("Withdrawing \"${item.itemName}\" removes it from the public marketplace. This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateDonationStatus(item.id, DonationStatus.WITHDRAWN)
                        confirmWithdrawDonation = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Withdraw") }
            },
            dismissButton = {
                TextButton(onClick = { confirmWithdrawDonation = null }) { Text("Cancel") }
            }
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
private fun DonorOverviewTab(
    profile: UserProfile,
    donations: List<DonationItem>,
    requests: List<DonationRequest>,
    deliveries: List<DeliveryTask>,
    onNavigateAdd: () -> Unit,
    onNavigateRequests: () -> Unit
) {
    val activeCount = donations.count { it.statusEnum == DonationStatus.AVAILABLE }
    val completedCount = donations.count { it.statusEnum == DonationStatus.COMPLETED } +
        requests.count { it.statusEnum == RequestStatus.COMPLETED }
    val pendingReqs = requests.count { it.statusEnum == RequestStatus.PENDING }
    val activeDeliveries = deliveries.count {
        it.statusEnum !in listOf(DeliveryStatus.COMPLETED, DeliveryStatus.CANCELLED)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        "Welcome back, ${profile.fullName.substringBefore(" ")}!",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Share surplus essentials safely. Your exact pickup address stays private until you approve a request.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onNavigateAdd,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.onPrimary,
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Donation")
                        }
                        if (pendingReqs > 0) {
                            OutlinedButton(
                                onClick = onNavigateRequests,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onPrimary),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimary)
                            ) {
                                Text("Review $pendingReqs Pending")
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatMiniCard("Active Listings", activeCount.toString(), Icons.Default.Inventory, Modifier.weight(1f))
                StatMiniCard("Pending Requests", pendingReqs.toString(), Icons.Default.PendingActions, Modifier.weight(1f))
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatMiniCard("Active Deliveries", activeDeliveries.toString(), Icons.Default.LocalShipping, Modifier.weight(1f))
                StatMiniCard("Completed", completedCount.toString(), Icons.Default.TaskAlt, Modifier.weight(1f))
            }
        }

        item {
            Text("Contribution History", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        if (donations.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No donations published yet",
                    subtitle = "Tap Add Donation above to share food, clothing, books, or household items."
                )
            }
        } else {
            items(donations.take(5), key = { it.id }) { item ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DataUriImage(
                            dataUri = item.imageUrls.firstOrNull() ?: "",
                            contentDescription = item.itemName,
                            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.itemName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "${item.quantityAvailable} ${item.unit} available • ${item.displayCategory}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(
                            label = item.statusEnum.label,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StatMiniCard(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddDonationForm(
    profile: UserProfile,
    categories: List<String>,
    isBusy: Boolean,
    onPublish: (DonationItem, String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedCategory by remember { mutableStateOf(categories.firstOrNull() ?: "Food and Groceries") }
    var categoryExpanded by remember { mutableStateOf(false) }
    var customCategory by remember { mutableStateOf("") }
    var itemName by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var quantityText by remember { mutableStateOf("1") }
    var unit by remember { mutableStateOf("units") }
    var condition by remember { mutableStateOf(DonationCondition.GOOD_CONDITION) }
    var expiryDate by remember { mutableStateOf("") }
    var manufacturingInfo by remember { mutableStateOf("") }
    var foodType by remember { mutableStateOf("") }
    var storageConditions by remember { mutableStateOf("") }
    var imageDataUris by remember { mutableStateOf<List<String>>(emptyList()) }
    var exactPickupAddress by remember { mutableStateOf(profile.completeAddress) }
    var donorPhone by remember { mutableStateOf(profile.mobileNumber) }
    var pickupCity by remember { mutableStateOf(profile.city) }
    var pickupDistrict by remember { mutableStateOf(profile.district) }
    var pickupArea by remember { mutableStateOf(profile.area) }
    var pickupPinCode by remember { mutableStateOf(profile.pinCode) }
    var pickupAvailability by remember { mutableStateOf("Weekdays & Weekends") }
    var preferredWindow by remember { mutableStateOf("10:00 AM - 6:00 PM") }
    var specialInstructions by remember { mutableStateOf("") }
    var confirmedAccuracy by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 3)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val compressed = uris.take(3).mapNotNull {
                    ImageUtils.compressUriToDataUri(context, it, maxDimension = 480, quality = 68)
                }
                imageDataUris = (imageDataUris + compressed).take(3)
            }
        }
    }

    val isFood = selectedCategory.contains("Food", ignoreCase = true)
    val isMedicine = selectedCategory.contains("Medicine", ignoreCase = true)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Publish a Donation", style = MaterialTheme.typography.headlineSmall)

        // Category Dropdown
        ExposedDropdownMenuBox(
            expanded = categoryExpanded,
            onExpandedChange = { categoryExpanded = it }
        ) {
            OutlinedTextField(
                value = selectedCategory,
                onValueChange = {},
                readOnly = true,
                label = { Text("Donation Category *") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                modifier = Modifier.menuAnchor().fillMaxWidth()
            )
            ExposedDropdownMenu(
                expanded = categoryExpanded,
                onDismissRequest = { categoryExpanded = false }
            ) {
                categories.forEach { cat ->
                    DropdownMenuItem(
                        text = { Text(cat) },
                        onClick = {
                            selectedCategory = cat
                            categoryExpanded = false
                        }
                    )
                }
            }
        }

        if (selectedCategory == "Other") {
            OutlinedTextField(
                value = customCategory,
                onValueChange = { customCategory = it },
                label = { Text("Custom Category *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        OutlinedTextField(
            value = itemName,
            onValueChange = { itemName = it },
            label = { Text("Item Name *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("donation_item_name")
        )

        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Detailed Description *") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth().testTag("donation_description")
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = quantityText,
                onValueChange = { quantityText = it.filter { ch -> ch.isDigit() } },
                label = { Text("Available Qty *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("donation_quantity")
            )
            OutlinedTextField(
                value = unit,
                onValueChange = { unit = it },
                label = { Text("Unit (e.g. bags, kg, pcs) *") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        Text("Item Condition & Quality", style = MaterialTheme.typography.labelLarge)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DonationCondition.entries.take(2).forEach { cond ->
                FilterChip(
                    selected = condition == cond,
                    onClick = { condition = cond },
                    label = { Text(cond.label, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DonationCondition.entries.drop(2).forEach { cond ->
                FilterChip(
                    selected = condition == cond,
                    onClick = { condition = cond },
                    label = { Text(cond.label, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (isFood || isMedicine) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (isMedicine) "Medicine Safety & Expiry (Required)" else "Food & Perishables Details (Required)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (isFood) {
                        OutlinedTextField(
                            value = foodType,
                            onValueChange = { foodType = it },
                            label = { Text("Food Type (e.g., Dry Grains, Packaged, Fresh) *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = storageConditions,
                            onValueChange = { storageConditions = it },
                            label = { Text("Storage Conditions (e.g., Cool dry place / Refrigerated) *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = manufacturingInfo,
                        onValueChange = { manufacturingInfo = it },
                        label = { Text(if (isFood) "Preparation / Packaging Date *" else "Manufacturing / Batch Info *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = expiryDate,
                        onValueChange = { expiryDate = it },
                        label = { Text("Expiry Date (YYYY-MM-DD) *") },
                        placeholder = { Text("2027-06-30") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            OutlinedTextField(
                value = expiryDate,
                onValueChange = { expiryDate = it },
                label = { Text("Expiry / Warranty Date (Optional, YYYY-MM-DD)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Photo Picker (Zero-permission PickVisualMedia)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Item Photographs (up to 3)", style = MaterialTheme.typography.labelLarge)
            OutlinedButton(
                onClick = {
                    multiPhotoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                enabled = imageDataUris.size < 3
            ) {
                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add Photos")
            }
        }
        if (imageDataUris.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(imageDataUris) { uri ->
                    Box {
                        DataUriImage(
                            dataUri = uri,
                            contentDescription = "Selected item photo",
                            modifier = Modifier.size(84.dp).clip(RoundedCornerShape(12.dp))
                        )
                        IconButton(
                            onClick = { imageDataUris = imageDataUris - uri },
                            modifier = Modifier.align(Alignment.TopEnd).size(26.dp)
                        ) {
                            Icon(
                                Icons.Default.Cancel,
                                contentDescription = "Remove photo",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider()
        Text("Pickup Location & Schedule", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            value = exactPickupAddress,
            onValueChange = { exactPickupAddress = it },
            label = { Text("Exact Pickup Address (private until approved) *") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = pickupArea,
                onValueChange = { pickupArea = it },
                label = { Text("Public Area *") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = pickupCity,
                onValueChange = { pickupCity = it },
                label = { Text("City *") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = pickupDistrict,
                onValueChange = { pickupDistrict = it },
                label = { Text("District *") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = pickupPinCode,
                onValueChange = { pickupPinCode = it },
                label = { Text("PIN Code *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        OutlinedTextField(
            value = donorPhone,
            onValueChange = { donorPhone = it },
            label = { Text("Donor Contact Number (private until approved) *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = pickupAvailability,
            onValueChange = { pickupAvailability = it },
            label = { Text("Pickup Availability") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = preferredWindow,
            onValueChange = { preferredWindow = it },
            label = { Text("Preferred Pickup Date & Time Window") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = specialInstructions,
            onValueChange = { specialInstructions = it },
            label = { Text("Special Instructions (Optional)") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = confirmedAccuracy,
                onCheckedChange = { confirmedAccuracy = it },
                modifier = Modifier.testTag("donor_accuracy_checkbox")
            )
            Text(
                text = "I confirm I have the right to donate these items, they are safe, and all details are accurate.",
                style = MaterialTheme.typography.bodySmall
            )
        }

        if (validationError != null) {
            Text(validationError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = {
                val qty = quantityText.toLongOrNull() ?: 0L
                val isExpired = isPastDateString(expiryDate)
                when {
                    selectedCategory == "Other" && customCategory.trim().length < 2 ->
                        validationError = "Please enter a custom category."
                    itemName.trim().length < 2 -> validationError = "Item name must be at least 2 characters."
                    description.trim().length < 4 -> validationError = "Please add a detailed description."
                    qty < 1L -> validationError = "Quantity must be at least 1."
                    (isFood || isMedicine) && expiryDate.trim().isBlank() ->
                        validationError = "Expiry date (YYYY-MM-DD) is required for food and medicines."
                    isExpired ->
                        validationError = "Expired items cannot be listed on Neednest for safety reasons."
                    isMedicine && manufacturingInfo.trim().isBlank() ->
                        validationError = "Manufacturing and safety info is required for medicines."
                    isFood && (foodType.trim().isBlank() || storageConditions.trim().isBlank()) ->
                        validationError = "Food type and storage conditions are required for food donations."
                    exactPickupAddress.trim().length < 4 -> validationError = "Exact pickup address is required."
                    donorPhone.trim().length < 4 -> validationError = "Donor contact number is required."
                    pickupCity.trim().isBlank() || pickupArea.trim().isBlank() || pickupPinCode.trim().isBlank() ->
                        validationError = "City, area, and PIN code are required."
                    !confirmedAccuracy -> validationError = "Please confirm accuracy before publishing."
                    else -> {
                        validationError = null
                        val item = DonationItem(
                            donorId = profile.userId,
                            donorName = profile.fullName,
                            itemName = itemName.trim(),
                            category = selectedCategory,
                            customCategory = customCategory.trim().takeIf { selectedCategory == "Other" },
                            description = description.trim(),
                            quantityAvailable = qty,
                            unit = unit.trim().ifBlank { "units" },
                            condition = condition.name,
                            expiryDate = expiryDate.trim().takeIf { it.isNotBlank() },
                            manufacturingInfo = manufacturingInfo.trim().takeIf { it.isNotBlank() },
                            foodType = foodType.trim().takeIf { it.isNotBlank() },
                            storageConditions = storageConditions.trim().takeIf { it.isNotBlank() },
                            imageUrls = imageDataUris,
                            pickupCity = pickupCity.trim(),
                            pickupDistrict = pickupDistrict.trim().ifBlank { pickupCity.trim() },
                            pickupArea = pickupArea.trim(),
                            pickupPinCode = pickupPinCode.trim(),
                            pickupAvailability = pickupAvailability.trim(),
                            preferredPickupWindow = preferredWindow.trim(),
                            specialInstructions = specialInstructions.trim(),
                            donorConfirmedAccuracy = true
                        )
                        onPublish(item, exactPickupAddress, donorPhone)
                    }
                }
            },
            enabled = !isBusy,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("publish_donation_button")
        ) {
            if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else Text("Publish Donation to Marketplace")
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

private fun isPastDateString(dateStr: String): Boolean {
    val trimmed = dateStr.trim()
    if (trimmed.isEmpty()) return false
    return try {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val parsed = fmt.parse(trimmed) ?: return false
        val todayStr = fmt.format(Date())
        val today = fmt.parse(todayStr) ?: return false
        parsed.before(today)
    } catch (_: Exception) {
        false
    }
}

@Composable
private fun DonorListingsTab(
    state: UiState<List<DonationItem>>,
    onEdit: (DonationItem) -> Unit,
    onPauseToggle: (DonationItem) -> Unit,
    onWithdraw: (DonationItem) -> Unit
) {
    when (state) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        is UiState.Error -> Box(Modifier.fillMaxSize().padding(16.dp), Alignment.Center) { Text(state.message) }
        is UiState.Success -> {
            val list = state.data
            if (list.isEmpty()) {
                Box(Modifier.padding(16.dp)) {
                    EmptyStateCard("No Listings Yet", "Create your first donation listing using the Add Donation tab.")
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(list, key = { it.id }) { item ->
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    DataUriImage(
                                        dataUri = item.imageUrls.firstOrNull() ?: "",
                                        contentDescription = item.itemName,
                                        modifier = Modifier.size(64.dp).clip(RoundedCornerShape(12.dp))
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.itemName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text(
                                            "${item.displayCategory} • ${item.conditionEnum.label}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            "Available: ${item.quantityAvailable} ${item.unit} | Reserved: ${item.quantityReserved}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    StatusPill(
                                        label = item.statusEnum.label,
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Text(item.description, style = MaterialTheme.typography.bodySmall)
                                if (item.statusEnum in listOf(DonationStatus.AVAILABLE, DonationStatus.PAUSED)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = { onEdit(item) }, modifier = Modifier.weight(1f)) {
                                            Text("Edit")
                                        }
                                        OutlinedButton(onClick = { onPauseToggle(item) }, modifier = Modifier.weight(1f)) {
                                            Text(if (item.statusEnum == DonationStatus.PAUSED) "Resume" else "Pause")
                                        }
                                        TextButton(
                                            onClick = { onWithdraw(item) },
                                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                        ) {
                                            Text("Withdraw")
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
}

@Composable
private fun DonorRequestsTab(
    state: UiState<List<DonationRequest>>,
    isBusy: Boolean,
    onApprove: (DonationRequest) -> Unit,
    onReject: (DonationRequest) -> Unit,
    onConfirmSelfPickup: (DonationRequest) -> Unit
) {
    when (state) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        is UiState.Error -> Box(Modifier.fillMaxSize().padding(16.dp), Alignment.Center) { Text(state.message) }
        is UiState.Success -> {
            val list = state.data
            if (list.isEmpty()) {
                Box(Modifier.padding(16.dp)) {
                    EmptyStateCard("No Requests Yet", "Requests from partner NGOs will appear here.")
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(list, key = { it.id }) { req ->
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(req.itemName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    StatusPill(
                                        label = req.statusEnum.label,
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                Text(
                                    "NGO / Requester: ${req.recipientName} • Qty: ${req.requestedQuantity} • ${req.deliveryMethodEnum.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text("Reason: ${req.reason}", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "Needed by: ${req.requiredDate} • Area: ${req.generalDeliveryArea}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (req.statusEnum == RequestStatus.PENDING) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(
                                            onClick = { onApprove(req) },
                                            enabled = !isBusy,
                                            modifier = Modifier.weight(1f).testTag("approve_request_${req.id}")
                                        ) {
                                            Text("Approve")
                                        }
                                        OutlinedButton(
                                            onClick = { onReject(req) },
                                            enabled = !isBusy,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Decline")
                                        }
                                    }
                                } else if (req.deliveryMethodEnum == DeliveryMethod.SELF_PICKUP &&
                                    req.statusEnum == RequestStatus.APPROVED && !req.donorConfirmed
                                ) {
                                    Button(
                                        onClick = { onConfirmSelfPickup(req) },
                                        enabled = !isBusy,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Confirm Item Handed Over (Self-Pickup)")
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
private fun DonorDeliveriesTab(
    state: UiState<List<DeliveryTask>>,
    onNotifyNoVolunteer: (DeliveryTask) -> Unit,
    onDispute: (DeliveryTask) -> Unit
) {
    when (state) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        is UiState.Error -> Box(Modifier.fillMaxSize().padding(16.dp), Alignment.Center) { Text(state.message) }
        is UiState.Success -> {
            val list = state.data
            if (list.isEmpty()) {
                Box(Modifier.padding(16.dp)) {
                    EmptyStateCard("No Deliveries Yet", "Approved volunteer deliveries will appear here with real-time milestones.")
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(list, key = { it.id }) { del ->
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("${del.itemName} (Qty: ${del.quantity})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "To: ${del.recipientName} (${del.deliveryLocation})",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (del.volunteerName.isNotBlank()) {
                                    Text(
                                        "Assigned Volunteer: ${del.volunteerName}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                DeliveryProgressTimeline(del.statusEnum)
                                if (del.statusEnum == DeliveryStatus.AWAITING_VOLUNTEER) {
                                    OutlinedButton(
                                        onClick = { onNotifyNoVolunteer(del) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Send No-Volunteer Delay Notice")
                                    }
                                }
                                if (del.statusEnum !in listOf(DeliveryStatus.COMPLETED, DeliveryStatus.CANCELLED, DeliveryStatus.DISPUTED)) {
                                    TextButton(
                                        onClick = { onDispute(del) },
                                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                    ) {
                                        Text("Report Issue / Dispute")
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
private fun EditDonationDialog(
    donation: DonationItem,
    onSave: (String, String, Long, String, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(donation.itemName) }
    var desc by remember { mutableStateOf(donation.description) }
    var qty by remember { mutableStateOf(donation.quantityAvailable.toString()) }
    var unit by remember { mutableStateOf(donation.unit) }
    var inst by remember { mutableStateOf(donation.specialInstructions ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Donation") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Item Name") })
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, minLines = 2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qty,
                        onValueChange = { qty = it.filter(Char::isDigit) },
                        label = { Text("Quantity") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("Unit") },
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(value = inst, onValueChange = { inst = it }, label = { Text("Special Instructions") })
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(name, desc, qty.toLongOrNull() ?: donation.quantityAvailable, unit, inst.takeIf { it.isNotBlank() })
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
