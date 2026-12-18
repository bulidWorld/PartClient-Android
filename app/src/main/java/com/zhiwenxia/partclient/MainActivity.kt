package com.zhiwenxia.partclient

import android.os.Bundle
import android.content.Intent
import android.content.Context
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Velocity
import androidx.compose.material3.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.runtime.produceState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.input.pointer.pointerInput
import com.zhiwenxia.partclient.ui.theme.PartClientTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

private val Green = Color(0xFF398C77)
private val GreenAction = Color(0xFF2C7965)
private val Page = Color(0xFFF6F7F9)
private val Ink = Color(0xFF20252E)
private val Muted = Color(0xFF646B75)
private val Tertiary = Color(0xFF8D949E)
private val SelfBubble = Color(0xFFDDF1E9)
private val sessionExpired = AtomicBoolean(false)
@Volatile private var unauthorizedHandler: (() -> Unit)? = null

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

class PublishActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); showScreen("publish") }
}

class RoomActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); showScreen("room") }
}

private fun ComponentActivity.showScreen(screen: String) {
    val prefs = getSharedPreferences("session", Context.MODE_PRIVATE)
    unauthorizedHandler = {
        runOnUiThread {
            prefs.edit().remove("token").apply()
            if (screen != "login") {
                startActivity(Intent(this, LoginActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                })
                finish()
            }
        }
    }
    setContent {
        PartClientTheme {
            ClientScreen(
                screen = if (screen == "home" && intent.getStringExtra("destination") == "settings") "settings" else screen,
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
                        "publish" -> PublishActivity::class.java
                        "room" -> RoomActivity::class.java
                        "settings" -> HomeActivity::class.java
                        else -> MainActivity::class.java
                    }
                    val next = Intent(this, target).apply {
                        navExtras.forEach { (key, value) -> putExtra(key, value) }
                        if (destination == "settings") putExtra("destination", "settings")
                        if (destination == "home" || destination == "welcome") {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        }
                    }
                    startActivity(next)
                },
                finishPage = { finish() },
                completePublish = { finish() },
                saveToken = {
                    prefs.edit().putString("token", it).apply()
                    sessionExpired.set(false)
                }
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
        if (code == HttpURLConnection.HTTP_UNAUTHORIZED) {
            if (sessionExpired.compareAndSet(false, true)) unauthorizedHandler?.invoke()
            throw UnauthorizedException()
        }
        val text = (if (code in 200..299) connection.inputStream else connection.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        val result = try { JSONObject(text) } catch (_: Exception) { JSONObject() }
        if (code !in 200..299 || result.optInt("code", -1) != 0)
            error(result.optString("message").ifBlank { "请求失败：HTTP $code" })
        return result
    } finally { connection.disconnect() }
}

private class UnauthorizedException : Exception("登录状态已失效")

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
private fun Header(title: String, back: (() -> Unit)? = null, action: String? = null, onAction: (() -> Unit)? = null, centered: Boolean = false) {
    if (centered) {
        Box(Modifier.fillMaxWidth().height(56.dp).background(Page).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
            Image(
                painter = painterResource(R.drawable.brand_wordmark),
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier.width(240.dp).height(56.dp).padding(vertical = 5.dp)
            )
            if (action != null && onAction != null) {
                IconButton(onClick = onAction, modifier = Modifier.align(Alignment.CenterEnd).semantics { contentDescription = action }) {
                    if (action == "＋" || action == "⌕") Text(action, color = Ink, style = MaterialTheme.typography.headlineSmall)
                    else androidx.compose.foundation.Canvas(Modifier.size(22.dp)) {
                        val unit = size.minDimension / 24f
                        val path = androidx.compose.ui.graphics.Path().apply {
                            moveTo(13f * unit, 4f * unit); lineTo(20f * unit, 4f * unit)
                            quadraticTo(21f * unit, 4f * unit, 21f * unit, 5f * unit); lineTo(21f * unit, 19f * unit)
                            quadraticTo(21f * unit, 20f * unit, 20f * unit, 20f * unit); lineTo(13f * unit, 20f * unit)
                            moveTo(10f * unit, 8f * unit); lineTo(14f * unit, 12f * unit); lineTo(10f * unit, 16f * unit)
                            moveTo(14f * unit, 12f * unit); lineTo(3f * unit, 12f * unit)
                        }
                        drawPath(path, Ink, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f * unit, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                    }
                }
            }
        }
        return
    }
    Row(
        Modifier.fillMaxWidth().height(56.dp).background(Page).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (back != null) {
            IconButton(onClick = back, modifier = Modifier.semantics { contentDescription = "返回" }) {
                Text("←", color = Ink, style = MaterialTheme.typography.headlineSmall)
            }
        }
        if (title.isNotBlank()) Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        else Spacer(Modifier.weight(1f))
        if (action != null && onAction != null) {
            IconButton(onClick = onAction, modifier = Modifier.semantics { contentDescription = action }) {
                if (action == "＋" || action == "⌕") {
                    Text(action, color = Ink, style = MaterialTheme.typography.headlineSmall)
                } else androidx.compose.foundation.Canvas(Modifier.size(22.dp)) {
                    val unit = size.minDimension / 24f
                    val stroke = 1.8f * unit
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(13f * unit, 4f * unit)
                        lineTo(20f * unit, 4f * unit)
                        quadraticTo(21f * unit, 4f * unit, 21f * unit, 5f * unit)
                        lineTo(21f * unit, 19f * unit)
                        quadraticTo(21f * unit, 20f * unit, 20f * unit, 20f * unit)
                        lineTo(13f * unit, 20f * unit)
                        moveTo(10f * unit, 8f * unit)
                        lineTo(14f * unit, 12f * unit)
                        lineTo(10f * unit, 16f * unit)
                        moveTo(14f * unit, 12f * unit)
                        lineTo(3f * unit, 12f * unit)
                    }
                    drawPath(path, Ink, style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 2f * unit,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    ))
                }
            }
        }
    }
}

