package com.example.auth

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.util.ImageUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoleAndProfileSetupScreen(
    existingProfile: UserProfile?,
    isAdmin: Boolean,
    isBusy: Boolean,
    onSaveProfile: (UserProfile, Boolean) -> Unit,
    onOpenAdminDashboard: () -> Unit,
    onSignOut: () -> Unit
) {
    val authUser = Firebase.auth.currentUser
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedRole by remember(existingProfile) {
        mutableStateOf(existingProfile?.userRole ?: UserRole.DONOR)
    }
    var step by remember(existingProfile) {
        mutableIntStateOf(if (existingProfile == null) 1 else 2)
    }

    var fullName by remember(existingProfile) {
        mutableStateOf(existingProfile?.fullName?.ifBlank { authUser?.displayName ?: "" } ?: (authUser?.displayName ?: ""))
    }
    var mobileNumber by remember(existingProfile) { mutableStateOf(existingProfile?.mobileNumber ?: "") }
    var photoDataUri by remember(existingProfile) { mutableStateOf(existingProfile?.photoDataUri ?: "") }
    var stateName by remember(existingProfile) { mutableStateOf(existingProfile?.state ?: "") }
    var district by remember(existingProfile) { mutableStateOf(existingProfile?.district ?: "") }
    var city by remember(existingProfile) { mutableStateOf(existingProfile?.city ?: "") }
    var area by remember(existingProfile) { mutableStateOf(existingProfile?.area ?: "") }
    var completeAddress by remember(existingProfile) { mutableStateOf(existingProfile?.completeAddress ?: "") }
    var pinCode by remember(existingProfile) { mutableStateOf(existingProfile?.pinCode ?: "") }
    var preferredComm by remember(existingProfile) {
        mutableStateOf(existingProfile?.preferredCommunication ?: "In-App & Phone")
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val dataUri = ImageUtils.compressUriToDataUri(context, uri, maxDimension = 320, quality = 70)
                if (dataUri != null) {
                    photoDataUri = dataUri
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (step == 1) "Choose Your Role" else "Complete Your Profile",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                actions = {
                    if (isAdmin) {
                        TextButton(onClick = onOpenAdminDashboard) {
                            Text("Admin")
                        }
                    }
                    IconButton(onClick = onSignOut) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign Out")
                    }
                }
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (step == 1) {
                Text(
                    text = "How would you like to contribute to Neednest?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Select your primary role. You can also request or switch between roles later.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                UserRole.entries.forEach { role ->
                    val isSelected = selectedRole == role
                    val icon: ImageVector = when (role) {
                        UserRole.DONOR -> Icons.Default.VolunteerActivism
                        UserRole.VOLUNTEER -> Icons.Default.LocalShipping
                        UserRole.ORGANIZATION -> Icons.Default.CorporateFare
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedRole = role }
                            .testTag("role_card_${role.name.lowercase()}"),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface
                        ),
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    icon,
                                    contentDescription = role.label,
                                    tint = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = role.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = role.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            RadioButton(
                                selected = isSelected,
                                onClick = { selectedRole = role }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = { step = 2 },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("continue_to_profile_button")
                ) {
                    Text("Continue as ${selectedRole.label}")
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                }
            } else {
                // Step 2: Complete Profile
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val avatarBitmap = remember(photoDataUri) { ImageUtils.decodeDataUriToBitmap(photoDataUri) }
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .clickable {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (avatarBitmap != null) {
                            Image(
                                bitmap = avatarBitmap.asImageBitmap(),
                                contentDescription = "Profile photo",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Icon(
                                Icons.Default.AddAPhoto,
                                contentDescription = "Upload optional profile photo",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Selected Role: ${selectedRole.label}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Tap avatar to add an optional photo",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (existingProfile == null) {
                            TextButton(
                                onClick = { step = 1 },
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Change role")
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Full Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("profile_full_name")
                )

                OutlinedTextField(
                    value = authUser?.email ?: existingProfile?.email ?: "",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Verified Email") },
                    trailingIcon = {
                        Icon(Icons.Default.Verified, contentDescription = "Verified", tint = MaterialTheme.colorScheme.primary)
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = mobileNumber,
                    onValueChange = { mobileNumber = it },
                    label = { Text("Mobile Number *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("profile_mobile")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = stateName,
                        onValueChange = { stateName = it },
                        label = { Text("State *") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = district,
                        onValueChange = { district = it },
                        label = { Text("District *") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = city,
                        onValueChange = { city = it },
                        label = { Text("City *") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("profile_city")
                    )
                    OutlinedTextField(
                        value = pinCode,
                        onValueChange = { pinCode = it },
                        label = { Text("PIN Code *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("profile_pin")
                    )
                }

                OutlinedTextField(
                    value = area,
                    onValueChange = { area = it },
                    label = { Text("Neighborhood / Area *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("profile_area")
                )

                OutlinedTextField(
                    value = completeAddress,
                    onValueChange = { completeAddress = it },
                    label = { Text("Complete Address (kept private) *") },
                    supportingText = { Text("Never shown publicly; revealed only after approval or assignment.") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("profile_address")
                )

                // Preferred communication method
                Text("Preferred Communication Method", style = MaterialTheme.typography.labelLarge)
                val commOptions = listOf("In-App & Phone", "Phone Call", "SMS / WhatsApp", "Email")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    commOptions.take(2).forEach { opt ->
                        FilterChip(
                            selected = preferredComm == opt,
                            onClick = { preferredComm = opt },
                            label = { Text(opt, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    commOptions.drop(2).forEach { opt ->
                        FilterChip(
                            selected = preferredComm == opt,
                            onClick = { preferredComm = opt },
                            label = { Text(opt, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Button(
                    onClick = {
                        when {
                            fullName.trim().length < 2 -> validationError = "Please enter your full name."
                            mobileNumber.trim().length < 7 -> validationError = "Please enter a valid mobile number."
                            city.trim().isEmpty() || area.trim().isEmpty() || pinCode.trim().isEmpty() ->
                                validationError = "Please fill in your city, area, and PIN code."
                            completeAddress.trim().length < 5 ->
                                validationError = "Please provide your complete address for pickup/delivery coordination."
                            else -> {
                                validationError = null
                                val profile = UserProfile(
                                    userId = authUser?.uid ?: "",
                                    fullName = fullName.trim(),
                                    email = authUser?.email ?: "",
                                    emailVerified = authUser?.isEmailVerified ?: false,
                                    mobileNumber = mobileNumber.trim(),
                                    photoDataUri = photoDataUri,
                                    role = selectedRole.name,
                                    state = stateName.trim(),
                                    district = district.trim(),
                                    city = city.trim(),
                                    area = area.trim(),
                                    completeAddress = completeAddress.trim(),
                                    pinCode = pinCode.trim(),
                                    preferredCommunication = preferredComm
                                )
                                onSaveProfile(profile, existingProfile == null)
                            }
                        }
                    },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("save_profile_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Text(if (existingProfile == null) "Complete Setup & Enter Neednest" else "Save Profile Changes")
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
