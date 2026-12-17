package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.AssistantAiService
import com.example.ai.AssistantIntent
import com.example.ai.ExtractedTask
import com.example.data.local.AppLanguage
import com.example.data.local.TaskEntity
import com.example.data.local.TaskRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "AssistantViewModel"

enum class TaskFilter {
    ALL,
    ACTIVE,
    DONE
}

sealed interface AssistantResponseState {
    data object Idle : AssistantResponseState
    data class Loading(val command: String) : AssistantResponseState
    data class Success(
        val command: String,
        val intent: AssistantIntent,
        val reply: String,
        val addedTasks: List<ExtractedTask>
    ) : AssistantResponseState
    data class Error(val message: String) : AssistantResponseState
}

class AssistantViewModel(
    private val repository: TaskRepository,
    private val aiService: AssistantAiService
) : ViewModel() {

    val tasks: StateFlow<List<TaskEntity>> = repository.tasks
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    private val _language = MutableStateFlow(repository.getSavedLanguage())
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _quickTaskText = MutableStateFlow("")
    val quickTaskText: StateFlow<String> = _quickTaskText.asStateFlow()

    private val _taskFilter = MutableStateFlow(TaskFilter.ALL)
    val taskFilter: StateFlow<TaskFilter> = _taskFilter.asStateFlow()

    private val _responseState = MutableStateFlow<AssistantResponseState>(AssistantResponseState.Idle)
    val responseState: StateFlow<AssistantResponseState> = _responseState.asStateFlow()

    fun onInputChange(text: String) {
        _inputText.value = text
    }

    fun onQuickTaskTextChange(text: String) {
        _quickTaskText.value = text
    }

    fun setTaskFilter(filter: TaskFilter) {
        _taskFilter.value = filter
    }

    fun setLanguage(language: AppLanguage) {
        _language.value = language
        repository.saveLanguage(language)
    }

    fun dismissResponse() {
        _responseState.value = AssistantResponseState.Idle
    }

    fun showVoiceError(message: String) {
        _responseState.value = AssistantResponseState.Error(message)
    }

    fun submitCommand(commandOverride: String? = null) {
        val command = (commandOverride ?: _inputText.value).trim()
        if (command.isEmpty()) return
        if (_responseState.value is AssistantResponseState.Loading) return

        _inputText.value = ""
        _responseState.value = AssistantResponseState.Loading(command)

        viewModelScope.launch {
            try {
                val result = aiService.processCommand(
                    command = command,
                    preferredLanguage = _language.value
                )

                if (result.tasks.isNotEmpty() &&
                    (result.intent == AssistantIntent.ADD_TASK || result.intent == AssistantIntent.BOTH)
                ) {
                    repository.addTasks(result.tasks.map { it.title to it.dueLabel })
                }

                val finalReply = result.reply.ifBlank {
                    if (result.tasks.isNotEmpty()) {
                        if (_language.value == AppLanguage.BENGALI) {
                            "আপনার কাজের তালিকায় ${result.tasks.size}টি কাজ যোগ করা হয়েছে।"
                        } else {
                            "Added ${result.tasks.size} task(s) to your To-Do List."
                        }
                    } else {
                        if (_language.value == AppLanguage.BENGALI) {
                            "দুঃখিত, উত্তর তৈরি করা যায়নি। অনুগ্রহ করে আবার চেষ্টা করুন।"
                        } else {
                            "Could not generate a response. Please try again."
                        }
                    }
                }

                _responseState.value = AssistantResponseState.Success(
                    command = command,
                    intent = result.intent,
                    reply = finalReply,
                    addedTasks = result.tasks
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI command timed out", e)
                val msg = if (_language.value == AppLanguage.BENGALI) {
                    "অনুরোধের সময় শেষ হয়েছে। অনুগ্রহ করে আবার চেষ্টা করুন।"
                } else {
                    "The request timed out. Please try again."
                }
                _responseState.value = AssistantResponseState.Error(msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI command failed", e)
                _responseState.value = AssistantResponseState.Error(
                    e.localizedMessage ?: "Something went wrong. Please try again."
                )
            }
        }
    }

    fun addManualTask() {
        val title = _quickTaskText.value.trim()
        if (title.isEmpty()) return
        _quickTaskText.value = ""
        viewModelScope.launch {
            repository.addTask(title = title)
        }
    }

    fun toggleTask(task: TaskEntity) {
        viewModelScope.launch {
            repository.setTaskCompleted(task.id, !task.isCompleted)
        }
    }

    fun deleteTask(task: TaskEntity) {
        viewModelScope.launch {
            repository.deleteTask(task.id)
        }
    }

    fun clearCompleted() {
        viewModelScope.launch {
            repository.clearCompleted()
        }
    }

    class Factory(
        private val repository: TaskRepository,
        private val aiService: AssistantAiService
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AssistantViewModel(repository, aiService) as T
        }
    }
}
