package ru.kmv.guest

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private const val API_BASE = "http://127.0.0.1:8000"

private val Green = Color(0xFF168C78)
private val Background = Color(0xFFF5F8F6)
private val Dark = Color(0xFF19352F)

data class Place(
    val id: Int,
    val name: String,
    val description: String,
    val category: String,
    val city: String
)

data class ChatMessage(
    val role: String,
    val content: String
)

object ApiClient {
    private fun request(
        path: String,
        method: String = "GET",
        body: JSONObject? = null
    ): String {
        val connection = URL("$API_BASE$path").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 10000
            connection.readTimeout = 45000
            connection.setRequestProperty("Accept", "application/json")

            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use {
                    it.write(body.toString().toByteArray(Charsets.UTF_8))
                }
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }

            val response = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val detail = try {
                    JSONObject(response).optString("detail", response)
                } catch (_: Exception) {
                    response
                }
                throw Exception("Ошибка сервера ($code): $detail")
            }
            return response
        } finally {
            connection.disconnect()
        }
    }

    suspend fun getPlaces(search: String = ""): List<Place> =
        withContext(Dispatchers.IO) {
            val encoded = URLEncoder.encode(search, "UTF-8")
            val path = if (search.isBlank()) {
                "/api/places"
            } else {
                "/api/places?search=$encoded"
            }

            val array = JSONArray(request(path))
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    add(
                        Place(
                            id = item.optInt("id"),
                            name = item.optString("name"),
                            description = item.optString("description"),
                            category = item.optString("category"),
                            city = item.optString("city")
                        )
                    )
                }
            }
        }

    suspend fun sendMessage(
        message: String,
        conversationId: Int?
    ): Pair<Int, String> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("message", message)
            if (conversationId != null) {
                put("conversation_id", conversationId)
            }
        }

        val result = JSONObject(request("/api/chat", "POST", body))
        Pair(
            result.getInt("conversation_id"),
            result.optString("answer", "Ответ не получен")
        )
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Green,
                    background = Background,
                    surface = Color.White
                )
            ) {
                KMVGuestApp()
            }
        }
    }
}

@Composable
fun KMVGuestApp() {
    var currentPage by remember { mutableStateOf("home") }
    var selectedPlace by remember { mutableStateOf<Place?>(null) }

    BackHandler(enabled = currentPage != "home") {
        if (currentPage == "detail") {
            currentPage = "places"
            selectedPlace = null
        } else {
            currentPage = "home"
        }
    }

    val selectedTab = when (currentPage) {
        "home" -> 0
        "places", "detail", "hotels" -> 1
        "routes" -> 2
        else -> 3
    }

    Scaffold(
        containerColor = Background,
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                val items = listOf(
                    "Главная" to Icons.Default.Home,
                    "Места" to Icons.Default.Place,
                    "Маршруты" to Icons.Default.Route,
                    "Профиль" to Icons.Default.Person
                )

                items.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = {
                            currentPage = when (index) {
                                0 -> "home"
                                1 -> "places"
                                2 -> "routes"
                                else -> "profile"
                            }
                        },
                        icon = { Icon(item.second, contentDescription = item.first) },
                        label = { Text(item.first) }
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (currentPage) {
                "home" -> HomeScreen { currentPage = it }
                "places" -> PlacesScreen(
                    onPlaceClick = {
                        selectedPlace = it
                        currentPage = "detail"
                    }
                )
                "detail" -> selectedPlace?.let {
                    PlaceDetailScreen(it)
                }
                "hotels" -> HotelsScreen()
                "routes" -> RoutesScreen()
                "profile" -> ProfileScreen()
                "assistant" -> AssistantScreen()
            }
        }
    }
}

@Composable
fun HomeScreen(onNavigate: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Background)
            .padding(20.dp)
    ) {
        Text("КМВ Гость", fontSize = 29.sp, fontWeight = FontWeight.Bold, color = Dark)
        Text("Открой для себя Кавказские Минеральные Воды", fontSize = 14.sp, color = Color.Gray)

        Spacer(Modifier.height(22.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Green)
        ) {
            Column(Modifier.padding(22.dp)) {
                Text("Добро пожаловать!", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Твой персональный гид по Пятигорску и всему региону КМВ.",
                    color = Color.White,
                    fontSize = 15.sp
                )
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = { onNavigate("places") },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Green
                    )
                ) {
                    Text("Начать путешествие")
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Text("Исследуй регион", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Dark)
        Spacer(Modifier.height(12.dp))

        FeatureCard("🏛️", "Достопримечательности", "Места из базы данных приложения") {
            onNavigate("places")
        }
        FeatureCard("🏨", "Отели и жильё", "Раздел размещения") {
            onNavigate("hotels")
        }
        FeatureCard("🗺️", "Маршруты", "Идеи для путешествий") {
            onNavigate("routes")
        }
        FeatureCard("🤖", "ИИ-консьерж", "Задай вопрос туристическому помощнику") {
            onNavigate("assistant")
        }

        Spacer(Modifier.height(12.dp))
        Text(
            "КМВ Гость · Версия 1.2",
            modifier = Modifier.align(Alignment.CenterHorizontally),
            color = Color.Gray,
            fontSize = 12.sp
        )
    }
}

