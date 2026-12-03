package ru.kmv.guest

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Green = Color(0xFF168C78)
private val Background = Color(0xFFF5F8F6)
private val Dark = Color(0xFF19352F)
private val Sun = Color(0xFFD9952B)
private val LineColor = Color(0xFFD3DFDA)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val state = AppState(applicationContext)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(primary = Green, background = Background, surface = Color.White)
            ) {
                KMVGuestApp(state)
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/*  Каркас: баннер города, 5 вкладок, экраны поверх                    */
/* ------------------------------------------------------------------ */

@Composable
fun KMVGuestApp(state: AppState) {
    val ctx = LocalContext.current
    var tab by remember { mutableStateOf(0) }
    var detailId by remember { mutableStateOf<String?>(null) }
    var requestId by remember { mutableStateOf<String?>(null) }
    var assistant by remember { mutableStateOf(false) }
    var cityPicker by remember { mutableStateOf(false) }
    var placesCat by remember { mutableStateOf(Cat.ALL) }
    var routeTo by remember { mutableStateOf<String?>(null) }

    val cityId = state.city
    if (cityId == null) {
        CityPickerScreen(state, canClose = false, onClose = {})
        return
    }
    val city = Catalog.city(cityId)

    BackHandler(enabled = requestId != null || detailId != null || assistant || cityPicker || tab != 0) {
        when {
            requestId != null -> requestId = null
            detailId != null -> detailId = null
            assistant -> assistant = false
            cityPicker -> cityPicker = false
            else -> tab = 0
        }
    }

    val tabs = listOf(
        "Главная" to Icons.Default.Home,
        "Места" to Icons.Default.Place,
        "Маршрут" to Icons.Default.Route,
        "Транспорт" to Icons.Default.DirectionsBus,
        "Профиль" to Icons.Default.Person
    )

    Scaffold(
        containerColor = Background,
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                tabs.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = {
                            tab = i
                            detailId = null
                            requestId = null
                            assistant = false
                            cityPicker = false
                        },
                        icon = { Icon(t.second, contentDescription = t.first) },
                        label = { Text(t.first, fontSize = 11.sp, maxLines = 1) }
                    )
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            TopBanner(city, onCity = { cityPicker = true }, onAssistant = { assistant = true })
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    cityPicker -> CityPickerScreen(state, canClose = true, onClose = { cityPicker = false; routeTo = null })
                    assistant -> AssistantScreen(city)
                    requestId != null -> RequestScreen(state, city, requestId!!, onDone = { requestId = null; tab = 4 })
                    detailId != null -> PlaceDetailScreen(
                        state, detailId!!,
                        onRequest = { requestId = it },
                        onRoute = { routeTo = it; detailId = null; tab = 2 }
                    )
                    else -> when (tab) {
                        0 -> HomeScreen(
                            city,
                            onCategory = { placesCat = it; tab = 1 },
                            onRequest = { requestId = it },
                            onAssistant = { assistant = true }
                        )
                        1 -> PlacesScreen(state, city, placesCat, onCat = { placesCat = it }, onOpen = { detailId = it })
                        2 -> RouteScreen(state, city, routeTo, onPick = { routeTo = it }, onOpen = { detailId = it })
                        3 -> TransportScreen(city, onRequest = { requestId = it })
                        else -> ProfileScreen(state, city, onOpen = { detailId = it }, onCity = { cityPicker = true }, onMap = { tab = 2 })
                    }
                }
            }
        }
    }
}

@Composable
fun TopBanner(city: City, onCity: () -> Unit, onAssistant: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Green).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).clickable { onCity() }) {
            Text(Hotel.NAME + if (Hotel.DEMO) " · демо" else "", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(city.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Icon(Icons.Default.ExpandMore, contentDescription = "Сменить город", tint = Color.White)
            }
        }
        IconButton(onClick = onAssistant) {
            Icon(Icons.Default.Chat, contentDescription = "Помощник КМВ", tint = Color.White)
        }
    }
}

