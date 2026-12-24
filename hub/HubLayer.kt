package org.mozilla.fenix.hub

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.concept.engine.EngineSession
import mozilla.components.lib.state.ext.observeAsComposableState
import mozilla.components.ui.icons.R as icons
import org.mozilla.fenix.R
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.theme.FirefoxTheme

internal val Tool.icon get() = when(this) {
    Tool.Chat -> icons.drawable.mozac_ic_sparkle_24
    Tool.Summary -> icons.drawable.mozac_ic_reader_summarize_20
    Tool.Agent -> icons.drawable.mozac_ic_cursor_arrow_24
    Tool.Translate -> icons.drawable.mozac_ic_translate_24
}

internal fun attachHub(view: View, heights: () -> Pair<Int, Int>) {
    val root = view as? FrameLayout ?: return
    val overlay = ComposeView(root.context)
    overlay.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
    overlay.setContent {
        FirefoxTheme {
            val configuration = LocalConfiguration.current
            val bounds = remember(configuration.screenHeightDp, configuration.screenWidthDp) { heights() }
            HubLayer(bounds.first,bounds.second)
        }
    }
    root.addView(overlay, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
}

internal data class Live(
    val id: String, val url: String, val private: Boolean, val pdf: Boolean, val full: Boolean,
    val engine: EngineSession?, val language: String, val translated: Boolean, val processing: Boolean,
    val error: Boolean, val loading: Boolean,
)
@Composable
internal fun HubLayer(top: Int, bottom: Int) {
    val ctx = LocalContext.current
    val c = ctx.components
    val revision = Hub.revision
    if (!ctx.hubPrefs.getBoolean("enabled",true)) return
    val mode by c.appStore.observeAsComposableState { it.mode.isPrivate to it.searchState.isSearchActive }
    val screen by c.core.store.observeAsComposableState { state ->
        state.selectedTab?.let {
            val t = it.translationsState
            Live(it.id,it.content.url,it.content.private,it.content.isPdf,it.content.fullScreen,
                it.engineState.engineSession,t.translationEngineState?.detectedLanguages?.documentLangTag.orEmpty().substringBefore('-'),
                t.isTranslated,t.isTranslateProcessing || t.isRestoreProcessing,t.translationError != null,it.content.loading)
        }
    }
    val live = screen ?: return
    if (live.private != mode.first) return
    val tab = c.core.store.state.selectedTab?.takeIf { it.id == live.id } ?: return
    key(live.id, revision) {
        val s = remember { Hub.session(ctx,tab) }
        LaunchedEffect(revision) {
            if (s.panel != null && !s.prefs.getBoolean("feature-${s.panel}",true)) {
                s.stopPlan(); s.panel = null; s.minimized = false; s.settings = false
            }
        }
        val ext by HubBridge.extension.collectAsState()
        LaunchedEffect(live.engine,ext) { HubBridge.bind(live.engine) }
        LaunchedEffect(live.url,live.language,live.loading) {
            s.pageChanged(live.url)
            if (!live.loading && !live.translated && !live.processing) s.autoTranslate(live.language)
        }
        if (!live.full && !mode.second && !s.hidden) {
            if (s.panel != null && !s.minimized) HubPanel(s, live)
            else {
                val d = LocalDensity.current
                Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding()
                    .padding(top = with(d) { top.coerceAtLeast(0).toDp() },
                        bottom = with(d) { bottom.coerceAtLeast(0).toDp() }).padding(10.dp)) {
                    Bubble(s)
                }
            }
        }
    }
}

internal fun snapPoint(pos: Offset, width: Float, height: Float): Offset {
    val x = pos.x.coerceIn(0f,width)
    val y = pos.y.coerceIn(0f,height)
    return when (minOf(x, width-x, y, height-y)) {
        x -> Offset(0f,y)
        width-x -> Offset(width,y)
        y -> Offset(x,0f)
        else -> Offset(x,height)
    }
}

