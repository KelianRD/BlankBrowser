package org.mozilla.fenix.home.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mozilla.components.browser.state.state.selectedOrDefaultSearchEngine
import mozilla.components.lib.state.ext.observeAsComposableState
import mozilla.components.ui.icons.R as iconsR
import org.mozilla.fenix.R
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.sites.PinnedSites

internal fun recentTerms(terms: List<Pair<Long, String?>>): List<String> =
    terms.sortedByDescending { it.first }.asSequence()
        .mapNotNull { it.second?.trim()?.takeIf(String::isNotEmpty) }
        .distinctBy { it.lowercase() }.take(4).toList()

@Composable
internal fun BlankHome(
    searching: Boolean,
    onVisibility: (Boolean) -> Unit,
    onSearch: () -> Unit,
    onRepeat: (String) -> Unit,
    onPrivate: () -> Unit,
    onHistory: () -> Unit,
    onSite: (String) -> Unit,
) {
    val components = LocalContext.current.components
    val settings = components.settings
    val engine by components.core.store.observeAsComposableState { it.search.selectedOrDefaultSearchEngine }
    val allowHistory = settings.shouldShowHistorySuggestions && settings.shouldShowRecentSearchSuggestions
    val terms by produceState(emptyList<String>(), allowHistory, searching) {
        value = emptyList()
        if (allowHistory && !searching) {
            value = withContext(Dispatchers.IO) {
                val since = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
                val history = components.core.historyStorage.getHistoryMetadataSince(since)
                recentTerms(history.map { it.createdAt to it.key.searchTerm })
            }
        }
    }
    LaunchedEffect(searching) { onVisibility(!searching) }
    if (searching) return
    BlankHomeContent(engine?.name, terms, onSearch, onRepeat, onPrivate, onHistory) { PinnedSites(onSite) }
}

@Composable
internal fun BlankHomeContent(
    engineName: String?,
    terms: List<String>,
    onSearch: () -> Unit,
    onRepeat: (String) -> Unit,
    onPrivate: () -> Unit,
    onHistory: () -> Unit,
    pinned: @Composable () -> Unit = {},
) {
    val openPrivate by rememberUpdatedState(onPrivate)
    val openHistory by rememberUpdatedState(onHistory)
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().background(colors.surface).testTag("blank_home")
            .pointerInput(Unit) {
                val threshold = 72.dp.toPx()
                var distance = 0f
                detectHorizontalDragGestures(
                    onDragStart = { distance = 0f },
                    onDragCancel = { distance = 0f },
                    onDragEnd = {
                        when {
                            distance >= threshold -> openPrivate()
                            distance <= -threshold -> openHistory()
                        }
                    },
                    onHorizontalDrag = { _, amount -> distance += amount },
                )
            }
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(56.dp))
        Icon(painterResource(R.drawable.blank_mark), "Blank Browser", Modifier.size(74.dp), tint = colors.onSurface)
        Spacer(Modifier.height(32.dp))
        Column(Modifier.widthIn(max = 540.dp).fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().clip(CircleShape).background(colors.surfaceContainerHigh)
                    .clickable(onClick = onSearch).heightIn(min = 56.dp).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(iconsR.drawable.mozac_ic_search_24), null, tint = colors.onSurfaceVariant)
                Spacer(Modifier.width(14.dp))
                Text("Search ${engineName ?: "Google"} or type a URL",
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(18.dp))
            pinned()
            if (terms.isNotEmpty()) Spacer(Modifier.height(14.dp))
            if (terms.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(4) { index ->
                    val term = terms.getOrNull(index)
                    if (term == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        Column(
                            modifier = Modifier.weight(1f).aspectRatio(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.surfaceContainerHigh)
                                .clickable(enabled = engineName != null) { onRepeat(term) }
                                .padding(horizontal = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(painterResource(iconsR.drawable.mozac_ic_history_24), null,
                                Modifier.size(21.dp), tint = colors.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            Text(term, style = MaterialTheme.typography.labelMedium, color = colors.onSurface,
                                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(80.dp))
    }
}

/** On the private home screen only a deliberate leftward swipe exits private mode. */
@Composable
internal fun Modifier.privateHomeSwipe(enabled: Boolean, onNormal: () -> Unit): Modifier {
    if (!enabled) return this
    val exit by rememberUpdatedState(onNormal)
    return pointerInput(Unit) {
        var distance = 0f
        val threshold = 72.dp.toPx()
        detectHorizontalDragGestures(
            onDragStart = { distance = 0f },
            onDragCancel = { distance = 0f },
            onDragEnd = { if (distance <= -threshold) exit() },
            onHorizontalDrag = { _, amount -> distance += amount },
        )
    }
}
