// SPDX-License-Identifier: GPL-3.0-only
package dev.shephard.player.ui.components.m3

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector

/** A compact Material 3 SearchBar input used for inline query fields. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun M3SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: () -> Unit = {},
    leadingIcon: ImageVector = Icons.Filled.Search,
    leadingIconOnClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    SearchBar(
        inputField = {
            SearchBarDefaults.InputField(
                query = query,
                onQueryChange = onQueryChange,
                onSearch = { onSearch() },
                expanded = false,
                onExpandedChange = {},
                placeholder = { Text(placeholder) },
                leadingIcon = {
                    if (leadingIconOnClick == null) {
                        Icon(leadingIcon, contentDescription = null)
                    } else {
                        IconButton(onClick = leadingIconOnClick) {
                            Icon(leadingIcon, contentDescription = placeholder)
                        }
                    }
                },
                trailingIcon = trailingContent,
            )
        },
        expanded = false,
        onExpandedChange = {},
        modifier = modifier,
    ) {}
}
