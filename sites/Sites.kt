package org.mozilla.fenix.sites

import android.content.Context
import android.graphics.Bitmap
import java.net.IDN
import java.net.URI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import mozilla.components.browser.icons.Icon
import mozilla.components.browser.icons.IconRequest
import mozilla.components.feature.top.sites.PinnedSiteStorage
import mozilla.components.feature.top.sites.TopSite
import org.mozilla.fenix.ext.components

/** A typed address is never interpreted as a search or an Android deep link. */
internal fun siteUrl(input: String): String? = runCatching {
    val raw = input.trim()
    require(raw.length in 1..8192 && raw.none { it.isWhitespace() || it.isISOControl() || it == '\\' })
    val address = if ("://" in raw) raw else "https://$raw"
    val parsed = URI(address)
    require(parsed.scheme.lowercase() in listOf("https", "http"))
    val authority = requireNotNull(parsed.rawAuthority)
    require('@' !in authority && '%' !in authority && !authority.endsWith(':'))
    val asciiAuthority = if (authority.startsWith("[")) authority
        else IDN.toASCII(authority.substringBefore(':'), IDN.USE_STD3_ASCII_RULES) + authority.removePrefix(authority.substringBefore(':'))
    val uri = URI(parsed.scheme.lowercase() + "://" + asciiAuthority + address.substringAfter("://").removePrefix(authority))
    val host = requireNotNull(uri.host)
    require(host.contains('.') || host.startsWith("[") || host.equals("localhost", true) || "://" in raw)
    require(uri.port == -1 || uri.port in 1..65535)
    uri.toASCIIString()
}.getOrNull()

internal fun siteHost(url: String): String = URI(url).host.removePrefix("www.")

internal suspend fun PinnedSiteStorage.userPins(): List<TopSite.Pinned> =
    getPinnedSites().filterIsInstance<TopSite.Pinned>().filter { siteUrl(it.url) != null }
        .distinctBy { it.url }.sortedBy { it.id }

internal fun realIcon(icon: Icon): Bitmap? =
    icon.bitmap.takeUnless { icon.source == Icon.Source.GENERATOR || it.isRecycled }

/** Prefer the resources Gecko discovered, then try the site's conventional icon locations. */
internal suspend fun Context.siteIcon(url: String, tryRoot: Boolean = true): Bitmap? =
    withContext(Dispatchers.IO) {
        try {
            val icons = components.core.icons
            val request = IconRequest(url, size = IconRequest.Size.LAUNCHER)
            val known = withTimeoutOrNull(4000) { realIcon(icons.loadIcon(request).await()) }
            if (known != null || !tryRoot) return@withContext known
            val origin = URI(url).resolve("/").toASCIIString()
            val resources = listOf(
                IconRequest.Resource(origin + "apple-touch-icon.png", IconRequest.Resource.Type.APPLE_TOUCH_ICON),
                IconRequest.Resource(origin + "favicon.ico", IconRequest.Resource.Type.FAVICON),
            )
            withTimeoutOrNull(5500) { realIcon(icons.loadIcon(request.copy(resources = resources)).await()) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
