package net.winedownwednesday.web.composables

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Star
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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import net.winedownwednesday.web.data.models.WineReview

// ─── Shared UI Elements ───────────────────────────────────────────────────

@Composable
fun StarRatingBar(
    rating: Int,
    onRatingChange: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
    starSize: Int = 24
) {
    Row(modifier = modifier) {
        for (i in 1..5) {
            val starIcon = if (i <= rating) Icons.Filled.Star else Icons.Outlined.Star
            Icon(
                imageVector = starIcon,
                contentDescription = "$i star",
                modifier = Modifier
                    .size(starSize.dp)
                    .clickable(enabled = onRatingChange != null) {
                        // Toggle off if tapping same star, otherwise set
                        onRatingChange?.invoke(if (i == rating) i - 1 else i)
                    },
                tint = if (i <= rating) Color(0xFFD4AF37) else Color(0xFFD4AF37).copy(alpha = 0.3f)
            )
        }
    }
}

@Composable
fun WineRatingBadge(
    averageRating: Double,
    reviewCount: Int,
    modifier: Modifier = Modifier
) {
    if (reviewCount > 0) {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = "Rating",
                tint = Color(0xFFD4AF37),
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "${(averageRating * 10).toInt() / 10.0}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "($reviewCount)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
    } else {
        Text(
            text = "No reviews yet",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            modifier = modifier
        )
    }
}

// ─── Single Review Card ───────────────────────────────────────────────────

