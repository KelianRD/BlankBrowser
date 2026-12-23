package org.mozilla.fenix.tabgroups

import android.content.Context
import android.view.WindowManager
import androidx.activity.ComponentDialog
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.browser.state.state.TabSessionState
import mozilla.components.compose.base.text.Text as MenuText
import mozilla.components.compose.menu.data.MenuItem
import mozilla.components.compose.menu.data.MenuItemTitle
import mozilla.components.compose.menu.data.StandardMenuItem
import mozilla.components.compose.menu.store.MenuEvent
import mozilla.components.compose.menu.ui.MenuItemIconRes
import mozilla.components.lib.state.ext.observeAsComposableState
import mozilla.components.ui.icons.R as iconsR
import org.mozilla.fenix.components.appstate.AppAction
import org.mozilla.fenix.components.menu.MenuHost
import org.mozilla.fenix.components.menu.MenuItemProvider
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.tabgroups.strip.TabGroupsStripContent
import org.mozilla.fenix.theme.FirefoxTheme

internal class PrivateGroupMenu(private val context: Context) : MenuItemProvider {
    private object Manage : MenuEvent
    override val itemsFlow = MutableStateFlow<List<MenuItem>>(listOf(StandardMenuItem(
        title = MenuItemTitle(MenuText.String("Private tab groups")),
        icon = MenuItemIconRes(iconsR.drawable.mozac_ic_tab_group_24),
        onClickEvent = Manage,
    )))
    override fun handles(event: MenuEvent) = event == Manage
    override fun onEvent(event: MenuEvent, menu: MenuHost) {
        if (!handles(event)) return
        menu.dismiss()
        showPrivateGroups(context)
    }
}

private fun Context.currentPrivateTab(): TabSessionState? =
    components.core.store.state.selectedTab?.takeIf { it.content.private && components.appStore.state.mode.isPrivate }

private fun showPrivateGroups(context: Context) {
    val tab = context.currentPrivateTab() ?: return
    val store = context.components.core.store
    val dialog = ComponentDialog(context, android.R.style.Theme_Material_Dialog_NoActionBar)
    dialog.window?.apply {
        addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setBackgroundDrawableResource(android.R.color.transparent)
    }
    val owner = context as? LifecycleOwner
    val observer = object : DefaultLifecycleObserver {
        override fun onStop(owner: LifecycleOwner) { dialog.dismiss() }
    }
    owner?.lifecycle?.addObserver(observer)
    dialog.setOnDismissListener { owner?.lifecycle?.removeObserver(observer) }
    dialog.setContentView(ComposeView(context).apply {
        setContent {
            val active by store.observeAsComposableState { it.selectedTab?.takeIf { t -> t.content.private }?.id }
            val privateMode by context.components.appStore.observeAsComposableState { it.mode.isPrivate }
            val groups by privateGroups.groups.collectAsState()
            if (active != tab.id || !privateMode) {
                LaunchedEffect(Unit) { dialog.dismiss() }
            } else {
                FirefoxTheme {
                    PrivateGroupEditor(tab.id, groups, onDone = { dialog.dismiss() }) { command ->
                        if (context.currentPrivateTab()?.id == tab.id) {
                            command(privateGroups, tab) { group ->
                                store.state.tabs.filter { it.content.private && it.id in group.ids }
                                    .maxByOrNull { it.lastAccess }?.let {
                                        context.components.useCases.tabsUseCases.selectTab(it.id)
                                    }
                            }
                        }
                        dialog.dismiss()
                    }
                }
            }
        }
    })
    dialog.show()
    dialog.window?.setLayout((context.resources.displayMetrics.widthPixels * 0.92f).toInt(),
        WindowManager.LayoutParams.WRAP_CONTENT)
}

internal typealias GroupCommand = (PrivateGroups, TabSessionState, (PrivateGroup) -> Unit) -> Unit

