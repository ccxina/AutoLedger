package com.autoledger.app.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.autoledger.app.AutoLedgerApp
import com.autoledger.app.data.model.CaptureChannel
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.engine.CaptureOutcome
import com.autoledger.app.engine.OfflineOcrEngine
import com.autoledger.app.engine.RawCaptureEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executors
import kotlin.coroutines.resume

class AutoBookkeepingAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val screenshotExecutor = Executors.newSingleThreadExecutor()
    private val ocrEngine = OfflineOcrEngine()
    private var scanJob: Job? = null
    @Volatile
    private var lastOcrTimestampMillis: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        _isConnected.value = true
        Log.i(TAG, "AutoBookkeepingAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        val platform = PaymentPlatform.fromPackageName(pkg) ?: return

        val windowClass = event.className?.toString().orEmpty()
        val isWindowChange = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        val eventTimestamp = System.currentTimeMillis()

        scanJob?.cancel()
        scanJob = serviceScope.launch {
            delay(350L)
            val outcome1 = captureAndProcess(platform, pkg, windowClass, eventTimestamp)
            val needsRetry = (isWindowChange || windowClass.contains("WebView", ignoreCase = true)) &&
                outcome1 is CaptureOutcome.Unmatched
            if (needsRetry) {
                delay(900L)
                captureAndProcess(platform, pkg, windowClass, System.currentTimeMillis())
            }
        }
    }

    private suspend fun captureAndProcess(
        platform: PaymentPlatform,
        pkg: String,
        windowClass: String,
        timestampMillis: Long,
    ): CaptureOutcome {
        val roots = collectTargetRoots(pkg)
        if (roots.isEmpty()) {
            Log.d(TAG, "No target root for pkg=$pkg win=$windowClass activePkg=${rootInActiveWindow?.packageName}")
            return CaptureOutcome.Unmatched("无活动窗口")
        }

        val allTexts = LinkedHashSet<String>(96)
        var totalVisited = 0
        for (root in roots) {
            val snapshot = extractTexts(root)
            totalVisited += snapshot.visitedCount
            if (snapshot.hasPasswordField) {
                Log.d(TAG, "Skipping password screen for $pkg")
                return CaptureOutcome.Unmatched("密码安全页已跳过")
            }
            allTexts.addAll(snapshot.texts)
        }

        val finalTexts: List<String> = if (allTexts.isNotEmpty()) {
            allTexts.toList()
        } else {
            // When WeChat/payment pages hide their Accessibility tree (visited <= 3, e.g. MMWebViewUI / accessibilityDataSensitive),
            // fall back to throttled in-memory AccessibilityService.takeScreenshot + 100% offline Chinese OCR.
            val ocrLines = tryOfflineOcrFallback(pkg, windowClass, totalVisited)
            if (ocrLines.isEmpty()) {
                Log.d(TAG, "Empty texts & no OCR for pkg=$pkg win=$windowClass roots=${roots.size} visited=$totalVisited")
                return CaptureOutcome.Unmatched("页面无可读文本")
            }
            ocrLines
        }

        val rawEvent = RawCaptureEvent(
            platform = platform,
            channel = CaptureChannel.ACCESSIBILITY,
            packageName = pkg,
            timestampMillis = timestampMillis,
            windowClassName = if (allTexts.isEmpty()) "$windowClass[OCR]" else windowClass,
            texts = finalTexts,
        )
        val app = application as? AutoLedgerApp ?: return CaptureOutcome.Unmatched("App未就绪")
        val outcome = app.container.capturePipeline.process(rawEvent)
        Log.d(TAG, "Scan pkg=$pkg win=${rawEvent.windowClassName} visited=$totalVisited texts=${finalTexts.size} sample=${finalTexts.take(6)} -> $outcome")
        return outcome
    }

    private suspend fun tryOfflineOcrFallback(
        pkg: String,
        windowClass: String,
        visitedCount: Int,
    ): List<String> {
        // Only activate OCR when the view tree is genuinely hidden/empty (never on normal chat screens)
        if (visitedCount > 4) return emptyList()
        val now = System.currentTimeMillis()
        if (now - lastOcrTimestampMillis < OCR_COOLDOWN_MS) return emptyList()
        lastOcrTimestampMillis = now

        val bitmap = captureInMemoryBitmap() ?: return emptyList()
        return try {
            val lines = ocrEngine.recognizeLinesReadingOrder(bitmap)
            Log.d(TAG, "Offline OCR pkg=$pkg win=$windowClass lines=${lines.size} sample=${lines.take(6)}")
            lines
        } catch (e: Exception) {
            Log.w(TAG, "Offline OCR failed: ${e.message}")
            emptyList()
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    private suspend fun captureInMemoryBitmap(): Bitmap? = suspendCancellableCoroutine { cont ->
        try {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                screenshotExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val buffer = screenshot.hardwareBuffer
                        var hwBitmap: Bitmap? = null
                        try {
                            hwBitmap = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                            val soft = hwBitmap?.copy(Bitmap.Config.ARGB_8888, false)
                            if (cont.isActive) cont.resume(soft) else soft?.recycle()
                        } catch (e: Exception) {
                            Log.w(TAG, "Screenshot bitmap copy failed: ${e.message}")
                            if (cont.isActive) cont.resume(null)
                        } finally {
                            hwBitmap?.recycle()
                            buffer.close()
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        Log.w(TAG, "takeScreenshot failed with errorCode=$errorCode")
                        if (cont.isActive) cont.resume(null)
                    }
                },
            )
        } catch (e: Exception) {
            Log.w(TAG, "takeScreenshot threw: ${e.message}")
            if (cont.isActive) cont.resume(null)
        }
    }

    private fun collectTargetRoots(pkg: String): List<AccessibilityNodeInfo> {
        val list = ArrayList<AccessibilityNodeInfo>(3)
        val active = rootInActiveWindow
        if (active != null && active.packageName?.toString() == pkg) {
            list.add(active)
        }
        try {
            windows?.forEach { win ->
                val r = win.root ?: return@forEach
                if (r.packageName?.toString() == pkg && list.none { it == r }) {
                    list.add(r)
                }
            }
        } catch (_: Exception) {
        }
        return list
    }

    override fun onInterrupt() {
        // Required override
    }

    override fun onDestroy() {
        _isConnected.value = false
        ocrEngine.close()
        screenshotExecutor.shutdownNow()
        serviceScope.cancel()
        super.onDestroy()
    }

    private data class TreeSnapshot(
        val texts: List<String>,
        val hasPasswordField: Boolean,
        val visitedCount: Int,
    )

    private fun extractTexts(root: AccessibilityNodeInfo): TreeSnapshot {
        val result = ArrayList<String>(96)
        var sawPassword = false
        var visited = 0

        fun walk(node: AccessibilityNodeInfo?, depth: Int, insideWebView: Boolean) {
            if (node == null || depth > MAX_DEPTH || visited >= MAX_NODES || sawPassword) return
            visited++
            if (node.isPassword) {
                sawPassword = true
                return
            }

            val cls = node.className?.toString().orEmpty()
            val inWeb = insideWebView || cls.contains("WebView", ignoreCase = true)

            if (node.isVisibleToUser || inWeb) {
                val text = node.text?.toString()?.trim().orEmpty()
                if (text.isNotEmpty() && text.length <= 200) {
                    result.add(text)
                }
                val desc = node.contentDescription?.toString()?.trim().orEmpty()
                if (desc.isNotEmpty() && desc.length <= 200 && desc != text) {
                    result.add(desc)
                }
            }

            val childCount = node.childCount
            for (i in 0 until childCount) {
                walk(node.getChild(i), depth + 1, inWeb)
                if (sawPassword || visited >= MAX_NODES) return
            }
        }

        walk(root, 0, false)
        return TreeSnapshot(result.distinct(), sawPassword, visited)
    }

    companion object {
        private const val TAG = "AutoLedgerA11y"
        private const val MAX_DEPTH = 45
        private const val MAX_NODES = 900
        private const val OCR_COOLDOWN_MS = 1800L

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()
    }
}
