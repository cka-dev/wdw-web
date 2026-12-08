package net.winedownwednesday.web.composables

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import net.winedownwednesday.web.data.repositories.AppRepository
import net.winedownwednesday.web.viewmodels.AuthPageViewModel
import net.winedownwednesday.web.viewmodels.BlockedUserInfo
import net.winedownwednesday.web.data.models.NotificationPreferences
import net.winedownwednesday.web.data.models.PasskeyInfo
import net.winedownwednesday.web.composables.LocalFeatureFlags
import net.winedownwednesday.web.ui.icons.WdwIcons
import org.koin.compose.koinInject
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.OutlinedTextFieldDefaults

enum class SettingsCategory(val label: String, val icon: ImageVector) {
    NOTIFICATIONS("Notifications", Icons.Default.Notifications),
    SECURITY("Security", Icons.Default.Lock),
    PRIVACY("Privacy & Moderation", WdwIcons.Shield),
    DANGER_ZONE("Danger Zone", WdwIcons.DeleteForever)
}

@Composable
fun SettingsPage(
    isCompactScreen: Boolean,
    viewModel: AuthPageViewModel,
    onLogout: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appRepository: AppRepository = koinInject()
    val scope = rememberCoroutineScope()
    val userProfile by viewModel.profileData.collectAsStateWithLifecycle()
    val blockedUsers by viewModel.blockedUsers.collectAsStateWithLifecycle()
    val isLoadingBlockedUsers by viewModel.isLoadingBlockedUsers.collectAsStateWithLifecycle()
    val repoLoadingBlockedUsers by appRepository.isLoadingBlockedUsers.collectAsStateWithLifecycle()
    val blockedUsersLoaded by appRepository.blockedUsersLoaded.collectAsStateWithLifecycle()
    val blockedUsersError by appRepository.blockedUsersError.collectAsStateWithLifecycle()
    val isBlockedUsersLoading = isLoadingBlockedUsers || repoLoadingBlockedUsers
    val isUnblocking by viewModel.isUnblocking.collectAsStateWithLifecycle()
    val isSavingProfile by viewModel.isSavingProfile.collectAsStateWithLifecycle()
    val passkeys by viewModel.passkeys.collectAsStateWithLifecycle()
    val isLoadingPasskeys by viewModel.isLoadingPasskeys.collectAsStateWithLifecycle()
    val passkeyError by viewModel.passkeyError.collectAsStateWithLifecycle()

    val retryBlockedUsers: () -> Unit = {
        if (appRepository.blockedUsers.value == null) {
            viewModel.fetchBlockedUsers()
        } else {
            scope.launch { appRepository.refreshBlockedUsers() }
        }
    }

    val flags = LocalFeatureFlags.current
    val visibleCategories = SettingsCategory.entries.filter {
        if (it == SettingsCategory.NOTIFICATIONS) flags.notificationPreferences else true
    }

    // Default to the first visible category
    var selectedCategory by remember { mutableStateOf(visibleCategories.firstOrNull() ?: SettingsCategory.SECURITY) }

    // If selectedCategory is no longer visible, reset
    LaunchedEffect(visibleCategories) {
        if (!visibleCategories.contains(selectedCategory)) {
            selectedCategory = visibleCategories.firstOrNull() ?: SettingsCategory.SECURITY
        }
    }

    val isDark = LocalIsDarkTheme.current
    val backgroundBrush = if (!isDark) Brush.verticalGradient(
        colors = listOf(Color(0xFFFFE08A), Color(0xFFD4AF37))
    ) else null

    LaunchedEffect(Unit) {
        viewModel.fetchBlockedUsers()
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .let { m ->
                    if (backgroundBrush != null) m.background(brush = backgroundBrush)
                    else m.background(MaterialTheme.colorScheme.background)
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 24.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header with back button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = if (isDark) Color.White else LightOnPrimaryContainer
                        )
                    }
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (isDark) MaterialTheme.colorScheme.onBackground
                            else LightOnPrimaryContainer,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                }

                Spacer(Modifier.height(16.dp))

                if (isCompactScreen) {
                    // Compact: stacked cards
                    val settingsListState = rememberWdwLazyListState()
                    Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = settingsListState,
                        cacheWindow = WdwListCacheWindow,
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(bottom = 120.dp)
                    ) {
                        if (flags.notificationPreferences) {
                            item {
                                NotificationsSection(
                                    preferences = userProfile?.notificationPreferences,
                                    isSaving = isSavingProfile,
                                    onTogglePreference = { key, value ->
                                        viewModel.updateNotificationPreference(key, value)
                                    }
                                )
                            }
                        }
                        item {
                            SecuritySection(
                                hasPassword = userProfile?.hasPassword ?: false,
                                hasPasskey = userProfile?.hasPasskey ?: false,
                                passkeyCount = userProfile?.passkeyCount ?: 0,
                                passkeys = passkeys,
                                userEmail = userProfile?.email ?: "",
                                isPasskeyEnhancementsEnabled = flags.passkeyEnhancements,
                                isLoadingPasskeys = isLoadingPasskeys,
                                passkeyError = passkeyError,
                                onRegisterPasskey = { viewModel.registerPasskeyV2(it) },
                                onLinkPassword = { pw, cb -> viewModel.linkPasswordToAccount(pw, cb) },
                                onChangePassword = { cur, new, cb -> viewModel.changePassword(cur, new, cb) },
                                onDeletePasskey = { id, cb -> viewModel.deletePasskey(id, cb) },
                                onRenamePasskey = { id, lbl, cb -> viewModel.renamePasskey(id, lbl, cb) },
                                onAddPasskey = { viewModel.addAdditionalPasskey() },
                                onFetchPasskeys = { viewModel.fetchPasskeys() },
                                onClearPasskeyError = { viewModel.clearPasskeyError() },
                            )
                        }
                        item {
                            PrivacySection(
                                blockedUsers = blockedUsers,
                                isLoading = isBlockedUsersLoading,
                                isLoaded = blockedUsersLoaded,
                                errorMessage = blockedUsersError,
                                isUnblocking = isUnblocking,
                                onRetry = retryBlockedUsers,
                                onUnblock = { userId ->
                                    viewModel.unblockUser(userId) { }
                                }
                            )
                        }
                        item {
                            DeleteAccountSection(
                                viewModel = viewModel,
                                onLogout = onLogout
                            )
                        }
                    }
                    VerticalScrollbar(
                        adapter  = rememberScrollbarAdapter(settingsListState),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(end = 2.dp),
                        style    = wdwScrollbarStyle()
                    )
                    }
                } else {
                    // Wide: sidebar + detail pane
                    val detailScrollState = rememberScrollState()
                    LaunchedEffect(selectedCategory) {
                        detailScrollState.scrollTo(0)
                    }
                    Row(
                        modifier = Modifier
                            .widthIn(max = 800.dp)
                            .fillMaxWidth()
                            .fillMaxHeight(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Sidebar
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = Color(0xFF343434)
                            ),
                            elevation = CardDefaults.cardElevation(8.dp),
                            modifier = Modifier
                                .width(220.dp)
                                .fillMaxHeight()
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                visibleCategories.forEach { category ->
                                    val isSelected = category == selectedCategory
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (isSelected) Color(0xFF4A4A4A)
                                                else Color.Transparent
                                            )
                                            .clickable { selectedCategory = category }
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            category.icon,
                                            contentDescription = category.label,
                                            tint = if (category == SettingsCategory.DANGER_ZONE)
                                                Color(0xFFFF6B6B)
                                            else if (isSelected) Color(0xFFFF7F33)
                                            else Color.LightGray,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            category.label,
                                            color = if (category == SettingsCategory.DANGER_ZONE)
                                                Color(0xFFFF6B6B)
                                            else if (isSelected) Color.White
                                            else Color.LightGray,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isSelected) FontWeight.Bold
                                                else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }

                        // Detail pane
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = Color(0xFF343434)
                            ),
                            elevation = CardDefaults.cardElevation(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(detailScrollState)
                                        .padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Column(
                                        modifier = Modifier.widthIn(max = 480.dp),
                                        verticalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        when (selectedCategory) {
                                            SettingsCategory.NOTIFICATIONS -> NotificationsSection(
                                                preferences = userProfile?.notificationPreferences,
                                                isSaving = isSavingProfile,
                                                onTogglePreference = { key, value ->
                                                    viewModel.updateNotificationPreference(key, value)
                                                }
                                            )
                                            SettingsCategory.SECURITY -> SecuritySection(
                                                hasPassword = userProfile?.hasPassword ?: false,
                                                hasPasskey = userProfile?.hasPasskey ?: false,
                                                passkeyCount = userProfile?.passkeyCount ?: 0,
                                                passkeys = passkeys,
                                                userEmail = userProfile?.email ?: "",
                                                isPasskeyEnhancementsEnabled = flags.passkeyEnhancements,
                                                isLoadingPasskeys = isLoadingPasskeys,
                                                passkeyError = passkeyError,
                                                onRegisterPasskey = { viewModel.registerPasskeyV2(it) },
                                                onLinkPassword = { pw, cb -> viewModel.linkPasswordToAccount(pw, cb) },
                                                onChangePassword = { cur, new, cb -> viewModel.changePassword(cur, new, cb) },
                                                onDeletePasskey = { id, cb -> viewModel.deletePasskey(id, cb) },
                                                onRenamePasskey = { id, lbl, cb -> viewModel.renamePasskey(id, lbl, cb) },
                                                onAddPasskey = { viewModel.addAdditionalPasskey() },
                                                onFetchPasskeys = { viewModel.fetchPasskeys() },
                                                onClearPasskeyError = { viewModel.clearPasskeyError() },
                                            )
                                            SettingsCategory.PRIVACY -> PrivacySection(
                                                blockedUsers = blockedUsers,
                                                isLoading = isBlockedUsersLoading,
                                                isLoaded = blockedUsersLoaded,
                                                errorMessage = blockedUsersError,
                                                isUnblocking = isUnblocking,
                                                onRetry = retryBlockedUsers,
                                                onUnblock = { email ->
                                                    viewModel.unblockUser(email) { }
                                                }
                                            )
                                            SettingsCategory.DANGER_ZONE -> DeleteAccountSection(
                                                viewModel = viewModel,
                                                onLogout = onLogout
                                            )
                                        }
                                    }
                                }
                                VerticalScrollbar(
                                    adapter = rememberScrollbarAdapter(detailScrollState),
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .fillMaxHeight()
                                        .padding(end = 2.dp, top = 8.dp, bottom = 8.dp),
                                    style = wdwScrollbarStyle()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ─── Notifications Section ─────────────────────────────────────────────────────

@Composable
private fun NotificationsSection(
    preferences: NotificationPreferences?,
    isSaving: Boolean,
    onTogglePreference: (String, Boolean) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF2A2A2A)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Notification Preferences",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )

            HorizontalDivider(color = Color(0xFF444444))

            Text(
                "Choose which notifications you would like to receive. Note: these apply across all your devices.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.LightGray
            )
            Spacer(modifier = Modifier.height(4.dp))

            // Event Reminders
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text("Event Reminders", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text("Get notified when an event you RSVP'd to is coming up.", style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
                }
                Switch(
                    checked = preferences?.eventReminders ?: true,
                    onCheckedChange = { onTogglePreference("eventReminders", it) },
                    enabled = !isSaving,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFFFF7F33), checkedTrackColor = Color(0xFFFF7F33).copy(alpha = 0.5f))
                )
            }

            // Chat Messages
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text("Chat Messages", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text("Receive notifications for direct messages and mentions.", style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
                }
                Switch(
                    checked = preferences?.chatMessages ?: true,
                    onCheckedChange = { onTogglePreference("chatMessages", it) },
                    enabled = !isSaving,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFFFF7F33), checkedTrackColor = Color(0xFFFF7F33).copy(alpha = 0.5f))
                )
            }

            // Community Updates
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text("Community Updates", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text("Stay up to date with new announcements, blog posts, and community events.", style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
                }
                Switch(
                    checked = preferences?.communityUpdates ?: true,
                    onCheckedChange = { onTogglePreference("communityUpdates", it) },
                    enabled = !isSaving,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFFFF7F33), checkedTrackColor = Color(0xFFFF7F33).copy(alpha = 0.5f))
                )
            }

            // RSVP Confirmations
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text("RSVP Confirmations", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text("Get registration receipts and updates regarding events you're attending.", style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
                }
                Switch(
                    checked = preferences?.rsvpConfirmations ?: true,
                    onCheckedChange = { onTogglePreference("rsvpConfirmations", it) },
                    enabled = !isSaving,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFFFF7F33), checkedTrackColor = Color(0xFFFF7F33).copy(alpha = 0.5f))
                )
            }

            // Marketing
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text("Marketing & Offers", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text("Receive occasional offers and promotional updates from us.", style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
                }
                Switch(
                    checked = preferences?.marketing ?: true,
                    onCheckedChange = { onTogglePreference("marketing", it) },
                    enabled = !isSaving,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFFFF7F33), checkedTrackColor = Color(0xFFFF7F33).copy(alpha = 0.5f))
                )
            }
        }
    }
}

