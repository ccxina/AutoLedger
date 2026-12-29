package com.autoledger.app.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.autoledger.app.AutoLedgerApp
import com.autoledger.app.MainActivity
import com.autoledger.app.R
import com.autoledger.app.data.db.TransactionEntity
import com.autoledger.app.data.model.MoneyFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BookkeepingNotifier(private val context: Context) {

    init {
        ensureChannel()
    }

    private fun ensureChannel() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "自动记账提醒",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "微信、支付宝、云闪付自动入账后的静默卡片提醒，点击可直接修改分类或撤销"
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun notifyAutoRecorded(tx: TransactionEntity, categoryName: String, accountName: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return
        }

        val notifId = notificationIdFor(tx.id)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_EDIT_TRANSACTION_ID, tx.id)
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val undoIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_UNDO_TRANSACTION
            putExtra(NotificationActionReceiver.EXTRA_TRANSACTION_ID, tx.id)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notifId)
        }
        val undoPendingIntent = PendingIntent.getBroadcast(
            context,
            notifId + 200_000,
            undoIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val amountStr = MoneyFormat.formatSigned(tx.amountCents, tx.type)
        val title = "已记账 · $categoryName $amountStr"
        val content = "${tx.merchant} · ${tx.platform.label} · $accountName（点此修改）"

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setSilent(true)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .addAction(0, "修改", openPendingIntent)
            .addAction(0, "撤销删除", undoPendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notifId, notification)
    }

    fun cancelForTransaction(txId: Long) {
        if (txId <= 0L) return
        NotificationManagerCompat.from(context).cancel(notificationIdFor(txId))
    }

    companion object {
        const val CHANNEL_ID = "auto_record_channel"

        fun notificationIdFor(txId: Long): Int =
            1000 + ((txId.coerceAtLeast(1L) % 100_000L).toInt())
    }
}

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_UNDO_TRANSACTION) return
        val txId = intent.getLongExtra(EXTRA_TRANSACTION_ID, -1L)
        val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        if (txId <= 0L) return

        val pendingResult = goAsync()
        val app = context.applicationContext as? AutoLedgerApp
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app?.container?.repository?.deleteTransaction(txId)
                if (notifId > 0) {
                    NotificationManagerCompat.from(context).cancel(notifId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_UNDO_TRANSACTION = "com.autoledger.app.ACTION_UNDO_TRANSACTION"
        const val EXTRA_TRANSACTION_ID = "extra_transaction_id"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}
