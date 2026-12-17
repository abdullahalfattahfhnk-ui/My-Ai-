package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.AppLanguage
import com.example.data.local.TaskRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TaskRepositoryTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var repository: TaskRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = TaskRepository(database.taskDao(), context)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `add toggle and delete task persists in Room`() = runTest {
        repository.addTask("Call supplier", "5 PM")
        var items = repository.tasks.first()
        assertEquals(1, items.size)
        assertEquals("Call supplier", items[0].title)
        assertEquals("5 PM", items[0].dueLabel)
        assertFalse(items[0].isCompleted)

        repository.setTaskCompleted(items[0].id, true)
        items = repository.tasks.first()
        assertTrue(items[0].isCompleted)

        repository.deleteTask(items[0].id)
        items = repository.tasks.first()
        assertTrue(items.isEmpty())
    }

    @Test
    fun `language preference persists across reads`() {
        repository.saveLanguage(AppLanguage.BENGALI)
        assertEquals(AppLanguage.BENGALI, repository.getSavedLanguage())
    }
}