@Composable
internal fun Bubble(s: TabHub) {
    val p = s.prefs
    var x by remember { mutableFloatStateOf(p.getFloat("x",1f)) }
    var y by remember { mutableFloatStateOf(p.getFloat("y",1f)) }
    var menu by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val size = 54.dp
    val d = LocalDensity.current
    BackHandler(enabled = menu) { menu = false }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth < size || maxHeight < size) return@BoxWithConstraints
        val w = with(d) { (maxWidth-size).toPx() }
        val h = with(d) { (maxHeight-size).toPx() }
        val target = Offset(w*x,h*y)
        val px by animateFloatAsState(target.x,if (dragging) snap() else spring(stiffness=550f),label="Hub x")
        val py by animateFloatAsState(target.y,if (dragging) snap() else spring(stiffness=550f),label="Hub y")
        fun save() {
            val point = snapPoint(Offset(w*x,h*y),w,h)
            x = point.x / w.coerceAtLeast(1f); y = point.y / h.coerceAtLeast(1f)
            dragging = false
            p.edit().putFloat("x",x).putFloat("y",y).apply()
        }
        fun tap() {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (s.minimized) s.minimized = false else menu = !menu
        }
        fun hide() {
            menu = false; s.hidden = true
            android.widget.Toast.makeText(s.app,"Hidden on this tab. Restore in Settings → AI Hub.",android.widget.Toast.LENGTH_LONG).show()
        }
        if (menu) Box(Modifier.fillMaxSize().clickable(onClickLabel="Dismiss AI menu") { menu=false })
        val anchorX = if (dragging) target.x else px.coerceIn(0f,w)
        val anchorY = if (dragging) target.y else py.coerceIn(0f,h)
        val up = anchorY >= h/2
        val available = with(d) { (if (up) anchorY else h-anchorY).toDp() } - 8.dp
        val compact = available < 115.dp
        val wide = minOf(maxWidth,312.dp)
        val tall = if (compact) maxHeight else minOf(available, 360.dp)
        val menuX = (with(d) { anchorX.toDp() } + size/2 - wide/2).coerceIn(0.dp,maxWidth-wide)
        val menuY = when {
            compact -> 0.dp
            up -> with(d) { anchorY.toDp() } - tall - 8.dp
            else -> with(d) { anchorY.toDp() } + size + 8.dp
        }
        Surface(
            modifier = Modifier.absoluteOffset { IntOffset(anchorX.roundToInt(),anchorY.roundToInt()) }
                .size(size).clip(CircleShape)
                .pointerInput(w,h) {
                    detectDragGestures(onDragStart = { menu=false; dragging=true },
                        onDragEnd = { save() }, onDragCancel = { save() }) { change, amount ->
                        change.consume()
                        x = (x + amount.x / w.coerceAtLeast(1f)).coerceIn(0f,1f)
                        y = (y + amount.y / h.coerceAtLeast(1f)).coerceIn(0f,1f)
                    }
                }
                .combinedClickable(role = Role.Button, onClickLabel = if (s.minimized) "Resume AI Hub" else "AI Hub",
                    onClick = { tap() }, onLongClickLabel = "Hide on this tab", onLongClick = { hide() })
                .testTag("hub_bubble"),
            shape = CircleShape, shadowElevation = 6.dp, color = MaterialTheme.colorScheme.inverseSurface,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(painterResource(if (menu) icons.drawable.mozac_ic_cross_24 else R.drawable.blank_mark),
                    if (menu) "Close AI Hub" else "Blank AI Hub", Modifier.size(36.dp),
                    tint = MaterialTheme.colorScheme.inverseOnSurface)
                if (s.busy) CircularProgressIndicator(Modifier.size(50.dp),strokeWidth=2.dp)
                else if (s.minimized) Box(Modifier.align(Alignment.TopEnd).padding(7.dp).size(9.dp)
                    .background(MaterialTheme.colorScheme.primary,CircleShape))
            }
        }
        Box(Modifier.absoluteOffset(menuX,menuY).width(wide).height(tall),
            contentAlignment = if (up) Alignment.BottomCenter else Alignment.TopCenter) {
            androidx.compose.animation.AnimatedVisibility(visible = menu,
                enter = fadeIn(tween(160)) + expandVertically(expandFrom = if (up) Alignment.Bottom else Alignment.Top),
                exit = fadeOut(tween(110)) + shrinkVertically(shrinkTowards = if (up) Alignment.Bottom else Alignment.Top)) {
                Surface(shape=RoundedCornerShape(24.dp),shadowElevation=8.dp,
                    color=MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(6.dp)) {
                        Tool.entries.forEachIndexed { index, tool ->
                            val progress = remember { Animatable(0f) }
                            LaunchedEffect(Unit) { progress.animateTo(1f,tween(160, (if(up) 3-index else index)*35)) }
                            val enabled = p.getBoolean("feature-$tool",true)
                            Row(Modifier.fillMaxWidth().graphicsLayer {
                                alpha=progress.value; translationY=(1-progress.value)*(if(up) 16 else -16)
                            }.clip(RoundedCornerShape(16.dp)).clickable(enabled=enabled,role=Role.Button) {
                                menu=false; s.open(tool)
                            }.heightIn(min=56.dp).padding(horizontal=14.dp,vertical=8.dp),
                                verticalAlignment=Alignment.CenterVertically) {
                                Icon(painterResource(tool.icon), null, Modifier.size(24.dp),
                                    tint=if(enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                                Spacer(Modifier.width(14.dp))
                                Text(tool.title,style=MaterialTheme.typography.titleSmall,
                                    color=if(enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
                            }
                        }
                    }
                }
            }
        }
    }
}