@Composable
private fun RoomHeader(title: String, memberCount: Int, onBack: () -> Unit, onMore: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(64.dp).background(Color.White).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp).semantics { contentDescription = "返回" }) {
            Text("←", color = Ink, style = MaterialTheme.typography.headlineMedium)
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (memberCount > 0) "$memberCount 位成员" else "主题聊天室",
                style = MaterialTheme.typography.labelSmall, color = Muted)
        }
        IconButton(onClick = onMore, modifier = Modifier.size(48.dp).semantics { contentDescription = "更多聊天设置" }) {
            Text("⋯", color = Ink, style = MaterialTheme.typography.titleLarge)
        }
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
    finishPage: () -> Unit, completePublish: () -> Unit, saveToken: (String) -> Unit
) {
    var tab by remember { mutableStateOf("topics") }
    var category by remember { mutableStateOf("推荐") }
    var search by remember { mutableStateOf("") }
    var topicSearchExpanded by remember { mutableStateOf(false) }
    var publishScreen by remember { mutableStateOf(false) }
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
    val publisherProfiles = remember { mutableStateMapOf<String, JSONObject>() }
    val requestedPublisherIds = remember { mutableStateSetOf<String>() }
    val messageSenderProfiles = remember { mutableStateMapOf<String, JSONObject>() }
    val requestedMessageSenderIds = remember { mutableStateSetOf<String>() }
    var topicNextCursor by remember { mutableStateOf<String?>(null) }
    var topicHasMore by remember { mutableStateOf(true) }
    var topicLoading by remember { mutableStateOf(false) }
    var topicUnreadCount by remember { mutableIntStateOf(0) }
    var topicLoadMode by remember { mutableStateOf("initial") }
    val topicPageStarts = remember { mutableStateListOf<String?>() }
    val topicPageNextCursors = remember { mutableStateListOf<String?>() }
    val topicEvictedCursors = remember { mutableStateListOf<String?>() }
    var currentUser by remember { mutableStateOf(JSONObject()) }
    var profileRequestedForToken by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf("") }
    var editingNewTopic by remember { mutableStateOf(false) }
    var minAge by remember { mutableStateOf("") }
    var maxAge by remember { mutableStateOf("") }
    var selectedGenders by remember { mutableStateOf(setOf<String>()) }
    var expiryDays by remember { mutableIntStateOf(7) }
    var rooms by remember { mutableStateOf(JSONArray()) }
    val roomLastMessages = remember { mutableStateMapOf<String, JSONObject>() }
    val localUnreadCounts = remember { mutableStateMapOf<String, Int>() }
    val roomActivity = androidx.compose.ui.platform.LocalContext.current
    var roomNextCursor by remember { mutableStateOf<String?>(null) }
    var roomHasMore by remember { mutableStateOf(true) }
    var roomLoading by remember { mutableStateOf(false) }
    val roomPageStarts = remember { mutableStateListOf<String?>() }
    val roomPageNextCursors = remember { mutableStateListOf<String?>() }
    val roomEvictedCursors = remember { mutableStateListOf<String?>() }
    var messages by remember { mutableStateOf(JSONArray()) }
    var roomTitle by remember { mutableStateOf("主题聊天室") }
    val topicTitles = remember { mutableStateMapOf<String, String>() }
    var roomMemberCount by remember { mutableIntStateOf(0) }
    var messageHasOlder by remember { mutableStateOf(true) }
    var messageLoading by remember { mutableStateOf(false) }
    var topicRefreshScreen by remember { mutableStateOf(false) }
    var selectedTopic by remember { mutableStateOf<JSONObject?>(null) }
    var hasLoadedRoomMessages by remember(roomId) { mutableStateOf(false) }
    var latestKnownRoomMessageId by remember(roomId) { mutableStateOf("") }
    val feedScrollState = rememberScrollState()
    val messageScrollState = rememberScrollState()
    var draft by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        val stored = roomActivity.getSharedPreferences("local_room_unread", Context.MODE_PRIVATE)
        stored.all.forEach { (key, value) -> (value as? Int)?.let { localUnreadCounts[key] = it } }
    }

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
    fun loadCurrentUserIfNeeded() {
        if (token.isBlank() || profileRequestedForToken == token) return
        profileRequestedForToken = token
        call("GET", "/me") { result -> currentUser = result.getJSONObject("data") }
    }
    fun readCursor(page: JSONObject): String? = page.optString("nextCursor").takeIf { it.isNotBlank() && it != "null" }
    fun queryPath(base: String, key: String, value: String?): String =
        base + "?limit=10" + (value?.let { "&$key=${URLEncoder.encode(it, "UTF-8")}" } ?: "")

    fun loadTopics(reset: Boolean = false, previous: Boolean = false) {
        if (topicLoading || (!reset && !previous && !topicHasMore) || (previous && topicEvictedCursors.isEmpty())) return
        if (reset) {
            topicNextCursor = null; topicHasMore = true
            topicPageStarts.clear(); topicPageNextCursors.clear(); topicEvictedCursors.clear()
        }
        val requestCursor = if (previous) topicEvictedCursors.removeAt(topicEvictedCursors.lastIndex) else if (reset) null else topicNextCursor
        status = ""
        topicLoading = true
        topicLoadMode = when { reset && topics.length() > 0 -> "refresh"; previous -> "previous"; reset -> "initial"; else -> "more" }
        val loadingStartedAt = System.currentTimeMillis()
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { request(token, "GET", queryPath("/topics", "cursor", requestCursor)) }
                val page = result.getJSONObject("data")
                val items = page.getJSONArray("items")
                val next = readCursor(page)
                topicUnreadCount = page.optInt("unreadCount", 0).coerceAtLeast(0)
                var merged = JSONArray()
                if (previous) for (i in 0 until items.length()) merged.put(items.optJSONObject(i))
                if (!reset) for (i in 0 until topics.length()) merged.put(topics.optJSONObject(i))
                if (!previous) for (i in 0 until items.length()) merged.put(items.optJSONObject(i))
                if (previous) {
                    topicPageStarts.add(0, requestCursor); topicPageNextCursors.add(0, next)
                } else {
                    topicPageStarts.add(requestCursor); topicPageNextCursors.add(next)
                }
                while (merged.length() > 100) {
                    if (previous) {
                        merged = dropLastItems(merged, 10)
                        if (topicPageStarts.isNotEmpty()) { topicPageStarts.removeAt(topicPageStarts.lastIndex); topicPageNextCursors.removeAt(topicPageNextCursors.lastIndex) }
                    } else {
                        merged = dropFirstItems(merged, 10)
                        if (topicPageStarts.isNotEmpty()) {
                            val removed = topicPageStarts.removeAt(0); topicPageNextCursors.removeAt(0)
                            topicEvictedCursors.add(removed)
                        }
                    }
                }
                topics = merged
                topicNextCursor = topicPageNextCursors.lastOrNull()
                topicHasMore = if (previous) true else page.optBoolean("hasMore", items.length() >= 10)
            } catch (e: Exception) {
                if (previous) topicEvictedCursors.add(requestCursor)
                status = if (topicLoadMode == "refresh") "" else (e.message ?: "加载主题失败")
            }
            finally {
                val remaining = 450L - (System.currentTimeMillis() - loadingStartedAt)
                if (remaining > 0) delay(remaining)
                topicLoading = false
            }
        }
    }
    fun startTopicRefresh() {
        if (topicLoading || topicRefreshScreen) return
        topicRefreshScreen = true
        loadTopics(reset = true)
        scope.launch {
            snapshotFlow { topicLoading }.first { it }
            snapshotFlow { topicLoading }.first { !it }
            delay(750)
            topicRefreshScreen = false
        }
    }
    val topicRefreshConnection = remember(feedScrollState) {
        object : NestedScrollConnection {
            var pullDistance = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (feedScrollState.value == 0 && available.y > 0f && !topicLoading) {
                    pullDistance += available.y
                } else if (available.y < 0f) {
                    pullDistance = 0f
                }
                return Offset.Zero
            }
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (pullDistance >= 96f && !topicLoading) startTopicRefresh()
                pullDistance = 0f
                return Velocity.Zero
            }
        }
    }
    fun loadRooms(reset: Boolean = false, previous: Boolean = false) {
        if (roomLoading || (!reset && !previous && !roomHasMore) || (previous && roomEvictedCursors.isEmpty())) return
        if (reset) {
            rooms = JSONArray(); roomNextCursor = null; roomHasMore = true
            roomPageStarts.clear(); roomPageNextCursors.clear(); roomEvictedCursors.clear()
        }
        val requestCursor = if (previous) roomEvictedCursors.removeAt(roomEvictedCursors.lastIndex) else if (reset) null else roomNextCursor
        roomLoading = true
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { request(token, "GET", queryPath("/rooms", "cursor", requestCursor)) }
                val page = result.getJSONObject("data"); val items = page.getJSONArray("items"); val next = readCursor(page)
                val topicIds = (0 until items.length()).mapNotNull { items.optJSONObject(it)?.optString("topicId") }
                    .filter { it.isNotBlank() && it !in topicTitles }.distinct()
                coroutineScope {
                    topicIds.map { topicId -> async(Dispatchers.IO) {
                        topicId to runCatching {
                            request(token, "GET", "/topics/$topicId").getJSONObject("data").optString("title")
                        }.getOrNull()
                    } }.awaitAll().forEach { (topicId, topicTitle) ->
                        if (!topicTitle.isNullOrBlank()) topicTitles[topicId] = topicTitle
                    }
                }
                var merged = JSONArray()
                if (previous) for (i in 0 until items.length()) merged.put(items.optJSONObject(i))
                for (i in 0 until rooms.length()) merged.put(rooms.optJSONObject(i))
                if (!previous) for (i in 0 until items.length()) merged.put(items.optJSONObject(i))
                if (previous) { roomPageStarts.add(0, requestCursor); roomPageNextCursors.add(0, next) }
                else { roomPageStarts.add(requestCursor); roomPageNextCursors.add(next) }
                while (merged.length() > 100) {
                    if (previous) { merged = dropLastItems(merged, 10); if (roomPageStarts.isNotEmpty()) { roomPageStarts.removeAt(roomPageStarts.lastIndex); roomPageNextCursors.removeAt(roomPageNextCursors.lastIndex) } }
                    else { merged = dropFirstItems(merged, 10); if (roomPageStarts.isNotEmpty()) { val removed = roomPageStarts.removeAt(0); roomPageNextCursors.removeAt(0); roomEvictedCursors.add(removed) } }
                }
                rooms = merged; roomNextCursor = roomPageNextCursors.lastOrNull(); roomHasMore = if (previous) true else page.optBoolean("hasMore", items.length() >= 10)
                coroutineScope {
                    (0 until items.length()).mapNotNull { items.optJSONObject(it)?.optString("id")?.takeIf(String::isNotBlank) }
                        .distinct().map { id -> async(Dispatchers.IO) {
                            id to runCatching { request(token, "GET", "/rooms/$id/messages/last").getJSONObject("data") }.getOrNull()
                        } }.awaitAll().forEach { (id, message) -> if (message != null) roomLastMessages[id] = message }
                }
            } catch (e: Exception) { if (previous) roomEvictedCursors.add(requestCursor); status = e.message ?: "加载聊天列表失败" }
            finally { roomLoading = false }
        }
    }
    fun loadMessages(older: Boolean = false) {
        if (roomId.isBlank() || messageLoading || (older && !messageHasOlder)) return
        val before = if (older) messages.optJSONObject(0)?.optString("id") else null
        messageLoading = true
        scope.launch {
            try {
                val path = queryPath("/rooms/$roomId/messages", "before", before)
                val result = withContext(Dispatchers.IO) { request(token, "GET", path) }
                val page = result.getJSONObject("data"); val items = orderMessages(page.getJSONArray("items"))
                if (!older && screen == "room" && hasLoadedRoomMessages) {
                    val newestIncoming = (0 until items.length()).mapNotNull { items.optJSONObject(it) }
                        .filter { item -> item.optString("senderId") != currentUser.optString("id") && !item.optBoolean("recalled") }
                    val newIncoming = newestIncoming.filter { it.optString("id") != latestKnownRoomMessageId &&
                        (0 until messages.length()).none { index -> messages.optJSONObject(index)?.optString("id") == it.optString("id") } }
                    if (newIncoming.isNotEmpty()) {
                        val unread = (localUnreadCounts[roomId] ?: 0) + newIncoming.size
                        localUnreadCounts[roomId] = unread
                        roomActivity.getSharedPreferences("local_room_unread", Context.MODE_PRIVATE).edit().putInt(roomId, unread).apply()
                    }
                }
                if (!older && items.length() > 0) {
                    latestKnownRoomMessageId = items.optJSONObject(items.length() - 1)?.optString("id").orEmpty()
                    hasLoadedRoomMessages = true
                }
                var merged = JSONArray()
                if (older) {
                    for (i in 0 until items.length()) merged.put(items.optJSONObject(i))
                    for (i in 0 until messages.length()) merged.put(messages.optJSONObject(i))
                } else {
                    val knownIds = mutableSetOf<String>()
                    for (i in 0 until items.length()) {
                        val item = items.optJSONObject(i) ?: continue
                        merged.put(item)
                        knownIds.add(item.optString("id"))
                        knownIds.add(item.optString("clientMessageId"))
                    }
                    for (i in 0 until messages.length()) {
                        val item = messages.optJSONObject(i) ?: continue
                        if (item.optString("id") !in knownIds && item.optString("clientMessageId") !in knownIds) merged.put(item)
                    }
                    merged = orderMessages(merged)
                }
                if (merged.length() > 100) merged = dropFirstItems(merged, 10)
                messages = merged
                messageHasOlder = page.optBoolean("hasMore", items.length() >= 10)
            } catch (_: Exception) { /* Keep the conversation visible without surfacing transport errors. */ }
            finally { messageLoading = false }
        }
    }
    fun signedIn(result: JSONObject) {
        val accessToken = result.getJSONObject("data").getString("accessToken")
        require(accessToken.isNotBlank()) { "服务端未返回访问令牌" }
        saveToken(accessToken)
        navigate("home", emptyMap())
    }
    LaunchedEffect(screen, tab) {
        if (screen == "settings") {
            loadCurrentUserIfNeeded()
        } else if (screen == "publish") {
            loadTopics(reset = true)
            loadCurrentUserIfNeeded()
        } else if (screen == "home") {
            if (tab == "topics") {
                loadTopics(reset = true)
                loadCurrentUserIfNeeded()
            } else if (tab == "rooms") loadRooms(reset = true)
        } else if (screen == "room") {
            status = ""
            roomActivity.getSharedPreferences("local_room_unread", Context.MODE_PRIVATE).edit().putInt(roomId, 0).apply()
            localUnreadCounts[roomId] = 0

            scope.launch {
                if (currentUser.optString("id").isBlank()) {
                    runCatching {
                        val profile = withContext(Dispatchers.IO) { request(token, "GET", "/me").getJSONObject("data") }
                        currentUser = profile
                        profileRequestedForToken = token
                    }
                }
                loadMessages()
            }
            scope.launch {
                roomTitle = "主题聊天室"
                roomMemberCount = 0
                try {
                    val room = withContext(Dispatchers.IO) {
                        request(token, "GET", "/rooms/$roomId").getJSONObject("data")
                    }
                    roomMemberCount = room.optJSONArray("members")?.length() ?: 0
                    roomTitle = room.optString("title").ifBlank { "主题聊天室" }
                    val topicId = room.optString("topicId")
                    if (topicId.isNotBlank()) {
                        val topic = withContext(Dispatchers.IO) {
                            request(token, "GET", "/topics/$topicId").getJSONObject("data")
                        }
                        roomTitle = topic.optString("title").ifBlank { "主题聊天室" }
                    }
                } catch (_: Exception) {
                    // Keep the generic room header if room/topic details are unavailable.
                }
            }
        }
    }

    LaunchedEffect(topics) {
        val ids = (0 until topics.length()).mapNotNull { topics.optJSONObject(it)?.optString("publisherId") }
            .filter { it.isNotBlank() && it !in publisherProfiles && it !in requestedPublisherIds }
            .distinct()
        requestedPublisherIds.addAll(ids)
        coroutineScope {
            ids.map { publisherId ->
                async(Dispatchers.IO) {
                    publisherId to runCatching {
                        request(token, "GET", "/publishers/$publisherId").getJSONObject("data")
                    }.getOrNull()
                }
            }.awaitAll().forEach { (publisherId, profile) ->
                if (profile != null) publisherProfiles[publisherId] = profile
            }
        }
    }

    LaunchedEffect(messages, currentUser.optString("id")) {
        val currentUserId = currentUser.optString("id")
        val ids = (0 until messages.length()).mapNotNull { messages.optJSONObject(it)?.optString("senderId") }
            .filter { it.isNotBlank() && it != currentUserId && it !in messageSenderProfiles && it !in requestedMessageSenderIds }
            .distinct()
        requestedMessageSenderIds.addAll(ids)
        coroutineScope {
            ids.map { senderId ->
                async(Dispatchers.IO) {
                    senderId to runCatching {
                        request(token, "GET", "/publishers/$senderId").getJSONObject("data")
                    }.getOrNull()
                }
            }.awaitAll().forEach { (senderId, profile) ->
                if (profile != null) messageSenderProfiles[senderId] = profile
            }
        }
    }

    LaunchedEffect(screen, tab) {
        var previous = feedScrollState.value
        snapshotFlow { feedScrollState.value to feedScrollState.maxValue }.collect { (position, max) ->
            val movingDown = position > previous
            val movingUp = position < previous
            previous = position
            if (screen == "home" && movingDown && max > 0 && position >= max - 100) {
                if (tab == "topics") loadTopics() else if (tab == "rooms") loadRooms()
            }
            if (screen == "home" && movingUp && position <= 80) {
                if (tab == "topics") loadTopics(previous = true) else if (tab == "rooms") loadRooms(previous = true)
            }
        }
    }
    LaunchedEffect(screen, roomId) {
        var previous = messageScrollState.value
        snapshotFlow { messageScrollState.value }.collect { position ->
            val movingUp = position < previous
            previous = position
            if (screen == "room" && movingUp && position <= 80 && messageHasOlder) loadMessages(older = true)
        }
    }
    LaunchedEffect(messages.length()) {
        if (screen == "room" && messages.length() > 0) {
            messageScrollState.animateScrollTo(messageScrollState.maxValue)
        }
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
                if (screen == "home") {
                    Header(
                        title = "兴趣部落",
                        action = when {
                            topicRefreshScreen -> null
                            publishScreen && !editingNewTopic -> "＋"
                            !publishScreen && tab == "topics" -> "⌕"
                            else -> "退出"
                        },
                        onAction = when {
                            publishScreen && !editingNewTopic -> ({ editingNewTopic = true; title = ""; detail = "" })
                            publishScreen && editingNewTopic -> null
                            !publishScreen && tab == "topics" -> ({ topicSearchExpanded = !topicSearchExpanded; if (topicSearchExpanded) search = "" })
                            else -> ({ saveToken(""); navigate("welcome", emptyMap()) })
                        },
                        centered = true
                    )
                } else if (!(screen == "home" && tab == "topics" && !publishScreen)) {
                if (screen == "room") {
                    RoomHeader(roomTitle, roomMemberCount, onBack = finishPage, onMore = { status = "聊天设置即将开放" })
                } else Header(
                    title = when (screen) {
                        "home" -> if (publishScreen) { if (editingNewTopic) "新建主题" else "我的发布" } else when (tab) { "topics" -> ""; "rooms" -> "消息"; else -> "我的" }
                        "method" -> "注册新用户"
                        "community" -> "选择小区"
                        "register" -> "填写资料"
                        "login" -> "登录"
                        "room" -> "聊天记录"
                        "publish" -> if (editingNewTopic) "新建主题" else "我的发布"
                        "settings" -> "设置"
                        "profile" -> "我的"
                        else -> when (tab) { "topics" -> "发现"; "rooms" -> "消息"; else -> "我的" }
                    },
                    back = when (screen) {
                        "method", "login", "community", "register", "room", "profile", "settings" -> finishPage
                        "publish" -> if (editingNewTopic) ({ editingNewTopic = false }) else ({ publishScreen = false })
                        "home" -> if (publishScreen && editingNewTopic) ({ editingNewTopic = false }) else null
                        else -> null
                    },
                    action = when {
                        screen == "home" && !topicRefreshScreen && publishScreen && !editingNewTopic -> "＋"
                        screen == "home" && !topicRefreshScreen && tab == "topics" && !publishScreen && !topicSearchExpanded -> "⌕"
                        screen == "home" && !topicRefreshScreen -> "退出"
                        else -> null
                    },
                    onAction = when {
                        screen == "home" && publishScreen && !editingNewTopic -> ({ editingNewTopic = true; title = ""; detail = "" })
                        screen == "home" && publishScreen && editingNewTopic -> null
                        screen == "home" && tab == "topics" && !publishScreen && !topicSearchExpanded -> ({ topicSearchExpanded = true })
                        screen == "home" && !topicRefreshScreen -> ({ saveToken(""); navigate("welcome", emptyMap()) })
                        else -> null
                    }
                )
                }
                if (busy && screen != "room" && !topicRefreshScreen) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Green)
                if (status.isNotBlank() && screen != "room" && !topicRefreshScreen) Text(status, color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp))
                Box(Modifier.weight(1f)) {
                if (screen == "home" && publishScreen && !editingNewTopic) {
                    PublishListContent(
                        topics = topics, currentUser = currentUser,
                        loading = topicLoading, loadMode = topicLoadMode, hasMore = topicHasMore,
                        onRefresh = { loadTopics(reset = true) }, onLoadMore = { loadTopics() },
                        onNewTopic = { editingNewTopic = true; title = ""; detail = "" }
                    )
                } else if (screen == "home" && publishScreen && editingNewTopic) {
                    NewTopicContent(
                        title = title, detail = detail, minAge = minAge, maxAge = maxAge,
                        selectedGenders = selectedGenders, expiryDays = expiryDays, busy = busy,
                        onTitleChange = { title = it.take(80) }, onDetailChange = { detail = it },
                        onMinAgeChange = { minAge = it.filter(Char::isDigit).take(2) },
                        onMaxAgeChange = { maxAge = it.filter(Char::isDigit).take(2) },
                        onGenderToggle = { gender -> selectedGenders = if (gender in selectedGenders) selectedGenders - gender else selectedGenders + gender },
                        onExpiryChange = { expiryDays = it }, onBack = { editingNewTopic = false },
                        onPublish = {
                            val body = json("title" to title.trim(), "detail" to detail.trim())
                            if (minAge.isNotBlank()) body.put("minAge", minAge.toInt())
                            if (maxAge.isNotBlank()) body.put("maxAge", maxAge.toInt())
                            if (selectedGenders.isNotEmpty()) body.put("genders", JSONArray(selectedGenders.toList()))
                            body.put("expiresAt", java.time.OffsetDateTime.now().plusDays(expiryDays.toLong()).withHour(23).withMinute(59).withSecond(0).withNano(0).toString())
                            call("POST", "/topics", body) {
                                title = ""; detail = ""; minAge = ""; maxAge = ""; selectedGenders = emptySet()
                                editingNewTopic = false
                                loadTopics(reset = true)
                            }
                        }
                    )
                } else if (screen == "home" && tab == "topics" && topicRefreshScreen) {
                    TopicRefreshPage()
                } else {
                Column(
                    Modifier.fillMaxSize()
                        .then(if (screen == "room" || (screen == "publish" && !editingNewTopic)) Modifier else Modifier.verticalScroll(feedScrollState))
                        .then(if (screen == "home" && tab == "topics") Modifier.nestedScroll(topicRefreshConnection) else Modifier),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (screen) {
                        "publish" -> {
                            if (!editingNewTopic) {
                                PublishListContent(
                                    topics = topics, currentUser = currentUser,
                                    loading = topicLoading,
                                    loadMode = topicLoadMode,
                                    hasMore = topicHasMore,
                                    onRefresh = { loadTopics(reset = true) },
                                    onLoadMore = { loadTopics() },
                                    onNewTopic = { editingNewTopic = true; title = ""; detail = "" }
                                )
                            } else {
                                NewTopicContent(
                                    title = title, detail = detail, minAge = minAge, maxAge = maxAge,
                                    selectedGenders = selectedGenders, expiryDays = expiryDays, busy = busy,
                                    onTitleChange = { title = it.take(80) }, onDetailChange = { detail = it },
                                    onMinAgeChange = { minAge = it.filter(Char::isDigit).take(2) },
                                    onMaxAgeChange = { maxAge = it.filter(Char::isDigit).take(2) },
                                    onGenderToggle = { gender -> selectedGenders = if (gender in selectedGenders) selectedGenders - gender else selectedGenders + gender },
                                    onExpiryChange = { expiryDays = it }, onBack = { editingNewTopic = false },
                                    onPublish = {
                                        val body = json("title" to title.trim(), "detail" to detail.trim())
                                        if (minAge.isNotBlank()) body.put("minAge", minAge.toInt())
                                        if (maxAge.isNotBlank()) body.put("maxAge", maxAge.toInt())
                                        if (selectedGenders.isNotEmpty()) body.put("genders", JSONArray(selectedGenders.toList()))
                                        body.put("expiresAt", java.time.OffsetDateTime.now().plusDays(expiryDays.toLong()).withHour(23).withMinute(59).withSecond(0).withNano(0).toString())
                                        call("POST", "/topics", body) {
                                            title = ""; detail = ""; minAge = ""; maxAge = ""; selectedGenders = emptySet()
                                            editingNewTopic = false
                                            loadTopics(reset = true)
                                        }
                                    }
                                )
                            }
                        }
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
                            Column(Modifier.padding(16.dp)) { Input("搜索小区名称", query) { query = it } }
                            Section {
                                Text("选择你所在的小区", color = Muted, style = MaterialTheme.typography.labelLarge)
                                for (i in 0 until communities.length()) {
                                    val item = communities.optJSONObject(i) ?: continue
                                    val name = item.optString("name")
                                    if (name.contains(query.trim(), ignoreCase = true)) {
                                        MethodRow("社区", name) {
                                            navigate("register", mapOf(
                                                "identityType" to identityType,
                                                "communityId" to item.optString("id"),
                                                "communityName" to name
                                            ))
                                        }
                                        HorizontalDivider(color = Page)
                                    }
                                }
                                if (communities.length() == 0 && !busy) Text("暂无小区，请稍后重试", color = Muted)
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
                        "settings" -> SettingsContent(
                            nickname = currentUser.optString("nickname"),
                            avatarUrl = currentUser.optString("avatarUrl"),
                            communityName = currentUser.optString("communityName"),
                            gender = currentUser.optString("gender"),
                            birthDate = currentUser.optString("birthDate"),
                            busy = busy,
                            onSave = { body -> call("PATCH", "/me", body) { currentUser = it.getJSONObject("data"); status = "资料已保存" } },
                            onLogout = { saveToken(""); navigate("welcome", emptyMap()) }
                        )                        "home", "room" -> if (screen == "home" && tab == "topics") {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (topicSearchExpanded) {
                                    OutlinedTextField(
                                        value = search, onValueChange = { search = it }, singleLine = true,
                                        placeholder = { Text("搜索你感兴趣的主题", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        leadingIcon = { Text("⌕", color = Muted) },
                                        trailingIcon = { IconButton(onClick = { topicSearchExpanded = false; search = "" }) { Text("×", color = Muted) } },
                                        shape = RoundedCornerShape(12.dp), colors = OutlinedTextFieldDefaults.colors(
                                            unfocusedContainerColor = Color(0xFFF0F2F5), focusedContainerColor = Color.White,
                                            unfocusedBorderColor = Color.Transparent, focusedBorderColor = Green
                                        ), modifier = Modifier.weight(1f)
                                    )
                                }

                            }
                            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("推荐", "附近", "运动", "游戏", "旅行", "美食").forEach { item ->
                                        FilterChip(selected = category == item, onClick = { category = item }, label = { Text(item) },
                                            shape = RoundedCornerShape(16.dp), colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = Color(0xFFE7F4EF), selectedLabelColor = GreenAction
                                            ))
                                    }
                                }
                            }
                            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("主题广场", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                TextButton(onClick = { loadTopics(reset = true) }) { Text("刷新") }
                            }
                            val communityTopics = (0 until topics.length()).mapNotNull { topics.optJSONObject(it) }
                                .filter { it.optString("publisherId") != currentUser.optString("id") }
                            if (communityTopics.isEmpty() && !busy && !topicLoading) EmptyState("暂无小区主题", "稍后再来看看新发布的主题")
                            for (item in communityTopics) {
                                val id = item.optString("id")
                                val publisherId = item.optString("publisherId")
                                val publisher = publisherProfiles[publisherId]
                                    ?: item.optJSONObject("publisher") ?: item.optJSONObject("user") ?: JSONObject()
                                val isCurrentUser = publisherId.isNotBlank() && publisherId == currentUser.optString("id")
                                val authorName = publisher.optString("nickname").takeIf { it.isNotBlank() }
                                    ?: if (isCurrentUser) currentUser.optString("nickname", "用户") else "用户 · ${publisherId.takeLast(4)}"
                                val avatarUrl = publisher.optString("avatarUrl").ifBlank {
                                    if (isCurrentUser) currentUser.optString("avatarUrl") else ""
                                }
                                TopicCard(
                                    title = item.optString("title"), detail = item.optString("detail"),
                                    authorName = authorName, avatarUrl = avatarUrl,
                                    publishedAt = relativeTime(item.optString("createdAt")), isOwn = false,
                                    onOpen = { selectedTopic = item }
                                ) {
                                        call("POST", "/topics/$id/accept") { result ->
                                            val acceptedRoomId = result.optJSONObject("data")?.optString("roomId").orEmpty()
                                            if (acceptedRoomId.isNotBlank() && acceptedRoomId != "null") {
                                                navigate("room", mapOf("roomId" to acceptedRoomId))
                                            } else status = "已接受邀请"
                                        }
                                }
                            }
                        } else if (screen == "home" && tab == "profile") {
                            ProfileContent(onLogout = { saveToken(""); navigate("welcome", emptyMap()) }, onSettings = { navigate("settings", emptyMap()) }, nickname = currentUser.optString("nickname"), avatarUrl = currentUser.optString("avatarUrl"), communityName = currentUser.optString("communityName"))
                        } else {
                            if (screen == "home") {
                                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    OutlinedTextField(value = search, onValueChange = { search = it }, singleLine = true,
                                        placeholder = { Text("搜索主题或聊天记录") }, leadingIcon = { Text("⌕", color = Muted) },
                                        shape = RoundedCornerShape(12.dp), colors = OutlinedTextFieldDefaults.colors(
                                            unfocusedContainerColor = Color(0xFFF0F2F5), focusedContainerColor = Color.White,
                                            unfocusedBorderColor = Color.Transparent, focusedBorderColor = Green
                                        ), modifier = Modifier.fillMaxWidth())
                                }
                                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("最近聊天", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink, modifier = Modifier.weight(1f))
                                    Text("${rooms.length()} 个主题", color = Muted, style = MaterialTheme.typography.labelMedium)
                                }
                                if (rooms.length() == 0 && !busy && !roomLoading) EmptyState("还没有聊天", "接受主题邀请后，可以在这里继续交流")
                                for (i in 0 until rooms.length()) {
                                    val item = rooms.optJSONObject(i) ?: continue
                                    val topicId = item.optString("topicId")
                                    val roomIdValue = item.optString("id")
                                    val lastMessage = roomLastMessages[roomIdValue]
                                    ConversationRow(
                                        title = topicTitles[topicId] ?: item.optString("title").takeIf { it.isNotBlank() } ?: "主题聊天室",
                                        preview = if (lastMessage == null) "加入聊天室，开始交流吧" else if (lastMessage.optBoolean("recalled")) "消息已撤回" else lastMessage.optString("content", "加入聊天室，开始交流吧"),
                                        time = lastMessage?.optString("createdAt")?.takeIf { !it.isNullOrBlank() } ?: item.optString("updatedAt", "最近"),
                                        unread = localUnreadCounts[roomIdValue] ?: 0
                                    ) {
                                        navigate("room", mapOf("roomId" to roomIdValue))
                                    }
                                }
                            } else {
                                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                                        Column(
                                            Modifier.fillMaxWidth().heightIn(min = maxHeight).verticalScroll(messageScrollState)
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom)
                                        ) {
                                        Text("今天", modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp), color = Tertiary, style = MaterialTheme.typography.labelSmall)
                                        if (messages.length() == 0 && !messageLoading) {
                                            EmptyState("还没有消息", "和主题伙伴打个招呼，开启交流吧")
                                        }
                                        for (i in 0 until messages.length()) {
                                            val item = messages.optJSONObject(i) ?: continue
                                            val senderId = item.optString("senderId")
                                            val mine = item.optBoolean("isSelf") || (currentUser.optString("id").isNotBlank() && senderId == currentUser.optString("id"))
                                            val previousSenderId = messages.optJSONObject(i - 1)?.optString("senderId")
                                            val showSender = i == 0 || previousSenderId != senderId
                                            val senderName = if (mine) "我" else messageSenderProfiles[senderId]?.optString("nickname")
                                                ?.takeIf { it.isNotBlank() } ?: "伙伴"
                                            MessageRow(
                                                content = if (item.optBoolean("recalled")) "消息已撤回" else item.optString("content"),
                                                sender = senderName, mine = mine, showSender = showSender,
                                                sendFailed = item.optBoolean("sendFailed")
                                            )
                                        }
                                        }
                                        }
                                        Row(Modifier.fillMaxWidth().background(Color.White).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        IconButton(onClick = { status = "附件功能即将开放" }, modifier = Modifier.size(48.dp)) { Text("＋", color = Muted, style = MaterialTheme.typography.titleLarge) }
                                        OutlinedTextField(value = draft, onValueChange = { draft = it }, placeholder = { Text("输入消息…") },
                                            shape = RoundedCornerShape(20.dp), minLines = 1, maxLines = 4,
                                            colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color(0xFFF0F2F5),
                                                focusedContainerColor = Color(0xFFF0F2F5), unfocusedBorderColor = Color.Transparent,
                                                focusedBorderColor = Green), modifier = Modifier.weight(1f))
                                        Button(onClick = {
                                            val content = draft.trim()
                                            val clientMessageId = UUID.randomUUID().toString()
                                            draft = ""
                                            val optimistic = json(
                                                "id" to clientMessageId,
                                                "clientMessageId" to clientMessageId,
                                                "senderId" to currentUser.optString("id"),
                                                "content" to content,
                                                "createdAt" to Instant.now().toString(),
                                                "isSelf" to true,
                                                "pending" to true
                                            )
                                            messages = orderMessages(JSONArray().apply {
                                                for (index in 0 until messages.length()) put(messages.optJSONObject(index))
                                                put(optimistic)
                                            })
                                            scope.launch {
                                                try {
                                                    val result = withContext(Dispatchers.IO) {
                                                        request(token, "POST", "/rooms/$roomId/messages", json(
                                                            "clientMessageId" to clientMessageId,
                                                            "messageType" to "text", "content" to content
                                                        ))
                                                    }
                                                    val sent = result.optJSONObject("data")?.let { JSONObject(it.toString()) }
                                                    if (sent != null) {
                                                        // The server response may omit sender identity; preserve ownership before rendering it.
                                                        sent.put("senderId", currentUser.optString("id"))
                                                        sent.put("isSelf", true)
                                                        sent.put("pending", false)
                                                        val updated = JSONArray()
                                                        for (index in 0 until messages.length()) {
                                                            val existing = messages.optJSONObject(index) ?: continue
                                                            if (existing.optString("clientMessageId") != clientMessageId) updated.put(existing)
                                                        }
                                                        updated.put(sent)
                                                        messages = orderMessages(updated)
                                                    }
                                                    scope.launch {
                                                        snapshotFlow { messageLoading }.first { loading -> !loading }
                                                        loadMessages()
                                                    }
                                                } catch (_: Exception) {
                                                    val updated = JSONArray()
                                                    for (index in 0 until messages.length()) {
                                                        val existing = messages.optJSONObject(index) ?: continue
                                                        val copy = JSONObject(existing.toString())
                                                        if (copy.optString("clientMessageId") == clientMessageId) {
                                                            copy.put("pending", false)
                                                            copy.put("sendFailed", true)
                                                        }
                                                        updated.put(copy)
                                                    }
                                                    messages = updated
                                                }
                                            }
                                        }, enabled = draft.isNotBlank(), modifier = Modifier.heightIn(min = 48.dp),
                                            shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 16.dp)) { Text("发送") }
                                    }
                                }
                            }
                        }
                    }
                }
                val activeScrollState = if (screen == "room") messageScrollState else feedScrollState
                val atTop = activeScrollState.value <= 40
                val atBottom = activeScrollState.maxValue - activeScrollState.value <= 40
                val boundaryHint = when {
                    screen == "room" && atTop -> when {
                        messageLoading -> "正在加载更早的消息…"
                        messageHasOlder -> "继续上滑查看更早的消息"
                        else -> "已经到顶了"
                    }
                    screen == "home" && tab == "topics" && atTop ->
                        if (topicEvictedCursors.isEmpty()) "已经到顶了" else "继续上滑查看上一页"
                    screen == "home" && tab == "topics" && atBottom -> when {
                        topicLoading -> "正在加载…"
                        !topicHasMore -> "没有更多内容了"
                        else -> null
                    }
                    screen == "home" && tab == "rooms" && atTop ->
                        if (roomEvictedCursors.isEmpty()) "已经到顶了" else "继续上滑查看上一页"
                    screen == "home" && tab == "rooms" && atBottom -> when {
                        roomLoading -> "正在加载…"
                        roomHasMore -> "继续下滑加载下一页"
                        else -> "没有更多内容了"
                    }
                    else -> null
                }
                val hintAlpha by animateFloatAsState(
                    targetValue = if (boundaryHint != null && (activeScrollState.isScrollInProgress ||
                        (screen == "home" && tab == "topics" && atBottom && !topicHasMore))) 1f else 0f,
                    animationSpec = tween(durationMillis = 180), label = "scrollBoundaryHint"
                )
                if (boundaryHint != null) {
                    Surface(
                        modifier = Modifier.align(if (atTop) Alignment.TopCenter else Alignment.BottomCenter)
                            .padding(12.dp).alpha(hintAlpha),
                        color = Color.White.copy(alpha = 0.96f), shape = RoundedCornerShape(20.dp), tonalElevation = 1.dp
                    ) {
                        Text(boundaryHint, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            color = Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
                }
                }
                if (screen == "home" && !topicRefreshScreen) {
                    NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
                        NavigationBarItem(selected = tab == "topics" && !publishScreen, onClick = { publishScreen = false; editingNewTopic = false; tab = "topics" },
                            icon = {
                                BadgedBox(badge = {
                                    if (topicUnreadCount > 0) Badge(containerColor = Color(0xFFD94C4C), contentColor = Color.White) {
                                        Text(if (topicUnreadCount > 99) "99+" else topicUnreadCount.toString())
                                    }
                                }) { Text("⌕") }
                            }, label = { Text("发现") })
                        NavigationBarItem(selected = publishScreen, onClick = { publishScreen = true; editingNewTopic = false; search = "" },
                            icon = { Text("＋", color = GreenAction, style = MaterialTheme.typography.titleLarge) }, label = { Text("发布") })
                        NavigationBarItem(selected = tab == "rooms" && !publishScreen, onClick = { publishScreen = false; editingNewTopic = false; tab = "rooms" },
                            icon = { Text("◉") }, label = { Text("消息") })
                        NavigationBarItem(selected = tab == "profile" && !publishScreen, onClick = { publishScreen = false; editingNewTopic = false; tab = "profile" },
                            icon = { androidx.compose.foundation.Canvas(Modifier.size(20.dp).semantics { contentDescription = "我的" }) {
                                val unit = size.minDimension / 24f
                                drawCircle(if (tab == "profile") Green else Muted, radius = 4f * unit, center = androidx.compose.ui.geometry.Offset(size.width / 2f, 7f * unit))
                                val path = androidx.compose.ui.graphics.Path().apply {
                                    moveTo(4f * unit, 21f * unit)
                                    quadraticTo(4f * unit, 13f * unit, 12f * unit, 13f * unit)
                                    quadraticTo(20f * unit, 13f * unit, 20f * unit, 21f * unit)
                                    close()
                                }
                                drawPath(path, if (tab == "profile") Green else Muted)
                            } }, label = { Text("我的") })
                    }
                }
            }
        }
    }
    selectedTopic?.let { item ->
        AlertDialog(
            onDismissRequest = { selectedTopic = null },
            title = { Text(item.optString("title"), color = Ink, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(item.optString("detail").ifBlank { "暂无详细介绍" }, color = Muted)
                    Text("发布于${relativeTime(item.optString("createdAt"))}", color = Tertiary, style = MaterialTheme.typography.labelMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    selectedTopic = null
                    val id = item.optString("id")
                    call("POST", "/topics/$id/accept") { result ->
                        val acceptedRoomId = result.optJSONObject("data")?.optString("roomId").orEmpty()
                        if (acceptedRoomId.isNotBlank() && acceptedRoomId != "null") navigate("room", mapOf("roomId" to acceptedRoomId))
                        else status = "已接受邀请"
                    }
                }) { Text("申请加入", color = GreenAction) }
            },
            dismissButton = { TextButton(onClick = { selectedTopic = null }) { Text("关闭") } },
            containerColor = Color.White
        )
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
        Text("⋯", color = Muted, style = MaterialTheme.typography.titleLarge)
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

@Composable
private fun PublishListContent(
    topics: JSONArray, currentUser: JSONObject, loading: Boolean, loadMode: String, hasMore: Boolean,
    onRefresh: () -> Unit, onLoadMore: () -> Unit, onNewTopic: () -> Unit
) {
    val ownTopics = (0 until topics.length()).mapNotNull { topics.optJSONObject(it) }
        .filter { it.optString("publisherId") == currentUser.optString("id") }
    val listScrollState = rememberScrollState()
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("我的主题", style = MaterialTheme.typography.headlineSmall, color = Ink, fontWeight = FontWeight.Bold)
            Text("管理你发起的社区活动与话题", style = MaterialTheme.typography.bodyMedium, color = Muted)
        }
        Column(Modifier.weight(1f).fillMaxWidth()
            .verticalScroll(listScrollState)
            .pointerInput(listScrollState, loading, hasMore) {
                var dragTotal = 0f
                detectVerticalDragGestures(
                    onDragEnd = {
                        when {
                            dragTotal >= 96f && listScrollState.value == 0 && !loading -> onRefresh()
                            dragTotal <= -96f && listScrollState.value >= listScrollState.maxValue && !loading && hasMore -> onLoadMore()
                        }
                        dragTotal = 0f
                    },
                    onDragCancel = { dragTotal = 0f }
                ) { change, dragAmount ->
                    val atTop = listScrollState.value == 0
                    val atBottom = listScrollState.value >= listScrollState.maxValue
                    if ((atTop && dragAmount > 0) || (atBottom && dragAmount < 0)) {
                        dragTotal += dragAmount
                        change.consume()
                    }
                }
            }, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (loading && loadMode == "refresh") {
                RefreshStatus("正在刷新主题…")
            } else if (loading && loadMode == "more") {
                RefreshStatus("正在加载更多…")
            }
            if (ownTopics.isEmpty() && !loading) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 22.dp)
                    .background(Color.White, RoundedCornerShape(20.dp)).padding(horizontal = 24.dp, vertical = 34.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(64.dp).background(Color(0xFFE7F4EF), CircleShape), contentAlignment = Alignment.Center) {
                        Text("＋", color = GreenAction, style = MaterialTheme.typography.headlineMedium)
                    }
                    Text("还没有发布主题", style = MaterialTheme.typography.titleMedium, color = Ink, fontWeight = FontWeight.SemiBold)
                    Text("发起一次活动，认识兴趣相投的邻居", style = MaterialTheme.typography.bodyMedium, color = Muted)
                }
            }
            ownTopics.forEach { item ->
                MyTopicCard(item, currentUser)
            }
            if (!loading && !hasMore && ownTopics.isNotEmpty()) {
                Text("已经到底了", Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    color = Tertiary, style = MaterialTheme.typography.labelMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            if (loading && ownTopics.isEmpty()) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally), color = Green)
        }
    }
}

