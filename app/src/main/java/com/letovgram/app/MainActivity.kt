package com.letovgram.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Email
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val Black = Color(0xFF080808)
private val SurfaceDark = Color(0xFF151515)
private val Red = Color(0xFFE00025)
private val Chrome = Color(0xFFC6C6C6)
private val Muted = Color(0xFF888888)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { LetovTheme { LetovApp() } }
    }
}

@Composable
private fun LetovTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Red, secondary = Chrome, background = Black,
            surface = SurfaceDark, onPrimary = Color.White,
            onBackground = Color.White, onSurface = Color.White
        ),
        content = content
    )
}

@Serializable data class Profile(
    val id: String,
    val username: String,
    val display_name: String? = null,
    val bio: String? = null
)
@Serializable data class MessageRow(
    val id: String,
    val chat_id: String,
    val sender_id: String,
    val body: String,
    val created_at: String
)
@Serializable data class SendMessage(
    val chat_id: String,
    val sender_id: String,
    val body: String
)
@Serializable data class CreateChatArgs(val target_username: String)

@Composable
private fun LetovApp() {
    val scope = rememberCoroutineScope()
    var screen by remember { mutableStateOf("auth") }
    var isRegister by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Введите данные аккаунта") }
    var busy by remember { mutableStateOf(false) }
    var myId by remember { mutableStateOf<String?>(null) }
    var chats by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedChat by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        runCatching { Supabase.client.auth.currentUserOrNull()?.id }.getOrNull()?.let {
            myId = it
            screen = "home"
        }
    }

    Surface(Modifier.fillMaxSize(), color = Black) {
        when (screen) {
            "auth" -> AuthScreen(
                isRegister, { isRegister = !isRegister; status = "Введите данные аккаунта" },
                email, { email = it }, password, { password = it },
                confirmPassword, { confirmPassword = it },
                username, { username = it }, displayName, { displayName = it },
                status, busy,
                onSubmit = {
                    scope.launch {
                        busy = true
                        status = "Подключение к Supabase…"
                        try {
                            require(Config.SUPABASE_URL.startsWith("https://") && !Config.SUPABASE_URL.contains("YOUR_")) {
                                "Сначала укажи URL и anon key в Config.kt"
                            }
                            require(email.contains("@") && email.substringAfter("@").contains(".")) { "Проверь Email" }
                            if (isRegister) {
                                require(password.length >= 8) { "Пароль должен содержать минимум 8 символов" }
                                require(password == confirmPassword) { "Пароли не совпадают" }
                                require(username.matches(Regex("[a-zA-Z0-9_]{4,24}"))) { "Username: 4–24 символа, латиница, цифры и _" }
                                Supabase.client.auth.signUpWith(Email) {
                                    this.email = email.trim()
                                    this.password = password
                                }
                                status = "Письмо отправлено. Подтверди Email, затем войди."
                            } else {
                                Supabase.client.auth.signInWith(Email) {
                                    this.email = email.trim()
                                    this.password = password
                                }
                                myId = Supabase.client.auth.currentUserOrNull()?.id
                                screen = "home"
                            }
                        } catch (e: Exception) {
                            status = e.message ?: "Ошибка подключения"
                        } finally { busy = false }
                    }
                }
            )
            "home" -> HomeScreen(
                onNewChat = { screen = "newchat" },
                onSignOut = {
                    scope.launch { Supabase.client.auth.signOut(); myId = null; screen = "auth" }
                },
                onOpenChat = { selectedChat = it; screen = "chat" }
            )
            "newchat" -> NewChatScreen(
                onBack = { screen = "home" },
                onCreate = { target ->
                    scope.launch {
                        busy = true
                        try {
                            val id = Supabase.client.postgrest.rpc(
                                function = "create_direct_chat",
                                parameters = CreateChatArgs(target.trim().removePrefix("@"))
                            ).decodeAs<String>()
                            selectedChat = id
                            screen = "chat"
                        } catch (e: Exception) { status = e.message ?: "Не удалось создать чат" }
                        finally { busy = false }
                    }
                },
                status = status, busy = busy
            )
            "chat" -> selectedChat?.let { chatId ->
                ChatScreen(chatId, myId, onBack = { screen = "home" })
            } ?: run { screen = "home" }
            else -> { screen = "auth" }
        }
    }
}