/* ------------------------------------------------------------------ */
/*  Общие элементы                                                     */
/* ------------------------------------------------------------------ */

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Green else Color.White)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(text, color = if (selected) Color.White else Dark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun RoutePill(r: Route) {
    Box(
        Modifier.clip(RoundedCornerShape(6.dp)).background(Color(r.kind.color)).padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(r.kind.label + r.num, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Pills(routes: List<Route>) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        routes.forEach { RoutePill(it) }
    }
}

@Composable
fun WhiteCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val m = if (onClick != null) modifier.fillMaxWidth().clickable { onClick() } else modifier.fillMaxWidth()
    Card(
        modifier = m,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable
fun SectionHeader(title: String, description: String = "") {
    Column(Modifier.padding(bottom = 14.dp)) {
        Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Dark)
        if (description.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(description, fontSize = 13.sp, color = Color.Gray)
        }
    }
}

@Composable
fun ActionButton(text: String, filled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    if (filled) {
        Button(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(12.dp)) { Text(text, fontSize = 13.sp, textAlign = TextAlign.Center) }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, LineColor)) {
            Text(text, fontSize = 13.sp, color = Dark, textAlign = TextAlign.Center)
        }
    }
}

/* ------------------------------------------------------------------ */
/*  Выбор города                                                       */
/* ------------------------------------------------------------------ */

@Composable
fun CityPickerScreen(state: AppState, canClose: Boolean, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Background).verticalScroll(rememberScrollState()).padding(20.dp)
    ) {
        Spacer(Modifier.height(20.dp))
        Text("КМВ Гость", fontSize = 15.sp, color = Green, fontWeight = FontWeight.Bold)
        Text(Hotel.NAME, fontSize = 12.sp, color = Color.Gray)
        Spacer(Modifier.height(10.dp))
        Text(
            if (canClose) "Выберите город" else "Добро пожаловать на Кавказские Минеральные Воды",
            fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Dark
        )
        Spacer(Modifier.height(6.dp))
        Text("Места, транспорт и карта переключатся на выбранный город.", color = Color.Gray, fontSize = 14.sp)
        Spacer(Modifier.height(18.dp))
        Catalog.cities.forEach { c ->
            WhiteCard(Modifier.padding(bottom = 10.dp), onClick = { state.chooseCity(c.id); onClose() }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(c.emoji, fontSize = 34.sp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Dark)
                        Text(c.tag, fontSize = 12.sp, color = Color.Gray)
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Green)
                }
            }
        }
        if (canClose) ActionButton("Отмена", filled = false, onClick = onClose)
    }
}

/* ------------------------------------------------------------------ */
/*  Главная                                                            */
/* ------------------------------------------------------------------ */

@Composable
fun PictureCard(emoji: String, title: String, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    Card(
        modifier = modifier.height(104.dp).clickable { onClick() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = tint)
    ) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(emoji, fontSize = 32.sp)
            Text(title, fontWeight = FontWeight.Bold, color = Dark, fontSize = 14.sp)
        }
    }
}

