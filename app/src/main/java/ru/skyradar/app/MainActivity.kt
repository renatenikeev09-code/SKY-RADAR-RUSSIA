package ru.skyradar.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Instant

private val Night = Color(0xFF090C12)
private val Panel = Color(0xFF121925)
private val Line = Color(0xFF273241)
private val White = Color(0xFFF4F6F8)
private val Muted = Color(0xFF8F9AAA)
private val Amber = Color(0xFFFFAD32)
private val AmberSoft = Color(0xFFFFC46B)

private data class RegionalAlert(
    val id: String,
    val region: String,
    val title: String,
    val details: String,
    val level: String,
    val source: String,
    val published: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(9, 12, 18)
        window.navigationBarColor = android.graphics.Color.rgb(9, 12, 18)
        setContent { SkyRadarApp() }
    }
}

@Composable
private fun SkyRadarApp() {
    MaterialTheme(colorScheme = darkColorScheme(background = Night, surface = Panel, primary = Amber, onBackground = White, onSurface = White)) {
        val scope = rememberCoroutineScope()
        var tab by remember { mutableIntStateOf(0) }
        var refreshKey by remember { mutableIntStateOf(0) }
        var alerts by remember { mutableStateOf<List<RegionalAlert>>(emptyList()) }
        var configured by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }
        var loading by remember { mutableStateOf(false) }

        suspend fun refresh() {
            if (BuildConfig.SUPABASE_URL.isBlank() || BuildConfig.SUPABASE_ANON_KEY.isBlank()) {
                configured = false
                alerts = emptyList()
                error = null
                return
            }
            configured = true
            loading = true
            try {
                alerts = withContext(Dispatchers.IO) {
                    val expiry = URLEncoder.encode(Instant.now().toString(), StandardCharsets.UTF_8.name())
                    val endpoint = BuildConfig.SUPABASE_URL.trimEnd('/') +
                        "/rest/v1/civilian_alerts?select=id,region_code,region_name,title,details,status,source_name,published_at,expires_at,is_official" +
                        "&is_official=eq.true&expires_at=gt.$expiry&order=published_at.desc&limit=50"
                    val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 7000
                        readTimeout = 7000
                        setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        setRequestProperty("Authorization", "Bearer ${BuildConfig.SUPABASE_ANON_KEY}")
                        setRequestProperty("Accept", "application/json")
                    }
                    try {
                        if (connection.responseCode !in 200..299) throw IllegalStateException("Источник временно недоступен")
                        val json = JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
                        buildList {
                            for (i in 0 until json.length()) {
                                val item = json.optJSONObject(i) ?: continue
                                add(RegionalAlert(
                                    item.optString("id"),
                                    item.optString("region_name", "Регион не указан"),
                                    item.optString("title", "Официальное предупреждение"),
                                    item.optString("details"),
                                    item.optString("status", "info"),
                                    item.optString("source_name", "Официальный источник"),
                                    item.optString("published_at")
                                ))
                            }
                        }
                    } finally { connection.disconnect() }
                }
                error = null
            } catch (_: Exception) {
                error = "Не удалось обновить официальные данные"
            }
            loading = false
        }

        LaunchedEffect(refreshKey) { refresh() }

        Surface(Modifier.fillMaxSize(), color = Night) {
            Column(Modifier.fillMaxSize()) {
                when (tab) {
                    0 -> MapScreen(alerts, configured, error, loading, { refreshKey++ }) { tab = 1 }
                    1 -> AlertsScreen(alerts, configured, error, loading) { refreshKey++ }
                    else -> SettingsScreen(configured, error) { refreshKey++ }
                }
                BottomNav(tab) { tab = it }
            }
        }
    }
}