@Composable
private fun RefreshStatus(label: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Green)
        Text(label, Modifier.padding(start = 10.dp), color = Muted, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun TopicRefreshPage() {
    val transition = rememberInfiniteTransition(label = "topicRefresh")
    val pulse by transition.animateFloat(
        initialValue = 0.82f, targetValue = 1.18f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "refreshPulse"
    )
    val spin by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1150), RepeatMode.Restart),
        label = "refreshSpin"
    )
    Box(Modifier.fillMaxSize().background(Page), contentAlignment = Alignment.Center) {
        Box(Modifier.size(152.dp).graphicsLayer {
            scaleX = pulse
            scaleY = pulse
            alpha = (1.18f - pulse).coerceIn(0.18f, 0.42f)
        }.border(2.dp, Green.copy(alpha = 0.32f), CircleShape))
        Box(Modifier.size(108.dp).background(Color(0xFFE5F4EF), CircleShape), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                modifier = Modifier.size(62.dp).graphicsLayer { rotationZ = spin },
                strokeWidth = 5.dp, color = GreenAction, trackColor = Color.White
            )
        }
    }
}

@Composable
private fun MyTopicCard(item: JSONObject, currentUser: JSONObject) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).background(Color.White, RoundedCornerShape(18.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            UserAvatar(currentUser.optString("nickname", "我"), currentUser.optString("avatarUrl"), 40)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(currentUser.optString("nickname", "我"), color = Ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                Text(relativeTime(item.optString("createdAt")), color = Tertiary, style = MaterialTheme.typography.labelSmall)
            }
            Text("已发布", color = GreenAction, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium,
                modifier = Modifier.background(Color(0xFFE7F4EF), RoundedCornerShape(20.dp)).padding(horizontal = 10.dp, vertical = 6.dp))
        }
        Text(item.optString("title"), style = MaterialTheme.typography.titleMedium, color = Ink, fontWeight = FontWeight.SemiBold,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(item.optString("detail"), style = MaterialTheme.typography.bodyMedium, color = Muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun NewTopicContent(
    title: String, detail: String, minAge: String, maxAge: String, selectedGenders: Set<String>, expiryDays: Int,
    busy: Boolean, onTitleChange: (String) -> Unit, onDetailChange: (String) -> Unit,
    onMinAgeChange: (String) -> Unit, onMaxAgeChange: (String) -> Unit,
    onGenderToggle: (String) -> Unit, onExpiryChange: (Int) -> Unit,
    onBack: () -> Unit, onPublish: () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(onClick = onBack, shape = CircleShape, color = Color.White) {
                Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) { Text("←", color = Ink, style = MaterialTheme.typography.headlineSmall) }
            }
            Column {
                Text("新建主题", style = MaterialTheme.typography.headlineSmall, color = Ink, fontWeight = FontWeight.Bold)
                Text("写清计划，让邻居更容易加入", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        }
        Section {
            Text("主题信息", style = MaterialTheme.typography.titleMedium, color = Ink, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(value = title, onValueChange = onTitleChange, modifier = Modifier.fillMaxWidth(),
                label = { Text("主题名称") }, placeholder = { Text("例如：周末晨跑搭子") }, singleLine = true,
                supportingText = { Text("${title.length}/80") }, shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color(0xFFFAFBFC), focusedContainerColor = Color.White))
            OutlinedTextField(value = detail, onValueChange = onDetailChange, modifier = Modifier.fillMaxWidth().heightIn(min = 132.dp),
                label = { Text("主题内容") }, placeholder = { Text("介绍活动安排、地点和你希望认识的伙伴…") }, minLines = 4,
                shape = RoundedCornerShape(14.dp), colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color(0xFFFAFBFC), focusedContainerColor = Color.White))
        }
        Section {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("参与限制", style = MaterialTheme.typography.titleMedium, color = Ink, fontWeight = FontWeight.SemiBold)
                Text("选填", style = MaterialTheme.typography.labelSmall, color = GreenAction,
                    modifier = Modifier.background(Color(0xFFE7F4EF), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 4.dp))
            }
            Text("年龄范围", style = MaterialTheme.typography.labelLarge, color = Muted)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(minAge, onMinAgeChange, modifier = Modifier.weight(1f), label = { Text("最低年龄") },
                    suffix = { Text("岁") }, singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp))
                Text("至", color = Muted)
                OutlinedTextField(maxAge, onMaxAgeChange, modifier = Modifier.weight(1f), label = { Text("最高年龄") },
                    suffix = { Text("岁") }, singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp))
            }
            Text("允许参与的性别", style = MaterialTheme.typography.labelLarge, color = Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf("男", "女").forEach { gender ->
                    FilterChip(selected = gender in selectedGenders, onClick = { onGenderToggle(gender) }, label = { Text(gender) }, shape = RoundedCornerShape(12.dp))
                }
                Text("都不选表示不限", color = Tertiary, style = MaterialTheme.typography.labelSmall)
            }
            Text("主题有效期", style = MaterialTheme.typography.labelLarge, color = Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 3, 7, 14).forEach { days ->
                    FilterChip(selected = expiryDays == days, onClick = { onExpiryChange(days) }, label = { Text("$days 天") },
                        shape = RoundedCornerShape(12.dp), colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFFE7F4EF), selectedLabelColor = GreenAction))
                }
            }
        }
        Button(onClick = onPublish, enabled = title.isNotBlank() && detail.isNotBlank() && !busy &&
            (minAge.isBlank() || maxAge.isBlank() || minAge.toInt() <= maxAge.toInt()),
            modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = GreenAction)) {
            Text(if (busy) "正在发布…" else "发布主题", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
    }
}

