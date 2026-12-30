package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.core.model.NytoDestination
import com.example.data.drive.GoogleDriveBackupManager
import com.example.data.reminder.TaskReminderReceiver
import com.example.ui.NytoApp
import com.example.ui.NytoViewModel
import com.example.ui.NytoViewModelFactory

class MainActivity : ComponentActivity() {

    private val viewModel: NytoViewModel by viewModels {
        val container = (application as NytoApplication).container
        NytoViewModelFactory(
            repository = container.repository,
            driveManager = container.driveBackupManager
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Switch smoothly from splash background to the main edge-to-edge theme
        setTheme(R.style.Theme_NYTO)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        handleIncomingIntent(intent)

        setContent {
            NytoApp(viewModel = viewModel)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val data = intent?.data
        if (data != null &&
            data.scheme == GoogleDriveBackupManager.REDIRECT_SCHEME &&
            data.host == GoogleDriveBackupManager.REDIRECT_HOST
        ) {
            viewModel.navigateTo(NytoDestination.SETTINGS)
            viewModel.handleOAuthRedirect(data)
            return
        }
        if (intent?.hasExtra(TaskReminderReceiver.EXTRA_OPEN_TASK_ID) == true) {
            viewModel.navigateTo(NytoDestination.TODO)
        }
    }
}
