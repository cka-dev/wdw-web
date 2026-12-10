package net.winedownwednesday.web.composables

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun WDWSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    searchText: String,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val state = rememberTextFieldState(initialText = query)
    SyncExternalTextFieldState(
        state = state,
        externalValue = query,
        onValueChange = onQueryChange,
    )

    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        state = state,
        modifier = modifier
            .padding(16.dp)
            .fillMaxWidth()
            .then(
                if (focusRequester != null) Modifier.focusRequester(focusRequester)
                else Modifier
            )
            .onPreviewKeyEvent { event ->
                if (event.key == Key.Escape) {
                    if (event.type == KeyEventType.KeyDown) {
                        if (state.text.isNotEmpty()) {
                            state.clearText()
                        } else {
                            focusManager.clearFocus()
                        }
                    }
                    true
                } else {
                    false
                }
            },
        placeholder = {
            Text(
                text = searchText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        colors = wdwOutlinedTextFieldColors(),
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Search Icon"
            )
        },
        trailingIcon = if (state.text.isNotEmpty()) {
            {
                IconButton(onClick = { state.clearText() }) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear search"
                    )
                }
            }
        } else {
            null
        },
        lineLimits = TextFieldLineLimits.SingleLine,
        shape = RoundedCornerShape(24.dp),
    )
}