// ─── Security Section ────────────────────────────────────────────────────────

@Composable
private fun SecuritySection(
    hasPassword: Boolean,
    hasPasskey: Boolean,
    passkeyCount: Int,
    passkeys: List<PasskeyInfo>,
    userEmail: String,
    isPasskeyEnhancementsEnabled: Boolean,
    isLoadingPasskeys: Boolean,
    passkeyError: String?,
    onRegisterPasskey: (String) -> Unit,
    onLinkPassword: (String, (Boolean) -> Unit) -> Unit,
    onChangePassword: (String, String, (Boolean, String?) -> Unit) -> Unit,
    onDeletePasskey: (String, (Boolean) -> Unit) -> Unit,
    onRenamePasskey: (String, String, (Boolean) -> Unit) -> Unit,
    onAddPasskey: () -> Unit,
    onFetchPasskeys: () -> Unit,
    onClearPasskeyError: () -> Unit,
) {
    var showLinkPasswordDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }

    // Auto-fetch passkeys when enhanced mode is on.
    // Keyed on passkeyCount so it re-fetches after
    // profile changes (add/delete passkey).
    if (isPasskeyEnhancementsEnabled && hasPasskey) {
        LaunchedEffect(passkeyCount) { onFetchPasskeys() }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF2A2A2A)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Security",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )

            HorizontalDivider(color = Color(0xFF444444))

            // Password status
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Password", color = Color.White, modifier = Modifier.width(80.dp))
                    Icon(
                        if (hasPassword) Icons.Default.Check else WdwIcons.Cancel,
                        contentDescription = if (hasPassword) "Linked" else "Not linked",
                        tint = if (hasPassword) Color(0xFF4CAF50) else Color(0xFFFF5252),
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (hasPassword) {
                    TextButton(onClick = { showChangePasswordDialog = true }) {
                        Text("Change", color = Color(0xFFFF7F33))
                    }
                } else {
                    TextButton(onClick = { showLinkPasswordDialog = true }) {
                        Text("Link Password", color = Color(0xFFFF7F33))
                    }
                }
            }

            // ── Passkey section ──
            if (isPasskeyEnhancementsEnabled) {
                HorizontalDivider(color = Color(0xFF444444))

                // Prefer the live list size for immediate
                // optimistic updates; fall back to profile count
                // while the list is still loading.
                val displayCount = if (passkeys.isNotEmpty())
                    passkeys.size else passkeyCount

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Passkeys ($displayCount/8)",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (isLoadingPasskeys) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color(0xFFFF7F33)
                        )
                    }
                }

                // Passkey error banner
                if (passkeyError != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Color(0xFFFF5252).copy(alpha = 0.15f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            passkeyError,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFF5252),
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onClearPasskeyError) {
                            Text("Dismiss", color = Color.Gray,
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                if (isLoadingPasskeys && passkeys.isEmpty()) {
                    ShimmerHost {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            repeat(passkeyCount.coerceIn(1, 3)) {
                                PasskeyRowSkeleton()
                            }
                        }
                    }
                } else if (passkeys.isEmpty() && !hasPasskey) {
                    Text(
                        "No passkeys registered. Add one for faster, more secure login.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )
                    TextButton(
                        onClick = onAddPasskey,
                        enabled = !isLoadingPasskeys
                    ) {
                        Icon(Icons.Default.Add, null, Modifier.size(18.dp), tint = Color(0xFFFF7F33))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Passkey", color = Color(0xFFFF7F33))
                    }
                } else {
                    passkeys.forEach { passkey ->
                        PasskeyCard(
                            passkey = passkey,
                            isLastPasskey = displayCount <= 1,
                            onDelete = onDeletePasskey,
                            onRename = onRenamePasskey,
                        )
                    }

                    if (displayCount < 8) {
                        TextButton(
                            onClick = onAddPasskey,
                            enabled = !isLoadingPasskeys
                        ) {
                            Icon(Icons.Default.Add, null, Modifier.size(18.dp), tint = Color(0xFFFF7F33))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Another Passkey", color = Color(0xFFFF7F33))
                        }
                        Text(
                            "You can register up to 8 passkeys",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Gray
                        )
                    } else {
                        Text(
                            "Maximum passkeys reached (8/8)",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFF7F33)
                        )
                    }
                }
            } else {
                // Legacy single-row passkey status
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Passkey", color = Color.White, modifier = Modifier.width(80.dp))
                        Icon(
                            if (hasPasskey) Icons.Default.Check else WdwIcons.Cancel,
                            contentDescription = if (hasPasskey) "Registered" else "Not registered",
                            tint = if (hasPasskey) Color(0xFF4CAF50) else Color(0xFFFF5252),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (!hasPasskey) {
                        TextButton(onClick = { onRegisterPasskey(userEmail) }) {
                            Text("Add Passkey", color = Color(0xFFFF7F33))
                        }
                    }
                }
            }
        }
    }

    if (showLinkPasswordDialog) {
        LinkPasswordDialog(
            onLinkPassword = onLinkPassword,
            onDismiss = { showLinkPasswordDialog = false }
        )
    }

    if (showChangePasswordDialog) {
        ChangePasswordDialog(
            onChangePassword = onChangePassword,
            onDismiss = { showChangePasswordDialog = false }
        )
    }
}

