package com.zhiwenxia.partclient

import android.os.Bundle
import android.content.Intent
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.zhiwenxia.partclient.ui.theme.PartClientTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

private val Green = Color(0xFF07B75A)
private val Page = Color(0xFFF5F5F5)
private val Ink = Color(0xFF191919)
private val Muted = Color(0xFF888888)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!getSharedPreferences("session", MODE_PRIVATE).getString("token", "").isNullOrBlank()) {
            startActivity(Intent(this, HomeActivity::class.java))
            finish()
            return
        }
        showScreen("welcome")
    }
}

class LoginActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); showScreen("login") }
}

class MethodActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); showScreen("method") }
}

class CommunityActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); showScreen("community") }
}

class RegisterActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); showScreen("register") }
}

class HomeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); showScreen("home") }
}

class RoomActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); showScreen("room") }
}

private fun ComponentActivity.showScreen(screen: String) {
    val prefs = getSharedPreferences("session", Context.MODE_PRIVATE)
    setContent {
        PartClientTheme {
            ClientScreen(
                screen = screen,
                token = prefs.getString("token", "").orEmpty(),
                identityType = intent.getStringExtra("identityType") ?: "phone",
                communityId = intent.getStringExtra("communityId").orEmpty(),
                communityName = intent.getStringExtra("communityName").orEmpty(),
                roomId = intent.getStringExtra("roomId").orEmpty(),
                navigate = { destination, navExtras ->
                    val target = when (destination) {
                        "login" -> LoginActivity::class.java
                        "method" -> MethodActivity::class.java
                        "community" -> CommunityActivity::class.java
                        "register" -> RegisterActivity::class.java
                        "home" -> HomeActivity::class.java
                        "room" -> RoomActivity::class.java
                        else -> MainActivity::class.java
                    }
                    val next = Intent(this, target).apply {
                        navExtras.forEach { (key, value) -> putExtra(key, value) }
                        if (destination == "home" || destination == "welcome") {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        }
                    }
                    startActivity(next)
                },
                finishPage = { finish() },
                saveToken = { prefs.edit().putString("token", it).apply() }
            )
        }
    }
}

private fun json(vararg fields: Pair<String, Any>) = JSONObject().apply {
    fields.forEach { put(it.first, it.second) }
}

