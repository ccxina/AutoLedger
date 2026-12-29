package com.autoledger.app.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.autoledger.app.AutoLedgerApp
import com.autoledger.app.data.model.CaptureChannel
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.engine.RawCaptureEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PaymentNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isConnected.value = true
    }

    override fun onListenerDisconnected() {
        _isConnected.value = false
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        val platform = PaymentPlatform.fromPackageName(pkg) ?: return
        val extras = sbn.notification?.extras ?: return

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()

        val body = listOf(bigText.ifBlank { text }, subText).filter { it.isNotBlank() }.joinToString(" ")
        if (title.isBlank() && body.isBlank()) return

        val event = RawCaptureEvent(
            platform = platform,
            channel = CaptureChannel.NOTIFICATION,
            packageName = pkg,
            timestampMillis = if (sbn.postTime > 0) sbn.postTime else System.currentTimeMillis(),
            notificationTitle = title,
            notificationText = body,
        )

        val app = application as? AutoLedgerApp ?: return
        serviceScope.launch {
            app.container.capturePipeline.process(event)
        }
    }

    override fun onDestroy() {
        _isConnected.value = false
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()
    }
}
