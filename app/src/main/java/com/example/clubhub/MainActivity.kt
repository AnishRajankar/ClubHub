package com.example.clubhub

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ClubHubTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    ClubHubApp()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        InboxSignals.changed()
    }
}

@Composable
private fun ClubHubTheme(content: @Composable () -> Unit) {
    val colors = lightColorScheme(
        primary = Color(0xFF315C77),
        onPrimary = Color.White,
        secondary = Color(0xFF547B78),
        tertiary = Color(0xFF82633D),
        background = Color(0xFFF6F7F8),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFEAF0F3),
        onSurface = Color(0xFF17232D),
        onSurfaceVariant = Color(0xFF53636E),
        error = Color(0xFFB3261E)
    )
    MaterialTheme(colorScheme = colors, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClubHubApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var groups by remember { mutableStateOf(Prefs.groups(context)) }
    var messages by remember { mutableStateOf<List<CapturedMessage>>(emptyList()) }
    var includeHandled by rememberSaveable { mutableStateOf(false) }
    val revision = InboxSignals.revision

    LaunchedEffect(revision, includeHandled) {
        groups = Prefs.groups(context)
        messages = withContext(Dispatchers.IO) {
            Store.get(context).inbox(includeHandled = true)
        }
    }

    fun refreshGroups() {
        groups = Prefs.groups(context)
        InboxSignals.changed()
    }

    fun updateHandled(messageId: Long, handled: Boolean) {
        scope.launch {
            withContext(Dispatchers.IO) { Store.get(context).markHandled(messageId, handled) }
            InboxSignals.changed()
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("ClubHub", fontWeight = FontWeight.Bold)
                        Text(
                            "Your campus communication hub",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Inbox, contentDescription = null) },
                    label = { Text("Inbox") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.PriorityHigh, contentDescription = null) },
                    label = { Text("Important") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.CalendarMonth, contentDescription = null) },
                    label = { Text("Calendar") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text("Clubs & setup") }
                )
            }
        }
    ) { innerPadding ->
        when (selectedTab) {
            0 -> InboxScreen(
                modifier = Modifier.padding(innerPadding),
                messages = messages,
                groups = groups,
                includeHandled = includeHandled,
                onIncludeHandledChange = { includeHandled = it },
                onToggleHandled = { id, handled -> updateHandled(id, handled) },
                onAddToCalendar = { openCalendarComposer(context, it) }
            )
            1 -> ImportantScreen(
                modifier = Modifier.padding(innerPadding),
                messages = messages.filter { it.important && !it.handled },
                onToggleHandled = { id, handled -> updateHandled(id, handled) },
                onAddToCalendar = { openCalendarComposer(context, it) }
            )
            2 -> CalendarSuggestionsScreen(
                modifier = Modifier.padding(innerPadding),
                messages = messages,
                onAddToCalendar = { openCalendarComposer(context, it) },
                onToggleHandled = { id, handled -> updateHandled(id, handled) }
            )
            else -> ClubsSetupScreen(
                modifier = Modifier.padding(innerPadding),
                groups = groups,
                onGroupsChanged = { refreshGroups() }
            )
        }
    }
}

