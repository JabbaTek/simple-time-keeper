package com.example.simpletimekeeper

import android.app.DatePickerDialog
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import kotlin.math.ceil

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val repository = TimeEntryRepository(TimeKeeperDatabase(this))

        setContent {
            MaterialTheme {
                TimeKeeperApp(repository = repository)
            }
        }
    }
}

data class TimeEntry(
    val id: Long,
    val entryDate: LocalDate,
    val durationMinutes: Int,
    val description: String,
)

class TimeKeeperDatabase(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_NAME (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                entry_date TEXT NOT NULL,
                duration_minutes INTEGER NOT NULL,
                description TEXT NOT NULL
            )
            """.trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    companion object {
        private const val DATABASE_NAME = "simple_time_keeper.db"
        private const val DATABASE_VERSION = 1
        const val TABLE_NAME = "time_entries"
    }
}

class TimeEntryRepository(private val database: TimeKeeperDatabase) {
    fun insert(entryDate: LocalDate, durationMinutes: Int, description: String) {
        val values = ContentValues().apply {
            put("entry_date", entryDate.toString())
            put("duration_minutes", durationMinutes)
            put("description", description.trim())
        }

        database.writableDatabase.insert(TimeKeeperDatabase.TABLE_NAME, null, values)
    }

    fun delete(entryId: Long) {
        database.writableDatabase.delete(
            TimeKeeperDatabase.TABLE_NAME,
            "id = ?",
            arrayOf(entryId.toString()),
        )
    }

    fun getEntriesForMonth(yearMonth: YearMonth): List<TimeEntry> {
        val monthStart = yearMonth.atDay(1).toString()
        val monthEnd = yearMonth.atEndOfMonth().toString()
        val entries = mutableListOf<TimeEntry>()

        database.readableDatabase.query(
            TimeKeeperDatabase.TABLE_NAME,
            arrayOf("id", "entry_date", "duration_minutes", "description"),
            "entry_date BETWEEN ? AND ?",
            arrayOf(monthStart, monthEnd),
            null,
            null,
            "entry_date DESC, id DESC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                entries += TimeEntry(
                    id = cursor.getLong(0),
                    entryDate = LocalDate.parse(cursor.getString(1)),
                    durationMinutes = cursor.getInt(2),
                    description = cursor.getString(3),
                )
            }
        }

        return entries
    }
}

private enum class AppScreen(val title: String) {
    TIMER("Timer"),
    MANUAL("Manual Entry"),
    HISTORY("Monthly Activity"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeKeeperApp(repository: TimeEntryRepository) {
    var selectedScreen by rememberSaveable { mutableStateOf(AppScreen.TIMER) }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Simple Time Keeper") })
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            TabRow(selectedTabIndex = selectedScreen.ordinal) {
                AppScreen.entries.forEach { screen ->
                    Tab(
                        selected = selectedScreen == screen,
                        onClick = { selectedScreen = screen },
                        text = { Text(screen.title) },
                    )
                }
            }

            when (selectedScreen) {
                AppScreen.TIMER -> TimerScreen(repository)
                AppScreen.MANUAL -> ManualEntryScreen(repository)
                AppScreen.HISTORY -> MonthlyEntriesScreen(repository)
            }
        }
    }
}

@Composable
private fun TimerScreen(repository: TimeEntryRepository) {
    val context = LocalContext.current
    var startTimeMillis by rememberSaveable { mutableStateOf<Long?>(null) }
    var elapsedMillis by remember { mutableLongStateOf(0L) }
    var pendingDurationMinutes by rememberSaveable { mutableStateOf<Int?>(null) }
    var description by rememberSaveable { mutableStateOf("") }
    var saveMessage by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(startTimeMillis) {
        while (startTimeMillis != null) {
            elapsedMillis = System.currentTimeMillis() - (startTimeMillis ?: 0L)
            delay(1_000)
        }
    }

    val isRunning = startTimeMillis != null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "Automatic Timer",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = if (isRunning) {
                "Timer running: ${formatDuration(elapsedMillis)}"
            } else {
                "Tap Start to begin a new timekeeping event."
            },
            style = MaterialTheme.typography.bodyLarge,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = {
                    startTimeMillis = System.currentTimeMillis()
                    elapsedMillis = 0L
                    saveMessage = ""
                },
                enabled = !isRunning,
            ) {
                Text("Start")
            }

            Button(
                onClick = {
                    val startedAt = startTimeMillis ?: return@Button
                    val endedAt = System.currentTimeMillis()
                    val durationMinutes = maxOf(1, ceil((endedAt - startedAt) / 60_000.0).toInt())
                    pendingDurationMinutes = durationMinutes
                    startTimeMillis = null
                    elapsedMillis = 0L
                    saveMessage = ""
                },
                enabled = isRunning,
            ) {
                Text("Stop")
            }
        }

        if (saveMessage.isNotBlank()) {
            Text(
                text = saveMessage,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }

    if (pendingDurationMinutes != null) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Save Timed Activity") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Duration: ${pendingDurationMinutes} minute(s)")
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Activity description") },
                        minLines = 3,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val duration = pendingDurationMinutes ?: return@TextButton
                        val trimmedDescription = description.trim()
                        if (trimmedDescription.isBlank()) {
                            saveMessage = "Please add a description before saving."
                            return@TextButton
                        }

                        repository.insert(LocalDate.now(), duration, trimmedDescription)
                        pendingDurationMinutes = null
                        description = ""
                        saveMessage = "Timed activity saved."
                        Toast.makeText(context, "Activity saved", Toast.LENGTH_SHORT).show()
                    },
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingDurationMinutes = null
                        description = ""
                    },
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun ManualEntryScreen(repository: TimeEntryRepository) {
    val context = LocalContext.current
    var dateText by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var durationText by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "Manual Entry",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text("Save an activity directly without using the timer.")

        DateField(
            label = "Date",
            value = dateText,
            onValueChange = {
                dateText = it
                message = ""
            },
        )

        OutlinedTextField(
            value = durationText,
            onValueChange = {
                durationText = it.filter(Char::isDigit)
                message = ""
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Duration in minutes") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
        )

        OutlinedTextField(
            value = description,
            onValueChange = {
                description = it
                message = ""
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Description") },
            minLines = 3,
        )

        Button(
            onClick = {
                val parsedDate = parseIsoDate(dateText)
                val parsedDuration = durationText.toIntOrNull()
                val trimmedDescription = description.trim()

                when {
                    parsedDate == null -> message = "Enter a valid date in YYYY-MM-DD format."
                    parsedDuration == null || parsedDuration <= 0 -> {
                        message = "Duration must be a whole number greater than zero."
                    }
                    trimmedDescription.isBlank() -> message = "Description is required."
                    else -> {
                        repository.insert(parsedDate, parsedDuration, trimmedDescription)
                        durationText = ""
                        description = ""
                        message = "Manual entry saved."
                        Toast.makeText(context, "Manual entry saved", Toast.LENGTH_SHORT).show()
                    }
                }
            },
        ) {
            Text("Save")
        }

        if (message.isNotBlank()) {
            Text(
                text = message,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MonthlyEntriesScreen(repository: TimeEntryRepository) {
    var yearText by rememberSaveable { mutableStateOf(LocalDate.now().year.toString()) }
    var monthText by rememberSaveable { mutableStateOf(LocalDate.now().monthValue.toString()) }
    val entries = remember { mutableStateListOf<TimeEntry>() }
    var message by rememberSaveable { mutableStateOf("") }
    var entryPendingDelete by remember { mutableStateOf<TimeEntry?>(null) }

    fun loadEntries() {
        val year = yearText.toIntOrNull()
        val month = monthText.toIntOrNull()

        if (year == null || month == null || month !in 1..12) {
            message = "Enter a valid year and month."
            entries.clear()
            return
        }

        val yearMonth = YearMonth.of(year, month)
        entries.clear()
        entries.addAll(repository.getEntriesForMonth(yearMonth))
        message = if (entries.isEmpty()) {
            "No entries found for ${yearMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy"))}."
        } else {
            "Long press an entry to delete it."
        }
    }

    LaunchedEffect(Unit) {
        loadEntries()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "Monthly Activity",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = monthText,
                onValueChange = {
                    monthText = it.filter(Char::isDigit)
                    message = ""
                },
                modifier = Modifier.weight(1f),
                label = { Text("Month") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
            )
            OutlinedTextField(
                value = yearText,
                onValueChange = {
                    yearText = it.filter(Char::isDigit)
                    message = ""
                },
                modifier = Modifier.weight(1f),
                label = { Text("Year") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
            )
        }

        Button(onClick = { loadEntries() }) {
            Text("Load")
        }

        if (message.isNotBlank()) {
            Text(
                text = message,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        Card(
            modifier = Modifier.fillMaxSize(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            ),
        ) {
            if (entries.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("No activity entries to show.")
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(entries, key = { it.id }) { entry ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {},
                                    onLongClick = { entryPendingDelete = entry },
                                )
                                .padding(16.dp),
                        ) {
                            Text(
                                text = entry.description,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Date: ${entry.entryDate}")
                            Text("Duration: ${entry.durationMinutes} minute(s)")
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    if (entryPendingDelete != null) {
        AlertDialog(
            onDismissRequest = { entryPendingDelete = null },
            title = { Text("Delete Entry") },
            text = {
                Text("Delete '${entryPendingDelete?.description}' from the activity list?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val entry = entryPendingDelete ?: return@TextButton
                        repository.delete(entry.id)
                        entryPendingDelete = null
                        loadEntries()
                        message = "Entry deleted."
                    },
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { entryPendingDelete = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun DateField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
) {
    val context = LocalContext.current
    val parsedDate = parseIsoDate(value) ?: LocalDate.now()

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            label = { Text(label) },
            singleLine = true,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Button(
            onClick = {
                DatePickerDialog(
                    context,
                    { _, year, month, dayOfMonth ->
                        onValueChange(LocalDate.of(year, month + 1, dayOfMonth).toString())
                    },
                    parsedDate.year,
                    parsedDate.monthValue - 1,
                    parsedDate.dayOfMonth,
                ).show()
            },
        ) {
            Text("Pick")
        }
    }
}

private fun parseIsoDate(text: String): LocalDate? =
    try {
        LocalDate.parse(text)
    } catch (_: DateTimeParseException) {
        null
    }

private fun formatDuration(durationMillis: Long): String {
    val totalSeconds = durationMillis / 1_000
    val hours = totalSeconds / 3_600
    val minutes = (totalSeconds % 3_600) / 60
    val seconds = totalSeconds % 60

    return if (hours > 0) {
        String.format("%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}
