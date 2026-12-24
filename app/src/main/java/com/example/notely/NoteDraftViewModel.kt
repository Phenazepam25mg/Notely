package com.example.notely

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.notely.data.NoteDao
import com.example.notely.data.NoteEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class NoteDraftViewModel : ViewModel() {
    var visible by mutableStateOf(false)
    var confirming by mutableStateOf(false)
    var current by mutableStateOf<NoteEntity?>(null)
    var title by mutableStateOf("")
    var content by mutableStateOf("")
    var tag by mutableStateOf("")
    var busy by mutableStateOf(false)
    var error by mutableStateOf("")
    var saved by mutableStateOf(false)
    private var pending: Job? = null
    private var original: NoteEntity? = null
    private var dirty = false
    private var revision = 0

    fun open(note: NoteEntity?) {
        if (busy || visible) return
        original = note
        current = note
        title = note?.title.orEmpty()
        content = note?.content.orEmpty()
        tag = note?.tag.orEmpty()
        saved = false
        dirty = false
        error = ""
        confirming = false
        visible = true
    }

    fun changed(dao: NoteDao) {
        revision++
        dirty = true
        saved = false
        error = ""
        pending?.cancel()
        pending = viewModelScope.launch {
            delay(700)
            flush(dao)
        }
    }

    fun flush(dao: NoteDao, close: Boolean = false) {
        if (!visible || busy || confirming) return
        if (title.isBlank() || content.isBlank()) {
            if (close) error = "Заполни название и текст"
            return
        }
        if (!dirty && current != null) {
            if (close) visible = false
            return
        }
        pending?.cancel()
        val version = revision
        val note = (current ?: NoteEntity(title = "", content = "")).copy(
            title = title.trim(),
            content = content.trim(),
            tag = tag.trim().removePrefix("#").trim().ifBlank { "Без тега" }
        )
        execute("Не удалось сохранить заметку") {
            current = if (note.id == 0) {
                note.copy(id = dao.insertNote(note).toInt())
            } else {
                check(dao.updateText(note.id, note.title, note.content, note.tag) == 1)
                note
            }
            if (version == revision) {
                saved = true
                dirty = false
                if (close) visible = false
            } else {
                changed(dao)
            }
        }
    }

    fun cancel(dao: NoteDao) {
        if (busy) return
        pending?.cancel()
        val before = original
        if (before != null && current != before) {
            execute("Не удалось отменить изменения") {
                check(dao.updateText(before.id, before.title, before.content, before.tag) == 1)
                visible = false
            }
        } else {
            visible = false
        }
    }

    val canUndo get() = original != null || current == null

    fun delete(dao: NoteDao) {
        val note = current ?: return
        pending?.cancel()
        confirming = false
        execute("Не удалось удалить заметку") {
            check(dao.deleteNote(note) == 1)
            visible = false
        }
    }

    private fun execute(message: String, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = ""
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = message
            } finally {
                busy = false
            }
        }
    }
}