@Composable
internal fun PrivateGroupEditor(
    tabId: String,
    groups: List<PrivateGroup>,
    onDone: () -> Unit,
    run: (GroupCommand) -> Unit,
) {
    val current = groups.find { tabId in it.ids }
    var name by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Private tab groups", style = MaterialTheme.typography.headlineSmall)
            Text("Groups disappear when you close their last private tab.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (current != null) {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(current.name, style = MaterialTheme.typography.titleMedium)
                        Text("Current group · " + current.ids.size, style = MaterialTheme.typography.bodySmall)
                        Row {
                            TextButton(onClick = { renaming = true; name = current.name }) { Text("Rename") }
                            TextButton(onClick = { run { model, tab, _ -> model.remove(setOf(tab.id)) } }) {
                                Text("Remove tab")
                            }
                        }
                        if (current.ids.size > 1) TextButton(onClick = {
                            run { model, _, _ -> model.ungroup(current.id) }
                        }) { Text("Ungroup all tabs") }
                    }
                }
            }
            OutlinedTextField(value = name, onValueChange = { name = it.take(40) }, singleLine = true,
                label = { Text(if (renaming) "Group name" else "New group name") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                run { model, tab, _ ->
                    if (renaming && current != null) model.rename(current.id, name)
                    else model.assign(tab, name = name)
                }
            }, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                Text(if (renaming) "Save name" else "Create group")
            }
            if (renaming) TextButton(onClick = { renaming = false; name = "" }) { Text("Cancel rename") }
            groups.filterNot { it == current }.forEach { group ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(group.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(if (group.ids.size == 1) "1 tab" else "${group.ids.size} tabs",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { run { _, _, open -> open(group) } }) { Text("Open") }
                    TextButton(onClick = { run { model, tab, _ -> model.assign(tab, group.id) } }) {
                        Text(if (current == null) "Add" else "Move")
                    }
                }
            }
            TextButton(onClick = onDone, modifier = Modifier.align(Alignment.End)) { Text("Done") }
        }
    }
}

@Composable
internal fun PrivateStrip(
    context: Context,
    listState: LazyListState,
    modifier: Modifier,
    containerColor: androidx.compose.ui.graphics.Color,
) {
    val components = context.components
    val groups by privateGroups.groups.collectAsState()
    // Rebuild the selector when membership changes without a tab selection event.
    val strip = key(groups) {
        components.core.store.observeAsComposableState { it.privateStrip(groups) }.value
    } ?: return
    fun stillActive(): Boolean {
        if (context.currentPrivateTab()?.id != strip.focusedTabId) return false
        return components.core.store.state.privateStrip(privateGroups.groups.value)?.groupId == strip.groupId
    }
    Surface(modifier = modifier.fillMaxWidth().height(
        androidx.compose.ui.res.dimensionResource(org.mozilla.fenix.R.dimen.tab_groups_strip_height)),
        color = containerColor) {
        TabGroupsStripContent(
            state = strip, listState = listState,
            onTabClick = { id ->
                if (stillActive() && components.core.store.state.privateStrip(privateGroups.groups.value)
                        ?.tabs?.any { it.id == id } == true) {
                    components.useCases.tabsUseCases.selectTab(id)
                }
            },
            onAddTabClick = {
                if (stillActive()) privateGroups.addPrivateHome(strip.groupId, components.useCases.fenixBrowserUseCases)
            },
            onCloseTab = { id ->
                if (id == strip.focusedTabId && stillActive()) {
                    val tabs = components.core.store.state.tabs.filter { it.content.private }
                    val neighbor = tabs.filter { it.id != id && strip.tabs.any { member -> member.id == it.id } }
                        .maxByOrNull { it.lastAccess }
                    if (neighbor != null) components.useCases.tabsUseCases.selectTab(neighbor.id)
                    if (tabs.size == 1) components.useCases.fenixBrowserUseCases.addNewHomepageTab(private = true)
                    components.useCases.tabsUseCases.removeTab(id)
                    components.appStore.dispatch(AppAction.CurrentTabClosed(true))
                }
            },
            onExpandGroupClick = { if (stillActive()) showPrivateGroups(context) },
        )
    }
}

@Composable
internal fun PrivateGroupFilters(groups: List<PrivateGroup>, selected: String?, select: (String?) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = selected == null, onClick = { select(null) }, label = { Text("All private tabs") })
        groups.forEach { group ->
            FilterChip(selected = selected == group.id, onClick = { select(group.id) },
                label = { Text(group.name + " · " + group.ids.size) })
        }
    }
}
