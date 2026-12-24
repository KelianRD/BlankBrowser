package org.mozilla.fenix.hub

import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.annotation.RequiresApi
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import mozilla.components.browser.state.state.TabSessionState
import mozilla.components.concept.engine.EngineSession
import mozilla.components.concept.engine.pageextraction.ContentParams
import mozilla.components.concept.engine.webextension.MessageHandler
import mozilla.components.concept.engine.webextension.Port
import mozilla.components.concept.engine.webextension.WebExtension
import mozilla.components.concept.fetch.Response
import org.json.JSONObject

internal object HubBridge : MessageHandler {
    val extension = MutableStateFlow<WebExtension?>(null)
    private const val NAME = "blankHub"
    private val pending = ConcurrentHashMap<String,Pair<EngineSession, CompletableDeferred<JSONObject>>>()
    fun bind(engine: EngineSession?) {
        val ext = extension.value ?: return
        if (engine != null && !ext.hasContentMessageHandler(engine, NAME))
            ext.registerContentMessageHandler(engine, NAME, this)
    }
    override fun onPortMessage(message: Any, port: Port) {
        val json = message as? JSONObject ?: return
        val req = pending[json.optString("id")] ?: return
        if (req.first === port.engineSession) req.second.complete(json)
    }
    suspend fun ask(tab: TabSessionState, op: String, field: String = "", value: String = ""): String {
        val engine = tab.engineState.engineSession ?: throw HubError("Wait for the page to load.")
        bind(engine)
        val port = extension.value?.getConnectedPort(NAME, engine)
            ?: throw HubError("Page controls unavailable here. Select text and paste it into the Hub instead.")
        val id = UUID.randomUUID().toString()
        val answer = CompletableDeferred<JSONObject>()
        pending[id] = engine to answer
        try {
            port.postMessage(JSONObject().put("id",id).put("op",op).put("page",tab.content.url)
                .put("field", field).put("value",value))
            val response = withTimeoutOrNull(4500) { answer.await() } ?: throw HubError("Page changed or did not respond.")
            if (response.has("error")) throw HubError(if (response.optString("error") == "protected")
                "This page contains login, payment or verification controls. Use the site directly."
                else "No unique eligible empty text field. Use the exact field label.")
            return response.optString("value")
        } finally { pending.remove(id) }
    }
}

private suspend fun EngineSession.text() = suspendCancellableCoroutine<String> { continuation ->
    getPageContent(
        options = ContentParams(removeBoilerplate = true, useSimpleText = true),
        onResult = { if (continuation.isActive) continuation.resume(it) },
        onException = { if (continuation.isActive) continuation.resumeWithException(HubError("Reader could not extract this page.")) },
    )
}

private suspend fun EngineSession.pdfBytes() = suspendCancellableCoroutine<Response> { continuation ->
    requestPdfToShare(onResult = {
        if (continuation.isActive) continuation.resume(it) else it.close()
    }, onException = {
        if (continuation.isActive) continuation.resumeWithException(HubError("This PDF is unavailable to the browser."))
    })
}

@RequiresApi(35)
private suspend fun pdfText(response: Response): String {
    val fd = android.system.Os.memfd_create("blank-document", 0)
    val file = try { ParcelFileDescriptor.dup(fd) } finally { android.system.Os.close(fd) }
    return file.use {
        ParcelFileDescriptor.AutoCloseOutputStream(ParcelFileDescriptor.dup(file.fileDescriptor)).use { output ->
            response.body.useStream { input ->
                val buffer = ByteArray(32768)
                var total = 0
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > 32*1024*1024) throw HubError("PDF exceeds the 32 MB reading limit. Open a shorter document.")
                    output.write(buffer,0,n)
                }
            }
        }
        val text = StringBuilder()
        PdfRenderer(ParcelFileDescriptor.dup(file.fileDescriptor)).use { pdf ->
            val count = minOf(pdf.pageCount, 200)
            for (i in 0 until count) {
                currentCoroutineContext().ensureActive()
                pdf.openPage(i).use { page ->
                    val line = page.textContents.joinToString(" ") { it.text }.replace(Regex("\\s+")," ").trim()
                    if (line.isNotEmpty()) text.append("[Page ${i+1}] ").append(line.take(12000)).append('\n')
                }
                if (text.length > 200000) {
                    text.append("[Excerpt ends on page ${i+1} of ${pdf.pageCount}]")
                    break
                }
            }
            if (text.isNotBlank() && count < pdf.pageCount) text.append("\n[Limited to first 200 pages]")
        }
        text.toString()
    }
}

internal suspend fun readDocument(tab: TabSessionState, selection: Boolean = false): String {
    val engine = tab.engineState.engineSession ?: throw HubError("Open a website or a PDF first.")
    val pdf = tab.content.isPdf
    val text = withTimeout(45000) {
        when {
            selection -> HubBridge.ask(tab, "selection")
            pdf && Build.VERSION.SDK_INT >= 35 -> {
                val response = engine.pdfBytes()
                try { withContext(Dispatchers.IO) { pdfText(response) } } finally { response.close() }
            }
            pdf -> throw HubError("PDF text extraction requires Android 15 or later. Paste selected text instead.")
            !tab.content.url.startsWith("https://") && !tab.content.url.startsWith("http://") ->
                throw HubError("Open a website or a PDF first.")
            else -> {
                val connected = HubBridge.extension.value?.getConnectedPort("blankHub",engine) != null
                val body = if (connected) HubBridge.ask(tab,"read") else ""
                if (body.length >= 100) body else engine.text().ifBlank { body }
            }
        }
    }
    if (text.isBlank()) throw HubError(when {
        selection -> "Select some text on the page first, or paste it here."
        pdf -> "No readable PDF text. Scanned pages require OCR, which is unavailable here."
        else -> "No readable text was extracted. Try selecting a passage."
    })
    return withContext(Dispatchers.Default) {
        if (text.startsWith("[") || selection) text.take(220000)
        else text.take(180000).lines().filter { it.isNotBlank() }
            .mapIndexed { i, line -> "[Section ${i+1}] $line" }.joinToString("\n")
    }
}
