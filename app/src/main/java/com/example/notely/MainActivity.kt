package com.example.notely

import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import kotlinx.coroutines.CancellationException
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.example.notely.ui.theme.NotelyTheme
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
    private val exporter by viewModels<ExportViewModel>()
    private val draft by viewModels<NoteDraftViewModel>()

    override fun onStop() {
        draft.flush(NotelyDatabase.getDatabase(this).noteDao())
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val database = NotelyDatabase.getDatabase(this)
        val noteDao = database.noteDao()

        setContent {
            NotelyApp(noteDao, draft, exporter)
        }
    }
}

private fun NoteEntity.matchesSearch(query: String): Boolean =
    title.contains(query, ignoreCase = true) ||
        content.contains(query, ignoreCase = true) ||
        "#$tag".contains(query, ignoreCase = true)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotelyApp(noteDao: NoteDao, draft: NoteDraftViewModel, exporter: ExportViewModel) {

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
    val saving = draft.busy
    val editingNote = draft.current
    val errorMessage = draft.error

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

    val notes = remember(allNotes, search) {
        if (search.isBlank()) allNotes else allNotes.filter { it.matchesSearch(search) }
    }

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
    val snackbarHostState = remember { SnackbarHostState() }

    val context = LocalContext.current
    var exportId by rememberSaveable { mutableStateOf<Int?>(null) }
    val createFile = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) exporter.write(context.contentResolver, uri, noteDao, exportId)
    }
    fun export(note: NoteEntity?) {
        exportId = note?.id
        try {
            createFile.launch(if (note == null) "Notely.txt" else "Заметка-${note.id}.txt")
        } catch (e: android.content.ActivityNotFoundException) {
            exporter.message = "Не удалось открыть выбор файла"
        }
    }
    LaunchedEffect(exporter.message) {
        if (exporter.message.isNotEmpty()) {
            snackbarHostState.showSnackbar(exporter.message)
            exporter.message = ""
        }
    }

    NotelyTheme {

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            "Notely",
                            fontWeight = FontWeight.Bold
                        )
                    },
                    actions = {
                        TextButton(
                            enabled = allNotes.isNotEmpty() && !exporter.writing,
                            onClick = { export(null) }
                        ) { Text("Все в TXT") }
                    }
                )
            },

            floatingActionButton = {
                FloatingActionButton(
                    modifier = Modifier.semantics { contentDescription = "Создать заметку" },
                    onClick = {
                        draft.open(null)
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

                if (filteredNotes.isEmpty()) {
                    Text(
                        when {
                            search.isNotBlank() -> "По запросу ничего не найдено"
                            allNotes.isEmpty() -> "Заметок пока нет. Нажми «+», чтобы создать первую."
                            showFavorites && selectedTag == null -> "В избранном пока нет заметок"
                            else -> "Нет заметок с выбранными фильтрами"
                        }
                    )
                }

                LazyColumn(
                    contentPadding = PaddingValues(bottom = 80.dp),
                    modifier = Modifier.weight(1f),
                    verticalArrangement =
                        Arrangement.spacedBy(10.dp)
                ) {

                    items(filteredNotes, key = { it.id }) { note ->

                        Card(
                            onClick = {
                                draft.open(note)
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

                                    Box {
                                        var expanded by remember { mutableStateOf(false) }
                                        IconButton(
                                            modifier = Modifier.semantics { contentDescription = "Действия с заметкой" },
                                            onClick = { expanded = true }
                                        ) { Text("⋮", fontSize = 24.sp) }
                                        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                                            DropdownMenuItem(
                                                text = { Text("Поделиться") },
                                                onClick = {
                                                    expanded = false
                                                    try {
                                                        context.share(note)
                                                    } catch (e: RuntimeException) {
                                                        exporter.message = "Не удалось отправить заметку"
                                                    }
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Сохранить в TXT") },
                                                enabled = !exporter.writing,
                                                onClick = {
                                                    expanded = false
                                                    export(note)
                                                }
                                            )
                                        }
                                    }
                                    IconButton(
                                        modifier = Modifier.semantics {
                                            contentDescription = if (note.isFavorite)
                                                "Убрать из избранного" else "Добавить в избранное"
                                        },
                                        onClick = {
                                            scope.launch {
                                                val updated = try {
                                                    noteDao.toggleFavorite(note.id) > 0
                                                } catch (e: CancellationException) {
                                                    throw e
                                                } catch (e: Exception) {
                                                    false
                                                }
                                                if (!updated) {
                                                    snackbarHostState.showSnackbar(
                                                        "Не удалось обновить избранное"
                                                    )
                                                }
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

        if (draft.confirming) {
            AlertDialog(
                onDismissRequest = {
                    if (!saving) {
                        draft.confirming = false
                        draft.flush(noteDao)
                    }
                },
                title = { Text("Удаление заметки") },
                text = { Text("Удалить заметку? Восстановить её не получится.") },
                confirmButton = {
                    TextButton(
                        enabled = !saving,
                        onClick = {
                            draft.delete(noteDao)
                        }
                    ) {
                        Text("Удалить", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !saving,
                        onClick = { draft.confirming = false; draft.flush(noteDao) }
                    ) { Text("Отмена") }
                }
            )
        } else if (draft.visible) {

            AlertDialog(

                onDismissRequest = {
                    if (!saving) {
                        if (draft.title.isBlank() || draft.content.isBlank()) {
                            draft.cancel(noteDao)
                        } else {
                            draft.flush(noteDao, close = true)
                        }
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

                    Column(Modifier.verticalScroll(rememberScrollState())) {

                        OutlinedTextField(
                            value = draft.title,
                            onValueChange = {
                                draft.title = it
                                draft.changed(noteDao)
                            },
                            label = { Text("Название") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        Spacer(Modifier.height(8.dp))

                        OutlinedTextField(
                            value = draft.content,
                            onValueChange = {
                                draft.content = it
                                draft.changed(noteDao)
                            },
                            label = { Text("Текст заметки") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 3
                        )

                        Spacer(Modifier.height(8.dp))

                        OutlinedTextField(
                            value = draft.tag,
                            onValueChange = {
                                draft.tag = it
                                draft.changed(noteDao)
                            },
                            label = { Text("Тег") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        Text(
                            if (draft.saved) "Сохранено автоматически"
                            else "Автосохранение после ввода названия и текста",
                            style = MaterialTheme.typography.bodySmall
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

                            draft.flush(noteDao, close = true)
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
                                    draft.confirming = true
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
                                if (draft.canUndo) draft.cancel(noteDao)
                                else draft.flush(noteDao, close = true)
                            }
                        ) {
                            Text(if (draft.canUndo) "Отмена" else "Закрыть")
                        }
                    }
                }
            )
        }
    }
}