@Composable
fun ReviewCard(
    review: WineReview,
    isMyReview: Boolean,
    isDeleting: Boolean = false,
    displayNameOverride: String? = null,
    isExpandedOverride: Boolean? = null,
    onToggleExpand: (() -> Unit)? = null,
    onEditReview: (() -> Unit)? = null,
    onDeleteReview: (() -> Unit)? = null,
    onFlagReview: (() -> Unit)? = null
) {
    val displayName = displayNameOverride ?: review.userName
    val isEdited = review.createdAt != review.updatedAt
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(2.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (review.flagged)
                Color.Red.copy(alpha = 0.08f)
            else
                MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Moderation notice for flagged reviews
            if (review.flagged && isMyReview) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Color.Red.copy(alpha = 0.1f),
                            RoundedCornerShape(8.dp)
                        )
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Moderation notice",
                        tint = Color.Red.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = review.moderationNote
                            ?: "This review has been removed by a moderator.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Red.copy(alpha = 0.8f),
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Avatar Placeholder
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF800020)), // Burgundy
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = displayName.firstOrNull()?.uppercase() ?: "?",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = displayName + (if (isMyReview) " (You)" else ""),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (isEdited) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "(edited)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontStyle = FontStyle.Italic,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                )
                            }
                        }
                        StarRatingBar(rating = review.rating, starSize = 16)
                    }
                }
                
                // Actions (Edit + Delete for me, Flag for others)
                if (isMyReview) {
                    Row {
                        if (onEditReview != null && !isDeleting) {
                            IconButton(
                                onClick = onEditReview,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit",
                                    tint = Color(0xFFD4AF37),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (onDeleteReview != null) {
                            if (isDeleting) {
                                Box(
                                    modifier = Modifier.size(36.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = Color.Red,
                                        strokeWidth = 2.dp
                                    )
                                }
                            } else {
                                IconButton(
                                    onClick = onDeleteReview,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete",
                                        tint = Color.Red,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                } else if (onFlagReview != null) {
                    DisableSelection {
                        TextButton(onClick = onFlagReview) {
                            Text(
                                text = "Flag",
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            if (!review.reviewText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                var localExpanded by remember(review.reviewText) { mutableStateOf(false) }
                val isExpanded = isExpandedOverride ?: localExpanded
                var hasOverflow by remember(review.reviewText) { mutableStateOf(false) }
                Text(
                    text = review.reviewText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (isExpanded) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { result ->
                        if (!isExpanded) {
                            hasOverflow = result.hasVisualOverflow
                        }
                    }
                )
                if (hasOverflow || isExpanded) {
                    DisableSelection {
                        Text(
                            text = if (isExpanded) "Show less" else "Read more",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFD4AF37),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .clickable {
                                    if (onToggleExpand != null) {
                                        onToggleExpand()
                                    } else {
                                        localExpanded = !localExpanded
                                    }
                                }
                        )
                    }
                }
            }
        }
    }
}

// ─── Main Reviews Section for Detail Page ─────────────────────────────────

@Composable
fun ReviewsSection(
    wineId: Long,
    isLoggedIn: Boolean,
    userName: String?,
    userEmail: String?,
    reviews: List<WineReview>,
    myReview: WineReview?,
    isLoading: Boolean,
    isDeletingReview: Boolean = false,
    isFlaggingReview: Boolean = false,
    flagSuccess: Boolean = false,
    flagError: String? = null,
    hasFetchedReviews: Boolean,
    onWriteReviewClick: () -> Unit,
    onEditReviewClick: () -> Unit,
    onDeleteReview: (Long) -> Unit,
    onFlagReview: (reviewerEmail: String, reason: String?) -> Unit,
    onClearFlagFeedback: () -> Unit,
    onRetryLoadReviews: (() -> Unit)? = null,
    expandedReviewKeys: Set<String>? = null,
    onToggleReviewExpanded: ((String) -> Unit)? = null,
    onRequestDeleteConfirm: (() -> Unit)? = null,
    onRequestFlagReview: ((reviewerEmail: String) -> Unit)? = null,
) {
    // Fallback local state when dialogs are not hoisted by the caller
    var flagTargetEmail by remember(wineId) { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember(wineId) { mutableStateOf(false) }

    LaunchedEffect(isLoggedIn) {
        if (!isLoggedIn) {
            flagTargetEmail = null
            showDeleteConfirm = false
        }
    }

    Column(modifier = Modifier.fillMaxWidth().padding(top = 24.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Community Reviews",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            
            if (isLoggedIn && myReview == null) {
                Button(
                    onClick = onWriteReviewClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFD4AF37)
                    )
                ) {
                    Text("Write a Review", color = Color.White)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxWidth().height(100.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Color(0xFFD4AF37))
            }
        } else if (reviews.isEmpty() && myReview == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp)
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant,
                        RoundedCornerShape(8.dp)
                    )
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val emptyText = if (!hasFetchedReviews) {
                        "Failed to load reviews."
                    } else if (isLoggedIn) {
                        "No reviews yet. Be the first to share your thoughts!"
                    } else {
                        "No reviews yet."
                    }
                    Text(
                        text = emptyText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    if (!hasFetchedReviews && onRetryLoadReviews != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = onRetryLoadReviews,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFD4AF37)
                            )
                        ) {
                            Text("Retry", color = Color.White)
                        }
                    } else if (!isLoggedIn && hasFetchedReviews) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Log in to leave a review.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFD4AF37),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        } else {
            // If not logged in, show a hint above the review list
            if (!isLoggedIn) {
                Text(
                    text = "Log in to leave your own review.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFD4AF37),
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // Place "my review" at the top if it exists (case-insensitive email comparison)
                val sortedReviews = remember(reviews, myReview) {
                    if (myReview != null) {
                        listOf(myReview) + reviews.filter {
                            !it.userEmail.equals(myReview.userEmail, ignoreCase = true)
                        }
                    } else {
                        reviews
                    }
                }

                sortedReviews.forEach { review ->
                    val reviewKey = "${wineId}:${review.userEmail.lowercase()}"
                    key(reviewKey) {
                        val isMine = userEmail != null &&
                            review.userEmail.equals(userEmail, ignoreCase = true)
                        ReviewCard(
                            review = review,
                            isMyReview = isMine,
                            isDeleting = isMine && isDeletingReview,
                            displayNameOverride =
                                if (isMine && !userName.isNullOrBlank()) userName else null,
                            isExpandedOverride = expandedReviewKeys?.contains(reviewKey),
                            onToggleExpand = if (onToggleReviewExpanded != null) {
                                { onToggleReviewExpanded(reviewKey) }
                            } else null,
                            onEditReview =
                                if (isMine) { { onEditReviewClick() } } else null,
                            onDeleteReview =
                                if (isMine && !isDeletingReview) {
                                    {
                                        if (onRequestDeleteConfirm != null) {
                                            onRequestDeleteConfirm()
                                        } else {
                                            showDeleteConfirm = true
                                        }
                                    }
                                } else null,
                            onFlagReview =
                                if (!isMine && isLoggedIn) {
                                    {
                                        if (onRequestFlagReview != null) {
                                            onRequestFlagReview(review.userEmail)
                                        } else {
                                            flagTargetEmail = review.userEmail
                                        }
                                    }
                                } else null
                        )
                    }
                }
            }
        }
    }

    // Fallback Delete confirmation dialog (when not hoisted by caller)
    if (onRequestDeleteConfirm == null && showDeleteConfirm) {
        DeleteReviewConfirmDialog(
            onDismiss = { showDeleteConfirm = false },
            onConfirm = {
                showDeleteConfirm = false
                onDeleteReview(wineId)
            },
        )
    }

    // Fallback Flag dialog (when not hoisted by caller)
    val emailToFlag = flagTargetEmail
    if (onRequestFlagReview == null && emailToFlag != null) {
        FlagReviewDialog(
            isFlagging = isFlaggingReview,
            flagSuccess = flagSuccess,
            flagError = flagError,
            onDismiss = {
                flagTargetEmail = null
                onClearFlagFeedback()
            },
            onSubmit = { reason ->
                onFlagReview(emailToFlag, reason)
            }
        )
    }
}

@Composable
fun DeleteReviewConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete",
                    tint = Color.Red.copy(alpha = 0.7f),
                    modifier = Modifier.size(36.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Delete your review?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "This action cannot be undone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onConfirm,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Red
                        )
                    ) {
                        Text("Delete", color = Color.White)
                    }
                }
            }
        }
    }
}

// ─── Write Review Dialog ──────────────────────────────────────────────────

