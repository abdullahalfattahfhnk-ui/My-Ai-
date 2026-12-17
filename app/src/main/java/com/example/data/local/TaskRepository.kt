package com.example.data.local

import android.content.Context
import kotlinx.coroutines.flow.Flow

enum class AppLanguage(val speechLocaleTag: String) {
    ENGLISH("en-US"),
    BENGALI("bn-BD")
}

class TaskRepository(
    private val taskDao: TaskDao,
    context: Context
) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "sathi_prefs",
        Context.MODE_PRIVATE
    )

    val tasks: Flow<List<TaskEntity>> = taskDao.getAllTasks()

    fun getSavedLanguage(): AppLanguage {
        val name = prefs.getString(KEY_LANGUAGE, AppLanguage.ENGLISH.name)
        return runCatching { AppLanguage.valueOf(name ?: AppLanguage.ENGLISH.name) }
            .getOrDefault(AppLanguage.ENGLISH)
    }

    fun saveLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.name).apply()
    }

    suspend fun addTask(title: String, dueLabel: String = "") {
        val trimmed = title.trim()
        if (trimmed.isNotEmpty()) {
            taskDao.insertTask(
                TaskEntity(
                    title = trimmed,
                    dueLabel = dueLabel.trim()
                )
            )
        }
    }

    suspend fun addTasks(items: List<Pair<String, String>>) {
        val entities = items.mapNotNull { (title, due) ->
            val cleanTitle = title.trim()
            if (cleanTitle.isEmpty()) null
            else TaskEntity(title = cleanTitle, dueLabel = due.trim())
        }
        if (entities.isNotEmpty()) {
            taskDao.insertTasks(entities)
        }
    }

    suspend fun setTaskCompleted(id: Long, completed: Boolean) {
        taskDao.setCompleted(id, completed)
    }

    suspend fun deleteTask(id: Long) {
        taskDao.deleteById(id)
    }

    suspend fun clearCompleted() {
        taskDao.clearCompleted()
    }

    private companion object {
        const val KEY_LANGUAGE = "preferred_language"
    }
}