@Composable
private fun InboxScreen(
    modifier: Modifier,
    messages: List<CapturedMessage>,
    groups: List<ClubGroup>,
    includeHandled: Boolean,
    onIncludeHandledChange: (Boolean) -> Unit,
    onToggleHandled: (Long, Boolean) -> Unit,
    onAddToCalendar: (CapturedMessage) -> Unit
) {
    var search by rememberSaveable { mutableStateOf("") }
    var selectedClub by rememberSaveable { mutableStateOf("All clubs") }
    // A club turns green once it has messages and every one of them is handled.
    val doneByClub = remember(messages) { messages.groupBy { it.clubName }.mapValues { entry -> entry.value.all { it.handled } } }
    val everythingDone = messages.isNotEmpty() && messages.all { it.handled }
    val filtered = messages.filter { message ->
        val handledMatch = includeHandled || !message.handled
        val clubMatch = selectedClub == "All clubs" || message.clubName == selectedClub
        val query = search.trim()
        val searchMatch = query.isBlank() ||
            message.body.contains(query, ignoreCase = true) ||
            message.sender.contains(query, ignoreCase = true) ||
            message.clubName.contains(query, ignoreCase = true) ||
            message.groupTitle.contains(query, ignoreCase = true)
        handledMatch && clubMatch && searchMatch
    }

    Column(modifier.fillMaxSize()) {
        NotificationAccessBanner()

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Your club inbox", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "${filtered.size} ${if (filtered.size == 1) "message" else "messages"} shown",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Handled", style = MaterialTheme.typography.labelSmall)
                Switch(checked = includeHandled, onCheckedChange = onIncludeHandledChange)
            }
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            singleLine = true,
            placeholder = { Text("Search messages, people or clubs") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
        )

        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = selectedClub == "All clubs",
                    onClick = { selectedClub = "All clubs" },
                    label = { Text(if (everythingDone) "✓ All clubs" else "All clubs") },
                    colors = if (everythingDone) doneChipColors() else FilterChipDefaults.filterChipColors()
                )
            }
            items(groups.map { it.clubName }.distinct()) { club ->
                val done = doneByClub[club] == true
                FilterChip(
                    selected = selectedClub == club,
                    onClick = { selectedClub = club },
                    label = { Text(if (done) "✓ $club" else club) },
                    colors = if (done) doneChipColors() else FilterChipDefaults.filterChipColors()
                )
            }
        }

        if (groups.isEmpty()) {
            EmptyState(
                title = "Add your first club",
                body = "Open Clubs & setup and enter the exact WhatsApp group title. ClubHub only stores messages from group titles you register."
            )
        } else if (filtered.isEmpty() && selectedClub == "All clubs") {
            EmptyState(
                title = "Your inbox is clear",
                body = "Captured messages from your registered groups will appear here. If you have just enabled access, send a new test message to one of those groups."
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (selectedClub != "All clubs") {
                    item(key = "club-summary") {
                        ClubSummaryCard(
                            clubName = selectedClub,
                            messages = messages.filter { it.clubName == selectedClub }
                        )
                    }
                    if (filtered.isEmpty()) {
                        item(key = "club-nothing-shown") {
                            Text(
                                "No messages to show with the current search or filter. Switch on Handled to see handled messages.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                items(filtered, key = { it.id }) { message ->
                    MessageCard(
                        message = message,
                        onToggleHandled = { onToggleHandled(message.id, !message.handled) },
                        onAddToCalendar = { onAddToCalendar(message) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportantScreen(
    modifier: Modifier,
    messages: List<CapturedMessage>,
    onToggleHandled: (Long, Boolean) -> Unit,
    onAddToCalendar: (CapturedMessage) -> Unit
) {
    Column(modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text("Needs your attention", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "Rule-based highlights. Always verify dates and instructions in the original WhatsApp chat.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (messages.isEmpty()) {
            EmptyState(
                title = "No priority messages yet",
                body = "Messages containing meeting, deadline, selection, registration, task, date, time or link patterns will appear here."
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages, key = { it.id }) { message ->
                    MessageCard(
                        message = message,
                        onToggleHandled = { onToggleHandled(message.id, !message.handled) },
                        onAddToCalendar = { onAddToCalendar(message) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarSuggestionsScreen(
    modifier: Modifier,
    messages: List<CapturedMessage>,
    onAddToCalendar: (CapturedMessage) -> Unit,
    onToggleHandled: (Long, Boolean) -> Unit
) {
    val now = System.currentTimeMillis()
    val events = messages
        .filter { it.eventAt != null && it.eventAt >= now }
        .sortedBy { it.eventAt }

    Column(modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text("Upcoming dates & times", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "Suggestions extracted from captured messages. Review the original WhatsApp message before adding an event.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (events.isEmpty()) {
            EmptyState(
                title = "No upcoming event suggestions",
                body = "When a club notification contains both a recognisable future date and a clock time, it will appear here."
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(events, key = { it.id }) { message ->
                    MessageCard(
                        message = message,
                        onToggleHandled = { onToggleHandled(message.id, !message.handled) },
                        onAddToCalendar = { onAddToCalendar(message) }
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageCard(
    message: CapturedMessage,
    onToggleHandled: () -> Unit,
    onAddToCalendar: () -> Unit
) {
    var showDetail by remember { mutableStateOf(false) }
    var bodyTruncated by remember { mutableStateOf(false) }
    if (showDetail) {
        MessageDetailDialog(
            message = message,
            onDismiss = { showDetail = false },
            onToggleHandled = onToggleHandled,
            onAddToCalendar = onAddToCalendar
        )
    }
    Card(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable { showDetail = true },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (message.important) Color(0xFFFFF7E7) else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(38.dp).clip(CircleShape)
                        .background(if (message.important) Color(0xFFFFE6B8) else MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (message.important) Icons.Default.PriorityHigh else Icons.Default.Groups,
                        contentDescription = null,
                        tint = if (message.important) Color(0xFF80520C) else MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(message.clubName, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${message.sender}  ·  ${formatTimestamp(message.receivedAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        message.category,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                message.body,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { bodyTruncated = it.hasVisualOverflow }
            )
            if (bodyTruncated) {
                Text(
                    "Tap to read the full message",
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                "Group: ${message.groupTitle}",
                modifier = Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (message.eventAt != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Event, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(7.dp))
                    Text(
                        "Possible event: ${formatTimestamp(message.eventAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onAddToCalendar) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Calendar")
                    }
                }
            }

            HorizontalDivider(Modifier.padding(top = 10.dp, bottom = 4.dp), color = MaterialTheme.colorScheme.surfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onToggleHandled) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(if (message.handled) "Move back to inbox" else "Mark handled")
                }
            }
        }
    }
}

@Composable
private fun MessageDetailDialog(
    message: CapturedMessage,
    onDismiss: () -> Unit,
    onToggleHandled: () -> Unit,
    onAddToCalendar: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(16.dp).heightIn(max = 640.dp),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(message.clubName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "${message.sender}  ·  ${formatTimestamp(message.receivedAt)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(50)) {
                        Text(
                            message.category,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                Text(
                    "Group: ${message.groupTitle}",
                    modifier = Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.surfaceVariant)

                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    SelectionContainer {
                        Text(message.body, style = MaterialTheme.typography.bodyLarge)
                    }
                    if (message.eventAt != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Event, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(7.dp))
                            Text(
                                "Possible event: ${formatTimestamp(message.eventAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onAddToCalendar) { Text("Calendar") }
                        }
                    }
                }

                HorizontalDivider(Modifier.padding(top = 12.dp, bottom = 4.dp), color = MaterialTheme.colorScheme.surfaceVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Close") }
                    TextButton(onClick = {
                        onToggleHandled()
                        onDismiss()
                    }) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(if (message.handled) "Move back to inbox" else "Mark handled")
                    }
                }
            }
        }
    }
}

@Composable
private fun doneChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = Color(0xFFD7F2DA),
    labelColor = Color(0xFF0F3B1C),
    selectedContainerColor = Color(0xFF8FD99A),
    selectedLabelColor = Color(0xFF0B2E14)
)

@Composable
private fun ClubsSetupScreen(
    modifier: Modifier,
    groups: List<ClubGroup>,
    onGroupsChanged: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var clubName by rememberSaveable { mutableStateOf("") }
    var groupTitle by rememberSaveable { mutableStateOf("") }
    var keywordMode by rememberSaveable { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    var autoDismiss by remember { mutableStateOf(Prefs.autoDismiss(context)) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Set up your watchlist", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "Add one entry per WhatsApp group, or one keyword to cover every group whose title contains it. You can put several entries under the same club label.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item { NotificationAccessCard() }
        item { CaptureDiagnosticsCard() }
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Register a WhatsApp group", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = clubName,
                        onValueChange = { clubName = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Club / organisation label (optional)") },
                        placeholder = { Text("Leave blank to use the group title") }
                    )
                    OutlinedTextField(
                        value = groupTitle,
                        onValueChange = { groupTitle = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(if (keywordMode) "Keyword (part of the group title)" else "Exact WhatsApp group title") },
                        placeholder = { Text(if (keywordMode) "Robotics" else "Robotics Core Team 2026") }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !keywordMode,
                            onClick = { keywordMode = false },
                            label = { Text("Exact title") }
                        )
                        FilterChip(
                            selected = keywordMode,
                            onClick = { keywordMode = true },
                            label = { Text("Keyword") }
                        )
                    }
                    formError?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    Text(
                        if (keywordMode) "Keyword mode: every WhatsApp group whose title contains this word is captured under the label above. For example, the keyword Robotics also catches Robotics Club Events and Chill Robotics. Capitalisation is ignored and it can match inside longer words. Use at least 3 characters. If a group also has an exact entry, the exact entry wins; otherwise the longest matching keyword wins." else "The exact WhatsApp group title is required for matching. The club / organisation label is optional: use it to group several chats under one club, or leave it blank for a standalone group (its group title will be used as the label). Matching ignores capitalisation and repeated spaces, but does not use partial-name matching.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            formError = null
                            val cleanTitle = groupTitle.trim()
                            // The display label is optional. A standalone WhatsApp group
                            // uses its own exact group title as the ClubHub label.
                            val cleanClub = clubName.trim().ifBlank { cleanTitle }
                            if (cleanTitle.isNotBlank()) {
                                val existing = Prefs.groups(context)
                                val duplicate = existing.any {
                                    Prefs.normalizeGroupTitle(it.groupTitle) == Prefs.normalizeGroupTitle(cleanTitle)
                                }
                                if (keywordMode && cleanTitle.length < 3) {
                                    formError = "Use at least 3 characters for a keyword."
                                } else if (duplicate) {
                                    formError = "That title or keyword is already registered."
                                } else {
                                    Prefs.saveGroups(context, existing + ClubGroup(
                                            clubName = cleanClub,
                                            groupTitle = cleanTitle,
                                            matchMode = if (keywordMode) MatchMode.KEYWORD else MatchMode.EXACT
                                        ))
                                    clubName = ""
                                    groupTitle = ""
                                    onGroupsChanged()
                                }
                            }
                        },
                        enabled = groupTitle.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Add group")
                    }
                }
            }
        }
        item {
            Text("Registered groups (${groups.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        if (groups.isEmpty()) {
            item {
                Text("No groups registered yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(groups, key = { it.id }) { group ->
                Card(shape = RoundedCornerShape(14.dp)) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(group.clubName, fontWeight = FontWeight.SemiBold)
                            if (!group.clubName.equals(group.groupTitle, ignoreCase = true) || group.matchMode == MatchMode.KEYWORD) {
                                Text(
                                    if (group.matchMode == MatchMode.KEYWORD) "Keyword: ${group.groupTitle}" else group.groupTitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(onClick = {
                            Prefs.saveGroups(context, Prefs.groups(context).filterNot { it.id == group.id })
                            onGroupsChanged()
                        }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Remove group")
                        }
                    }
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Notification tray", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Auto-dismiss captured club notifications", fontWeight = FontWeight.Medium)
                            Text(
                                "OFF by default. When enabled, ClubHub dismisses an individual matching notification only after its message data has been saved locally.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = autoDismiss,
                            onCheckedChange = {
                                autoDismiss = it
                                Prefs.setAutoDismiss(context, it)
                            }
                        )
                    }
                    Text(
                        "This does not delete WhatsApp messages or mark chats as read. Group summary notifications are intentionally not dismissed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Privacy & troubleshooting", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("• No INTERNET permission is requested.\n• Message data is stored in this app's private local database.\n• Only WhatsApp and WhatsApp Business notifications are considered.\n• Only exact registered group-title matches are stored.\n• Notifications that have no readable message preview cannot be reconstructed.", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(
                        onClick = { openNotificationAccessSettings(context) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Open notification access settings")
                    }
                    TextButton(onClick = { showDeleteDialog = true }, modifier = Modifier.align(Alignment.End)) {
                        Text("Delete all captured messages")
                    }
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete all captured messages?") },
            text = { Text("This permanently clears ClubHub's local message history. It does not delete anything from WhatsApp.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    scope.launch {
                        withContext(Dispatchers.IO) { Store.get(context).deleteAll() }
                        InboxSignals.changed()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun NotificationAccessBanner() {
    val context = LocalContext.current
    val enabled = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    if (!enabled) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFFE9E6)),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(Modifier.padding(14.dp)) {
                Text("Notification access is turned off", fontWeight = FontWeight.SemiBold, color = Color(0xFF84251D))
                Text("ClubHub cannot capture new WhatsApp notifications until you enable access.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { openNotificationAccessSettings(context) }) { Text("Enable notification access") }
            }
        }
    }
}

@Composable
private fun NotificationAccessCard() {
    val context = LocalContext.current
    val enabled = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (enabled) Color(0xFFE8F4EC) else Color(0xFFFFF1DC)
        )
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.NotificationsActive,
                contentDescription = null,
                tint = if (enabled) Color(0xFF28613B) else Color(0xFF855A18),
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (enabled) "Notification access is enabled" else "Notification access is not enabled", fontWeight = FontWeight.SemiBold)
                Text(
                    if (enabled) "The listener is authorised. Send a new message to a registered club group to test capture."
                    else "Android must explicitly authorise ClubHub before it can read notification previews.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            TextButton(onClick = { openNotificationAccessSettings(context) }) { Text("Open") }
        }
    }
}

@Composable
private fun EmptyState(title: String, body: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Inbox, contentDescription = null, modifier = Modifier.size(30.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun openNotificationAccessSettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}

private fun openCalendarComposer(context: Context, message: CapturedMessage) {
    val begin = message.eventAt ?: return
    val title = "${message.clubName}: ${message.category}"
    val description = "From WhatsApp group: ${message.groupTitle}\nSender: ${message.sender}\n\n${message.body}"
    val intent = Intent(Intent.ACTION_INSERT).apply {
        data = CalendarContract.Events.CONTENT_URI
        putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
        putExtra(CalendarContract.EXTRA_EVENT_END_TIME, begin + 60L * 60L * 1000L)
        putExtra(CalendarContract.Events.TITLE, title)
        putExtra(CalendarContract.Events.DESCRIPTION, description)
    }
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun formatTimestamp(timestamp: Long): String =
    SimpleDateFormat("EEE, d MMM · h:mm a", Locale.getDefault()).format(Date(timestamp))
