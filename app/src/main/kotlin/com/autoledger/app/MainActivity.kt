package com.autoledger.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.autoledger.app.ui.AutoLedgerRoot
import com.autoledger.app.ui.LedgerViewModel
import com.autoledger.app.ui.theme.AutoLedgerTheme

class MainActivity : ComponentActivity() {
    private val viewModel: LedgerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleDeepLinkIntent(intent)

        setContent {
            AutoLedgerTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    AutoLedgerRoot(viewModel = viewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        val txId = intent?.getLongExtra(EXTRA_EDIT_TRANSACTION_ID, -1L) ?: -1L
        if (txId > 0L) {
            viewModel.openEditTransactionById(txId)
            intent?.removeExtra(EXTRA_EDIT_TRANSACTION_ID)
        }
    }

    companion object {
        const val EXTRA_EDIT_TRANSACTION_ID = "extra_edit_transaction_id"
    }
}
