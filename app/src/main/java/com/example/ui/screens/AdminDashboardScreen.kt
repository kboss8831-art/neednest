package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.*
import com.example.ui.viewmodel.AdminDashboardData

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    adminState: UiState<AdminDashboardData>,
    categories: List<CategoryItem>,
    isBusy: Boolean,
    onToggleSuspension: (String, Boolean) -> Unit,
    onChangeUserRole: (String, UserRole) -> Unit,
    onVerifyOrg: (OrganizationProfile, VerificationStatus) -> Unit,
    onRemoveDonation: (String, String, String) -> Unit,
    onResolveDispute: (DeliveryTask, DeliveryStatus) -> Unit,
    onAddCategory: (String, Long) -> Unit,
    onToggleCategory: (CategoryItem) -> Unit,
    onRespondReport: (String, ReportStatus, String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Overview", "Users", "Orgs", "Donations", "Deliveries", "Categories", "Reports & Logs")

    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 12.dp) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title) },
                    modifier = Modifier.testTag("admin_tab_$idx")
                )
            }
        }

        when (adminState) {
            is UiState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            is UiState.Error -> Box(Modifier.fillMaxSize().padding(16.dp), Alignment.Center) {
                Text(adminState.message, color = MaterialTheme.colorScheme.error)
            }
            is UiState.Success -> {
                val data = adminState.data
                when (selectedTab) {
                    0 -> AdminOverviewTab(data)
                    1 -> AdminUsersTab(data.users, isBusy, onToggleSuspension, onChangeUserRole)
                    2 -> AdminOrgsTab(data.organizations, isBusy, onVerifyOrg)
                    3 -> AdminDonationsTab(data.donations, isBusy, onRemoveDonation)
                    4 -> AdminDeliveriesTab(data.deliveries, isBusy, onResolveDispute)
                    5 -> AdminCategoriesTab(categories, isBusy, onAddCategory, onToggleCategory)
                    6 -> AdminReportsAndLogsTab(data.reports, data.logs, isBusy, onRespondReport)
                }
            }
        }
    }
}