private fun dropFirstItems(source: JSONArray, count: Int): JSONArray = JSONArray().apply {
    for (i in count.coerceAtMost(source.length()) until source.length()) put(source.optJSONObject(i))
}

private fun dropLastItems(source: JSONArray, count: Int): JSONArray = JSONArray().apply {
    for (i in 0 until (source.length() - count).coerceAtLeast(0)) put(source.optJSONObject(i))
}

private fun orderMessages(source: JSONArray): JSONArray {
    val items = (0 until source.length()).mapNotNull { source.optJSONObject(it) }
        .sortedBy { it.optString("createdAt") }
    return JSONArray().apply { items.forEach { put(it) } }
}

@Composable
private fun TopicGroupHeader(title: String, subtitle: String, tint: Color, accent: Color) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp)
        .background(tint, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.width(4.dp).height(30.dp).background(accent, RoundedCornerShape(2.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = accent, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun TopicCard(title: String, detail: String, authorName: String, avatarUrl: String, publishedAt: String, isOwn: Boolean = false, onOpen: () -> Unit = {}, onJoin: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).background(Color.White, RoundedCornerShape(12.dp))
            .clickable(onClick = onOpen).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            UserAvatar(name = authorName, imageUrl = avatarUrl, size = 38)
            Column(Modifier.weight(1f)) {
                Text(authorName, style = MaterialTheme.typography.labelLarge, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(publishedAt, style = MaterialTheme.typography.labelSmall, color = Tertiary)
            }
            Text(if (isOwn) "我的" else "小区", color = if (isOwn) GreenAction else Color(0xFF526B9A), style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.background(if (isOwn) Color(0xFFE7F4EF) else Color(0xFFEAF0FA), RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 4.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = Muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("兴趣搭子  ·  等你加入", style = MaterialTheme.typography.labelMedium, color = Tertiary, modifier = Modifier.weight(1f))
            FilledTonalButton(onClick = onJoin, enabled = !isOwn, modifier = Modifier.heightIn(min = 40.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFFE7F4EF), contentColor = GreenAction)) {
                Text(if (isOwn) "我的主题" else "申请加入")
            }
        }
    }
}

@Composable
private fun UserAvatar(name: String, imageUrl: String, size: Int) {
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, key1 = imageUrl) {
        value = if (imageUrl.isBlank()) null else withContext(Dispatchers.IO) {
            runCatching { URL(imageUrl).openConnection().apply { connectTimeout = 5000; readTimeout = 5000 }.getInputStream().use(BitmapFactory::decodeStream) }.getOrNull()
        }
    }
    if (bitmap != null) {
        androidx.compose.foundation.Image(bitmap!!.asImageBitmap(), contentDescription = "$name 的头像",
            modifier = Modifier.size(size.dp).clip(CircleShape), contentScale = ContentScale.Crop)
    } else {
        Box(Modifier.size(size.dp).background(Color(0xFFE7F4EF), CircleShape), contentAlignment = Alignment.Center) {
            Text(name.firstOrNull()?.toString() ?: "用", color = GreenAction, fontWeight = FontWeight.Medium)
        }
    }
}

private fun relativeTime(value: String): String {
    if (value.isBlank()) return "发布时间未知"
    return runCatching {
        val published = Instant.parse(value)
        val elapsed = Duration.between(published, Instant.now()).coerceAtLeast(Duration.ZERO)
        when {
            elapsed.toMinutes() < 1 -> "刚刚发布"
            elapsed.toHours() < 1 -> "${elapsed.toMinutes()} 分钟前发布"
            elapsed.toDays() < 1 -> "${elapsed.toHours()} 小时前发布"
            elapsed.toDays() < 7 -> "${elapsed.toDays()} 天前发布"
            else -> DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneId.systemDefault()).format(published)
        }
    }.getOrElse { "发布时间未知" }
}