@Composable
fun WriteReviewDialog(
    wineName: String,
    initialRating: Int = 0,
    initialReviewText: String = "",
    isEditing: Boolean = false,
    isSubmitting: Boolean,
    errorMsg: String?,
    onDismiss: () -> Unit,
    onSubmit: (rating: Int, text: String) -> Unit,
    ratingOverride: Int? = null,
    onRatingChange: ((Int) -> Unit)? = null,
    onReviewTextChange: ((String) -> Unit)? = null,
) {
    var localRating by rememberSaveable { mutableStateOf(initialRating) }
    val rating = ratingOverride ?: localRating
    val reviewTextState = rememberTextFieldState(initialText = initialReviewText)
    val latestOnTextChange by rememberUpdatedState(onReviewTextChange)

    LaunchedEffect(reviewTextState) {
        snapshotFlow { reviewTextState.text.toString() }
            .distinctUntilChanged()
            .collect { text ->
                latestOnTextChange?.invoke(text)
            }
    }
    
    Dialog(onDismissRequest = { if (!isSubmitting) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (isEditing) "Edit Review" else "Review $wineName",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                
                Spacer(modifier = Modifier.height(24.dp))
                
                Text(
                    text = "Tap a star to rate",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                Spacer(modifier = Modifier.height(8.dp))
                StarRatingBar(
                    rating = rating,
                    onRatingChange = { next ->
                        if (onRatingChange != null) {
                            onRatingChange(next)
                        } else {
                            localRating = next
                        }
                    },
                    starSize = 40
                )
                
                Spacer(modifier = Modifier.height(24.dp))
                
                OutlinedTextField(
                    state = reviewTextState,
                    label = { Text("What did you think? (Optional)") },
                    inputTransformation = InputTransformation.maxLengthTrim(500),
                    lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4),
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        cursorColor = Color(0xFFD4AF37),
                        focusedBorderColor = Color(0xFFD4AF37),
                        focusedLabelColor = Color(0xFFD4AF37)
                    )
                )
                
                if (errorMsg != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorMsg,
                        color = Color.Red,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                
                Spacer(modifier = Modifier.height(24.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isSubmitting
                    ) {
                        Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onSubmit(rating, reviewTextState.text.toString()) },
                        enabled = !isSubmitting && rating > 0,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFD4AF37)
                        )
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = Color.White
                            )
                        } else {
                            Text(
                                if (isEditing) "Update" else "Submit",
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

// ─── Flag Review Dialog ───────────────────────────────────────────────────

@Composable
fun FlagReviewDialog(
    isFlagging: Boolean,
    flagSuccess: Boolean,
    flagError: String?,
    onDismiss: () -> Unit,
    onSubmit: (reason: String?) -> Unit,
    initialReason: String = "",
    onReasonChange: ((String) -> Unit)? = null,
) {
    val reasonState = rememberTextFieldState(initialText = initialReason)
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestOnReasonChange by rememberUpdatedState(onReasonChange)
    val latestFlagSuccess by rememberUpdatedState(flagSuccess)
    var successDismissed by remember { mutableStateOf(false) }

    LaunchedEffect(reasonState) {
        snapshotFlow { reasonState.text.toString() }
            .distinctUntilChanged()
            .collect { text ->
                latestOnReasonChange?.invoke(text)
            }
    }

    // If the user switches tabs during the 1.5s success banner before the timer fires,
    // still invoke onDismiss so the dialog never pops back up upon returning to Wines.
    DisposableEffect(Unit) {
        onDispose {
            if (latestFlagSuccess && !successDismissed) {
                successDismissed = true
                latestOnDismiss()
            }
        }
    }

    // Auto-dismiss after a short delay on success
    LaunchedEffect(flagSuccess) {
        if (flagSuccess) {
            kotlinx.coroutines.delay(1500)
            if (!successDismissed) {
                successDismissed = true
                latestOnDismiss()
            }
        }
    }

    Dialog(onDismissRequest = { if (!isFlagging) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (flagSuccess) {
                    // Success state
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Success",
                        tint = Color(0xFF4CAF50),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Report submitted",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Thank you. Our team will review this.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                } else {
                    // Input state
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Flag",
                        tint = Color(0xFFCC7A00),
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Report this review",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Please tell us why this review is inappropriate.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedTextField(
                        state = reasonState,
                        label = { Text("Reason (optional)") },
                        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 3),
                        modifier = Modifier.fillMaxWidth().height(100.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            cursorColor = Color(0xFFD4AF37),
                            focusedBorderColor = Color(0xFFD4AF37),
                            focusedLabelColor = Color(0xFFD4AF37)
                        )
                    )

                    if (flagError != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = flagError,
                            color = Color.Red,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            enabled = !isFlagging
                        ) {
                            Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { onSubmit(reasonState.text.toString().trim().ifEmpty { null }) },
                            enabled = !isFlagging,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFCC7A00)
                            )
                        ) {
                            if (isFlagging) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = Color.White
                                )
                            } else {
                                Text("Submit Report", color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}
