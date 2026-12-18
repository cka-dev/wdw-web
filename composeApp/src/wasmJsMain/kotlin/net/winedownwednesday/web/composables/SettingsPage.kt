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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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
import net.winedownwednesday.web.data.repositories.AppRepository
import net.winedownwednesday.web.viewmodels.AuthPageViewModel
import net.winedownwednesday.web.viewmodels.BlockedUserInfo
import net.winedownwednesday.web.data.models.NotificationPreferences
import net.winedownwednesday.web.data.models.PasskeyInfo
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

private data class DeleteAccountParams(
    val viewModel: AuthPageViewModel,
    val onLogout: () -> Unit,
    val isCompactLayout: Boolean,
    val showConfirm: Boolean,
    val onShowConfirmChange: (Boolean) -> Unit,
    val confirmText: String,
    val onConfirmTextChange: (String) -> Unit,
    val deleteError: String?,
    val onDeleteErrorChange: (String?) -> Unit,
    val onFocusedInCompact: () -> Unit,
)

@Composable
fun SettingsPage(
    isCompactScreen: Boolean,
    viewModel: AuthPageViewModel,
    onLogout: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appRepository: AppRepository = koinInject()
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
    val isAddingPasskey by viewModel.isAddingPasskey.collectAsStateWithLifecycle()
    val passkeyError by viewModel.passkeyError.collectAsStateWithLifecycle()

    val flags = LocalFeatureFlags.current
    val visibleCategories = SettingsCategory.entries.filter {
        if (it == SettingsCategory.NOTIFICATIONS) flags.notificationPreferences else true
    }

    // Hoisted & saveable above isCompactScreen so 840dp resizes and tab switches
    // preserve category, scroll positions, dialogs, and Danger Zone draft (AUTH-04, AUTH-16).
    var selectedCategoryName by rememberSaveable {
        mutableStateOf((visibleCategories.firstOrNull() ?: SettingsCategory.SECURITY).name)
    }
    val selectedCategory = visibleCategories.firstOrNull { it.name == selectedCategoryName }
        ?: visibleCategories.firstOrNull()
        ?: SettingsCategory.SECURITY

    LaunchedEffect(visibleCategories) {
        if (visibleCategories.none { it.name == selectedCategoryName }) {
            selectedCategoryName = (visibleCategories.firstOrNull() ?: SettingsCategory.SECURITY).name
        }
    }

    val compactScrollState = rememberScrollState()
    val detailScrollState = rememberScrollState()
    var lastScrolledCategoryName by rememberSaveable { mutableStateOf(selectedCategory.name) }
    LaunchedEffect(selectedCategory.name) {
        if (selectedCategory.name != lastScrolledCategoryName) {
            lastScrolledCategoryName = selectedCategory.name
            detailScrollState.scrollTo(0)
        }
    }

    // Hoisted dialog & Danger Zone states (survive 840dp layout switch & sidebar switches).
    var showLinkPasswordDialog by rememberSaveable { mutableStateOf(false) }
    var showChangePasswordDialog by rememberSaveable { mutableStateOf(false) }
    var renamePasskeyId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletePasskeyId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmUnblockUserId by rememberSaveable { mutableStateOf<String?>(null) }
    var unblockError by rememberSaveable { mutableStateOf<String?>(null) }
    var showDeleteAccountConfirm by rememberSaveable { mutableStateOf(false) }
    var deleteAccountConfirmText by rememberSaveable { mutableStateOf("") }
    var deleteAccountError by rememberSaveable { mutableStateOf<String?>(null) }

    // Movable Danger Zone slot preserves live TextFieldState, typing focus, cursor,
    // and IME composition across the 840dp Compact <-> Expanded layout switch.
    // Both Compact (verticalScroll Column) and Wide (SettingsCategory.DANGER_ZONE)
    // live in the same parent composition and are mutually exclusive under
    // `if (isCompactScreen) ... else ...`, so FocusTargetNode transfers cleanly
    // in both directions and this slot is never invoked twice on the same frame.
    val sharedDeleteAccountSection = remember {
        movableContentOf<DeleteAccountParams> { params ->
            val focusRequester = remember { FocusRequester() }
            var isFocusedNow by remember { mutableStateOf(false) }
            var lastLayoutKey by remember { mutableStateOf(params.isCompactLayout) }
            var shouldRestoreFocus by remember { mutableStateOf(false) }

            if (!params.showConfirm) {
                isFocusedNow = false
                shouldRestoreFocus = false
            }
            if (params.isCompactLayout != lastLayoutKey) {
                if (isFocusedNow && params.showConfirm) {
                    shouldRestoreFocus = true
                }
                lastLayoutKey = params.isCompactLayout
            }

            LaunchedEffect(params.isCompactLayout, shouldRestoreFocus) {
                if (shouldRestoreFocus) {
                    shouldRestoreFocus = false
                    try {
                        focusRequester.requestFocus()
                    } catch (_: Throwable) {
                    }
                }
            }

            DeleteAccountSection(
                viewModel = params.viewModel,
                onLogout = params.onLogout,
                showConfirm = params.showConfirm,
                onShowConfirmChange = params.onShowConfirmChange,
                confirmText = params.confirmText,
                onConfirmTextChange = params.onConfirmTextChange,
                deleteError = params.deleteError,
                onDeleteErrorChange = params.onDeleteErrorChange,
                confirmFieldModifier = Modifier
                    .focusRequester(focusRequester)
                    .onFocusChanged { focusState ->
                        isFocusedNow = focusState.hasFocus
                        if (focusState.hasFocus && params.isCompactLayout) {
                            params.onFocusedInCompact()
                        }
                    },
            )
        }
    }
    val deleteAccountParams = DeleteAccountParams(
        viewModel = viewModel,
        onLogout = onLogout,
        isCompactLayout = isCompactScreen,
        showConfirm = showDeleteAccountConfirm,
        onShowConfirmChange = { show ->
            showDeleteAccountConfirm = show
            if (show && isCompactScreen) {
                selectedCategoryName = SettingsCategory.DANGER_ZONE.name
            }
        },
        confirmText = deleteAccountConfirmText,
        onConfirmTextChange = { text ->
            deleteAccountConfirmText = text
            if (isCompactScreen) {
                selectedCategoryName = SettingsCategory.DANGER_ZONE.name
            }
        },
        deleteError = deleteAccountError,
        onDeleteErrorChange = { deleteAccountError = it },
        onFocusedInCompact = {
            selectedCategoryName = SettingsCategory.DANGER_ZONE.name
        },
    )

    // Run retry inside viewModelScope so navigation/resize never cancels shared
    // singleflight inFlightBlockedUsers in AppRepository (AUTH-16).
    val retryBlockedUsers: () -> Unit = {
        unblockError = null
        viewModel.fetchBlockedUsers(forceRefresh = true)
    }

    // Hoist passkey fetch out of layout-branched SecuritySection so resizing or
    // switching sidebar tabs does not trigger duplicate network fetches (AUTH-04, AUTH-16).
    val hasPasskey = userProfile?.hasPasskey ?: false
    val passkeyCount = userProfile?.passkeyCount ?: 0
    LaunchedEffect(flags.passkeyEnhancements, hasPasskey, passkeyCount) {
        if (flags.passkeyEnhancements && hasPasskey) {
            viewModel.fetchPasskeys()
        }
    }

    val isDark = LocalIsDarkTheme.current
    val accent = wdwAccentColor(isDark)

    LaunchedEffect(Unit) {
        viewModel.fetchBlockedUsers()
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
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
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                }

                Spacer(Modifier.height(16.dp))

                if (isCompactScreen) {
                    // Compact: stacked cards in the parent composition with stable keys
                    // so async feature-flag changes never shift slots (AUTH-13) and
                    // movableContentOf transfers live FocusTargetNode across 840dp.
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(compactScrollState)
                                .padding(bottom = 120.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            if (flags.notificationPreferences) {
                                key("notifications") {
                                    NotificationsSection(
                                        preferences = userProfile?.notificationPreferences,
                                        isSaving = isSavingProfile,
                                        onTogglePreference = { key, value ->
                                            selectedCategoryName = SettingsCategory.NOTIFICATIONS.name
                                            viewModel.updateNotificationPreference(key, value)
                                        }
                                    )
                                }
                            }
                            key("security") {
                                SecuritySection(
                                    hasPassword = userProfile?.hasPassword ?: false,
                                    hasPasskey = hasPasskey,
                                    passkeyCount = passkeyCount,
                                    passkeys = passkeys,
                                    isPasskeyEnhancementsEnabled = flags.passkeyEnhancements,
                                    isLoadingPasskeys = isLoadingPasskeys,
                                    isAddingPasskey = isAddingPasskey,
                                    passkeyError = passkeyError,
                                    onOpenLinkPassword = {
                                        selectedCategoryName = SettingsCategory.SECURITY.name
                                        showLinkPasswordDialog = true
                                    },
                                    onOpenChangePassword = {
                                        selectedCategoryName = SettingsCategory.SECURITY.name
                                        showChangePasswordDialog = true
                                    },
                                    onRequestRenamePasskey = {
                                        selectedCategoryName = SettingsCategory.SECURITY.name
                                        renamePasskeyId = it
                                    },
                                    onRequestDeletePasskey = {
                                        selectedCategoryName = SettingsCategory.SECURITY.name
                                        deletePasskeyId = it
                                    },
                                    onAddPasskey = {
                                        selectedCategoryName = SettingsCategory.SECURITY.name
                                        viewModel.addAdditionalPasskey()
                                    },
                                    onClearPasskeyError = {
                                        selectedCategoryName = SettingsCategory.SECURITY.name
                                        viewModel.clearPasskeyError()
                                    },
                                )
                            }
                            key("privacy") {
                                PrivacySection(
                                    blockedUsers = blockedUsers,
                                    isLoading = isBlockedUsersLoading,
                                    isLoaded = blockedUsersLoaded,
                                    errorMessage = blockedUsersError,
                                    unblockError = unblockError,
                                    isUnblocking = isUnblocking,
                                    onRetry = {
                                        selectedCategoryName = SettingsCategory.PRIVACY.name
                                        retryBlockedUsers()
                                    },
                                    onDismissUnblockError = {
                                        selectedCategoryName = SettingsCategory.PRIVACY.name
                                        unblockError = null
                                    },
                                    onRequestUnblock = { userId ->
                                        selectedCategoryName = SettingsCategory.PRIVACY.name
                                        unblockError = null
                                        confirmUnblockUserId = userId
                                    }
                                )
                            }
                            key("danger_zone") {
                                sharedDeleteAccountSection(deleteAccountParams)
                            }
                        }
                        VerticalScrollbar(
                            adapter  = rememberScrollbarAdapter(compactScrollState),
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight()
                                .padding(end = 2.dp),
                            style    = wdwScrollbarStyle()
                        )
                    }
                } else {
                    // Wide: sidebar + detail pane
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
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp, MaterialTheme.colorScheme.outlineVariant
                            ),
                            elevation = CardDefaults.cardElevation(if (isDark) 6.dp else 1.dp),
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
                                                if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                                else Color.Transparent
                                            )
                                            .clickable { selectedCategoryName = category.name }
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            category.icon,
                                            contentDescription = category.label,
                                            tint = if (category == SettingsCategory.DANGER_ZONE)
                                                MaterialTheme.colorScheme.error
                                            else if (isSelected) accent
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            category.label,
                                            color = if (category == SettingsCategory.DANGER_ZONE)
                                                MaterialTheme.colorScheme.error
                                            else if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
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
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp, MaterialTheme.colorScheme.outlineVariant
                            ),
                            elevation = CardDefaults.cardElevation(if (isDark) 6.dp else 1.dp),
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
                                                hasPasskey = hasPasskey,
                                                passkeyCount = passkeyCount,
                                                passkeys = passkeys,
                                                isPasskeyEnhancementsEnabled = flags.passkeyEnhancements,
                                                isLoadingPasskeys = isLoadingPasskeys,
                                                isAddingPasskey = isAddingPasskey,
                                                passkeyError = passkeyError,
                                                onOpenLinkPassword = { showLinkPasswordDialog = true },
                                                onOpenChangePassword = { showChangePasswordDialog = true },
                                                onRequestRenamePasskey = { renamePasskeyId = it },
                                                onRequestDeletePasskey = { deletePasskeyId = it },
                                                onAddPasskey = { viewModel.addAdditionalPasskey() },
                                                onClearPasskeyError = { viewModel.clearPasskeyError() },
                                            )
                                            SettingsCategory.PRIVACY -> PrivacySection(
                                                blockedUsers = blockedUsers,
                                                isLoading = isBlockedUsersLoading,
                                                isLoaded = blockedUsersLoaded,
                                                errorMessage = blockedUsersError,
                                                unblockError = unblockError,
                                                isUnblocking = isUnblocking,
                                                onRetry = retryBlockedUsers,
                                                onDismissUnblockError = { unblockError = null },
                                                onRequestUnblock = { userId ->
                                                    unblockError = null
                                                    confirmUnblockUserId = userId
                                                }
                                            )
                                            SettingsCategory.DANGER_ZONE ->
                                                sharedDeleteAccountSection(deleteAccountParams)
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

    // ─── Hoisted Settings Dialogs (survive 840dp layout switches & sidebar switches) ───

    if (showLinkPasswordDialog) {
        LinkPasswordDialog(
            onLinkPassword = { pw, cb -> viewModel.linkPasswordToAccount(pw, cb) },
            onDismiss = { showLinkPasswordDialog = false }
        )
    }

    if (showChangePasswordDialog) {
        ChangePasswordDialog(
            onChangePassword = { cur, new, cb -> viewModel.changePassword(cur, new, cb) },
            onDismiss = { showChangePasswordDialog = false }
        )
    }

    // Auto-clear dialog target IDs if the underlying item vanishes from live
    // lists so stale IDs can never auto-reopen dialogs later (P3-AUTH-09).
    LaunchedEffect(passkeys, renamePasskeyId) {
        val id = renamePasskeyId
        if (id != null && passkeys.none { it.id == id }) {
            renamePasskeyId = null
        }
    }
    LaunchedEffect(passkeys, deletePasskeyId) {
        val id = deletePasskeyId
        if (id != null && passkeys.none { it.id == id }) {
            deletePasskeyId = null
        }
    }
    LaunchedEffect(blockedUsers, confirmUnblockUserId) {
        val id = confirmUnblockUserId
        if (id != null && blockedUsers.none { it.id == id }) {
            confirmUnblockUserId = null
        }
    }

    val passkeyDisplayCount = if (passkeys.isNotEmpty()) passkeys.size else passkeyCount
    renamePasskeyId?.let { targetId ->
        val targetPasskey = passkeys.firstOrNull { it.id == targetId }
        if (targetPasskey != null) {
            key(targetPasskey.id) {
                RenamePasskeyDialog(
                    currentLabel = targetPasskey.label,
                    onRename = { newLabel, resultCallback ->
                        viewModel.renamePasskey(targetPasskey.id, newLabel) { success ->
                            val err = if (!success) {
                                viewModel.passkeyError.value ?: "Failed to rename passkey. Please try again."
                            } else null
                            resultCallback(success, err)
                            if (success) renamePasskeyId = null
                        }
                    },
                    onDismiss = {
                        renamePasskeyId = null
                        viewModel.clearPasskeyError()
                    }
                )
            }
        }
    }

    deletePasskeyId?.let { targetId ->
        val targetPasskey = passkeys.firstOrNull { it.id == targetId }
        if (targetPasskey != null) {
            key(targetPasskey.id) {
                ConfirmDeletePasskeyDialog(
                    passkeyLabel = targetPasskey.label,
                    isLastPasskey = passkeyDisplayCount <= 1,
                    onConfirm = { resultCallback ->
                        viewModel.deletePasskey(targetPasskey.id) { success ->
                            val err = if (!success) {
                                viewModel.passkeyError.value ?: "Failed to delete passkey. Please try again."
                            } else null
                            resultCallback(success, err)
                            if (success) deletePasskeyId = null
                        }
                    },
                    onDismiss = {
                        deletePasskeyId = null
                        viewModel.clearPasskeyError()
                    }
                )
            }
        }
    }

    confirmUnblockUserId?.let { targetId ->
        val target = blockedUsers.firstOrNull { it.id == targetId }
        if (target != null) {
            AlertDialog(
                onDismissRequest = { if (!isUnblocking) confirmUnblockUserId = null },
                title = { Text("Unblock User") },
                text = { Text("Are you sure you want to unblock ${target.name}?") },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.unblockUser(target.id) { success ->
                                if (!success) {
                                    unblockError = "Could not unblock ${target.name}. Please try again."
                                }
                            }
                            confirmUnblockUserId = null
                        },
                        enabled = !isUnblocking,
                        colors = wdwPrimaryButtonColors()
                    ) {
                        Text("Unblock")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { confirmUnblockUserId = null },
                        enabled = !isUnblocking
                    ) {
                        Text("Cancel")
                    }
                }
            )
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
    val accent = wdwAccentColor()
    val switchColors = SwitchDefaults.colors(
        checkedThumbColor = Color.White,
        checkedTrackColor = WdwOrangeButton,
    )
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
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
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                "Choose which notifications you would like to receive. Note: these apply across all your devices.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))

            // Event Reminders
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text("Event Reminders", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text("Get notified when an event you RSVP'd to is coming up.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = preferences?.eventReminders ?: true,
                    onCheckedChange = { onTogglePreference("eventReminders", it) },
                    enabled = !isSaving,
                    colors = switchColors
                )
            }

            // Chat Messages
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text("Chat Messages", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text("Receive notifications for direct messages and mentions.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = preferences?.chatMessages ?: true,
                    onCheckedChange = { onTogglePreference("chatMessages", it) },
                    enabled = !isSaving,
                    colors = switchColors
                )
            }

            // Community Updates
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text("Community Updates", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text("Stay up to date with new announcements, blog posts, and community events.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = preferences?.communityUpdates ?: true,
                    onCheckedChange = { onTogglePreference("communityUpdates", it) },
                    enabled = !isSaving,
                    colors = switchColors
                )
            }

            // RSVP Confirmations
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text("RSVP Confirmations", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text("Get registration receipts and updates regarding events you're attending.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = preferences?.rsvpConfirmations ?: true,
                    onCheckedChange = { onTogglePreference("rsvpConfirmations", it) },
                    enabled = !isSaving,
                    colors = switchColors
                )
            }

            // Marketing
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text("Marketing & Offers", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text("Receive occasional offers and promotional updates from us.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = preferences?.marketing ?: true,
                    onCheckedChange = { onTogglePreference("marketing", it) },
                    enabled = !isSaving,
                    colors = switchColors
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
    isPasskeyEnhancementsEnabled: Boolean,
    isLoadingPasskeys: Boolean,
    isAddingPasskey: Boolean,
    passkeyError: String?,
    onOpenLinkPassword: () -> Unit,
    onOpenChangePassword: () -> Unit,
    onRequestRenamePasskey: (String) -> Unit,
    onRequestDeletePasskey: (String) -> Unit,
    onAddPasskey: () -> Unit,
    onClearPasskeyError: () -> Unit,
) {
    val isPasskeyBusy = isLoadingPasskeys || isAddingPasskey
    val accent = wdwAccentColor()
    val statusSuccess = if (LocalIsDarkTheme.current) Color(0xFF4CAF50) else Color(0xFF2E7D32)
    val errorColor = MaterialTheme.colorScheme.error

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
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
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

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
                    Text("Password", color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.width(80.dp))
                    Icon(
                        if (hasPassword) Icons.Default.Check else WdwIcons.Cancel,
                        contentDescription = if (hasPassword) "Linked" else "Not linked",
                        tint = if (hasPassword) statusSuccess else errorColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (hasPassword) {
                    TextButton(onClick = onOpenChangePassword) {
                        Text("Change", color = accent)
                    }
                } else {
                    TextButton(onClick = onOpenLinkPassword) {
                        Text("Link Password", color = accent)
                    }
                }
            }

            // ── Passkey section ──
            if (isPasskeyEnhancementsEnabled) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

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
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (isPasskeyBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = accent
                        )
                    }
                }

                // Passkey error banner
                if (passkeyError != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                errorColor.copy(alpha = 0.14f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            passkeyError,
                            style = MaterialTheme.typography.bodySmall,
                            color = errorColor,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onClearPasskeyError) {
                            Text("Dismiss", color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = onAddPasskey,
                        enabled = !isPasskeyBusy
                    ) {
                        Icon(Icons.Default.Add, null, Modifier.size(18.dp), tint = accent)
                        Spacer(Modifier.width(4.dp))
                        Text("Add Passkey", color = accent)
                    }
                } else {
                    passkeys.forEach { passkey ->
                        key(passkey.id) {
                            PasskeyCard(
                                passkey = passkey,
                                onRequestDelete = { onRequestDeletePasskey(passkey.id) },
                                onRequestRename = { onRequestRenamePasskey(passkey.id) },
                            )
                        }
                    }

                    if (displayCount < 8) {
                        TextButton(
                            onClick = onAddPasskey,
                            enabled = !isPasskeyBusy
                        ) {
                            Icon(Icons.Default.Add, null, Modifier.size(18.dp), tint = accent)
                            Spacer(Modifier.width(4.dp))
                            Text("Add Another Passkey", color = accent)
                        }
                        Text(
                            "You can register up to 8 passkeys",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            "Maximum passkeys reached (8/8)",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                    }
                }
            } else {
                // Legacy single-row passkey status — uses addAdditionalPasskey so
                // adding a passkey while authenticated never resets _uiState to Loading (AUTH-09).
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Passkey", color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.width(80.dp))
                        Icon(
                            if (hasPasskey) Icons.Default.Check else WdwIcons.Cancel,
                            contentDescription = if (hasPasskey) "Registered" else "Not registered",
                            tint = if (hasPasskey) statusSuccess else errorColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (!hasPasskey) {
                        TextButton(
                            onClick = onAddPasskey,
                            enabled = !isPasskeyBusy,
                        ) {
                            Text(
                                if (isAddingPasskey) "Adding..." else "Add Passkey",
                                color = accent
                            )
                        }
                    }
                }
                if (passkeyError != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                errorColor.copy(alpha = 0.14f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            passkeyError,
                            style = MaterialTheme.typography.bodySmall,
                            color = errorColor,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onClearPasskeyError) {
                            Text(
                                "Dismiss",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }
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
    onRequestDelete: () -> Unit,
    onRequestRename: () -> Unit,
) {
    val accent = wdwAccentColor()
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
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
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        passkey.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium
                    )
                }
                Row {
                    IconButton(
                        onClick = onRequestRename,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Edit, "Rename",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = onRequestDelete,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Delete, "Delete",
                            tint = MaterialTheme.colorScheme.error,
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ─── Rename Passkey Dialog ───────────────────────────────────────────────────

@Composable
private fun RenamePasskeyDialog(
    currentLabel: String,
    onRename: (String, (Boolean, String?) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    var label by rememberSaveable(currentLabel) { mutableStateOf(currentLabel) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    val accent = wdwAccentColor()
    val errorColor = MaterialTheme.colorScheme.error

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text("Rename Passkey", color = MaterialTheme.colorScheme.onSurface) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (errorMessage != null) {
                    Text(
                        text = errorMessage ?: "",
                        color = errorColor,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                errorColor.copy(alpha = 0.14f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
                WdwOutlinedTextField(
                    value = label,
                    onValueChange = {
                        label = it
                        errorMessage = null
                    },
                    label = { Text("Label") },
                    inputTransformation = InputTransformation.maxLengthTrim(50),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    enabled = !isSubmitting,
                    colors = wdwOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    isSubmitting = true
                    errorMessage = null
                    onRename(label.trim()) { success, err ->
                        if (!success) {
                            isSubmitting = false
                            errorMessage = err ?: "Failed to rename passkey. Please try again."
                        }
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
                        color = accent
                    )
                } else {
                    Text("Save", color = accent)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSubmitting
            ) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

// ─── Confirm Delete Passkey Dialog ───────────────────────────────────────────

@Composable
private fun ConfirmDeletePasskeyDialog(
    passkeyLabel: String,
    isLastPasskey: Boolean,
    onConfirm: ((Boolean, String?) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    val errorColor = MaterialTheme.colorScheme.error
    val accent = wdwAccentColor()

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text("Delete Passkey", color = MaterialTheme.colorScheme.onSurface) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (errorMessage != null) {
                    Text(
                        text = errorMessage ?: "",
                        color = errorColor,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                errorColor.copy(alpha = 0.14f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
                Text(
                    "Are you sure you want to delete \"$passkeyLabel\"?",
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (isLastPasskey) {
                    Text(
                        "⚠️ This is your last passkey. " +
                            "You will lose the ability to log in with a passkey.",
                        color = accent,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    isSubmitting = true
                    errorMessage = null
                    onConfirm { success, err ->
                        if (!success) {
                            isSubmitting = false
                            errorMessage = err ?: "Failed to delete passkey. Please try again."
                        }
                    }
                },
                enabled = !isSubmitting
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = errorColor
                    )
                } else {
                    Text("Delete", color = errorColor)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSubmitting
            ) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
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
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    val password = passwordState.text.toString()
    val confirmPassword = confirmPasswordState.text.toString()

    LaunchedEffect(password, confirmPassword) {
        if (errorMessage != null) {
            errorMessage = null
        }
    }

    val passwordTooShort = password.isNotEmpty() && password.length < 6
    val passwordsMismatch = confirmPassword.isNotEmpty() && password != confirmPassword
    val canSubmit = !isLinking && password.length >= 6 && password == confirmPassword

    AlertDialog(
        onDismissRequest = { if (!isLinking) onDismiss() },
        title = { Text("Link Password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Set a password for your account to use as an alternative login method.")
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
                    state = passwordState,
                    label = { Text("Password") },
                    isError = passwordTooShort,
                    supportingText = if (passwordTooShort) {
                        { Text("Must be at least 6 characters", color = Color(0xFFFF5252)) }
                    } else null,
                    enabled = !isLinking,
                    imeAction = ImeAction.Next,
                    modifier = Modifier.fillMaxWidth()
                )
                WdwSecurePasswordField(
                    state = confirmPasswordState,
                    label = { Text("Confirm Password") },
                    isError = passwordsMismatch,
                    supportingText = if (passwordsMismatch) {
                        { Text("Passwords do not match", color = Color(0xFFFF5252)) }
                    } else null,
                    enabled = !isLinking,
                    imeAction = ImeAction.Done,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (canSubmit) {
                        isLinking = true
                        errorMessage = null
                        onLinkPassword(password) { success ->
                            isLinking = false
                            if (success) {
                                onDismiss()
                            } else {
                                errorMessage =
                                    "Could not link password. Please check your connection and try again."
                            }
                        }
                    }
                },
                enabled = canSubmit,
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
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }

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
    unblockError: String? = null,
    isUnblocking: Boolean,
    onRetry: () -> Unit = {},
    onDismissUnblockError: () -> Unit = {},
    onRequestUnblock: (String) -> Unit
) {
    val errorColor = MaterialTheme.colorScheme.error
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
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
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
                if (blockedUsers.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .background(errorColor, CircleShape)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            "${blockedUsers.size}",
                            color = MaterialTheme.colorScheme.onError,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (unblockError != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            errorColor.copy(alpha = 0.14f),
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        unblockError,
                        style = MaterialTheme.typography.bodySmall,
                        color = errorColor,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismissUnblockError) {
                        Text("Dismiss", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if ((isLoading || (!isLoaded && errorMessage == null)) && blockedUsers.isEmpty()) {
                ShimmerHost {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(2) {
                            PasskeyRowSkeleton()
                        }
                    }
                }
            } else if (errorMessage != null && blockedUsers.isEmpty()) {
                OfflineOrErrorState(
                    title = "Couldn't load blocked users",
                    subtitle = errorMessage,
                    onRetry = onRetry,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            } else if (isLoaded && errorMessage == null && blockedUsers.isEmpty()) {
                Text(
                    "You haven't blocked anyone.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                blockedUsers.forEach { user ->
                    key(user.id) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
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
                                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        user.name.firstOrNull()?.uppercase() ?: "?",
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    user.name,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }

                            Button(
                                onClick = { onRequestUnblock(user.id) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                shape = RoundedCornerShape(8.dp),
                                enabled = !isUnblocking
                            ) {
                                if (isUnblocking) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onSurface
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
        }

        LegalPoliciesCard()
    }
}

@Composable
internal fun LegalPoliciesCard(
    onOpenUrl: (String) -> Unit = ::openLegalUrl,
) {
    val accent = wdwAccentColor()
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "Legal & Policies",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            LegalPolicyRow(
                icon = WdwIcons.Policy,
                title = "Privacy Policy",
                subtitle = "How we collect, use, and protect your data",
                tint = accent,
                onClick = { onOpenUrl(PRIVACY_POLICY_URL) },
            )
            LegalPolicyRow(
                icon = WdwIcons.Article,
                title = "Terms of Use & Community Guidelines",
                subtitle = "Community conduct standards and moderation",
                tint = accent,
                onClick = { onOpenUrl(TERMS_OF_USE_URL) },
            )
            LegalPolicyRow(
                icon = WdwIcons.DeleteForever,
                title = "Account & Data Deletion",
                subtitle = "How to delete your account and what data is removed",
                tint = MaterialTheme.colorScheme.error,
                onClick = { onOpenUrl(DELETE_ACCOUNT_URL) },
            )
        }
    }
}

@Composable
private fun LegalPolicyRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .semantics { contentDescription = "Open $title" }
            .clickable(
                role = Role.Button,
                onClickLabel = "Open $title",
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
