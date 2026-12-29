package com.autoledger.app.data.prefs

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LedgerSettings(
    val autoRecordEnabled: Boolean = true,
    val notifyOnAutoRecord: Boolean = true,
    val debugCaptureLogsEnabled: Boolean = true,
    val captureNextRawSnapshot: Boolean = false,
)

class AppPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("autoledger_prefs", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<LedgerSettings> = _settings.asStateFlow()

    private fun load(): LedgerSettings = LedgerSettings(
        autoRecordEnabled = prefs.getBoolean(KEY_AUTO_RECORD, true),
        notifyOnAutoRecord = prefs.getBoolean(KEY_NOTIFY, true),
        debugCaptureLogsEnabled = prefs.getBoolean(KEY_DEBUG_LOGS, true),
        captureNextRawSnapshot = prefs.getBoolean(KEY_CAPTURE_NEXT, false),
    )

    fun setAutoRecordEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_RECORD, enabled).apply()
        _settings.value = _settings.value.copy(autoRecordEnabled = enabled)
    }

    fun setNotifyOnAutoRecord(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY, enabled).apply()
        _settings.value = _settings.value.copy(notifyOnAutoRecord = enabled)
    }

    fun setDebugCaptureLogsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DEBUG_LOGS, enabled).apply()
        _settings.value = _settings.value.copy(debugCaptureLogsEnabled = enabled)
    }

    fun setCaptureNextRawSnapshot(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CAPTURE_NEXT, enabled).apply()
        _settings.value = _settings.value.copy(captureNextRawSnapshot = enabled)
    }

    fun consumeCaptureNextRawSnapshot(): Boolean {
        val current = prefs.getBoolean(KEY_CAPTURE_NEXT, false)
        if (current) {
            setCaptureNextRawSnapshot(false)
        }
        return current
    }

    companion object {
        private const val KEY_AUTO_RECORD = "auto_record_enabled"
        private const val KEY_NOTIFY = "notify_on_auto_record"
        private const val KEY_DEBUG_LOGS = "debug_capture_logs_enabled"
        private const val KEY_CAPTURE_NEXT = "capture_next_raw_snapshot"
    }
}
