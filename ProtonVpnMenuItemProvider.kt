package org.mozilla.fenix.components.menu

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import mozilla.components.compose.base.text.Text
import mozilla.components.compose.menu.data.MenuItem
import mozilla.components.compose.menu.data.MenuItemTitle
import mozilla.components.compose.menu.data.StandardMenuItem
import mozilla.components.compose.menu.store.MenuEvent
import mozilla.components.compose.menu.ui.MenuItemIconRes
import mozilla.components.ui.icons.R as iconsR

internal class ProtonVpnMenuItemProvider(
    private val context: Context,
    target: MenuTarget,
) : MenuItemProvider {
    private object OpenProtonVpn : MenuEvent
    private val interactive = target != MenuTarget.Preview && target != MenuTarget.CustomizeMenu

    override val itemsFlow: StateFlow<List<MenuItem>> = MutableStateFlow(
        listOf(StandardMenuItem(
            title = MenuItemTitle(Text.String("Proton VPN")),
            icon = MenuItemIconRes(iconsR.drawable.mozac_ic_shield_24),
            onClickEvent = if (interactive) OpenProtonVpn else null,
        ))
    )

    override fun handles(event: MenuEvent) = interactive && event === OpenProtonVpn

    override fun onEvent(event: MenuEvent, menu: MenuHost) {
        if (!handles(event)) return
        menu.dismiss()
        val intent = Intent(context, ProtonPanel::class.java)
        if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
