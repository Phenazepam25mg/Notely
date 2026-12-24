package com.example.notely

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.notely.data.NoteDao
import com.example.notely.data.NoteEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun NoteEntity.asText(): String = buildString {
    appendLine(title)
    appendLine(SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.forLanguageTag("ru-RU")).format(Date(createdAt)))
    if (tag.isNotBlank()) appendLine("#$tag")
    if (isFavorite) appendLine("Избранное")
    appendLine()
    append(content)
}

internal fun Context.share(note: NoteEntity) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, note.title)
        putExtra(Intent.EXTRA_TEXT, note.asText())
    }
    startActivity(Intent.createChooser(send, "Поделиться заметкой"))
}

class ExportViewModel : ViewModel() {
    var message by mutableStateOf("")
    var writing by mutableStateOf(false)
        private set

    fun write(resolver: ContentResolver, uri: Uri, dao: NoteDao, id: Int?) {
        if (writing) return
        writing = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val notes = dao.getAllNotes().first().filter { id == null || it.id == id }
                    check(notes.isNotEmpty())
                    checkNotNull(resolver.openOutputStream(uri, "wt")).bufferedWriter(Charsets.UTF_8).use { writer ->
                        notes.forEachIndexed { index, note ->
                            if (index > 0) writer.write("\n\n--------------------\n\n")
                            writer.write(note.asText())
                        }
                    }
                }
                message = "Файл TXT сохранён"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Не удалось записать файл. Проверь место сохранения."
            } finally {
                writing = false
            }
        }
    }
}
