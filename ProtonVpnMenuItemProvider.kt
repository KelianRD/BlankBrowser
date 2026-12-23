package org.mozilla.fenix.components.menu

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import mozilla.components.compose.base.text.Text
import mozilla.components.compose.menu.data.MenuItem
import mozilla.components.compose.menu.data.MenuItemTitle
import mozilla.components.compose.menu.data.StandardMenuItem
import mozilla.components.compose.menu.store.MenuEvent
import mozilla.components.compose.menu.ui.MenuItemIconRes
import mozilla.components.ui.icons.R as iconsR

internal const val PROTON_PACKAGE = "ch.protonvpn.android"

/** Launch only the installed Android client. No URL, search query or tab data is sent. */
internal fun launchProtonVpn(context: Context): Boolean {
    return try {
        val intent = context.packageManager.getLaunchIntentForPackage(PROTON_PACKAGE) ?: return false
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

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
        if (!launchProtonVpn(context)) {
            Toast.makeText(context, "Install or enable the Proton VPN app to open it.", Toast.LENGTH_LONG).show()
        }
    }
}
