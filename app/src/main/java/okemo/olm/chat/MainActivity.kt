package com.example.aichat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import java.util.*

// --- Models ---

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val isUser: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

data class ChatSession(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New Chat",
    val messages: List<ChatMessage> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)

// --- ViewModel ---

class ChatViewModel : ViewModel() {
    // Session Management
    var sessions = mutableStateListOf<ChatSession>(ChatSession())
    var currentSessionId by mutableStateOf(sessions[0].id)

    // App Settings
    var temperature by mutableFloatStateOf(0.7f)
    var isWebSearchEnabled by mutableStateOf(false)
    var isLoading by mutableStateOf(false)
    var selectedAccentColor by mutableStateOf<Color?>(null) // null for Dynamic/Auto

    val currentSession: ChatSession
        get() = sessions.find { it.id == currentSessionId } ?: sessions[0]

    fun createNewSession() {
        val newSession = ChatSession()
        sessions.add(0, newSession)
        currentSessionId = newSession.id
    }

    fun deleteSession(id: String) {
        if (sessions.size > 1) {
            val index = sessions.indexOfFirst { it.id == id }
            sessions.removeAt(index)
            if (currentSessionId == id) {
                currentSessionId = sessions[0].id
            }
        } else {
            // Just clear the current one if it's the last one
            val index = sessions.indexOfFirst { it.id == id }
            sessions[index] = ChatSession(id = id)
        }
    }

    fun sendMessage(text: String) {
        if (text.isBlank()) return

        val userMsg = ChatMessage(text = text, isUser = true)
        updateCurrentSession(userMsg)
        generateAIResponse(text)
    }

    fun regenerateMessage(index: Int) {
        val session = currentSession
        val history = session.messages.toMutableList()
        if (index < history.size) {
            val lastUserPrompt = history[index - 1].text
            // Remove everything from the AI response onwards
            val newHistory = history.subList(0, index)
            val updatedSession = session.copy(messages = newHistory)
            val sessionIndex = sessions.indexOfFirst { it.id == currentSessionId }
            sessions[sessionIndex] = updatedSession
            generateAIResponse(lastUserPrompt)
        }
    }

    private fun updateCurrentSession(newMessage: ChatMessage) {
        val index = sessions.indexOfFirst { it.id == currentSessionId }
        if (index != -1) {
            val current = sessions[index]
            val newMessages = current.messages + newMessage
            val newTitle = if (current.messages.isEmpty()) {
                if (newMessage.text.length > 25) newMessage.text.take(22) + "..." else newMessage.text
            } else current.title

            sessions[index] = current.copy(messages = newMessages, title = newTitle)
        }
    }

    private fun generateAIResponse(userPrompt: String) {
        isLoading = true
        // Mocking logic to mirror the web OLM logic
        val response = when {
            userPrompt.contains("hello", true) -> "Hello! I'm OLM North Star. How can I assist you today?"
            userPrompt.contains("math", true) -> "Sure, the quadratic formula is: \n\n $$x = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}$$ \n\n Anything else?"
            isWebSearchEnabled -> "Browsing the web for: '$userPrompt'... Found relevant information regarding your query."
            else -> "I've synthesized a response based on your prompt with a temperature of ${String.format("%.2f", temperature)}."
        }

        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            updateCurrentSession(ChatMessage(text = response, isUser = false))
            isLoading = false
        }, 1200)
    }
}

// --- UI Components ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(viewModel: ChatViewModel = viewModel()) {
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            SidebarContent(viewModel, drawerState)
        }
    ) {
        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "Menu")
                        }
                    },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("OLM North Star", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                    },
                    actions = {
                        IconButton(onClick = { viewModel.createNewSession() }) {
                            Icon(Icons.Default.Add, contentDescription = "New Chat")
                        }
                    }
                )
            }
        ) { padding ->
            Column(modifier = Modifier.padding(padding).fillMaxSize()) {
                val messages = viewModel.currentSession.messages

                if (messages.isEmpty()) {
                    WelcomeState(onPromptClick = { viewModel.sendMessage(it) })
                } else {
                    MessageList(viewModel)
                }

                ChatInputArea(viewModel)
            }
        }
    }
}