@Composable
fun FeatureCard(
    icon: String,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(icon, fontSize = 30.sp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, color = Dark)
                Text(subtitle, fontSize = 12.sp, color = Color.Gray)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Green)
        }
    }
}

@Composable
fun SectionHeader(title: String, description: String) {
    Column(Modifier.padding(bottom = 18.dp)) {
        Text(title, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Dark)
        Spacer(Modifier.height(6.dp))
        Text(description, fontSize = 14.sp, color = Color.Gray)
    }
}

@Composable
fun PlacesScreen(onPlaceClick: (Place) -> Unit) {
    var places by remember { mutableStateOf<List<Place>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun loadPlaces(query: String) {
        loading = true
        error = null
        try {
            places = ApiClient.getPlaces(query)
        } catch (e: Exception) {
            error = e.message ?: "Не удалось загрузить места"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        loadPlaces("")
    }

    LaunchedEffect(search) {
        delay(350)
        loadPlaces(search)
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp)
    ) {
        Spacer(Modifier.height(18.dp))
        SectionHeader(
            "Достопримечательности",
            "Каталог загружается с сервера КМВ Гость"
        )

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            placeholder = { Text("Поиск по названию или городу") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (search.isNotEmpty()) {
                    IconButton(onClick = { search = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Очистить")
                    }
                }
            }
        )

        Spacer(Modifier.height(12.dp))

        when {
            loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Green)
                }
            }

            error != null -> {
                Column(
                    Modifier.fillMaxWidth().padding(top = 35.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.CloudOff, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(42.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("Не удалось связаться с сервером", fontWeight = FontWeight.Bold, color = Dark)
                    Text(error ?: "", color = Color.Gray, fontSize = 12.sp)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { scope.launch { loadPlaces(search) } }) {
                        Text("Повторить")
                    }
                }
            }

            places.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Ничего не найдено", color = Color.Gray)
                }
            }

            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text(
                            "Найдено мест: ${places.size}",
                            color = Green,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    items(places, key = { it.id }) { place ->
                        PlaceCard(place, onClick = { onPlaceClick(place) })
                    }
                }
            }
        }
    }
}

@Composable
fun PlaceCard(place: Place, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                when (place.category.lowercase()) {
                    "природа" -> "⛰️"
                    "парк" -> "🌳"
                    "история" -> "🏛️"
                    "развлечения" -> "🚡"
                    else -> "📍"
                },
                fontSize = 30.sp
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(place.name, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Dark)
                Text(place.description, fontSize = 13.sp, color = Color.Gray, maxLines = 2)
                Spacer(Modifier.height(6.dp))
                Text("${place.category} · ${place.city}", fontSize = 12.sp, color = Green)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Green)
        }
    }
}

