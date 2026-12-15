package com.example.ui.components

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
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.*

@Composable
fun MarketplaceDiscoveryTab(
    categories: List<String>,
    availableDonationsState: UiState<List<DonationItem>>,
    currentUserId: String,
    onRequestItem: (DonationItem) -> Unit,
    onReportItem: (DonationItem) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var locationFilter by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var selectedCondition by remember { mutableStateOf<DonationCondition?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search items (e.g., rice, textbooks, blanket)") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("marketplace_search")
            )
            OutlinedTextField(
                value = locationFilter,
                onValueChange = { locationFilter = it },
                placeholder = { Text("Filter by City, District, or PIN code") },
                leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("marketplace_location_filter")
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedCategory == "All",
                        onClick = { selectedCategory = "All" },
                        label = { Text("All Categories") }
                    )
                }
                items(categories) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) }
                    )
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedCondition == null,
                        onClick = { selectedCondition = null },
                        label = { Text("Any Condition") }
                    )
                }
                items(DonationCondition.entries) { cond ->
                    FilterChip(
                        selected = selectedCondition == cond,
                        onClick = { selectedCondition = cond },
                        label = { Text(cond.label) }
                    )
                }
            }
        }

        when (availableDonationsState) {
            is UiState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            is UiState.Error -> Box(Modifier.fillMaxSize().padding(16.dp), Alignment.Center) {
                Text(availableDonationsState.message, color = MaterialTheme.colorScheme.error)
            }
            is UiState.Success -> {
                val filtered = remember(
                    availableDonationsState.data, searchQuery, locationFilter, selectedCategory, selectedCondition
                ) {
                    availableDonationsState.data.filter { item ->
                        item.quantityAvailable > 0L &&
                            (searchQuery.isBlank() ||
                                item.itemName.contains(searchQuery, ignoreCase = true) ||
                                item.description.contains(searchQuery, ignoreCase = true) ||
                                item.displayCategory.contains(searchQuery, ignoreCase = true)) &&
                            (locationFilter.isBlank() ||
                                item.pickupCity.contains(locationFilter, ignoreCase = true) ||
                                item.pickupDistrict.contains(locationFilter, ignoreCase = true) ||
                                item.pickupPinCode.contains(locationFilter, ignoreCase = true) ||
                                item.pickupLocation.contains(locationFilter, ignoreCase = true)) &&
                            (selectedCategory == "All" || item.category == selectedCategory) &&
                            (selectedCondition == null || item.conditionEnum == selectedCondition)
                    }
                }

                if (filtered.isEmpty()) {
                    Box(Modifier.padding(16.dp)) {
                        EmptyStateCard(
                            title = "No matching donations",
                            subtitle = "Try clearing your search or location filters to explore more available items."
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filtered, key = { it.id }) { item ->
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        DataUriImage(
                                            dataUri = item.imageUrls.firstOrNull() ?: "",
                                            contentDescription = item.itemName,
                                            modifier = Modifier.size(76.dp).clip(RoundedCornerShape(14.dp))
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.itemName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            Text(
                                                "${item.displayCategory} • ${item.conditionEnum.label}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                "Available: ${item.quantityAvailable} ${item.unit}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                "Area: ${item.pickupLocation}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(item.description, style = MaterialTheme.typography.bodySmall)
                                    if (!item.expiryDate.isNullOrBlank()) {
                                        Text(
                                            "Expiry / Best Before: ${item.expiryDate}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.tertiary
                                        )
                                    }
                                    Text(
                                        "Shared by ${item.donorName} (exact address stays private until approved)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(onClick = { onReportItem(item) }) {
                                            Text("Report Listing", style = MaterialTheme.typography.labelSmall)
                                        }
                                        Button(
                                            onClick = { onRequestItem(item) },
                                            enabled = item.donorId != currentUserId,
                                            modifier = Modifier.testTag("request_item_${item.id}")
                                        ) {
                                            Text(if (item.donorId == currentUserId) "Your Listing" else "Request for NGO")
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
fun RequestItemDialog(
    donation: DonationItem,
    profile: UserProfile,
    isBusy: Boolean,
    onSubmit: (Long, String, String, DeliveryMethod, String, String, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var qtyText by remember { mutableStateOf("1") }
    var reason by remember { mutableStateOf("") }
    var requiredDate by remember { mutableStateOf("As soon as possible") }
    var deliveryAddress by remember { mutableStateOf(profile.completeAddress) }
    var contactNumber by remember { mutableStateOf(profile.mobileNumber) }
    var additionalInfo by remember { mutableStateOf("") }
    var deliveryMethod by remember { mutableStateOf(DeliveryMethod.SELF_PICKUP) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Request ${donation.itemName}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Available: ${donation.quantityAvailable} ${donation.unit} • Area: ${donation.pickupLocation}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it.filter(Char::isDigit) },
                    label = { Text("Requested Quantity (max ${donation.quantityAvailable}) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("request_quantity_input")
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("NGO Purpose / Drive Reason *") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("request_reason_input")
                )
                OutlinedTextField(
                    value = requiredDate,
                    onValueChange = { requiredDate = it },
                    label = { Text("Required Date *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = deliveryAddress,
                    onValueChange = { deliveryAddress = it },
                    label = { Text("NGO Address (for delivery/verification) *") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = contactNumber,
                    onValueChange = { contactNumber = it },
                    label = { Text("NGO Contact Number *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = additionalInfo,
                    onValueChange = { additionalInfo = it },
                    label = { Text("Additional Information (Optional)") },
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    "How should this donation reach your NGO?",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DeliveryMethod.entries.forEach { method ->
                        FilterChip(
                            selected = deliveryMethod == method,
                            onClick = { deliveryMethod = method },
                            label = { Text(method.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.weight(1f).testTag("method_${method.name.lowercase()}")
                        )
                    }
                }
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val qty = qtyText.toLongOrNull() ?: 0L
                    when {
                        qty < 1L || qty > donation.quantityAvailable ->
                            error = "Quantity must be between 1 and ${donation.quantityAvailable}."
                        reason.trim().length < 3 -> error = "Please describe your NGO's purpose."
                        deliveryAddress.trim().length < 4 -> error = "Please enter the NGO address."
                        contactNumber.trim().length < 4 -> error = "Please enter a contact number."
                        else -> {
                            error = null
                            onSubmit(
                                qty,
                                reason,
                                requiredDate,
                                deliveryMethod,
                                deliveryAddress,
                                contactNumber,
                                additionalInfo.takeIf { it.isNotBlank() }
                            )
                        }
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.testTag("submit_request_button")
            ) {
                Text("Submit Request")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun OpenOrgDrivesTab(openOrgNeedsState: UiState<List<OrgNeed>>) {
    when (openOrgNeedsState) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        is UiState.Error -> Box(Modifier.fillMaxSize().padding(16.dp), Alignment.Center) { Text(openOrgNeedsState.message) }
        is UiState.Success -> {
            val list = openOrgNeedsState.data
            if (list.isEmpty()) {
                Box(Modifier.padding(16.dp)) {
                    EmptyStateCard("No Active NGO Drives", "Verified NGOs can post community aid needs here.")
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(list, key = { it.id }) { need ->
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(need.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    if (need.verifiedOrg) {
                                        StatusPill("Verified NGO", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                                    }
                                }
                                Text("${need.organizationName} • ${need.city}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text("Needs: ${need.quantityNeeded} ${need.unit} (${need.category})", style = MaterialTheme.typography.bodySmall)
                                Text(need.description, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
