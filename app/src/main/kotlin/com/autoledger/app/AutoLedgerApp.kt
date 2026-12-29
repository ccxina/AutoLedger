package com.autoledger.app

import android.app.Application
import com.autoledger.app.ai.LocalSlmEngine
import com.autoledger.app.data.LedgerRepository
import com.autoledger.app.data.backup.BackupManager
import com.autoledger.app.data.db.AutoLedgerDatabase
import com.autoledger.app.data.prefs.AppPrefs
import com.autoledger.app.engine.CapturePipeline
import com.autoledger.app.service.BookkeepingNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(app: Application) {
    val database: AutoLedgerDatabase = AutoLedgerDatabase.getInstance(app)
    val prefs: AppPrefs = AppPrefs(app)
    val backupManager: BackupManager = BackupManager(database)
    val notifier: BookkeepingNotifier = BookkeepingNotifier(app)
    val slmEngine: LocalSlmEngine = LocalSlmEngine(app)
    val repository: LedgerRepository = LedgerRepository(
        db = database,
        backupManager = backupManager,
        onTransactionDeleted = { txId -> notifier.cancelForTransaction(txId) },
    )
    val capturePipeline: CapturePipeline = CapturePipeline(
        db = database,
        prefs = prefs,
        onTransactionRecorded = { tx, categoryName, accountName ->
            notifier.notifyAutoRecorded(tx, categoryName, accountName)
        },
    )
}

class AutoLedgerApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            container.repository.ensureSeeded()
        }
    }
}