@Composable
fun SidebarContent(viewModel: ChatViewModel, drawerState: DrawerState) {
    val scope = rememberCoroutineScope()
    ModalDrawerSheet(modifier = Modifier.width(300.dp)) {
        Text("Sessions", modifier = Modifier.padding(24.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

        LazyColumn(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
            items(viewModel.sessions) { session ->
                NavigationDrawerItem(
                    label = { Text(session.title, maxLines = 1) },
                    selected = viewModel.currentSessionId == session.id,
                    onClick = {
                        viewModel.currentSessionId = session.id
                        scope.launch { drawerState.close() }
                    },
                    icon = { Icon(Icons.Default.ChatBubbleOutline, null, modifier = Modifier.size(18.dp)) },
                    badge = {
                        if (viewModel.sessions.size > 1) {
                            IconButton(onClick = { viewModel.deleteSession(session.id) }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.DeleteOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    shape = RoundedCornerShape(16.dp)
                )
                Spacer(Modifier.height(4.dp))
            }
        }

        Divider(modifier = Modifier.padding(vertical = 8.dp))

        // Settings Section
        Column(modifier = Modifier.padding(20.dp)) {
            Text("AI CONFIG", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Temp: ${String.format("%.2f", viewModel.temperature)}", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = viewModel.temperature,
                    onValueChange = { viewModel.temperature = it },
                    modifier = Modifier.padding(start = 12.dp)
                )
            }

            Spacer(Modifier.height(16.dp))
            Text("ACCENT COLOR", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AccentDot(null, viewModel) // Auto
                AccentDot(Color(0xFF3B82F6), viewModel) // Blue
                AccentDot(Color(0xFF10B981), viewModel) // Emerald
                AccentDot(Color(0xFFF43F5E), viewModel) // Rose
            }
        }
    }
}

@Composable
fun AccentDot(color: Color?, viewModel: ChatViewModel) {
    val isSelected = viewModel.selectedAccentColor == color
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(color ?: MaterialTheme.colorScheme.outline)
            .clickable { viewModel.selectedAccentColor = color }
            .padding(2.dp)
    ) {
        if (isSelected) {
            Box(Modifier.fillMaxSize().clip(CircleShape).background(Color.White.copy(alpha = 0.5f)))
        }
    }
}

@Composable
fun WelcomeState(onPromptClick: (String) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("How can I help today?", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(32.dp))

        val prompts = listOf(
            "Write a drama about a toaster" to Icons.Default.Kitchen,
            "The moon is Swiss cheese?" to Icons.Default.Brightness3,
            "Explain Inception with emojis" to Icons.Default.Face,
            "Film noir cake recipe" to Icons.Default.MenuBook
        )

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            prompts.forEach { (text, icon) ->
                Surface(
                    onClick = { onPromptClick(text) },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text(text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
fun MessageList(viewModel: ChatViewModel) {
    val listState = rememberLazyListState()
    LaunchedEffect(viewModel.currentSession.messages.size) {
        if (viewModel.currentSession.messages.isNotEmpty()) {
            listState.animateScrollToItem(viewModel.currentSession.messages.size - 1)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth().weight(1f),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(viewModel.currentSession.messages.zip(viewModel.currentSession.messages.indices)) { (msg, index) ->
            ChatBubble(msg, onRegenerate = { viewModel.regenerateMessage(index) })
        }
        if (viewModel.isLoading) {
            item {
                Box(Modifier.fillMaxWidth().padding(8.dp)) {
                    CircularProgressIndicator(Modifier.size(20.dp).align(Alignment.CenterStart), strokeWidth = 2.dp)
                }
            }
        }
    }
}

@Composable
fun ChatBubble(message: ChatMessage, onRegenerate: () -> Unit) {
    val context = LocalContext.current
    val isUser = message.isUser
    val alignment = if (isUser) Alignment.End else Alignment.Start

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = alignment) {
        Surface(
            color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
            shape = if (isUser) RoundedCornerShape(20.dp, 20.dp, 4.dp, 20.dp) else RoundedCornerShape(20.dp, 20.dp, 20.dp, 4.dp)
        ) {
            Text(
                text = message.text,
                modifier = Modifier.padding(14.dp),
                color = if (isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
            )
        }

        if (!isUser) {
            Row(modifier = Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    "COPY",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("AI Response", message.text))
                    }
                )
                Text(
                    "REGEN",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { onRegenerate() }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatInputArea(viewModel: ChatViewModel) {
    var text by remember { mutableStateOf("") }

    Surface(tonalElevation = 4.dp, shadowElevation = 8.dp) {
        Row(
            modifier = Modifier.padding(16.dp).navigationBarsPadding().imePadding(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { viewModel.isWebSearchEnabled = !viewModel.isWebSearchEnabled },
                modifier = Modifier.background(
                    if (viewModel.isWebSearchEnabled) MaterialTheme.colorScheme.primary else Color.Transparent,
                    CircleShape
                )
            ) {
                Icon(
                    Icons.Default.Language,
                    null,
                    tint = if (viewModel.isWebSearchEnabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.outline
                )
            }

            Spacer(Modifier.width(8.dp))

            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Message OLM...") },
                shape = RoundedCornerShape(24.dp),
                maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                colors = TextFieldDefaults.outlinedTextFieldColors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                )
            )

            Spacer(Modifier.width(8.dp))

            FloatingActionButton(
                onClick = { if (text.isNotBlank()) { viewModel.sendMessage(text); text = "" } },
                containerColor = MaterialTheme.colorScheme.primary,
                shape = CircleShape,
                elevation = FloatingActionButtonDefaults.elevation(0.dp)
            ) {
                Icon(Icons.Default.ArrowUpward, null)
            }
        }
    }
}

// --- Entry Point ---

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val viewModel: ChatViewModel = viewModel()
            val colorScheme = when {
                viewModel.selectedAccentColor != null -> darkColorScheme(primary = viewModel.selectedAccentColor!!)
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_codes.S -> dynamicDarkColorScheme(this)
                else -> darkColorScheme()
            }

            MaterialTheme(colorScheme = colorScheme) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    ChatScreen(viewModel)
                }
            }
        }
    }
}