@Composable
private fun Header(hasWarnings: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 21.dp, vertical = 17.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(35.dp).clip(RoundedCornerShape(11.dp)).background(Amber.copy(alpha = .14f)), Alignment.Center) {
                Text("✦", color = Amber, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text("SKY RADAR", color = White, fontSize = 17.sp, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp)
                Text("R U S S I A", color = Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            }
        }
        Row(Modifier.clip(CircleShape).background(Panel).border(1.dp, Line, CircleShape).padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(if (hasWarnings) Amber else Muted))
            Spacer(Modifier.width(7.dp))
            Text(if (hasWarnings) "ЕСТЬ ПРЕДУПРЕЖДЕНИЯ" else "НЕТ СВЕЖИХ ДАННЫХ", color = if (hasWarnings) AmberSoft else Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun MapScreen(alerts: List<RegionalAlert>, configured: Boolean, error: String?, loading: Boolean, onRefresh: () -> Unit, onAlerts: () -> Unit) {
    val active = alerts.count { it.level == "active" || it.level == "warning" }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header(active > 0)
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text("ОБСТАНОВКА", color = Amber, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.4.sp)
            Spacer(Modifier.height(7.dp))
            Text("Предупреждения\nпо регионам", color = White, fontSize = 31.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(8.dp))
            Text("Официальные сообщения о гражданской безопасности", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(18.dp))
            RegionalMap(active) { onAlerts() }
            Spacer(Modifier.height(14.dp))
            StatusCard(configured, error, active, loading, onRefresh)
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("ПОСЛЕДНИЕ СООБЩЕНИЯ", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                Text("Все  →", color = Amber, fontSize = 11.sp, modifier = Modifier.clickable { onAlerts() }.padding(4.dp))
            }
            Spacer(Modifier.height(9.dp))
            if (alerts.isEmpty()) EmptyCard(configured, error)
            else alerts.take(3).forEach { AlertCard(it) }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun RegionalMap(active: Int, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().height(265.dp).clip(RoundedCornerShape(24.dp))
        .background(Brush.linearGradient(listOf(Color(0xFF17212B), Color(0xFF0D131D), Color(0xFF101722))))
        .border(1.dp, Line, RoundedCornerShape(24.dp)).clickable { onClick() }) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Column {
                Text("КАРТА ПРЕДУПРЕЖДЕНИЙ", color = White, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text("Схема регионов России", color = Muted, fontSize = 10.sp)
            }
            Text("ОБЗОР", color = AmberSoft, fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(CircleShape).background(Amber.copy(alpha = .12f)).padding(horizontal = 10.dp, vertical = 6.dp))
        }
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                for (i in 0..7) drawLine(Color(0xFF344250).copy(alpha = .22f), Offset(w * i / 7f, 0f), Offset(w * i / 7f, h), 1f)
                for (i in 0..4) drawLine(Color(0xFF344250).copy(alpha = .2f), Offset(0f, h * i / 4f), Offset(w, h * i / 4f), 1f)
                val center = Offset(w * .54f, h * .50f)
                listOf(.34f, .52f, .72f).forEachIndexed { index, radius ->
                    drawCircle(Amber.copy(alpha = .10f - index * .02f), radius = w * radius, center = center, style = Stroke(1.2f))
                }
                val land = Path().apply {
                    moveTo(w*.16f,h*.36f); lineTo(w*.23f,h*.21f); lineTo(w*.34f,h*.18f); lineTo(w*.40f,h*.24f)
                    lineTo(w*.51f,h*.18f); lineTo(w*.62f,h*.27f); lineTo(w*.76f,h*.24f); lineTo(w*.85f,h*.38f)
                    lineTo(w*.79f,h*.55f); lineTo(w*.86f,h*.69f); lineTo(w*.70f,h*.78f); lineTo(w*.58f,h*.70f)
                    lineTo(w*.48f,h*.81f); lineTo(w*.36f,h*.70f); lineTo(w*.23f,h*.72f); lineTo(w*.18f,h*.56f); close()
                }
                drawPath(land, Color(0xFF283442).copy(alpha = .36f))
                drawPath(land, Color(0xFF536171).copy(alpha = .58f), style = Stroke(1.5f))
                val divisions = listOf(
                    listOf(.23f to .22f,.31f to .42f,.27f to .70f),
                    listOf(.36f to .19f,.43f to .38f,.39f to .69f),
                    listOf(.51f to .20f,.53f to .47f,.48f to .80f),
                    listOf(.65f to .26f,.60f to .50f,.70f to .77f),
                    listOf(.78f to .25f,.72f to .46f,.84f to .66f),
                    listOf(.18f to .48f,.40f to .50f,.58f to .53f,.81f to .48f)
                )
                divisions.forEach { pts ->
                    val path = Path().apply { pts.forEachIndexed { i, p -> if (i == 0) moveTo(w*p.first,h*p.second) else lineTo(w*p.first,h*p.second) } }
                    drawPath(path, Color(0xFF7C8998).copy(alpha = .42f), style = Stroke(1.1f))
                }
            }
            Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(Amber))
                    Spacer(Modifier.width(6.dp))
                    Text("РЕГИОНАЛЬНЫЙ УРОВЕНЬ", color = Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = .8.sp)
                }
                Text("Без координат объектов", color = Muted.copy(alpha = .8f), fontSize = 8.sp)
            }
            Text("$active предупреждений", color = if (active > 0) AmberSoft else Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xBB0A1018)).padding(horizontal = 9.dp, vertical = 6.dp))
        }
    }
}

