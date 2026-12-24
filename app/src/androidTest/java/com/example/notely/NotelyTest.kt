package com.example.notely

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.notely.data.NoteEntity
import com.example.notely.data.NotelyDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class NotelyTest {
    @get:Rule val ui = createComposeRule()
    private lateinit var db: NotelyDatabase
    private val draft = NoteDraftViewModel()

    @Before fun start() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, NotelyDatabase::class.java).build()
        val exporter = ExportViewModel()
        ui.setContent { NotelyApp(db.noteDao(), draft, exporter) }
    }

    @After fun finish() = db.close()

    private fun notes() = runBlocking { db.noteDao().getAllNotes().first() }
    private fun click(label: String) = ui.onNodeWithText(label).performClick()
    private fun field(index: Int) = ui.onAllNodes(hasSetTextAction() and hasAnyAncestor(isDialog()))[index]
    private fun waitFor(label: String) {
        ui.waitUntil(10000) { ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun editor() {
        waitFor("Заметок пока нет. Нажми «+», чтобы создать первую.")
        ui.onNodeWithContentDescription("Создать заметку").performClick()
        click("Сохранить")
        waitFor("Заполни название и текст")
        assertTrue(notes().isEmpty())
        field(0).performTextReplacement("Учёба")
        field(1).performTextReplacement("Защита")
        field(2).performTextReplacement("#Вуз")
        waitFor("Сохранено автоматически")
        val created = notes().single()
        assertEquals("Вуз", created.tag)
        click("Сохранить")
        waitFor("Заметки (1)")
        click("Учёба")
        field(1).performTextReplacement("Курсовая")
        field(2).performTextReplacement("Проект")
        waitFor("Сохранено автоматически")
        assertEquals(created.copy(content = "Курсовая", tag = "Проект"), notes().single())
        click("Сохранить")
        click("Учёба")
        click("Удалить")
        click("Отмена")
        assertEquals(1, notes().size)
        click("Удалить")
        click("Удалить")
        waitFor("Заметки (0)")
        assertTrue(notes().isEmpty())
    }

    @Test fun searchFiltersAndSort() {
        runBlocking {
            db.noteDao().insertNote(NoteEntity(title = "Альфа", content = "Скидка 5%", tag = "Дом", createdAt = 1))
            db.noteDao().insertNote(NoteEntity(title = "Январь", content = "ПЛАН_1", tag = "Дела", createdAt = 2))
        }
        waitFor("Заметки (2)")
        val search = ui.onNode(hasSetTextAction())
        for (query in listOf("янв", "план", "_", "#дела")) {
            search.performTextReplacement(query)
            waitFor("Заметки (1)")
            ui.onNodeWithText("Январь").assertExists()
        }
        search.performTextReplacement("%")
        ui.onNodeWithText("Альфа").assertExists()
        search.performTextReplacement("нет совпадений")
        waitFor("По запросу ничего не найдено")
        search.performTextClearance()
        ui.onAllNodesWithText("#Дом")[0].performClick()
        waitFor("Заметки (1)")
        ui.onNodeWithContentDescription("Добавить в избранное").performClick()
        ui.waitUntil(10000) { notes().any { it.isFavorite } }
        click("Все")
        click("★ Избранное")
        waitFor("Заметки (1)")
        ui.onNodeWithText("Альфа").assertExists()
        click("Все")
        for ((mode, first) in listOf("Сначала старые" to "Альфа", "Сначала новые" to "Январь", "По названию" to "Альфа")) {
            click("Сортировка")
            click(mode)
            ui.onAllNodes(hasText("Альфа") or hasText("Январь"))[0].assertTextContains(first)
        }
    }
}