@Composable
private fun AdminOverviewTab(data: AdminDashboardData) {
    val totalUsers = data.users.size
    val donors = data.users.count { it.userRole == UserRole.DONOR }
    val volunteers = data.users.count { it.userRole == UserRole.VOLUNTEER }
    val orgUsers = data.users.count { it.userRole == UserRole.ORGANIZATION }
    val verifiedOrgs = data.organizations.count { it.verificationEnum == VerificationStatus.VERIFIED }
    val totalDonations = data.donations.size
    val pendingRequests = data.requests.count { it.statusEnum == RequestStatus.PENDING }
    val activeDeliveries = data.deliveries.count {
        it.statusEnum !in listOf(DeliveryStatus.COMPLETED, DeliveryStatus.CANCELLED)
    }
    val completedDeliveries = data.deliveries.count { it.statusEnum == DeliveryStatus.COMPLETED }
    val openReports = data.reports.count { it.statusEnum == ReportStatus.OPEN }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Live Platform Statistics", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatMiniCard("Total Users", totalUsers.toString(), Icons.Default.People, Modifier.weight(1f))
                StatMiniCard("Donors", donors.toString(), Icons.Default.VolunteerActivism, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatMiniCard("Volunteers", volunteers.toString(), Icons.Default.LocalShipping, Modifier.weight(1f))
                StatMiniCard("NGO Accounts", orgUsers.toString(), Icons.Default.CorporateFare, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatMiniCard("Verified NGOs", verifiedOrgs.toString(), Icons.Default.Verified, Modifier.weight(1f))
                StatMiniCard("Total Donations", totalDonations.toString(), Icons.Default.CardGiftcard, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatMiniCard("Pending Requests", pendingRequests.toString(), Icons.Default.PendingActions, Modifier.weight(1f))
                StatMiniCard("Active Deliveries", activeDeliveries.toString(), Icons.Default.DeliveryDining, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatMiniCard("Completed Deliveries", completedDeliveries.toString(), Icons.Default.TaskAlt, Modifier.weight(1f))
                StatMiniCard("Open Reports", openReports.toString(), Icons.Default.ReportProblem, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AdminUsersTab(
    users: List<UserProfile>,
    isBusy: Boolean,
    onToggleSuspension: (String, Boolean) -> Unit,
    onChangeRole: (String, UserRole) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var roleFilter by remember { mutableStateOf<UserRole?>(null) }

    val filtered = remember(users, query, roleFilter) {
        users.filter { u ->
            (query.isBlank() || u.fullName.contains(query, ignoreCase = true) || u.email.contains(query, ignoreCase = true)) &&
                (roleFilter == null || u.userRole == roleFilter)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search users by name or email") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(selected = roleFilter == null, onClick = { roleFilter = null }, label = { Text("All") })
                }
                items(UserRole.entries) { role ->
                    FilterChip(selected = roleFilter == role, onClick = { roleFilter = role }, label = { Text(role.label) })
                }
            }
        }
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(filtered, key = { it.userId }) { user ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(user.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(user.email, style = MaterialTheme.typography.bodySmall)
                                Text("${user.userRole.label} • ${user.generalArea}", style = MaterialTheme.typography.labelSmall)
                            }
                            StatusPill(
                                if (user.suspended) "Suspended" else "Active",
                                if (user.suspended) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                                if (user.suspended) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        if (user.requestedRoles.isNotEmpty()) {
                            Text("Requested roles: ${user.requestedRoles.joinToString()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onToggleSuspension(user.userId, !user.suspended) },
                                enabled = !isBusy
                            ) {
                                Text(if (user.suspended) "Reactivate" else "Suspend")
                            }
                            val nextRole = UserRole.entries[(UserRole.entries.indexOf(user.userRole) + 1) % UserRole.entries.size]
                            OutlinedButton(
                                onClick = { onChangeRole(user.userId, nextRole) },
                                enabled = !isBusy
                            ) {
                                Text("Set ${nextRole.label}")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminOrgsTab(
    orgs: List<OrganizationProfile>,
    isBusy: Boolean,
    onVerifyOrg: (OrganizationProfile, VerificationStatus) -> Unit
) {
    if (orgs.isEmpty()) {
        Box(Modifier.padding(16.dp)) { EmptyStateCard("No Organizations", "Registered organizations will appear here for review.") }
        return
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(orgs, key = { it.id }) { org ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(org.organizationName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        StatusPill(org.verificationEnum.label, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                    Text("${org.organizationType} • Rep: ${org.authorizedRepresentative}", style = MaterialTheme.typography.bodySmall)
                    Text("${org.officialEmail} • ${org.contactNumber}", style = MaterialTheme.typography.bodySmall)
                    if (!org.registrationDetails.isNullOrBlank()) {
                        Text("Reg ID: ${org.registrationDetails}", style = MaterialTheme.typography.labelSmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onVerifyOrg(org, VerificationStatus.VERIFIED) },
                            enabled = !isBusy && org.verificationEnum != VerificationStatus.VERIFIED,
                            modifier = Modifier.weight(1f).testTag("verify_org_${org.id}")
                        ) { Text("Verify") }
                        OutlinedButton(
                            onClick = { onVerifyOrg(org, VerificationStatus.REJECTED) },
                            enabled = !isBusy && org.verificationEnum != VerificationStatus.REJECTED,
                            modifier = Modifier.weight(1f)
                        ) { Text("Reject") }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminDonationsTab(
    donations: List<DonationItem>,
    isBusy: Boolean,
    onRemoveDonation: (String, String, String) -> Unit
) {
    if (donations.isEmpty()) {
        Box(Modifier.padding(16.dp)) { EmptyStateCard("No Donations", "Published donations will appear here.") }
        return
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(donations, key = { it.id }) { d ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(d.itemName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("${d.displayCategory} • Donor: ${d.donorName} • Status: ${d.statusEnum.label}", style = MaterialTheme.typography.bodySmall)
                        Text("Available: ${d.quantityAvailable} | Reserved: ${d.quantityReserved}", style = MaterialTheme.typography.labelSmall)
                    }
                    if (d.statusEnum != DonationStatus.REMOVED) {
                        TextButton(
                            onClick = { onRemoveDonation(d.id, d.donorId, d.itemName) },
                            enabled = !isBusy,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) { Text("Remove") }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminDeliveriesTab(
    deliveries: List<DeliveryTask>,
    isBusy: Boolean,
    onResolveDispute: (DeliveryTask, DeliveryStatus) -> Unit
) {
    if (deliveries.isEmpty()) {
        Box(Modifier.padding(16.dp)) { EmptyStateCard("No Deliveries", "Delivery tasks will appear here.") }
        return
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(deliveries, key = { it.id }) { del ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(del.itemName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        StatusPill(del.statusEnum.label, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                    Text("Donor: ${del.donorName} -> NGO: ${del.recipientName}", style = MaterialTheme.typography.bodySmall)
                    Text("Volunteer: ${del.volunteerName.ifBlank { "Unassigned" }}", style = MaterialTheme.typography.labelSmall)
                    if (del.statusEnum == DeliveryStatus.DISPUTED) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onResolveDispute(del, DeliveryStatus.COMPLETED) },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f)
                            ) { Text("Mark Completed") }
                            OutlinedButton(
                                onClick = { onResolveDispute(del, DeliveryStatus.CANCELLED) },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f)
                            ) { Text("Cancel Task") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminCategoriesTab(
    categories: List<CategoryItem>,
    isBusy: Boolean,
    onAddCategory: (String, Long) -> Unit,
    onToggleCategory: (CategoryItem) -> Unit
) {
    var newCategory by remember { mutableStateOf("") }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newCategory,
                    onValueChange = { newCategory = it },
                    label = { Text("New Category Name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        if (newCategory.trim().length >= 2) {
                            onAddCategory(newCategory, (categories.size + 1).toLong())
                            newCategory = ""
                        }
                    },
                    enabled = !isBusy
                ) { Text("Add") }
            }
        }
        items(categories, key = { it.id }) { cat ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(cat.name, style = MaterialTheme.typography.titleSmall)
                    Switch(checked = cat.enabled, onCheckedChange = { onToggleCategory(cat) }, enabled = !isBusy)
                }
            }
        }
    }
}

@Composable
private fun AdminReportsAndLogsTab(
    reports: List<ReportItem>,
    logs: List<ActivityLogItem>,
    isBusy: Boolean,
    onRespondReport: (String, ReportStatus, String) -> Unit
) {
    var activeReport by remember { mutableStateOf<ReportItem?>(null) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Reports & Complaints (${reports.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        if (reports.isEmpty()) {
            item { Text("No user reports filed.", style = MaterialTheme.typography.bodySmall) }
        } else {
            items(reports, key = { it.id }) { rep ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(rep.subject, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            StatusPill(rep.statusEnum.label, MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                        }
                        Text("${rep.targetTypeEnum.label} • By ${rep.reporterName}", style = MaterialTheme.typography.labelSmall)
                        Text(rep.description, style = MaterialTheme.typography.bodySmall)
                        if (!rep.adminResponse.isNullOrBlank()) {
                            Text("Admin decision: ${rep.adminResponse}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        if (rep.statusEnum == ReportStatus.OPEN || rep.statusEnum == ReportStatus.IN_REVIEW) {
                            OutlinedButton(onClick = { activeReport = rep }, enabled = !isBusy) {
                                Text("Respond & Resolve")
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            Text("Audit Activity Logs (${logs.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        items(logs.take(30), key = { it.id }) { log ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("${log.action} • ${log.targetType}", style = MaterialTheme.typography.labelLarge)
                    Text(log.details, style = MaterialTheme.typography.bodySmall)
                    Text("Actor: ${log.actorId.take(10)}... • ${formatTimestamp(log.timestamp)}", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }

    activeReport?.let { rep ->
        var response by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { activeReport = null },
            title = { Text("Resolve Report") },
            text = {
                OutlinedTextField(
                    value = response,
                    onValueChange = { response = it },
                    label = { Text("Administrative decision / response *") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (response.trim().isNotBlank()) {
                        onRespondReport(rep.id, ReportStatus.RESOLVED, response)
                        activeReport = null
                    }
                }) { Text("Mark Resolved") }
            },
            dismissButton = {
                TextButton(onClick = { activeReport = null }) { Text("Cancel") }
            }
        )
    }
}