@Composable
fun HomeScreen(city: City, onCategory: (String) -> Unit, onRequest: (String) -> Unit, onAssistant: () -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Green)
        ) {
            Column(Modifier.padding(20.dp)) {
                Text(city.emoji, fontSize = 40.sp)
                Spacer(Modifier.height(6.dp))
                Text(city.name, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(city.tag, color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("Что вас интересует?", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Dark)
        Spacer(Modifier.height(10.dp))

        val cards = listOf(
            Triple("🏛️", "Что посмотреть", Color(0xFFD5ECE6)) to { onCategory(Cat.SIGHTS) },
            Triple("🍽️", "Где поесть", Color(0xFFFBEBCF)) to { onCategory(Cat.FOOD) },
            Triple("🌙", "Куда сходить вечером", Color(0xFFDCE3F7)) to { onCategory(Cat.EVENING) },
            Triple("🏔️", "Экскурсии", Color(0xFFD5E8F0)) to { onCategory(Cat.TOURS) },
            Triple("✈️", "Трансфер в аэропорт", Color(0xFFFBEBCF)) to { onRequest("s-transfer") },
            Triple("🚕", "Вызвать такси", Color(0xFFF7DEDA)) to { openUrl(ctx, TAXI_URL) }
        )
        cards.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (t, action) -> PictureCard(t.first, t.second, t.third, Modifier.weight(1f), action) }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth().clickable { onAssistant() },
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Dark)
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("🤖", fontSize = 32.sp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Помощник КМВ", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("Спросите: «Где поужинать с видом?» или «Как доехать до Провала?»", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        WhiteCard {
            Text(Hotel.NAME, fontWeight = FontWeight.Bold, color = Dark, fontSize = 16.sp)
            Spacer(Modifier.height(8.dp))
            Text("☕ Завтрак: ${Hotel.BREAKFAST}", fontSize = 13.sp)
            Text("🚪 Выезд: ${Hotel.CHECKOUT}", fontSize = 13.sp)
            Text("📶 Wi-Fi: ${Hotel.WIFI}", fontSize = 13.sp)
            Text("📞 Ресепшен: ${Hotel.RECEPTION}", fontSize = 13.sp)
            if (Hotel.DEMO) {
                Spacer(Modifier.height(8.dp))
                Text("Демо-данные. У каждой гостиницы будут свои контакты и QR-код в номерах.", fontSize = 11.sp, color = Color.Gray)
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/* ------------------------------------------------------------------ */
/*  Места                                                              */
/* ------------------------------------------------------------------ */

@Composable
fun SpotCard(state: AppState, s: Spot, onClick: () -> Unit) {
    WhiteCard(Modifier.padding(bottom = 10.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.Top) {
            Text(s.emoji, fontSize = 30.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Dark, modifier = Modifier.weight(1f))
                    if (state.favs.contains(s.id)) Text("❤️", fontSize = 14.sp)
                    if (state.visited.contains(s.id)) Text("⭐", fontSize = 14.sp)
                }
                Text(s.short, fontSize = 13.sp, color = Color.Gray)
                Spacer(Modifier.height(6.dp))
                if (s.routes.isNotEmpty()) {
                    Pills(s.routes.take(4))
                    Spacer(Modifier.height(4.dp))
                }
                val extra = listOfNotNull(
                    if (s.partner) "пример партнёра" else null,
                    s.price.ifEmpty { null }
                ).joinToString(" · ")
                if (extra.isNotEmpty()) Text(extra, fontSize = 12.sp, color = Green)
            }
        }
    }
}

@Composable
fun PlacesScreen(state: AppState, city: City, cat: String, onCat: (String) -> Unit, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    val list = Catalog.forCity(city.id).filter { cat == Cat.ALL || it.cat == cat }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(14.dp))
        SectionHeader("Места · ${city.name}")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Cat.names.forEach { (id, name) -> Chip(name, cat == id) { onCat(id) } }
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (cat == Cat.FOOD || cat == Cat.PHARMACY) {
                val q = if (cat == Cat.FOOD) "кафе и рестораны" else "аптека"
                WhiteCard(Modifier.padding(bottom = 10.dp)) {
                    Text(if (cat == Cat.FOOD) "Рестораны и кафе рядом" else "Аптеки рядом", fontWeight = FontWeight.Bold, color = Dark)
                    Text("Откроется Яндекс Карты: покажут ближайшие заведения с адресами и маршрутами.", fontSize = 12.sp, color = Color.Gray)
                    Spacer(Modifier.height(8.dp))
                    ActionButton("Найти на карте", onClick = { openUrl(ctx, yandexSearch("$q ${city.name}")) })
                }
            }
            if (list.isEmpty()) {
                Text(
                    if (cat == Cat.PHARMACY) "Список проверенных аптек с адресами добавит гостиница. Пока используйте поиск на карте."
                    else "В этой категории пока ничего нет.",
                    color = Color.Gray, fontSize = 13.sp
                )
            }
            list.forEach { s -> SpotCard(state, s) { onOpen(s.id) } }
            Text(
                "Т трамвай, А автобус, М маршрутка, К канатка, Э электричка. Номера собраны по открытым источникам, перед поездкой сверяйтесь с Яндекс Картами.",
                fontSize = 11.sp, color = Color.Gray, modifier = Modifier.padding(vertical = 10.dp)
            )
        }
    }
}

/* ------------------------------------------------------------------ */
/*  Карточка места                                                     */
/* ------------------------------------------------------------------ */