private fun request(token: String, method: String, path: String, body: JSONObject? = null): JSONObject {
    val connection = URL(BuildConfig.API_BASE_URL.trimEnd('/') + path).openConnection() as HttpURLConnection
    try {
        connection.requestMethod = method
        connection.connectTimeout = 10000
        connection.readTimeout = 10000
        connection.setRequestProperty("Accept", "application/json")
        if (token.isNotBlank()) connection.setRequestProperty("Authorization", "Bearer $token")
        if (body != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        }
        val code = connection.responseCode
        val text = (if (code in 200..299) connection.inputStream else connection.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        val result = try { JSONObject(text) } catch (_: Exception) { JSONObject() }
        if (code !in 200..299 || result.optInt("code", -1) != 0)
            error(result.optString("message").ifBlank { "请求失败：HTTP $code" })
        return result
    } finally { connection.disconnect() }
}

@Composable
private fun Input(
    label: String, value: String, modifier: Modifier = Modifier,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        singleLine = true, shape = RoundedCornerShape(12.dp), visualTransformation = visualTransformation,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
            focusedBorderColor = Green, unfocusedBorderColor = Color(0xFFE8E8E8)
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
private fun PrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().height(50.dp),
        shape = RoundedCornerShape(12.dp)) { Text(text, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun Header(title: String, back: (() -> Unit)? = null, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().height(56.dp).background(Page).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (back != null) {
            IconButton(onClick = back, modifier = Modifier.semantics { contentDescription = "返回" }) {
                Text("←", color = Ink, style = MaterialTheme.typography.headlineSmall)
            }
        }
        Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) TextButton(onClick = onAction) { Text(action, color = Ink) }
    }
}

@Composable
private fun Section(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(Color.White).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
private fun ClientScreen(
    screen: String, token: String, identityType: String, communityId: String,
    communityName: String, roomId: String,
    navigate: (String, Map<String, String>) -> Unit,
    finishPage: () -> Unit, saveToken: (String) -> Unit
) {
    var tab by remember { mutableStateOf("topics") }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var selectedIdentityType by remember { mutableStateOf(identityType) }
    var identity by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordLogin by remember { mutableStateOf(false) }
    var nickname by remember { mutableStateOf("") }
    var communities by remember { mutableStateOf(JSONArray()) }
    var query by remember { mutableStateOf("") }
    var topics by remember { mutableStateOf(JSONArray()) }
    var title by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf("") }
    var rooms by remember { mutableStateOf(JSONArray()) }
    var messages by remember { mutableStateOf(JSONArray()) }
    var draft by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun call(method: String, path: String, body: JSONObject? = null, done: (JSONObject) -> Unit = {}) {
        busy = true
        status = ""
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { request(token, method, path, body) }
                done(result)
            } catch (e: Exception) {
                status = e.message ?: "请求失败"
            } finally { busy = false }
        }
    }
    fun loadTopics() {
        call("GET", "/topics") { topics = it.getJSONObject("data").getJSONArray("items") }
    }
    fun loadRooms() {
        call("GET", "/rooms") { rooms = it.getJSONObject("data").getJSONArray("items") }
    }
    fun loadMessages() {
        if (roomId.isNotBlank()) call("GET", "/rooms/$roomId/messages") {
            messages = it.getJSONObject("data").getJSONArray("items")
        }
    }
    fun signedIn(result: JSONObject) {
        val accessToken = result.getJSONObject("data").getString("accessToken")
        require(accessToken.isNotBlank()) { "服务端未返回访问令牌" }
        saveToken(accessToken)
        navigate("home", emptyMap())
    }
    LaunchedEffect(screen, tab) {
        if (screen == "home") {
            if (tab == "topics") loadTopics() else loadRooms()
        } else if (screen == "room") loadMessages()
    }

    Column(Modifier.fillMaxSize().background(Page)) {
        when (screen) {
            "welcome" -> {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        Box(Modifier.size(88.dp).background(Green, RoundedCornerShape(22.dp)), contentAlignment = Alignment.Center) {
                            Text("P", color = Color.White, style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                        }
                        Text("Part", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                        Text("发现主题，遇见同好", color = Muted)
                    }
                }
                Column(Modifier.padding(horizontal = 32.dp, vertical = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PrimaryButton("登录") { navigate("login", emptyMap()) }
                    OutlinedButton(onClick = { navigate("method", emptyMap()) }, modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(12.dp)) { Text("注册新用户", color = Ink) }
                }
            }
            else -> {
                Header(
                    title = when (screen) {
                        "method" -> "注册新用户"
                        "community" -> "选择社区"
                        "register" -> "填写资料"
                        "login" -> "登录"
                        "room" -> "聊天记录"
                        else -> if (tab == "topics") "主题" else "聊天"
                    },
                    back = when (screen) {
                        "method", "login", "community", "register", "room" -> finishPage
                        else -> null
                    },
                    action = if (screen == "home") "退出" else null,
                    onAction = if (screen == "home") ({ saveToken(""); navigate("welcome", emptyMap()) }) else null
                )
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Green)
                if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (screen) {
                        "method" -> {
                            Spacer(Modifier.height(20.dp))
                            Text("选择注册方式", modifier = Modifier.padding(horizontal = 20.dp), color = Muted)
                            Section {
                                MethodRow("手机", "使用手机号注册") { navigate("community", mapOf("identityType" to "phone")) }
                                HorizontalDivider(color = Page)
                                MethodRow("邮箱", "使用邮箱注册") { navigate("community", mapOf("identityType" to "email")) }
                            }
                        }
                        "community" -> {
                            LaunchedEffect(Unit) { call("GET", "/communities") { communities = it.getJSONArray("data") } }
                            Column(Modifier.padding(16.dp)) { Input("搜索社区名称", query) { query = it } }
                            Section {
                                Text("选择你所在的社区", color = Muted, style = MaterialTheme.typography.labelLarge)
                                for (i in 0 until communities.length()) {
                                    val item = communities.optJSONObject(i) ?: continue
                                    val name = item.optString("name")
                                    if (name.contains(query.trim(), ignoreCase = true)) {
                                        MethodRow("社", name) {
                                            navigate("register", mapOf(
                                                "identityType" to identityType,
                                                "communityId" to item.optString("id"),
                                                "communityName" to name
                                            ))
                                        }
                                        HorizontalDivider(color = Page)
                                    }
                                }
                                if (communities.length() == 0 && !busy) Text("暂无社区，请稍后重试", color = Muted)
                            }
                        }
                        "register" -> {
                            Spacer(Modifier.height(16.dp))
                            Section {
                                Text("社区：$communityName", color = Muted)
                                Input(if (identityType == "phone") "手机号" else "邮箱", identity) { identity = it.trim() }
                                Input("昵称", nickname) { nickname = it.take(32) }
                                Input("设置密码（8 至 72 位）", password, visualTransformation = PasswordVisualTransformation()) { password = it }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Input("验证码", code, Modifier.weight(1f)) { code = it.trim() }
                                    TextButton(onClick = {
                                        call("POST", "/auth/send-code", json("identityType" to identityType, "identityValue" to identity, "purpose" to "register")) { status = "验证码已发送" }
                                    }, enabled = identity.isNotBlank() && !busy) { Text("获取验证码") }
                                }
                            }
                            Box(Modifier.padding(20.dp)) {
                                PrimaryButton("完成注册", identity.isNotBlank() && nickname.isNotBlank() && password.length in 8..72 && communityId.isNotBlank() && !busy) {
                                    val body = json("identityType" to identityType, "identityValue" to identity, "password" to password, "nickname" to nickname, "communityId" to communityId)
                                    if (code.isNotBlank()) body.put("code", code)
                                    call("POST", "/auth/register", body) { signedIn(it) }
                                }
                            }
                        }
                        "login" -> {
                            Spacer(Modifier.height(16.dp))
                            Section {
                                Text("使用邮箱或手机号登录", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { passwordLogin = false }) {
                                        Text("验证码登录", color = if (passwordLogin) Muted else Green)
                                    }
                                    TextButton(onClick = { passwordLogin = true }) {
                                        Text("密码登录", color = if (passwordLogin) Green else Muted)
                                    }
                                }
                                Input("邮箱或手机号", identity) { identity = it.trim() }
                                if (passwordLogin) {
                                    Input("密码", password, visualTransformation = PasswordVisualTransformation()) { password = it }
                                } else {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Input("验证码", code, Modifier.weight(1f)) { code = it.trim() }
                                        TextButton(onClick = {
                                            selectedIdentityType = if (identity.contains('@')) "email" else "phone"
                                            call("POST", "/auth/send-code", json("identityType" to selectedIdentityType, "identityValue" to identity, "purpose" to "login")) { status = "验证码已发送" }
                                        }, enabled = identity.isNotBlank() && !busy) { Text("获取验证码") }
                                    }
                                }
                            }
                            Box(Modifier.padding(20.dp)) {
                                PrimaryButton("登录", identity.isNotBlank() && (if (passwordLogin) password.length in 8..72 else code.isNotBlank()) && !busy) {
                                    selectedIdentityType = if (identity.contains('@')) "email" else "phone"
                                    val credential = if (passwordLogin) "password" to password else "code" to code
                                    call("POST", "/auth/login", json("identityType" to selectedIdentityType, "identityValue" to identity, credential)) { signedIn(it) }
                                }
                            }
                        }
                        "home", "room" -> if (screen == "home" && tab == "topics") {
                            Spacer(Modifier.height(4.dp))
                            Section {
                                Text("发起主题", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Input("主题标题", title) { title = it.take(80) }
                                Input("说说你想聊什么", detail) { detail = it }
                                PrimaryButton("发布主题", title.isNotBlank() && detail.isNotBlank() && !busy) {
                                    call("POST", "/topics", json("title" to title.trim(), "detail" to detail.trim())) {
                                        title = ""; detail = ""; loadTopics()
                                    }
                                }
                            }
                            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("发现主题", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                TextButton(onClick = { loadTopics() }) { Text("刷新") }
                            }
                            if (topics.length() == 0 && !busy) EmptyState("暂无主题", "发布一个主题，开启交流")
                            for (i in 0 until topics.length()) {
                                val item = topics.optJSONObject(i) ?: continue
                                val id = item.optString("id")
                                Section {
                                    Text(item.optString("title"), fontWeight = FontWeight.SemiBold)
                                    Text(item.optString("detail"), color = Muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                    TextButton(onClick = {
                                        call("POST", "/topics/$id/accept") { result ->
                                            val acceptedRoomId = result.optJSONObject("data")?.optString("roomId").orEmpty()
                                            if (acceptedRoomId.isNotBlank() && acceptedRoomId != "null") {
                                                navigate("room", mapOf("roomId" to acceptedRoomId))
                                            } else status = "已接受邀请"
                                        }
                                    }) { Text("接受邀请") }
                                }
                            }
                        } else {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (screen == "room") "聊天记录" else "聊天", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                TextButton(onClick = { if (screen == "room") loadMessages() else loadRooms() }) { Text("刷新") }
                            }
                            if (screen == "home") {
                                if (rooms.length() == 0 && !busy) EmptyState("暂无聊天", "接受主题邀请后会显示在这里")
                                for (i in 0 until rooms.length()) {
                                    val item = rooms.optJSONObject(i) ?: continue
                                    MethodRow("聊", "主题 ${item.optString("topicId")}") {
                                        navigate("room", mapOf("roomId" to item.optString("id")))
                                    }
                                }
                            } else {
                                for (i in 0 until messages.length()) {
                                    val item = messages.optJSONObject(i) ?: continue
                                    Section {
                                        Text(item.optString("senderId"), color = Muted, style = MaterialTheme.typography.labelSmall)
                                        Text(if (item.optBoolean("recalled")) "消息已撤回" else item.optString("content"))
                                    }
                                }
                                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Input("发送消息", draft, Modifier.weight(1f)) { draft = it }
                                    Button(onClick = {
                                        call("POST", "/rooms/$roomId/messages", json(
                                            "clientMessageId" to UUID.randomUUID().toString(),
                                            "messageType" to "text", "content" to draft.trim()
                                        )) { draft = ""; loadMessages() }
                                    }, enabled = draft.isNotBlank() && !busy) { Text("发送") }
                                }
                            }
                        }
                    }
                }
                if (screen == "home") {
                    NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
                        NavigationBarItem(selected = tab == "topics", onClick = { tab = "topics" },
                            icon = { Text("◉") }, label = { Text("主题") })
                        NavigationBarItem(selected = tab == "rooms", onClick = { tab = "rooms" },
                            icon = { Text("▣") }, label = { Text("聊天") })
                    }
                }
            }
        }
    }
}

@Composable
private fun MethodRow(symbol: String, title: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).background(Color.White).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(42.dp).background(Color(0xFFE8F8EE), CircleShape), contentAlignment = Alignment.Center) {
            Text(symbol, color = Green, fontWeight = FontWeight.Bold)
        }
        Text(title, modifier = Modifier.weight(1f), color = Ink)
        Text("›", color = Muted, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun EmptyState(title: String, detail: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 54.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = Ink, fontWeight = FontWeight.Medium)
        Text(detail, color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}
