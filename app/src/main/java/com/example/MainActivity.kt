package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.AssistantAiService
import com.example.ai.configureAppCheck
import com.example.data.local.AppDatabase
import com.example.data.local.TaskRepository
import com.example.ui.AssistantScreen
import com.example.ui.AssistantViewModel
import com.example.ui.theme.SathiAiTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        val database = AppDatabase.getInstance(applicationContext)
        val repository = TaskRepository(
            taskDao = database.taskDao(),
            context = applicationContext
        )
        val aiService = AssistantAiService()

        setContent {
            SathiAiTheme {
                val viewModel: AssistantViewModel = viewModel(
                    factory = AssistantViewModel.Factory(
                        repository = repository,
                        aiService = aiService
                    )
                )
                AssistantScreen(viewModel = viewModel)
            }
        }
    }
}
