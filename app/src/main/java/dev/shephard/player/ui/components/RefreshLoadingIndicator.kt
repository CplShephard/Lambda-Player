// SPDX-License-Identifier: GPL-3.0-only
package dev.shephard.player.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.shephard.player.ui.i18n.LocalStrings

/**
 * Reuses each engine's library refresh animation for first-load and lyrics-search feedback.
 * Miuix exposes its indicator through PullToRefresh; Material 3 provides the matching
 * expressive loading indicator from its pull-to-refresh components.
 */
@OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)
@Composable
fun RefreshLoadingIndicator(
    useMiuix: Boolean,
    modifier: Modifier = Modifier,
) {
    if (useMiuix) {
        val strings = LocalStrings.current
        val state = top.yukonga.miuix.kmp.basic.rememberPullToRefreshState()
        top.yukonga.miuix.kmp.basic.PullToRefresh(
            isRefreshing = true,
            onRefresh = {},
            modifier = modifier,
            pullToRefreshState = state,
            refreshTexts = listOf(
                strings.pullToRefresh,
                strings.releaseToRefresh,
                strings.refreshing,
                strings.refreshComplete,
            ),
        ) {
            Box(Modifier.fillMaxSize())
        }
    } else {
        val state = rememberPullToRefreshState()
        Box(modifier, contentAlignment = Alignment.Center) {
            PullToRefreshDefaults.LoadingIndicator(
                state = state,
                isRefreshing = true,
            )
        }
    }
}