@Composable
fun PlaceDetailScreen(place: Place) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(20.dp)
    ) {
        Text("Достопримечательность", color = Green, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(14.dp))
        Text(place.name, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Dark)
        Spacer(Modifier.height(18.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(Modifier.padding(20.dp)) {
                Text("📍 ${place.city}", fontSize = 16.sp, color = Green, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Text("Категория: ${place.category}", color = Color.Gray)
                Spacer(Modifier.height(18.dp))
                Text("Описание", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Dark)
                Spacer(Modifier.height(8.dp))
                Text(place.description, fontSize = 16.sp, color = Dark, lineHeight = 24.sp)
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("Информация загружена из базы данных приложения.", fontSize = 12.sp, color = Color.Gray)
    }
}

@Composable
fun AssistantScreen() {
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var conversationId by remember { mutableStateOf<Int?>(null) }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val messages = remember {
        mutableStateListOf(
            ChatMessage(
                "assistant",
                "Привет! Я туристический помощник КМВ Гость. Спроси меня о достопримечательностях, маршрутах и отдыхе в регионе."
            )
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(16.dp))
        SectionHeader("ИИ-консьерж", "Задай вопрос о путешествии по КМВ")

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages) { message ->
                val isUser = message.role == "user"
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                ) {
                    Card(
                        modifier = Modifier.widthIn(max = 310.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isUser) Green else Color.White
                        )
                    ) {
                        Text(
                            message.content,
                            Modifier.padding(14.dp),
                            color = if (isUser) Color.White else Dark,
                            fontSize = 14.sp
                        )
                    }
                }
            }

            if (sending) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Green
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Консьерж отвечает...", color = Color.Gray, fontSize = 13.sp)
                    }
                }
            }
        }

        if (error != null) {
            Text(error ?: "", color = Color.Red, fontSize = 12.sp)
        }

        Row(
            Modifier.fillMaxWidth().padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Напиши сообщение...") },
                shape = RoundedCornerShape(18.dp),
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        val text = input.trim()
                        if (text.isNotEmpty() && !sending) {
                            input = ""
                            error = null
                            messages.add(ChatMessage("user", text))
                            sending = true
                            scope.launch {
                                try {
                                    val result = ApiClient.sendMessage(text, conversationId)
                                    conversationId = result.first
                                    messages.add(ChatMessage("assistant", result.second))
                                } catch (e: Exception) {
                                    error = e.message ?: "Ошибка отправки"
                                } finally {
                                    sending = false
                                }
                            }
                        }
                    }
                )
            )
            Spacer(Modifier.width(8.dp))
            IconButton(
                enabled = input.isNotBlank() && !sending,
                onClick = {
                    val text = input.trim()
                    input = ""
                    error = null
                    messages.add(ChatMessage("user", text))
                    sending = true
                    scope.launch {
                        try {
                            val result = ApiClient.sendMessage(text, conversationId)
                            conversationId = result.first
                            messages.add(ChatMessage("assistant", result.second))
                        } catch (e: Exception) {
                            error = e.message ?: "Ошибка отправки"
                        } finally {
                            sending = false
                        }
                    }
                },
                modifier = Modifier.size(52.dp).background(Green, RoundedCornerShape(16.dp))
            ) {
                Icon(Icons.Default.Send, contentDescription = "Отправить", tint = Color.White)
            }
        }
    }
}

@Composable
fun InfoCard(
    icon: String,
    title: String,
    description: String,
    extra: String = ""
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Text(icon, fontSize = 32.sp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Dark)
                Spacer(Modifier.height(5.dp))
                Text(description, fontSize = 13.sp, color = Color.Gray)
                if (extra.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(extra, fontSize = 12.sp, color = Green, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun HotelsScreen() {
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        SectionHeader("Отели и жильё", "Раздел размещения в регионе КМВ")
        InfoCard("🏨", "Отели Пятигорска", "Каталог гостиниц будет подключён отдельным этапом.", "Пятигорск")
        InfoCard("🌿", "Санатории Кисловодска", "Информация о санаториях и отдыхе.", "Кисловодск")
        InfoCard("🏡", "Апартаменты", "Варианты самостоятельного проживания.", "Регион КМВ")
        Text("Пока здесь представлены категории, а не реальные предложения с ценами и бронированием.", color = Color.Gray, fontSize = 12.sp)
    }
}

@Composable
fun RoutesScreen() {
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        SectionHeader("Маршруты", "Идеи для путешествий по Кавказским Минеральным Водам")
        InfoCard("🚶", "Прогулка по Пятигорску", "Парк Цветник, Эолова арфа, грот Дианы и озеро Провал.", "Примерно 2–3 часа")
        InfoCard("🌳", "Курортный Кисловодск", "Прогулка по Курортному парку и знакомство с Нарзанной галереей.", "Примерно 3–4 часа")
        InfoCard("⛰️", "Восхождение на Бештау", "Пешеходный маршрут для любителей природы и горных видов.", "Продолжительность зависит от темпа")
        InfoCard("💧", "Ессентуки", "Знакомство с курортной архитектурой и питьевыми галереями.", "Примерно 2 часа")
        InfoCard("🏞️", "Железноводск", "Каскадная лестница, Курортное озеро и прогулка по парку.", "Примерно 2–3 часа")
    }
}

@Composable
fun ProfileScreen() {
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        SectionHeader("Профиль", "Твои настройки и избранное")
        InfoCard("👤", "Мой профиль", "Персональные данные и настройки пользователя.")
        InfoCard("❤️", "Избранное", "Здесь будут храниться сохранённые места и маршруты.")
        InfoCard("⚙️", "Настройки", "Настройки приложения и уведомлений.")
        InfoCard("ℹ️", "О приложении", "КМВ Гость — твой помощник в путешествии по региону.")
    }
}