@Composable
fun PlaceDetailScreen(state: AppState, id: String, onRequest: (String) -> Unit, onRoute: (String) -> Unit) {
    val ctx = LocalContext.current
    val s = Catalog.byId[id] ?: return
    val fav = state.favs.contains(id)
    val vis = state.visited.contains(id)
    var rating by remember(id) { mutableStateOf(state.reviews[id]?.rating ?: 0) }
    var text by remember(id) { mutableStateOf(state.reviews[id]?.text ?: "") }

    Column(Modifier.fillMaxSize().background(Background).verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(s.emoji, fontSize = 48.sp)
        Text(Cat.names[s.cat] ?: "", color = Green, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        Text(s.name, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Dark)
        Spacer(Modifier.height(10.dp))
        Text(s.desc, fontSize = 15.sp, color = Dark, lineHeight = 22.sp)
        Spacer(Modifier.height(12.dp))
        if (s.address.isNotEmpty()) Text("📍 ${s.address}", fontSize = 14.sp)
        if (s.hours.isNotEmpty()) Text("🕒 ${s.hours}", fontSize = 14.sp)
        if (s.price.isNotEmpty()) Text("💰 ${s.price}", fontSize = 14.sp)
        Spacer(Modifier.height(14.dp))

        if (s.service.isNotEmpty() || s.cat == Cat.FOOD) {
            ActionButton(if (s.cat == Cat.FOOD) "Забронировать столик" else "Оставить заявку", modifier = Modifier.fillMaxWidth()) { onRequest(id) }
            Spacer(Modifier.height(10.dp))
        }

        if (s.hasCoords) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton(if (fav) "❤️ В избранном" else "🤍 В избранное", filled = fav, modifier = Modifier.weight(1f)) { state.toggleFav(id) }
                ActionButton(if (vis) "⭐ Был здесь" else "☆ Отметить посещение", filled = vis, modifier = Modifier.weight(1f)) { state.toggleVisited(id) }
            }
            Spacer(Modifier.height(14.dp))

            WhiteCard {
                Text("Как добраться", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Dark)
                Spacer(Modifier.height(8.dp))
                Text("Остановка ${s.stop}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                Pills(s.routes)
                Spacer(Modifier.height(6.dp))
                Text("🚶 ${s.walk}", fontSize = 13.sp, color = Color.Gray)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton("Пешком", false, Modifier.weight(1f)) { openUrl(ctx, yandexRoute(s, "pd")) }
                    ActionButton("Транспорт", false, Modifier.weight(1f)) { openUrl(ctx, yandexRoute(s, "mt")) }
                    ActionButton("Такси", true, Modifier.weight(1f)) { openUrl(ctx, yandexRoute(s, "taxi")) }
                }
                Text("Маршрут строится от вашей геолокации в Яндекс Картах.", fontSize = 11.sp, color = Color.Gray, modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(8.dp))
                ActionButton("Показать на карте и построить маршрут", false, Modifier.fillMaxWidth()) { onRoute(id) }
            }
            Spacer(Modifier.height(14.dp))

            WhiteCard {
                Text(if (state.reviews.containsKey(id)) "Ваш отзыв" else "Оставить отзыв", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Dark)
                Spacer(Modifier.height(8.dp))
                Row {
                    for (n in 1..5) {
                        Text(
                            if (rating >= n) "★" else "☆",
                            fontSize = 32.sp, color = Sun,
                            modifier = Modifier.clickable { rating = n }.padding(end = 4.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Что понравилось, что посоветуете другим гостям?") },
                    minLines = 2
                )
                Spacer(Modifier.height(8.dp))
                ActionButton("Сохранить отзыв") {
                    if (rating == 0) Toast.makeText(ctx, "Поставьте оценку звёздочками", Toast.LENGTH_SHORT).show()
                    else {
                        state.saveReview(id, rating, text.trim())
                        Toast.makeText(ctx, "Отзыв сохранён в профиле", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

/* ------------------------------------------------------------------ */
/*  Заявка                                                             */
/* ------------------------------------------------------------------ */

@Composable
fun RequestScreen(state: AppState, city: City, id: String, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = Catalog.byId[id] ?: return
    val type = when {
        s.service.isNotEmpty() -> s.service
        s.cat == Cat.FOOD -> "table"
        else -> "other"
    }
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) }
    var date by remember { mutableStateOf(today) }
    var time by remember { mutableStateOf(if (type == "table") "19:00" else "09:00") }
    var people by remember { mutableStateOf("2") }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var comment by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(Background).verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(
            when (type) { "transfer" -> "Трансфер"; "excursion" -> "Экскурсия"; "table" -> "Бронь столика"; else -> "Заявка" },
            color = Green, fontWeight = FontWeight.SemiBold
        )
        Text(s.name, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Dark)
        Text("Заявка уйдёт партнёру и на ресепшен. С вами свяжутся по телефону.", fontSize = 13.sp, color = Color.Gray)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(date, { date = it }, Modifier.weight(1f), label = { Text("Дата") }, singleLine = true)
            OutlinedTextField(time, { time = it }, Modifier.weight(0.7f), label = { Text("Время") }, singleLine = true)
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(people, { people = it.filter { c -> c.isDigit() }.take(2) }, Modifier.fillMaxWidth(), label = { Text("Сколько человек") }, singleLine = true)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Ваше имя") }, singleLine = true)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(phone, { phone = it }, Modifier.fillMaxWidth(), label = { Text("Телефон") }, singleLine = true)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            comment, { comment = it }, Modifier.fillMaxWidth(),
            label = { Text(if (type == "transfer") "Номер рейса и время вылета" else "Комментарий") }, minLines = 2
        )
        Spacer(Modifier.height(14.dp))
        ActionButton(if (sending) "Отправляем…" else "Отправить заявку", modifier = Modifier.fillMaxWidth()) {
            if (sending) return@ActionButton
            if (name.isBlank() || phone.isBlank()) {
                Toast.makeText(ctx, "Укажите имя и телефон", Toast.LENGTH_SHORT).show()
                return@ActionButton
            }
            sending = true
            val req = Req(
                "r" + System.currentTimeMillis().toString(36), s.name, type, "$date $time".trim(),
                people, name.trim(), phone.trim(), comment.trim()
            )
            scope.launch {
                val ok = try {
                    withContext(Dispatchers.IO) { ApiClient.sendRequest(req, city.name) }
                    true
                } catch (_: Exception) {
                    false
                }
                state.addRequest(req.copy(local = !ok))
                Toast.makeText(
                    ctx,
                    if (ok) "Заявка отправлена. Статус в профиле." else "Сервер недоступен. Заявка сохранена на телефоне, сообщите о ней на ресепшен.",
                    Toast.LENGTH_LONG
                ).show()
                sending = false
                onDone()
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

/* ------------------------------------------------------------------ */
/*  Маршрут: карта с избранным (❤️) и посещёнными (⭐)                 */
/* ------------------------------------------------------------------ */

@Composable
fun RouteScreen(state: AppState, city: City, routeTo: String?, onPick: (String?) -> Unit, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    var filter by remember { mutableStateOf("all") }
    val spots = Catalog.forCity(city.id).filter { it.hasCoords }
    val shown = spots.filter {
        filter == "all" || (filter == "fav" && state.favs.contains(it.id)) || (filter == "food" && it.cat == Cat.FOOD)
    }
    val dest = routeTo?.let { Catalog.byId[it] }?.takeIf { it.city == city.id }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        SectionHeader("Маршрут", "Схема города: ❤️ избранное, ⭐ были здесь")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Все места", filter == "all") { filter = "all" }
            Chip("❤️ Избранное", filter == "fav") { filter = "fav" }
            Chip("Еда", filter == "food") { filter = "food" }
        }
        Spacer(Modifier.height(10.dp))

        // проекция координат на схему
        val lats = spots.map { it.lat } + city.hotelLat
        val lngs = spots.map { it.lng } + city.hotelLng
        val minLat = lats.minOrNull() ?: 0.0
        val maxLat = lats.maxOrNull() ?: 1.0
        val minLng = lngs.minOrNull() ?: 0.0
        val maxLng = lngs.maxOrNull() ?: 1.0
        fun fx(lng: Double) = (0.1 + 0.8 * (lng - minLng) / (if (maxLng - minLng < 1e-6) 1.0 else maxLng - minLng)).toFloat()
        fun fy(lat: Double) = (0.9 - 0.8 * (lat - minLat) / (if (maxLat - minLat < 1e-6) 1.0 else maxLat - minLat)).toFloat()

        BoxWithConstraints(
            Modifier.fillMaxWidth().aspectRatio(0.95f).clip(RoundedCornerShape(18.dp)).background(Color(0xFFCFE3E8))
        ) {
            val w = maxWidth
            val h = maxHeight
            Canvas(Modifier.fillMaxSize()) {
                for (i in 1..9) {
                    val x = size.width * i / 10f
                    val y = size.height * i / 10f
                    drawLine(Color.White.copy(alpha = 0.5f), Offset(x, 0f), Offset(x, size.height), 1f)
                    drawLine(Color.White.copy(alpha = 0.5f), Offset(0f, y), Offset(size.width, y), 1f)
                }
                if (dest != null) {
                    drawLine(
                        Dark, Offset(size.width * fx(city.hotelLng), size.height * fy(city.hotelLat)),
                        Offset(size.width * fx(dest.lng), size.height * fy(dest.lat)), 5f
                    )
                }
            }
            Box(Modifier.offset(x = w * fx(city.hotelLng) - 16.dp, y = h * fy(city.hotelLat) - 16.dp).size(32.dp), contentAlignment = Alignment.Center) {
                Text("🏨", fontSize = 22.sp)
            }
            shown.forEach { s ->
                val fav = state.favs.contains(s.id)
                val vis = state.visited.contains(s.id)
                val mark = when {
                    fav && vis -> "❤️⭐"
                    fav -> "❤️"
                    vis -> "⭐"
                    s.cat == Cat.FOOD -> "🍽️"
                    else -> "📍"
                }
                Box(
                    Modifier.offset(x = w * fx(s.lng) - 20.dp, y = h * fy(s.lat) - 16.dp).size(width = 40.dp, height = 32.dp)
                        .clickable { onPick(s.id) },
                    contentAlignment = Alignment.Center
                ) { Text(mark, fontSize = if (fav && vis) 14.sp else 20.sp) }
            }
            if (filter == "fav" && shown.isEmpty()) {
                Text("Добавьте места в избранное, они появятся здесь ❤️", Modifier.align(Alignment.Center).padding(24.dp), textAlign = TextAlign.Center, color = Dark)
            }
        }
        Text("Схема без масштаба улиц. 🏨 ваша гостиница.", fontSize = 11.sp, color = Color.Gray, modifier = Modifier.padding(vertical = 6.dp))

        if (dest != null) {
            WhiteCard {
                Text(dest.emoji + " " + dest.name, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Dark)
                Spacer(Modifier.height(8.dp))
                Text("1. Дойдите до остановки ${dest.stop}", fontSize = 14.sp)
                Spacer(Modifier.height(4.dp))
                Pills(dest.routes)
                Spacer(Modifier.height(4.dp))
                Text("2. 🚶 ${dest.walk}", fontSize = 14.sp)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton("Пешком", false, Modifier.weight(1f)) { openUrl(ctx, yandexRoute(dest, "pd")) }
                    ActionButton("Транспорт", false, Modifier.weight(1f)) { openUrl(ctx, yandexRoute(dest, "mt")) }
                    ActionButton("Такси", true, Modifier.weight(1f)) { openUrl(ctx, yandexRoute(dest, "taxi")) }
                }
                Spacer(Modifier.height(8.dp))
                ActionButton("Подробнее о месте", false, Modifier.fillMaxWidth()) { onOpen(dest.id) }
            }
        } else {
            Text("Нажмите на значок на карте или выберите место ниже: покажем остановку, номера транспорта и время пешком.", fontSize = 13.sp, color = Color.Gray)
        }
        Spacer(Modifier.height(10.dp))
        Text("Куда едем?", fontWeight = FontWeight.Bold, color = Dark)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            spots.forEach { s -> Chip(s.name, routeTo == s.id) { onPick(s.id) } }
        }
        Spacer(Modifier.height(20.dp))
    }
}

/* ------------------------------------------------------------------ */
/*  Транспорт                                                          */
/* ------------------------------------------------------------------ */

@Composable
fun TransportScreen(city: City, onRequest: (String) -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        SectionHeader("Транспорт · ${city.name}")
        WhiteCard {
            Text("По городу", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Dark)
            city.lines.forEach { l ->
                Spacer(Modifier.height(10.dp))
                Pills(l.routes)
                Spacer(Modifier.height(4.dp))
                Text(l.text, fontSize = 13.sp, color = Color.DarkGray)
            }
        }
        Spacer(Modifier.height(12.dp))
        WhiteCard {
            Text("Соседние города", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Dark)
            Spacer(Modifier.height(6.dp))
            city.links.forEach { l ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(l.to, Modifier.weight(1.2f), fontSize = 14.sp)
                    Text(l.time, Modifier.weight(0.8f), fontSize = 14.sp, color = Green)
                    Text(l.by, Modifier.weight(1.3f), fontSize = 13.sp, color = Color.Gray)
                }
            }
            Text("Электрички идут примерно раз в час. Расписание на сайте РЖД или Туту.ру.", fontSize = 11.sp, color = Color.Gray, modifier = Modifier.padding(top = 6.dp))
        }
        Spacer(Modifier.height(12.dp))
        WhiteCard {
            Text("✈️ Аэропорт Минеральные Воды", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Dark)
            Spacer(Modifier.height(6.dp))
            Text("Автобус №11 из аэропорта до «Стометровки», дальше №223 до Пятигорска: около часа, через Цветник и ж/д вокзал.", fontSize = 13.sp)
            Text("С багажом удобнее трансфер от гостиницы по фиксированной цене.", fontSize = 13.sp, color = Color.Gray, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(8.dp))
            ActionButton("Заказать трансфер", modifier = Modifier.fillMaxWidth()) { onRequest("s-transfer") }
        }
        Spacer(Modifier.height(12.dp))
        WhiteCard {
            Text("🚕 Такси", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Dark)
            Text("Откроются Яндекс Карты, поездка строится от вашей геолокации.", fontSize = 13.sp, color = Color.Gray)
            Spacer(Modifier.height(8.dp))
            ActionButton("Вызвать такси", modifier = Modifier.fillMaxWidth()) { openUrl(ctx, TAXI_URL) }
        }
        Text("Номера маршрутов собраны по открытым источникам и могут меняться.", fontSize = 11.sp, color = Color.Gray, modifier = Modifier.padding(vertical = 10.dp))
    }
}

/* ------------------------------------------------------------------ */
/*  Профиль                                                            */
/* ------------------------------------------------------------------ */

@Composable
fun ProfileScreen(state: AppState, city: City, onOpen: (String) -> Unit, onCity: () -> Unit, onMap: () -> Unit) {
    var sub by remember { mutableStateOf("favs") }
    var server by remember { mutableStateOf(state.apiBase) }
    val ctx = LocalContext.current
    val favs = state.favs.mapNotNull { Catalog.byId[it] }
    val vis = state.visited.mapNotNull { Catalog.byId[it] }
    val reviews = state.reviews.entries.filter { Catalog.byId.containsKey(it.key) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        SectionHeader("Мой профиль", "Посещённые места, отзывы, избранное")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatBox("⭐", vis.size, "посещено", Modifier.weight(1f))
            StatBox("❤️", favs.size, "избранное", Modifier.weight(1f))
            StatBox("✍️", reviews.size, "отзывов", Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("❤️ Избранное", sub == "favs") { sub = "favs" }
            Chip("⭐ Посещённые", sub == "vis") { sub = "vis" }
            Chip("Отзывы", sub == "rev") { sub = "rev" }
            Chip("Заявки", sub == "req") { sub = "req" }
        }
        Spacer(Modifier.height(12.dp))
        when (sub) {
            "favs" -> if (favs.isEmpty()) Text("Нажмите 🤍 в карточке места. Оно появится здесь и сердечком на карте.", color = Color.Gray, fontSize = 13.sp)
            else {
                favs.forEach { s -> SpotCard(state, s) { onOpen(s.id) } }
                ActionButton("Показать на карте", false, Modifier.fillMaxWidth(), onMap)
            }
            "vis" -> if (vis.isEmpty()) Text("Отмечайте места, где уже побывали. Они появятся здесь и звёздочкой на карте.", color = Color.Gray, fontSize = 13.sp)
            else vis.forEach { s -> SpotCard(state, s) { onOpen(s.id) } }
            "rev" -> if (reviews.isEmpty()) Text("Здесь будут ваши отзывы о местах.", color = Color.Gray, fontSize = 13.sp)
            else reviews.forEach { e ->
                val s = Catalog.byId[e.key]!!
                WhiteCard(Modifier.padding(bottom = 10.dp), onClick = { onOpen(s.id) }) {
                    Row {
                        Text(s.name, Modifier.weight(1f), fontWeight = FontWeight.Bold, color = Dark)
                        Text("★".repeat(e.value.rating), color = Sun)
                    }
                    if (e.value.text.isNotEmpty()) Text(e.value.text, fontSize = 13.sp, color = Color.DarkGray)
                }
            }
            else -> if (state.requests.isEmpty()) Text("Заявок пока нет. Экскурсию, трансфер или столик можно заказать из карточки.", color = Color.Gray, fontSize = 13.sp)
            else state.requests.forEach { r ->
                WhiteCard(Modifier.padding(bottom = 10.dp)) {
                    Text(r.title, fontWeight = FontWeight.Bold, color = Dark)
                    Text("${r.date} · ${r.people} чел.", fontSize = 12.sp, color = Color.Gray)
                    Text(if (r.local) "Сохранена на телефоне. Сообщите на ресепшен." else "Отправлена", fontSize = 12.sp, color = if (r.local) Sun else Green)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        ActionButton("Сменить город (сейчас ${city.name})", false, Modifier.fillMaxWidth(), onCity)
        Spacer(Modifier.height(12.dp))
        WhiteCard {
            Text("Сервер КМВ Гость", fontWeight = FontWeight.Bold, color = Dark)
            Text("Нужен для Помощника КМВ и отправки заявок. Для запуска в Termux оставьте адрес по умолчанию.", fontSize = 12.sp, color = Color.Gray)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(server, { server = it }, Modifier.fillMaxWidth(), singleLine = true)
            Spacer(Modifier.height(6.dp))
            ActionButton("Сохранить адрес") {
                state.setApi(server)
                Toast.makeText(ctx, "Адрес сохранён", Toast.LENGTH_SHORT).show()
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
fun StatBox(icon: String, n: Int, label: String, modifier: Modifier) {
    Card(modifier = modifier, shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.fillMaxWidth().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(icon, fontSize = 20.sp)
            Text("$n", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Dark)
            Text(label, fontSize = 11.sp, color = Color.Gray)
        }
    }
}

/* ------------------------------------------------------------------ */
/*  Помощник КМВ                                                       */
/* ------------------------------------------------------------------ */

@Composable
fun AssistantScreen(city: City) {
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var conversationId by remember { mutableStateOf<Int?>(null) }
    var sending by remember { mutableStateOf(false) }
    val messages = remember {
        mutableStateListOf(
            ChatMessage("assistant", "Здравствуйте! Я Помощник КМВ. Подскажу, что посмотреть в городе ${city.name}, где поесть и как добраться.")
        )
    }
    val scroll = rememberScrollState()

    fun send(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || sending) return
        input = ""
        messages.add(ChatMessage("user", text))
        sending = true
        scope.launch {
            try {
                val r = withContext(Dispatchers.IO) { ApiClient.chat(text, conversationId, knowledgeBase(city)) }
                conversationId = r.first
                messages.add(ChatMessage("assistant", r.second))
            } catch (_: Exception) {
                messages.add(ChatMessage("assistant", localAnswer(text, city) + "\n\n(ИИ-сервер недоступен, ответ из справочника приложения.)"))
            } finally {
                sending = false
            }
        }
    }

    LaunchedEffect(messages.size, sending) { scroll.animateScrollTo(scroll.maxValue) }

    Column(Modifier.fillMaxSize().background(Background).padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))
        SectionHeader("Помощник КМВ", "Отвечает по справочнику приложения")
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            messages.forEach { m ->
                val isUser = m.role == "user"
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start) {
                    Card(
                        modifier = Modifier.widthIn(max = 310.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = if (isUser) Green else Color.White)
                    ) {
                        Text(m.content, Modifier.padding(14.dp), color = if (isUser) Color.White else Dark, fontSize = 14.sp)
                    }
                }
            }
            if (sending) Text("Помощник отвечает…", color = Color.Gray, fontSize = 13.sp)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Что посмотреть за один день?", "Где поужинать?", "Как добраться до аэропорта?", "Куда сходить вечером?").forEach { q ->
                Chip(q, false) { send(q) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f),
                placeholder = { Text("Напишите вопрос…") }, shape = RoundedCornerShape(18.dp), maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send(input) })
            )
            Spacer(Modifier.width(8.dp))
            IconButton(
                enabled = input.isNotBlank() && !sending,
                onClick = { send(input) },
                modifier = Modifier.size(52.dp).background(Green, RoundedCornerShape(16.dp))
            ) { Icon(Icons.Default.Send, contentDescription = "Отправить", tint = Color.White) }
        }
    }
}
