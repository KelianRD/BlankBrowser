package org.mozilla.fenix.sites

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Base64
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.core.graphics.scale
import androidx.lifecycle.lifecycleScope
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.*
import mozilla.components.concept.engine.EngineSession
import mozilla.components.feature.tabs.TabsUseCases
import mozilla.components.feature.top.sites.TopSite
import org.mozilla.fenix.HomeActivity
import org.mozilla.fenix.R
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.theme.FirefoxTheme

internal data class WidgetSite(val url: String, val image: Bitmap?)

/** The launcher receives an immutable action for an ID, never a user-editable URL intent. */
internal class WidgetSites(private val context: Context) {
    private val data = context.getSharedPreferences("blank-site-widgets", Context.MODE_PRIVATE)

    fun read(id: Int): WidgetSite? {
        val url = data.getString("url-$id", null)?.let(::siteUrl) ?: return null
        val image = data.getString("icon-$id", null)?.let {
            runCatching {
                val bytes = Base64.decode(it, Base64.NO_WRAP)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
        }
        return WidgetSite(url, image)
    }

    fun save(id: Int, url: String, image: Bitmap?): Boolean {
        if (id <= 0 || siteUrl(url) == null) return false
        val encoded = image?.let {
            val scale = 144f / maxOf(it.width, it.height)
            val small = it.scale((it.width * scale).toInt().coerceAtLeast(1), (it.height * scale).toInt().coerceAtLeast(1))
            val bytes = ByteArrayOutputStream()
            small.compress(Bitmap.CompressFormat.PNG, 100, bytes)
            Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)
        }
        return data.edit().putString("url-$id", url).putString("icon-$id", encoded).commit()
    }

    fun remove(id: Int) = data.edit { remove("url-$id"); remove("icon-$id") }

    fun render(id: Int) {
        val site = read(id) ?: return
        val views = siteViews(context, id, site)
        AppWidgetManager.getInstance(context).updateAppWidget(id, views)
    }
}

internal fun siteViews(context: Context, id: Int, site: WidgetSite): RemoteViews {
    val tap = Intent(context, SiteWidgetOpen::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
    val action = PendingIntent.getActivity(context, id, tap, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    return RemoteViews(context.packageName, R.layout.blank_site_widget).apply {
        if (site.image == null) setImageViewResource(R.id.blank_site_icon, R.mipmap.ic_launcher)
        else setImageViewBitmap(R.id.blank_site_icon, site.image)
        setContentDescription(R.id.blank_site_icon, "Open ${siteHost(site.url)} in a new tab")
        setOnClickPendingIntent(R.id.blank_site_icon, action)
    }
}

class SiteWidget : AppWidgetProvider() {
    private fun update(context: Context, work: (WidgetSites) -> Unit) {
        val result = goAsync()
        val app = context.applicationContext
        app.components.applicationScope.launch(Dispatchers.IO) {
            try { work(WidgetSites(app)) } finally { result?.finish() }
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        update(context) { sites -> ids.forEach(sites::render) }

    override fun onDeleted(context: Context, ids: IntArray) =
        update(context) { sites -> ids.forEach(sites::remove) }
}

internal fun openSiteTab(tabs: TabsUseCases, url: String, private: Boolean): String =
    tabs.addTab(url = requireNotNull(siteUrl(url)), private = private, selectTab = true,
        flags = EngineSession.LoadUrlFlags.external())

class SiteWidgetOpen : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val app = applicationContext
        lifecycleScope.launch {
            val site = withContext(Dispatchers.IO) { WidgetSites(app).read(id) }
            if (site != null) {
                val private = components.settings.openLinksInAPrivateTab
                openSiteTab(components.useCases.tabsUseCases, site.url, private)
                startActivity(Intent(this@SiteWidgetOpen, HomeActivity::class.java)
                    .setAction(Intent.ACTION_VIEW)
                    .putExtra(HomeActivity.PRIVATE_BROWSING_MODE, private)
                    .putExtra(HomeActivity.OPEN_TO_BROWSER, true))
                // A first visit may discover a custom favicon that was unavailable at setup.
                if (site.image == null && !private) app.components.applicationScope.launch(Dispatchers.IO) {
                    delay(5000)
                    val icon = app.siteIcon(site.url, tryRoot = false)
                    val store = WidgetSites(app)
                    if (icon != null && store.read(id)?.url == site.url && store.save(id, site.url, icon)) {
                        store.render(id)
                    }
                }
            }
            finish()
        }
    }
}

class SiteWidgetConfig : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val manager = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, SiteWidget::class.java)
        if (id <= 0 || manager.getAppWidgetInfo(id)?.provider != provider) {
            finish()
            return
        }
        setContent {
            FirefoxTheme {
                Surface(Modifier.fillMaxSize()) {
                    SettingsContent(id, manager, provider)
                }
            }
        }
    }

    @Composable
    private fun SettingsContent(id: Int, manager: AppWidgetManager, provider: ComponentName) {
        val app = applicationContext
        var address by rememberSaveable { mutableStateOf<String?>(null) }
        var pins by remember { mutableStateOf(emptyList<TopSite.Pinned>()) }
        var busy by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        LaunchedEffect(id) {
            if (address == null) address = withContext(Dispatchers.IO) { WidgetSites(app).read(id)?.url.orEmpty() }
            pins = runCatching { components.core.pinnedSiteStorage.userPins() }.getOrDefault(emptyList())
        }
        val url = siteUrl(address.orEmpty())
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Website widget", style = MaterialTheme.typography.headlineMedium)
            Text("Tap the icon on your Android home screen to open this website in a new Blank tab.")
            AddressField(address.orEmpty(), { address = it; error = false }, !busy && address != null)
            if (error) Text("Could not save this widget. Try adding it again.", color = MaterialTheme.colorScheme.error)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(enabled = !busy && url != null, onClick = {
                    val target = url ?: return@Button
                    busy = true
                    scope.launch {
                        try {
                            val image = withTimeoutOrNull(6000) { app.siteIcon(target) }
                            if (manager.getAppWidgetInfo(id)?.provider != provider) {
                                finish()
                                return@launch
                            }
                            val saved = withContext(Dispatchers.IO) {
                                val store = WidgetSites(app)
                                store.save(id, target, image).also { if (it) store.render(id) }
                            }
                            if (saved) {
                                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                                finish()
                            } else error = true
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            error = true
                        } finally { busy = false }
                    }
                }) { Text(if (busy) "Loading icon…" else "Save widget") }
                TextButton(onClick = { finish() }) { Text("Cancel") }
            }
            if (pins.isNotEmpty()) {
                HorizontalDivider()
                Text("Choose a pinned site", style = MaterialTheme.typography.titleMedium)
                pins.forEach { pin ->
                    Row(Modifier.fillMaxWidth().clickable(enabled = !busy) { address = pin.url; error = false }
                        .heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                        SiteMark(pin.url, Modifier.size(32.dp))
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(pin.title.orEmpty().ifBlank { siteHost(pin.url) }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(siteHost(pin.url), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