@Composable
private fun StatusCard(configured: Boolean, error: String?, active: Int, loading: Boolean, onRefresh: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(18.dp)).padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(if (active > 0) Amber.copy(alpha = .13f) else Color(0xFF202A37)), Alignment.Center) {
            Text(if (active > 0) "!" else "·", color = if (active > 0) Amber else Muted, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(if (active > 0) "Есть официальные сообщения" else "Нет свежих данных", color = White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Spacer(Modifier.height(3.dp))
            Text(error ?: if (!configured) "Источник ещё не подключён" else "Активных предупреждений: $active", color = Muted, fontSize = 10.sp, lineHeight = 14.sp)
        }
        Button(onClick = onRefresh, enabled = !loading, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF263241), contentColor = White), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)) {
            Text(if (loading) "…" else "↻", fontSize = 18.sp)
        }
    }
}

@Composable
private fun EmptyCard(configured: Boolean, error: String?) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(18.dp)).padding(16.dp)) {
        Text(if (error != null) "Обновление не удалось" else "Пока нет сообщений", color = White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(7.dp))
        Text(if (!configured) "После подключения проверенного источника здесь появятся предупреждения по регионам." else "Новые официальные сообщения появятся здесь после получения источником.", color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
    }
}

@Composable
private fun AlertsScreen(alerts: List<RegionalAlert>, configured: Boolean, error: String?, loading: Boolean, onRefresh: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Header(alerts.any { it.level == "active" || it.level == "warning" })
        Column(Modifier.weight(1f).padding(horizontal = 20.dp)) {
            Text("Оповещения", color = White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
            Text("Только сообщения из официальных источников", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp, bottom = 16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("ЛЕНТА СОБЫТИЙ", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                Text(if (loading) "Обновление…" else "Обновить ↻", color = Amber, fontSize = 10.sp, modifier = Modifier.clickable { onRefresh() }.padding(6.dp))
            }
            if (alerts.isEmpty()) {
                Spacer(Modifier.height(12.dp)); EmptyCard(configured, error)
            } else LazyColumn(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(alerts, key = { it.id }) { AlertCard(it) }
            }
        }
    }
}

@Composable
private fun AlertCard(a: RegionalAlert) {
    val active = a.level == "active" || a.level == "warning"
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(17.dp)).padding(14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(a.region.uppercase(), color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = .7.sp)
            Text(if (active) "ПРЕДУПРЕЖДЕНИЕ" else "ИНФОРМАЦИЯ", color = if (active) Amber else Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Text(a.title, color = White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        if (a.details.isNotBlank()) Text(a.details, color = Muted, fontSize = 10.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 5.dp))
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(a.source, color = Muted, fontSize = 9.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(a.published.replace('T', ' ').take(16), color = Muted.copy(alpha = .75f), fontSize = 8.sp)
        }
    }
}

@Composable
private fun SettingsScreen(configured: Boolean, error: String?, onRefresh: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Header()
        Column(Modifier.padding(horizontal = 20.dp).verticalScroll(rememberScrollState())) {
            Text("Настройки", color = White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
            Text("Параметры приложения и источников", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp, bottom = 18.dp))
            SettingTile("Источник данных", error ?: if (configured) "Подключён. Проверка при открытии и вручную." else "Не настроен. Приложение не подменяет отсутствие данных выдуманным статусом.", "◉")
            SettingTile("Тип информации", "Официальные гражданские предупреждения на уровне регионов", "◎")
            SettingTile("Конфиденциальность", "Без точной геолокации и координат объектов", "◇")
            SettingTile("Версия", "1.0.0 • SKY RADAR RUSSIA", "✦")
            Spacer(Modifier.height(12.dp))
            Button(onClick = onRefresh, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = Color(0xFF17120A))) {
                Text("Проверить подключение", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SettingTile(title: String, description: String, symbol: String) {
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(17.dp)).background(Panel).border(1.dp, Line, RoundedCornerShape(17.dp)).padding(15.dp), verticalAlignment = Alignment.Top) {
        Text(symbol, color = Amber, fontSize = 19.sp, modifier = Modifier.width(30.dp))
        Column {
            Text(title, color = White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(5.dp))
            Text(description, color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
        }
    }
}

@Composable
private fun BottomNav(selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Color(0xFF0E141D)).border(1.dp, Line.copy(alpha = .7f)).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 9.dp), horizontalArrangement = Arrangement.SpaceAround) {
        listOf("Карта" to "⌖", "Оповещения" to "◉", "Настройки" to "⚙").forEachIndexed { index, item ->
            val current = selected == index
            Column(Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).clickable { onSelect(index) }.padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(item.second, color = if (current) Amber else Muted, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(item.first, color = if (current) White else Muted, fontSize = 9.sp, fontWeight = if (current) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}