// ─── Passkey Card ────────────────────────────────────────────────────────────

private fun platformIcon(platform: String): ImageVector =
    when (platform) {
        "android" -> WdwIcons.PhoneAndroid
        "ios" -> WdwIcons.PhoneIphone
        "web" -> WdwIcons.Computer
        else -> WdwIcons.Key
    }

@Composable
private fun PasskeyCard(
    passkey: PasskeyInfo,
    isLastPasskey: Boolean,
    onDelete: (String, (Boolean) -> Unit) -> Unit,
    onRename: (String, String, (Boolean) -> Unit) -> Unit,
) {
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF363636)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        platformIcon(passkey.platform),
                        contentDescription = passkey.platform,
                        tint = Color(0xFFFF7F33),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        passkey.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Medium
                    )
                }
                Row {
                    IconButton(
                        onClick = { showRenameDialog = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Edit, "Rename",
                            tint = Color.Gray,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = { showDeleteDialog = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Delete, "Delete",
                            tint = Color(0xFFFF5252),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            val metaParts = mutableListOf<String>()
            passkey.createdAt?.let { metaParts.add("Created $it") }
            passkey.lastUsedAt?.let { metaParts.add("Last used $it") }
            if (metaParts.isNotEmpty()) {
                Text(
                    metaParts.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.Gray
                )
            }
        }
    }

    if (showRenameDialog) {
        RenamePasskeyDialog(
            currentLabel = passkey.label,
            onRename = { newLabel, resultCallback ->
                onRename(passkey.id, newLabel) { success ->
                    resultCallback(success)
                    if (success) showRenameDialog = false
                }
            },
            onDismiss = { showRenameDialog = false }
        )
    }

    if (showDeleteDialog) {
        ConfirmDeletePasskeyDialog(
            passkeyLabel = passkey.label,
            isLastPasskey = isLastPasskey,
            onConfirm = { resultCallback ->
                onDelete(passkey.id) { success ->
                    resultCallback(success)
                    if (success) showDeleteDialog = false
                }
            },
            onDismiss = { showDeleteDialog = false }
        )
    }
}

// ─── Rename Passkey Dialog ───────────────────────────────────────────────────

@Composable
private fun RenamePasskeyDialog(
    currentLabel: String,
    onRename: (String, (Boolean) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    var label by remember { mutableStateOf(currentLabel) }
    var isSubmitting by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text("Rename Passkey", color = Color.White) },
        text = {
            WdwOutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("Label") },
                inputTransformation = InputTransformation.maxLengthTrim(50),
                lineLimits = TextFieldLineLimits.SingleLine,
                enabled = !isSubmitting,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFFFF7F33),
                    unfocusedBorderColor = Color(0xFF666666),
                    focusedLabelColor = Color(0xFFFF7F33),
                    unfocusedLabelColor = Color.Gray,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = Color(0xFFFF7F33),
                ),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    isSubmitting = true
                    onRename(label.trim()) { success ->
                        if (!success) isSubmitting = false
                    }
                },
                enabled = !isSubmitting
                        && label.isNotBlank()
                        && label.trim() != currentLabel
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFFFF7F33)
                    )
                } else {
                    Text("Save", color = Color(0xFFFF7F33))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSubmitting
            ) {
                Text("Cancel", color = Color.Gray)
            }
        },
        containerColor = Color(0xFF2A2A2A),
    )
}

