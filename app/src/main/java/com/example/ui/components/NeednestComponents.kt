package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.*
import com.example.util.ImageUtils
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

fun formatTimestamp(ts: Timestamp?): String {
    if (ts == null) return "Just now"
    val fmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
    return fmt.format(ts.toDate())
}

@Composable
fun DataUriImage(
    dataUri: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    fallbackIcon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Default.Inventory2
) {
    val bitmap = remember(dataUri) { ImageUtils.decodeDataUriToBitmap(dataUri) }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                fallbackIcon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        }
    }
}

@Composable
fun StatusPill(label: String, containerColor: Color, contentColor: Color) {
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun EmptyStateCard(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_donations),
                contentDescription = title,
                modifier = Modifier
                    .size(130.dp)
                    .clip(RoundedCornerShape(16.dp)),
                contentScale = ContentScale.Crop
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NeednestTopBar(
    profile: UserProfile,
    isAdmin: Boolean,
    adminModeActive: Boolean,
    unreadCount: Int,
    onOpenNotifications: () -> Unit,
    onOpenProfileMenu: () -> Unit,
    onToggleAdminMode: () -> Unit
) {
    TopAppBar(
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.ic_neednest_logo),
                    contentDescription = "Neednest",
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp)),
                    contentScale = ContentScale.Crop
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = if (adminModeActive) "NEEDNEST ADMIN" else "NEEDNEST",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (adminModeActive) "Platform Governance" else "${profile.userRole.label} Dashboard",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        actions = {
            if (isAdmin) {
                FilterChip(
                    selected = adminModeActive,
                    onClick = onToggleAdminMode,
                    label = { Text(if (adminModeActive) "Exit Admin" else "Admin", style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = {
                        Icon(
                            Icons.Default.AdminPanelSettings,
                            contentDescription = "Admin console",
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("admin_toggle_chip")
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            IconButton(
                onClick = onOpenNotifications,
                modifier = Modifier.testTag("notifications_button")
            ) {
                BadgedBox(
                    badge = {
                        if (unreadCount > 0) {
                            Badge { Text(unreadCount.coerceAtMost(99).toString()) }
                        }
                    }
                ) {
                    Icon(Icons.Default.Notifications, contentDescription = "Notifications")
                }
            }
            IconButton(
                onClick = onOpenProfileMenu,
                modifier = Modifier.testTag("profile_menu_button")
            ) {
                if (profile.photoDataUri.isNotBlank()) {
                    DataUriImage(
                        dataUri = profile.photoDataUri,
                        contentDescription = "Profile",
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                    )
                } else {
                    Icon(Icons.Default.AccountCircle, contentDescription = "Profile & Settings")
                }
            }
        }
    )
}

@Composable
fun DeliveryProgressTimeline(status: DeliveryStatus) {
    val steps = listOf(
        DeliveryStatus.AWAITING_VOLUNTEER to "Awaiting",
        DeliveryStatus.VOLUNTEER_ASSIGNED to "Assigned",
        DeliveryStatus.PICKED_UP to "Picked Up",
        DeliveryStatus.OUT_FOR_DELIVERY to "En Route",
        DeliveryStatus.DELIVERED to "Delivered",
        DeliveryStatus.COMPLETED to "Completed"
    )
    val currentIndex = when (status) {
        DeliveryStatus.AWAITING_VOLUNTEER -> 0
        DeliveryStatus.VOLUNTEER_ASSIGNED, DeliveryStatus.PICKUP_IN_PROGRESS -> 1
        DeliveryStatus.PICKED_UP -> 2
        DeliveryStatus.OUT_FOR_DELIVERY -> 3
        DeliveryStatus.DELIVERED -> 4
        DeliveryStatus.COMPLETED -> 5
        DeliveryStatus.CANCELLED, DeliveryStatus.DISPUTED -> -1
    }

    if (currentIndex < 0) {
        StatusPill(
            label = status.label,
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
        return
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        steps.forEachIndexed { idx, (_, label) ->
            val reached = idx <= currentIndex
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(
                            if (reached) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (reached) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (reached) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsSheet(
    notificationsState: UiState<List<AppNotification>>,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: (List<AppNotification>) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            val list = (notificationsState as? UiState.Success)?.data ?: emptyList()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Notifications", style = MaterialTheme.typography.titleLarge)
                if (list.any { !it.read }) {
                    TextButton(onClick = { onMarkAllRead(list) }) {
                        Text("Mark all read")
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            when (notificationsState) {
                is UiState.Loading -> CircularProgressIndicator()
                is UiState.Error -> Text(notificationsState.message, color = MaterialTheme.colorScheme.error)
                is UiState.Success -> {
                    if (list.isEmpty()) {
                        EmptyStateCard(
                            title = "All caught up",
                            subtitle = "Real-time donation, request, and delivery alerts will appear here."
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 420.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(list, key = { it.id }) { notif ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { if (!notif.read) onMarkRead(notif.id) },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (notif.read) MaterialTheme.colorScheme.surface
                                        else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    ),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = notif.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (!notif.read) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(9.dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.primary)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = notif.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = formatTimestamp(notif.timestamp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileAndSettingsSheet(
    profile: UserProfile,
    ratings: List<UserRating>,
    onSwitchRole: (UserRole) -> Unit,
    onRequestRole: (UserRole) -> Unit,
    onEditProfile: () -> Unit,
    onUpdateNotificationPrefs: (Boolean, Boolean) -> Unit,
    onOpenReport: () -> Unit,
    onOpenLegalSupport: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (profile.photoDataUri.isNotBlank()) {
                    DataUriImage(
                        dataUri = profile.photoDataUri,
                        contentDescription = profile.fullName,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(profile.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(profile.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "${profile.generalArea} • ${profile.preferredCommunication}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedButton(onClick = {
                    onDismiss()
                    onEditProfile()
                }) {
                    Text("Edit")
                }
            }

            if (ratings.isNotEmpty()) {
                val avg = ratings.map { it.score }.average()
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Community Rating: ${"%.1f".format(avg)} / 5 (${ratings.size} reviews)",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            HorizontalDivider()
            Text("Active Dashboard Role", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UserRole.entries.forEach { role ->
                    val shortLabel = when (role) {
                        UserRole.DONOR -> "Donate"
                        UserRole.VOLUNTEER -> "Volunteer"
                        UserRole.ORGANIZATION -> "NGOs"
                    }
                    FilterChip(
                        selected = profile.userRole == role,
                        onClick = { onSwitchRole(role) },
                        label = { Text(shortLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            TextButton(
                onClick = {
                    val nextRole = UserRole.entries.firstOrNull { it != profile.userRole } ?: UserRole.VOLUNTEER
                    onRequestRole(nextRole)
                },
                contentPadding = PaddingValues(0.dp)
            ) {
                Icon(Icons.Default.AddModerator, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Log Verified Additional Role Request")
            }

            HorizontalDivider()
            Text("Notification Preferences", style = MaterialTheme.typography.titleSmall)
            var inApp by remember(profile) { mutableStateOf(profile.notificationInAppEnabled) }
            var emailPref by remember(profile) { mutableStateOf(profile.notificationEmailEnabled) }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("In-App Real-Time Alerts", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = inApp, onCheckedChange = {
                    inApp = it
                    onUpdateNotificationPrefs(inApp, emailPref)
                })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Email Digest Notifications", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = emailPref, onCheckedChange = {
                    emailPref = it
                    onUpdateNotificationPrefs(inApp, emailPref)
                })
            }

            HorizontalDivider()
            ListItem(
                headlineContent = { Text("Report an Issue or Complaint") },
                leadingContent = { Icon(Icons.Default.ReportProblem, contentDescription = null) },
                modifier = Modifier.clickable {
                    onDismiss()
                    onOpenReport()
                }
            )
            ListItem(
                headlineContent = { Text("Privacy Policy, Terms & Support") },
                leadingContent = { Icon(Icons.Default.Policy, contentDescription = null) },
                modifier = Modifier.clickable {
                    onDismiss()
                    onOpenLegalSupport()
                }
            )
            Button(
                onClick = {
                    onDismiss()
                    onSignOut()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sign Out")
            }
        }
    }
}

@Composable
fun SubmitReportDialog(
    initialTargetType: ReportTargetType = ReportTargetType.GENERAL,
    initialTargetId: String = "general",
    onSubmit: (ReportTargetType, String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var targetType by remember { mutableStateOf(initialTargetType) }
    var subject by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Submit Report or Complaint") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Category: ${targetType.label}", style = MaterialTheme.typography.labelMedium)
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Subject *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Details *") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (subject.trim().length < 2 || description.trim().length < 4) {
                    error = "Please enter both a subject and detailed description."
                } else {
                    onSubmit(targetType, initialTargetId, subject, description)
                    onDismiss()
                }
            }) {
                Text("Submit")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun SubmitRatingDialog(
    targetName: String,
    onSubmit: (Int, String) -> Unit,
    onDismiss: () -> Unit
) {
    var score by remember { mutableIntStateOf(5) }
    var comment by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rate $targetName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { star ->
                        IconButton(onClick = { score = star }) {
                            Icon(
                                if (star <= score) Icons.Default.Star else Icons.Default.StarBorder,
                                contentDescription = "$star stars",
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Feedback comment") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSubmit(score, comment)
                onDismiss()
            }) {
                Text("Submit Rating")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun LegalAndSupportDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Neednest Policy, Terms & Support") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Privacy Policy", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Neednest protects your exact street address and mobile number. Only general neighborhood, city, and PIN code appear in public marketplace listings. Exact pickup/delivery addresses are unlocked only after donor approval (for Self-Pickup) or volunteer task assignment.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text("Terms & Safety Rules", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Donors confirm they hold the right to share listed items and never list expired food or unsafe medicines. Volunteers commit to completing accepted tasks safely or reporting disputes promptly.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text("Accessibility & Support", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Neednest honors system font scaling, TalkBack semantic labels, and 48dp touch targets. Support contact: support@neednest.org",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Close") }
        }
    )
}