@Composable
private fun ConversationRow(title: String, preview: String, time: String, unread: Int, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).background(Color.White).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.TopEnd) {
            Box(Modifier.align(Alignment.Center).size(48.dp).background(Color(0xFFE7F4EF), CircleShape), contentAlignment = Alignment.Center) {
                Text(title.take(1), color = GreenAction, fontWeight = FontWeight.Medium)
            }
            if (unread > 0) Box(Modifier.sizeIn(minWidth = 18.dp, minHeight = 18.dp).background(Color(0xFFD94C4C), CircleShape).padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
                Text(if (unread > 99) "99+" else unread.toString(), color = Color.White, style = MaterialTheme.typography.labelSmall)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = Ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(time.takeLast(5), style = MaterialTheme.typography.labelSmall, color = Tertiary)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(preview, style = MaterialTheme.typography.bodyMedium, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
        }
    }
    HorizontalDivider(Modifier.padding(start = 76.dp), color = Color(0xFFE6E9ED), thickness = 0.5.dp)
}

@Composable
private fun MessageRow(content: String, sender: String, mine: Boolean, showSender: Boolean, sendFailed: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom) {
        if (!mine && showSender) Box(Modifier.padding(end = 8.dp).size(36.dp).background(Color(0xFFE7F4EF), CircleShape), contentAlignment = Alignment.Center) {
            Text(sender.take(1), color = GreenAction, style = MaterialTheme.typography.labelLarge)
        }
        Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start, modifier = Modifier.widthIn(max = 290.dp)) {
            if (!mine && showSender) Text(sender, style = MaterialTheme.typography.labelSmall, color = Muted, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
            Text(content, modifier = Modifier.background(if (mine) SelfBubble else Color.White, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                style = MaterialTheme.typography.bodyLarge, color = Ink)
        }
        if (mine && sendFailed) {
            Box(Modifier.padding(start = 6.dp).size(20.dp).background(Color(0xFFD94C4C), CircleShape), contentAlignment = Alignment.Center) {
                Text("!", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ProfileContent(onLogout: () -> Unit, onSettings: () -> Unit, nickname: String, avatarUrl: String, communityName: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(16.dp)).padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            UserAvatar(name = nickname.ifBlank { "我" }, imageUrl = avatarUrl, size = 76)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    nickname.ifBlank { "我的账号" }, color = Ink,
                    fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    communityName.ifBlank { "欢迎来到 Part" }, color = Muted,
                    fontSize = 14.sp, lineHeight = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().height(68.dp).background(Color.White, RoundedCornerShape(16.dp))
                .clickable(onClick = onSettings).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.size(40.dp).background(Color(0xFFE8F5EF), CircleShape), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.size(20.dp).semantics { contentDescription = "设置" }) {
                    val unit = size.minDimension / 24f
                    val path = androidx.compose.ui.graphics.Path().apply {
                        addOval(androidx.compose.ui.geometry.Rect(9f * unit, 9f * unit, 15f * unit, 15f * unit))
                        moveTo(12f * unit, 2f * unit); lineTo(12f * unit, 6f * unit)
                        moveTo(12f * unit, 18f * unit); lineTo(12f * unit, 22f * unit)
                        moveTo(2f * unit, 12f * unit); lineTo(6f * unit, 12f * unit)
                        moveTo(18f * unit, 12f * unit); lineTo(22f * unit, 12f * unit)
                    }
                    drawPath(path, GreenAction, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f * unit, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                    drawCircle(GreenAction, radius = 7f * unit, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f * unit))
                }
            }
            Text("设置", modifier = Modifier.weight(1f), color = Ink, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
            Text("›", color = Tertiary, fontSize = 22.sp, lineHeight = 24.sp)
        }
        TextButton(
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) {
            Text("退出登录", color = Color(0xFFD94C4C), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
    }
}
@Composable
private fun SettingsContent(nickname: String, avatarUrl: String, communityName: String, gender: String, birthDate: String, busy: Boolean, onSave: (JSONObject) -> Unit, onLogout: () -> Unit) {
    var editedNickname by remember(nickname) { mutableStateOf(nickname) }
    var editedBirthDate by remember(birthDate) { mutableStateOf(birthDate) }
    var editedGender by remember(gender) { mutableStateOf(gender) }
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Section {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                UserAvatar(name = editedNickname.ifBlank { "我" }, imageUrl = avatarUrl, size = 64)
                Input("昵称", editedNickname) { editedNickname = it.take(32) }
            }
            HorizontalDivider(color = Page)
            Text("个人资料", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink)
            Input("出生日期（YYYY-MM-DD）", editedBirthDate) { editedBirthDate = it.take(10) }
            Text("性别", color = Muted, style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("男", "女", "其他").forEach { option -> FilterChip(selected = editedGender == option, onClick = { editedGender = option }, label = { Text(option) }) }
            }
            Text("年龄将根据出生日期计算", style = MaterialTheme.typography.bodySmall, color = Muted)
            PrimaryButton("保存资料", enabled = !busy && editedNickname.isNotBlank() && (editedBirthDate.isBlank() || editedBirthDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}")))) {
                onSave(json("nickname" to editedNickname.trim(), "gender" to editedGender, "birthDate" to editedBirthDate))
            }
        }
        Section {
            Text("账号与社区", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink)
            HorizontalDivider(color = Page)
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("当前小区", modifier = Modifier.weight(1f), color = Ink)
                Text(communityName.ifBlank { "暂未设置" }, color = Muted)
            }
        }
        Section {
            Text("应用信息", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink)
            HorizontalDivider(color = Page)
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("鐗堟湰", modifier = Modifier.weight(1f), color = Ink)
                Text("Part 1.0", color = Muted)
            }
        }
        TextButton(onClick = onLogout, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("退出登录", color = Color(0xFFD94C4C))
        }
    }
}