// ─── Confirm Delete Passkey Dialog ───────────────────────────────────────────

@Composable
private fun ConfirmDeletePasskeyDialog(
    passkeyLabel: String,
    isLastPasskey: Boolean,
    onConfirm: ((Boolean) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    var isSubmitting by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text("Delete Passkey", color = Color.White) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Are you sure you want to delete \"$passkeyLabel\"?",
                    color = Color.White
                )
                if (isLastPasskey) {
                    Text(
                        "⚠️ This is your last passkey. " +
                            "You will lose the ability to log in with a passkey.",
                        color = Color(0xFFFF9800),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    isSubmitting = true
                    onConfirm { success ->
                        if (!success) isSubmitting = false
                    }
                },
                enabled = !isSubmitting
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFFFF5252)
                    )
                } else {
                    Text("Delete", color = Color(0xFFFF5252))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSubmitting
            ) {
                Text("Cancel", color = Color.Gray)
            }
        },
        containerColor = Color(0xFF2A2A2A),
    )
}

@Composable
private fun LinkPasswordDialog(
    onLinkPassword: (String, (Boolean) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val passwordState = rememberTextFieldState()
    val confirmPasswordState = rememberTextFieldState()
    var isLinking by remember { mutableStateOf(false) }

    val password = passwordState.text.toString()
    val confirmPassword = confirmPasswordState.text.toString()

    AlertDialog(
        onDismissRequest = { if (!isLinking) onDismiss() },
        title = { Text("Link Password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Set a password for your account to use as an alternative login method.")
                WdwSecurePasswordField(
                    state = passwordState,
                    label = { Text("Password") },
                    enabled = !isLinking,
                    imeAction = ImeAction.Next,
                    modifier = Modifier.fillMaxWidth()
                )
                WdwSecurePasswordField(
                    state = confirmPasswordState,
                    label = { Text("Confirm Password") },
                    enabled = !isLinking,
                    imeAction = ImeAction.Done,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (password == confirmPassword && password.isNotEmpty()) {
                        isLinking = true
                        onLinkPassword(password) { success ->
                            isLinking = false
                            if (success) onDismiss()
                        }
                    }
                },
                enabled = !isLinking && password.isNotEmpty() && password == confirmPassword,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF800020))
            ) {
                if (isLinking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                } else {
                    Text("Link")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isLinking) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ChangePasswordDialog(
    onChangePassword: (String, String, (Boolean, String?) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val currentPasswordState = rememberTextFieldState()
    val newPasswordState = rememberTextFieldState()
    val confirmNewPasswordState = rememberTextFieldState()
    var isChanging by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val currentPassword = currentPasswordState.text.toString()
    val newPassword = newPasswordState.text.toString()
    val confirmNewPassword = confirmNewPasswordState.text.toString()

    LaunchedEffect(currentPassword, newPassword, confirmNewPassword) {
        if (errorMessage != null) {
            errorMessage = null
        }
    }

    val passwordsMismatch = confirmNewPassword.isNotEmpty() && newPassword != confirmNewPassword
    val passwordTooShort = newPassword.isNotEmpty() && newPassword.length < 6
    val canSubmit = !isChanging &&
        currentPassword.isNotBlank() &&
        newPassword.length >= 6 &&
        newPassword == confirmNewPassword

    AlertDialog(
        onDismissRequest = { if (!isChanging) onDismiss() },
        title = { Text("Change Password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (errorMessage != null) {
                    Text(
                        text = errorMessage ?: "",
                        color = Color(0xFFFF5252),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Color(0xFFFF5252).copy(alpha = 0.15f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
                WdwSecurePasswordField(
                    state = currentPasswordState,
                    label = { Text("Current Password") },
                    enabled = !isChanging,
                    imeAction = ImeAction.Next,
                    modifier = Modifier.fillMaxWidth()
                )
                WdwSecurePasswordField(
                    state = newPasswordState,
                    label = { Text("New Password") },
                    isError = passwordTooShort,
                    supportingText = if (passwordTooShort) {
                        { Text("Must be at least 6 characters", color = Color(0xFFFF5252)) }
                    } else null,
                    enabled = !isChanging,
                    imeAction = ImeAction.Next,
                    modifier = Modifier.fillMaxWidth()
                )
                WdwSecurePasswordField(
                    state = confirmNewPasswordState,
                    label = { Text("Confirm New Password") },
                    isError = passwordsMismatch,
                    supportingText = if (passwordsMismatch) {
                        { Text("Passwords do not match", color = Color(0xFFFF5252)) }
                    } else null,
                    enabled = !isChanging,
                    imeAction = ImeAction.Done,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (canSubmit) {
                        isChanging = true
                        errorMessage = null
                        onChangePassword(currentPassword, newPassword) { success, err ->
                            isChanging = false
                            if (success) {
                                onDismiss()
                            } else {
                                errorMessage = err
                                    ?: "Failed to update password. Please verify your current password and try again."
                            }
                        }
                    }
                },
                enabled = canSubmit,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF800020))
            ) {
                if (isChanging) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                } else {
                    Text("Update")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isChanging) {
                Text("Cancel")
            }
        }
    )
}

// ─── Privacy Section ─────────────────────────────────────────────────────────

@Composable
private fun PrivacySection(
    blockedUsers: List<BlockedUserInfo>,
    isLoading: Boolean = false,
    isLoaded: Boolean = false,
    errorMessage: String? = null,
    isUnblocking: Boolean,
    onRetry: () -> Unit = {},
    onUnblock: (String) -> Unit
) {
    var confirmUnblockTarget by remember { mutableStateOf<BlockedUserInfo?>(null) }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF2A2A2A)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Blocked Users",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                if (blockedUsers.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .background(Color(0xFFFF5252), CircleShape)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            "${blockedUsers.size}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            HorizontalDivider(color = Color(0xFF444444))

            if ((isLoading || (!isLoaded && errorMessage == null)) && blockedUsers.isEmpty()) {
                ShimmerHost {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(2) {
                            PasskeyRowSkeleton()
                        }
                    }
                }
            } else if (errorMessage != null && blockedUsers.isEmpty()) {
                MaterialTheme(
                    colorScheme = MaterialTheme.colorScheme.copy(onSurface = Color.White)
                ) {
                    OfflineOrErrorState(
                        title = "Couldn't load blocked users",
                        subtitle = errorMessage,
                        onRetry = onRetry,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
            } else if (isLoaded && errorMessage == null && blockedUsers.isEmpty()) {
                Text(
                    "You haven't blocked anyone.",
                    color = Color.Gray,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                blockedUsers.forEach { user ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF333333))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Avatar fallback (initial letter)
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(Color(0xFF555555), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    user.name.firstOrNull()?.uppercase() ?: "?",
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                user.name,
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }

                        Button(
                            onClick = { confirmUnblockTarget = user },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF444444),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(8.dp),
                            enabled = !isUnblocking
                        ) {
                            if (isUnblocking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                            } else {
                                Text("Unblock", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }

    // Confirmation dialog
    confirmUnblockTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!isUnblocking) confirmUnblockTarget = null },
            title = { Text("Unblock User") },
            text = { Text("Are you sure you want to unblock ${target.name}?") },
            confirmButton = {
                Button(
                    onClick = {
                        onUnblock(target.id)
                        confirmUnblockTarget = null
                    },
                    enabled = !isUnblocking,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFFF7F33)
                    )
                ) {
                    Text("Unblock")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmUnblockTarget = null },
                    enabled = !isUnblocking
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
