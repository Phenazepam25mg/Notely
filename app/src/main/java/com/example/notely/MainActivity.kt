package com.example.notely

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import com.example.notely.data.NoteDao
import com.example.notely.data.NoteEntity
import com.example.notely.data.NotelyDatabase
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val database = NotelyDatabase.getDatabase(this)
        val noteDao = database.noteDao()

        setContent {
            NotelyApp(noteDao)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotelyApp(noteDao: NoteDao) {

    var search by remember { mutableStateOf("") }
    var sortType by remember { mutableStateOf(0) }
    var sortMenuExpanded by remember {
        mutableStateOf(false)
    }

    var showFavorites by remember {
        mutableStateOf(false)
    }

    var selectedTag by remember {
        mutableStateOf<String?>(null)
    }
    var showDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember {
        mutableStateOf(false)
    }
    var editingNote by remember {
        mutableStateOf<NoteEntity?>(null)
    }

    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var tag by remember { mutableStateOf("") }

    var saving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }

    val notesFlow = remember(search, noteDao) {
        if (search.isBlank()) {
            noteDao.getAllNotes()
        } else {
            noteDao.searchNotes(search)
        }
    }

    val notes by notesFlow.collectAsState(
        initial = emptyList()
    )

    val allNotesFlow = remember(noteDao) {
        noteDao.getAllNotes()
    }

    val allNotes by allNotesFlow.collectAsState(
        initial = emptyList()
    )

    val tags = allNotes.map { it.tag }
        .filter { it.isNotBlank() }
        .distinct()
        .sorted()

    val filteredNotes = notes.filter {
        (selectedTag == null || it.tag == selectedTag) &&
                (!showFavorites || it.isFavorite)
    }.let { list ->
        when (sortType) {
            1 -> list.sortedBy { it.createdAt }
            2 -> list.sortedBy { it.title.lowercase() }
            else -> list.sortedByDescending { it.createdAt }
        }
    }
    LaunchedEffect(tags) {
        if (selectedTag != null && selectedTag !in tags) {
            selectedTag = null
        }
    }
    val scope = rememberCoroutineScope()

    MaterialTheme {

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            "Notely",
                            fontWeight = FontWeight.Bold
                        )
                    }
                )
            },

            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        showDeleteDialog = false
                        editingNote = null
                        title = ""
                        content = ""
                        tag = ""
                        errorMessage = ""
                        showDialog = true
                    }
                ) {
                    Text("+")
                }
            }

        ) { padding ->

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp)
            ) {

                Text(
                    "Твои заметки",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(16.dp))

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Поиск заметок") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Spacer(Modifier.height(16.dp))

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = selectedTag == null && !showFavorites,
                            onClick = {
                                selectedTag = null
                                showFavorites = false
                            },
                            label = { Text("Все") }
                        )
                    }
                    item {
                        FilterChip(
                            selected = showFavorites,
                            onClick = {
                                showFavorites = !showFavorites
                            },
                            label = {
                                Text("★ Избранное")
                            }
                        )
                    }

                    items(tags) { currentTag ->
                        FilterChip(
                            selected = selectedTag == currentTag,
                            onClick = { selectedTag = currentTag },
                            label = { Text("#$currentTag") }
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment =
                        androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Text(
                        "Заметки (${filteredNotes.size})",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )

                    Box {
                        TextButton(
                            onClick = {
                                sortMenuExpanded = true
                            }
                        ) {
                            Text("Сортировка")
                        }

                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = {
                                sortMenuExpanded = false
                            }
                        ) {
                            listOf(
                                "Сначала новые",
                                "Сначала старые",
                                "По названию"
                            ).forEachIndexed { index, name ->
                                DropdownMenuItem(
                                    text = { Text(name) },
                                    onClick = {
                                        sortType = index
                                        sortMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement =
                        Arrangement.spacedBy(10.dp)
                ) {

                    items(filteredNotes, key = { it.id }) { note ->

                        Card(
                            onClick = {
                                showDeleteDialog = false
                                editingNote = note
                                title = note.title
                                content = note.content
                                tag = note.tag
                                errorMessage = ""
                                showDialog = true
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {

                            Column(
                                modifier = Modifier.padding(16.dp)
                            ) {

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = note.title.ifBlank {
                                            "Без названия"
                                        },
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.weight(1f)
                                    )

                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                noteDao.updateNote(
                                                    note.copy(
                                                        isFavorite = !note.isFavorite
                                                    )
                                                )
                                            }
                                        }
                                    ) {
                                        Text(
                                            text = if (note.isFavorite) "★" else "☆",
                                            fontSize = 26.sp,
                                            color = if (note.isFavorite)
                                                androidx.compose.ui.graphics.Color(0xFFFFB300)
                                            else
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Spacer(Modifier.height(6.dp))

                                Text(note.content)
                                Spacer(Modifier.height(8.dp))

                                Text(
                                    text = SimpleDateFormat(
                                        "dd.MM.yyyy HH:mm",
                                        Locale.getDefault()
                                    ).format(Date(note.createdAt)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Spacer(Modifier.height(8.dp))

                                Text(
                                    "#${note.tag}",
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showDeleteDialog) {
            AlertDialog(
                onDismissRequest = {
                    if (!saving) showDeleteDialog = false
                },
                title = { Text("Удаление заметки") },
                text = { Text("Удалить заметку? Восстановить её не получится.") },
                confirmButton = {
                    TextButton(
                        enabled = !saving,
                        onClick = {
                            val note = editingNote
                            if (note != null) {
                                saving = true
                                scope.launch {
                                    try {
                                        noteDao.deleteNote(note)
                                        showDeleteDialog = false
                                        showDialog = false
                                        editingNote = null
                                    } catch (e: Exception) {
                                        showDeleteDialog = false
                                        errorMessage = "Ошибка удаления"
                                    } finally {
                                        saving = false
                                    }
                                }
                            } else {
                                showDeleteDialog = false
                            }
                        }
                    ) {
                        Text("Удалить", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !saving,
                        onClick = { showDeleteDialog = false }
                    ) { Text("Отмена") }
                }
            )
        } else if (showDialog) {

            AlertDialog(

                onDismissRequest = {
                    if (!saving) {
                        showDialog = false
                    }
                },

                title = {
                    Text(
                        if (editingNote == null)
                            "Новая заметка"
                        else
                            "Редактирование заметки"
                    )
                },

                text = {

                    Column {

                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Название") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        Spacer(Modifier.height(8.dp))

                        OutlinedTextField(
                            value = content,
                            onValueChange = { content = it },
                            label = { Text("Текст заметки") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 3
                        )

                        Spacer(Modifier.height(8.dp))

                        OutlinedTextField(
                            value = tag,
                            onValueChange = { tag = it },
                            label = { Text("Тег") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        if (errorMessage.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))

                            Text(
                                errorMessage,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },

                confirmButton = {

                    TextButton(
                        enabled = !saving,
                        onClick = {

                            if (title.isBlank() ||
                                content.isBlank()
                            ) {
                                errorMessage =
                                    "Заполни название и текст"
                            } else {

                                // Сохраняем введённые данные
                                val savedTitle = title.trim()
                                val savedContent = content.trim()
                                val savedTag = tag.trim()
                                    .removePrefix("#")
                                    .ifBlank { "Без тега" }

                                val currentNote = editingNote

                                saving = true
                                errorMessage = ""

                                scope.launch {

                                    try {

                                        if (currentNote == null) {

                                            noteDao.insertNote(
                                                NoteEntity(
                                                    title = savedTitle,
                                                    content = savedContent,
                                                    tag = savedTag
                                                )
                                            )

                                        } else {

                                            noteDao.updateNote(
                                                currentNote.copy(
                                                    title = savedTitle,
                                                    content = savedContent,
                                                    tag = savedTag
                                                )
                                            )
                                        }

                                        showDialog = false
                                        editingNote = null

                                    } catch (e: Exception) {

                                        errorMessage =
                                            "Ошибка сохранения заметки"

                                    } finally {
                                        saving = false
                                    }
                                }
                            }
                        }
                    ) {
                        Text(
                            if (saving)
                                "Сохранение..."
                            else
                                "Сохранить"
                        )
                    }
                },

                dismissButton = {

                    Row {

                        if (editingNote != null) {

                            TextButton(
                                enabled = !saving,
                                onClick = {
                                    showDeleteDialog = true
                                }
                            ) {
                                Text(
                                    "Удалить",
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        TextButton(
                            enabled = !saving,
                            onClick = {
                                showDialog = false
                                editingNote = null
                            }
                        ) {
                            Text("Отмена")
                        }
                    }
                }
            )
        }
    }
}