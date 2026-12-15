package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.ui.components.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VolunteerDashboardScreen(
    profile: UserProfile,
    availableDeliveriesState: UiState<List<DeliveryTask>>,
    myDeliveriesState: UiState<List<DeliveryTask>>,
    authorizedAddressesMap: Map<String, DeliveryAuthorizedAddresses>,
    isBusy: Boolean,
    onAcceptDelivery: (DeliveryTask) -> Unit,
    onLoadAuthorizedAddresses: (String) -> Unit,
    onUpdateMilestone: (DeliveryTask, DeliveryStatus, String?) -> Unit,
    onReportDispute: (DeliveryTask, String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var deliveredProofTarget by remember { mutableStateOf<DeliveryTask?>(null) }
    var disputeTarget by remember { mutableStateOf<DeliveryTask?>(null) }

    val availableList = (availableDeliveriesState as? UiState.Success)?.data ?: emptyList()
    val myList = (myDeliveriesState as? UiState.Success)?.data ?: emptyList()
    val activeTasks = myList.filter { it.statusEnum !in listOf(DeliveryStatus.COMPLETED, DeliveryStatus.CANCELLED) }
    val completedTasks = myList.filter { it.statusEnum == DeliveryStatus.COMPLETED }

    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Available (${availableList.size})") },
                modifier = Modifier.testTag("volunteer_tab_available")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Active (${activeTasks.size})") },
                modifier = Modifier.testTag("volunteer_tab_active")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Completed (${completedTasks.size})") }
            )
        }

        when (selectedTab) {
            0 -> AvailableDeliveriesTab(
                state = availableDeliveriesState,
                currentUserId = profile.userId,
                isBusy = isBusy,
                onAccept = { task ->
                    onAcceptDelivery(task)
                    selectedTab = 1
                }
            )
            1 -> ActiveDeliveriesTab(
                activeTasks = activeTasks,
                authorizedAddressesMap = authorizedAddressesMap,
                isBusy = isBusy,
                onLoadAuthorizedAddresses = onLoadAuthorizedAddresses,
                onUpdateMilestone = onUpdateMilestone,
                onOpenProofDialog = { deliveredProofTarget = it },
                onDispute = { disputeTarget = it }
            )
            2 -> CompletedDeliveriesTab(completedTasks)
        }
    }

    deliveredProofTarget?.let { task ->
        var proofNote by remember { mutableStateOf("Delivered safely with NGO confirmation") }
        AlertDialog(
            onDismissRequest = { deliveredProofTarget = null },
            title = { Text("Mark as Delivered") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Add a delivery handoff note or confirmation code (no personal info exposed).",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (!task.confirmationCode.isNullOrBlank()) {
                        Text(
                            "Task Confirmation Code: ${task.confirmationCode}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    OutlinedTextField(
                        value = proofNote,
                        onValueChange = { proofNote = it },
                        label = { Text("Delivery Proof Note") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateMilestone(task, DeliveryStatus.DELIVERED, proofNote)
                    deliveredProofTarget = null
                }) {
                    Text("Confirm Delivered")
                }
            },
            dismissButton = {
                TextButton(onClick = { deliveredProofTarget = null }) { Text("Cancel") }
            }
        )
    }

    disputeTarget?.let { task ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { disputeTarget = null },
            title = { Text("Report Delivery Issue") },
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
                        onReportDispute(task, reason)
                        disputeTarget = null
                    }
                }) { Text("Submit") }
            },
            dismissButton = {
                TextButton(onClick = { disputeTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AvailableDeliveriesTab(
    state: UiState<List<DeliveryTask>>,
    currentUserId: String,
    isBusy: Boolean,
    onAccept: (DeliveryTask) -> Unit
) {
    when (state) {
        is UiState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        is UiState.Error -> Box(Modifier.fillMaxSize().padding(16.dp), Alignment.Center) { Text(state.message) }
        is UiState.Success -> {
            val list = state.data
            if (list.isEmpty()) {
                Box(Modifier.padding(16.dp)) {
                    EmptyStateCard(
                        "No Open Delivery Tasks",
                        "New volunteer delivery tasks appear here as soon as donors approve NGO requests."
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(list, key = { it.id }) { task ->
                        val isOwnParty = task.donorId == currentUserId || task.recipientId == currentUserId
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
                                    Text(task.itemName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    StatusPill(
                                        "${task.quantity} units",
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Text(task.category, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text("Pickup Area: ${task.pickupLocation}", style = MaterialTheme.typography.bodySmall)
                                Text("Delivery Area: ${task.deliveryLocation}", style = MaterialTheme.typography.bodySmall)
                                if (!task.preferredDate.isNullOrBlank()) {
                                    Text("Preferred Date: ${task.preferredDate}", style = MaterialTheme.typography.labelSmall)
                                }
                                if (!task.specialInstructions.isNullOrBlank()) {
                                    Text("Notes: ${task.specialInstructions}", style = MaterialTheme.typography.bodySmall)
                                }
                                Text(
                                    "Exact addresses unlock immediately after you accept this delivery.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = { onAccept(task) },
                                    enabled = !isBusy && !isOwnParty,
                                    modifier = Modifier.fillMaxWidth().testTag("accept_delivery_${task.id}")
                                ) {
                                    Icon(Icons.Default.LocalShipping, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(if (isOwnParty) "Your Own Listing/Request" else "Accept Delivery")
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
private fun ActiveDeliveriesTab(
    activeTasks: List<DeliveryTask>,
    authorizedAddressesMap: Map<String, DeliveryAuthorizedAddresses>,
    isBusy: Boolean,
    onLoadAuthorizedAddresses: (String) -> Unit,
    onUpdateMilestone: (DeliveryTask, DeliveryStatus, String?) -> Unit,
    onOpenProofDialog: (DeliveryTask) -> Unit,
    onDispute: (DeliveryTask) -> Unit
) {
    val context = LocalContext.current

    if (activeTasks.isEmpty()) {
        Box(Modifier.padding(16.dp)) {
            EmptyStateCard("No Active Tasks", "Accept an available delivery task to start delivering to partner NGOs.")
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items(activeTasks, key = { it.id }) { task ->
            LaunchedEffect(task.id) {
                onLoadAuthorizedAddresses(task.id)
            }
            val authAddr = authorizedAddressesMap[task.id]

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${task.itemName} (${task.quantity})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        StatusPill(
                            task.statusEnum.label,
                            MaterialTheme.colorScheme.secondaryContainer,
                            MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }

                    DeliveryProgressTimeline(task.statusEnum)

                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Authorized Route & Contacts", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text("Donor: ${task.donorName}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Pickup: ${authAddr?.exactPickupAddress ?: "Loading authorized address..."}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (authAddr != null && authAddr.donorPhone.isNotBlank()) {
                                Text("Donor Phone: ${authAddr.donorPhone}", style = MaterialTheme.typography.labelSmall)
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Text("NGO / Destination: ${task.recipientName}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Delivery: ${authAddr?.exactDeliveryAddress ?: "Loading authorized address..."}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (authAddr != null && authAddr.recipientPhone.isNotBlank()) {
                                Text("NGO Phone: ${authAddr.recipientPhone}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    if (authAddr != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val uri = Uri.parse("geo:0,0?q=${Uri.encode(authAddr.exactPickupAddress)}")
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Map Pickup", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = {
                                    val uri = Uri.parse("geo:0,0?q=${Uri.encode(authAddr.exactDeliveryAddress)}")
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Map Dropoff", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    when (task.statusEnum) {
                        DeliveryStatus.VOLUNTEER_ASSIGNED -> {
                            Button(
                                onClick = { onUpdateMilestone(task, DeliveryStatus.PICKUP_IN_PROGRESS, null) },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Start Pickup") }
                        }
                        DeliveryStatus.PICKUP_IN_PROGRESS -> {
                            Button(
                                onClick = { onUpdateMilestone(task, DeliveryStatus.PICKED_UP, null) },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth().testTag("confirm_pickup_${task.id}")
                            ) { Text("Confirm Pickup") }
                        }
                        DeliveryStatus.PICKED_UP -> {
                            Button(
                                onClick = { onUpdateMilestone(task, DeliveryStatus.OUT_FOR_DELIVERY, null) },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Mark Out for Delivery") }
                        }
                        DeliveryStatus.OUT_FOR_DELIVERY -> {
                            Button(
                                onClick = { onOpenProofDialog(task) },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth().testTag("mark_delivered_${task.id}")
                            ) { Text("Mark as Delivered") }
                        }
                        DeliveryStatus.DELIVERED -> {
                            Text(
                                "Waiting for ${task.recipientName} to confirm receipt.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        else -> {}
                    }

                    if (task.statusEnum !in listOf(DeliveryStatus.COMPLETED, DeliveryStatus.CANCELLED, DeliveryStatus.DISPUTED)) {
                        TextButton(
                            onClick = { onDispute(task) },
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) { Text("Report Issue / Dispute") }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompletedDeliveriesTab(completedTasks: List<DeliveryTask>) {
    if (completedTasks.isEmpty()) {
        Box(Modifier.padding(16.dp)) {
            EmptyStateCard("No Completed Deliveries Yet", "Completed community deliveries will be tracked here.")
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StatMiniCard(
                label = "Total Completed Deliveries",
                value = completedTasks.size.toString(),
                icon = Icons.Default.EmojiEvents,
                modifier = Modifier.fillMaxWidth()
            )
        }
        items(completedTasks, key = { it.id }) { task ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(task.itemName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        StatusPill("Completed", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Text("${task.pickupLocation} -> ${task.deliveryLocation}", style = MaterialTheme.typography.bodySmall)
                    Text("Completed: ${formatTimestamp(task.completedAt)}", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