@Composable
private fun AuthScreen(
    isRegister: Boolean, toggle: () -> Unit,
    email: String, setEmail: (String) -> Unit,
    password: String, setPassword: (String) -> Unit,
    confirm: String, setConfirm: (String) -> Unit,
    username: String, setUsername: (String) -> Unit,
    displayName: String, setDisplayName: (String) -> Unit,
    status: String, busy: Boolean, onSubmit: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("LETOVGRAM", color = Chrome, fontSize = 32.sp)
        Text("RED BLACK MESSENGER", color = Red, fontSize = 12.sp)
        Spacer(Modifier.height(28.dp))
        Text(if (isRegister) "Создать аккаунт" else "Вход по Email", fontSize = 24.sp)
        Spacer(Modifier.height(16.dp))
        DarkField(email, setEmail, "Email", KeyboardType.Email)
        Spacer(Modifier.height(10.dp))
        DarkField(password, setPassword, "Пароль", KeyboardType.Password, true)
        if (isRegister) {
            Spacer(Modifier.height(10.dp))
            DarkField(confirm, setConfirm, "Повтор пароля", KeyboardType.Password, true)
            Spacer(Modifier.height(10.dp))
            DarkField(username, setUsername, "Username")
            Spacer(Modifier.height(10.dp))
            DarkField(displayName, setDisplayName, "Имя (необязательно)")
        }
        Spacer(Modifier.height(16.dp))
        Button(onClick = onSubmit, enabled = !busy, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Red)) {
            Text(if (busy) "Подождите…" else if (isRegister) "Зарегистрироваться" else "Войти")
        }
        TextButton(onClick = toggle, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(if (isRegister) "Уже есть аккаунт? Войти" else "Создать аккаунт", color = Chrome)
        }
        Text(status, color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun DarkField(
    value: String, onValue: (String) -> Unit, label: String,
    keyboard: KeyboardType = KeyboardType.Text, secret: Boolean = false
) {
    OutlinedTextField(
        value, onValue, label = { Text(label) }, modifier = Modifier.fillMaxWidth(),
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Red, unfocusedBorderColor = Color.DarkGray,
            focusedLabelColor = Red, cursorColor = Red
        )
    )
}

@Composable
private fun HomeScreen(onNewChat: () -> Unit, onSignOut: () -> Unit, onOpenChat: (String) -> Unit) {
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("LETOVGRAM", color = Chrome, fontSize = 25.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = onNewChat) { Text("+ Чат", color = Red) }
        }
        Text("Твои переписки", color = Muted)
        Spacer(Modifier.height(20.dp))
        Text("Пока нет открытых переписок. Нажми «+ Чат» и введи username собеседника.",
            color = Chrome)
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onSignOut) { Text("Выйти", color = Muted) }
    }
}

@Composable
private fun NewChatScreen(onBack: () -> Unit, onCreate: (String) -> Unit, status: String, busy: Boolean) {
    var target by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null, tint = Chrome) }
        Text("Новый чат", fontSize = 25.sp)
        Spacer(Modifier.height(20.dp))
        DarkField(target, { target = it }, "Username собеседника")
        Spacer(Modifier.height(12.dp))
        Button(onClick = { onCreate(target) }, enabled = target.isNotBlank() && !busy,
            colors = ButtonDefaults.buttonColors(containerColor = Red)) { Text("Открыть чат") }
        Text(status, color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun ChatScreen(chatId: String, myId: String?, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var messages by remember { mutableStateOf<List<MessageRow>>(emptyList()) }
    var draft by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }

    suspend fun refresh() {
        try {
            messages = Supabase.client.from("messages").select {
                filter { eq("chat_id", chatId) }
                order("created_at", Order.ASCENDING)
                limit(200)
            }.decodeList()
            error = ""
        } catch (e: Exception) { error = e.message ?: "Не удалось загрузить сообщения" }
        loading = false
    }
    LaunchedEffect(chatId) {
        refresh()
        // Refresh on a lightweight polling fallback. Realtime subscriptions are added in a later milestone.
        while (true) {
            kotlinx.coroutines.delay(4000)
            refresh()
        }
    }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null, tint = Chrome) }
            Text("Переписка", fontSize = 21.sp)
        }
        if (loading) LinearProgressIndicator(color = Red, modifier = Modifier.fillMaxWidth())
        LazyColumn(Modifier.weight(1f), reverseLayout = false) {
            items(messages, key = { it.id }) { msg ->
                val mine = msg.sender_id == myId
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                    Column(Modifier.padding(vertical = 4.dp).background(
                        if (mine) Color(0xFF4B0714) else SurfaceDark, RoundedCornerShape(14.dp)
                    ).padding(12.dp).widthIn(max = 280.dp)) {
                        Text(msg.body, color = Color.White)
                        Text(msg.created_at.take(16).replace("T", " "), color = Muted, fontSize = 10.sp)
                    }
                }
            }
        }
        if (error.isNotBlank()) Text(error, color = Red, fontSize = 11.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(draft, { draft = it }, modifier = Modifier.weight(1f),
                placeholder = { Text("Сообщение…") }, maxLines = 4)
            IconButton(onClick = {
                val body = draft.trim()
                val sender = myId
                if (body.isNotEmpty() && sender != null) scope.launch {
                    try {
                        Supabase.client.from("messages").insert(SendMessage(chatId, sender, body))
                        draft = ""
                        refresh()
                    } catch (e: Exception) { error = e.message ?: "Ошибка отправки" }
                }
            }) { Icon(Icons.Default.Send, null, tint = Red) }
        }
    }
}
