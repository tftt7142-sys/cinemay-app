package com.cinemay.nativeapp

import android.os.Bundle
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

data class MediaEntry(
    val id: String,
    val title: String,
    val type: String, // movie, series, anime
    val origin: String, // عربي, تركي, آسيوي, أجنبي
    val platform: String,
    val year: String,
    val rating: String,
    val description: String,
    val posterUrl: String,
    val streamUrl: String
)

data class AddonEntry(
    val id: String,
    val name: String,
    val desc: String,
    val enabled: Boolean,
    val builtin: Boolean = false,
    val items: List<MediaEntry> = emptyList()
)

val NetflixRed = Color(0xFFE50914)
val DarkBg = Color(0xFF141414)
val CardBg = Color(0xFF1E1E1E)

val SAMPLE_MP4_1 = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4"
val SAMPLE_MP4_2 = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"
val SAMPLE_MP4_3 = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4"

val BUILTIN_MEDIA = listOf(
    MediaEntry("m1", "رحالة الكثبان: الأفق الأخير", "movie", "أجنبي", "Netflix", "2026", "8.9", "بعثة محفوفة بالمخاطر عبر الكثبان الذهبية في عالم صحراوي مستقبلي.", "https://picsum.photos/seed/dune1/400/600", SAMPLE_MP4_1),
    MediaEntry("ar1", "عاصفة دجلة", "series", "عربي", "شاهد", "2026", "9.0", "دراما عربية تشويقية حول صراع النفوذ والعدالة.", "https://picsum.photos/seed/baghdad/400/600", SAMPLE_MP4_2),
    MediaEntry("tr1", "سيوف الأناضول", "series", "تركي", "OSN+", "2026", "9.1", "ملحمة تاريخية تركية مليئة بالبطولات والتحالفات.", "https://picsum.photos/seed/anatolia/400/600", SAMPLE_MP4_3),
    MediaEntry("hbo1", "عرش الرمال", "series", "أجنبي", "HBO", "2025", "9.4", "صراع الممالك العظمى في عالم لا يرحم.", "https://picsum.photos/seed/sandthrone/400/600", SAMPLE_MP4_3),
    MediaEntry("as1", "سيول 2099", "series", "آسيوي", "Netflix", "2026", "8.9", "محقق إلكتروني يطارد منظمة تتحكم بالذكريات.", "https://picsum.photos/seed/seoul99/400/600", SAMPLE_MP4_1),
    MediaEntry("a1", "ساموراي النيون", "anime", "آسيوي", "ANIME", "2026", "9.0", "مقاتل سايبرنيتي يحارب لاستعادة ذكرياته المسروقة.", "https://picsum.photos/seed/cyberanime/400/600", SAMPLE_MP4_2)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                CinemayNativeApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CinemayNativeApp() {
    val scope = rememberCoroutineScope()
    var showSplash by remember { mutableStateOf(true) }
    var activeTab by remember { mutableStateOf("home") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedOrigin by remember { mutableStateOf("الكل") }
    var selectedMedia by remember { mutableStateOf<MediaEntry?>(null) }
    var playingMedia by remember { mutableStateOf<MediaEntry?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    var addons by remember {
        mutableStateOf(
            listOf(
                AddonEntry("builtin", "المكتبة المدمجة (عربي، تركي، آسيوي، عالمي)", "أعمال تجريبية جاهزة", true, true, BUILTIN_MEDIA),
                AddonEntry("tvmaze", "المزامنة الحية (TVmaze أونلاين)", "جلب أحدث المسلسلات العالمية تلقائياً", true, true, emptyList())
            )
        )
    }

    var customItems by remember { mutableStateOf<List<MediaEntry>>(emptyList()) }

    LaunchedEffect(Unit) {
        delay(1200)
        showSplash = false
        withContext(Dispatchers.IO) {
            try {
                val conn = URL("https://api.tvmaze.com/schedule/web").openConnection() as HttpURLConnection
                conn.connectTimeout = 7000
                conn.readTimeout = 7000
                if (conn.responseCode == 200) {
                    val text = conn.inputStream.bufferedReader().readText()
                    val arr = JSONArray(text)
                    val fetched = mutableListOf<MediaEntry>()
                    val seen = HashSet<String>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val show = obj.optJSONObject("_embedded")?.optJSONObject("show") ?: obj.optJSONObject("show") ?: continue
                        val id = "tv_${show.optInt("id")}"
                        if (!seen.add(id)) continue
                        val imgObj = show.optJSONObject("image") ?: continue
                        val poster = imgObj.optString("medium").ifEmpty { imgObj.optString("original") }
                        if (poster.isEmpty()) continue
                        val lang = show.optString("language", "").lowercase()
                        val origin = when {
                            lang.contains("turk") -> "تركي"
                            lang.contains("arab") -> "عربي"
                            lang.contains("korean") || lang.contains("japanese") -> "آسيوي"
                            else -> "أجنبي"
                        }
                        val net = show.optJSONObject("webChannel")?.optString("name")
                            ?.ifEmpty { show.optJSONObject("network")?.optString("name") ?: "" } ?: ""
                        fetched.add(
                            MediaEntry(
                                id = id,
                                title = show.optString("name", "مسلسل جديد"),
                                type = "series",
                                origin = origin,
                                platform = net.ifEmpty { "Live" },
                                year = show.optString("premiered", "2026").take(4).ifEmpty { "2026" },
                                rating = show.optJSONObject("rating")?.optDouble("average", 7.8)?.toString() ?: "7.8",
                                description = show.optString("summary", "").replace(Regex("<[^>]*>"), ""),
                                posterUrl = poster.replace("http://", "https://"),
                                streamUrl = SAMPLE_MP4_1
                            )
                        )
                        if (fetched.size >= 12) break
                    }
                    if (fetched.isNotEmpty()) {
                        addons = addons.map { if (it.id == "tvmaze") it.copy(items = fetched) else it }
                    }
                }
            } catch (_: Exception) {}
        }
    }

    val allCatalog = remember(addons, customItems) {
        customItems + addons.filter { it.enabled }.flatMap { it.items }
    }

    if (showSplash) {
        Box(
            modifier = Modifier.fillMaxSize().background(DarkBg),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.Movie, contentDescription = null, tint = NetflixRed, modifier = Modifier.size(64.dp))
                Spacer(Modifier.height(12.dp))
                Text("سينماي", color = NetflixRed, fontSize = 36.sp, fontWeight = FontWeight.Black)
            }
        }
        return
    }

    if (playingMedia != null) {
        NativeVideoPlayerScreen(media = playingMedia!!, onClose = { playingMedia = null })
        return
    }

    Scaffold(
        containerColor = DarkBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xEE141414)),
                title = { Text("سينماي", color = NetflixRed, fontWeight = FontWeight.Black, fontSize = 24.sp) },
                actions = {
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(Icons.Default.AddCircleOutline, contentDescription = "إضافة", tint = Color.White)
                    }
                    IconButton(onClick = { activeTab = "addons" }) {
                        Icon(Icons.Default.Extension, contentDescription = "الإضافات", tint = Color.White)
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF101010)) {
                val navItems = listOf(
                    Triple("home", "الرئيسية", Icons.Default.Home),
                    Triple("movie", "أفلام", Icons.Default.Movie),
                    Triple("series", "مسلسلات", Icons.Default.Tv),
                    Triple("search", "بحث", Icons.Default.Search),
                    Triple("addons", "الإضافات", Icons.Default.Extension)
                )
                navItems.forEach { (key, label, icon) ->
                    NavigationBarItem(
                        selected = activeTab == key,
                        onClick = { activeTab = key },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.White,
                            selectedTextColor = Color.White,
                            indicatorColor = NetflixRed,
                            unselectedIconColor = Color.Gray,
                            unselectedTextColor = Color.Gray
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (activeTab) {
                "home" -> {
                    val hero = allCatalog.firstOrNull()
                    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
                        if (hero != null) {
                            item {
                                Box(modifier = Modifier.fillMaxWidth().height(340.dp)) {
                                    AsyncImage(model = hero.posterUrl, contentDescription = hero.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                    Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, DarkBg))))
                                    Column(
                                        modifier = Modifier.align(Alignment.BottomStart).padding(16.dp)
                                    ) {
                                        Text("${hero.platform} • ${hero.year}", color = NetflixRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        Text(hero.title, color = Color.White, fontWeight = FontWeight.Black, fontSize = 24.sp)
                                        Spacer(Modifier.height(10.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Button(
                                                onClick = { playingMedia = hero },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                                Spacer(Modifier.width(4.dp))
                                                Text("تشغيل", fontWeight = FontWeight.Bold)
                                            }
                                            OutlinedButton(
                                                onClick = { selectedMedia = hero },
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text("التفاصيل", color = Color.White)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        val sections = listOf(
                            "أعمال عربية" to allCatalog.filter { it.origin == "عربي" },
                            "أعمال تركية وآسيوية" to allCatalog.filter { it.origin == "تركي" || it.origin == "آسيوي" },
                            "أفلام ومسلسلات عالمية" to allCatalog.filter { it.origin == "أجنبي" }
                        )
                        sections.forEach { (title, list) ->
                            if (list.isNotEmpty()) {
                                item {
                                    Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        items(list) { entry ->
                                            PosterCard(entry = entry, onClick = { selectedMedia = entry })
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                "movie", "series", "search" -> {
                    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                        if (activeTab == "search") {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("ابحث عن فيلم أو مسلسل...") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                            )
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                            items(listOf("الكل", "عربي", "تركي", "آسيوي", "أجنبي")) { org ->
                                FilterChip(
                                    selected = selectedOrigin == org,
                                    onClick = { selectedOrigin = org },
                                    label = { Text(org) }
                                )
                            }
                        }
                        val filtered = allCatalog.filter {
                            (activeTab == "search" || it.type == activeTab) &&
                                (selectedOrigin == "الكل" || it.origin == selectedOrigin) &&
                                (searchQuery.isBlank() || it.title.contains(searchQuery, ignoreCase = true))
                        }
                        LazyVerticalGrid(columns = GridCells.Fixed(3), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(filtered) { entry ->
                                PosterCard(entry = entry, onClick = { selectedMedia = entry }, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }

                "addons" -> {
                    var addonUrl by remember { mutableStateOf("") }
                    var addonStatus by remember { mutableStateOf("") }
                    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("إدارة الإضافات (Add-ons)", color = Color.White, fontWeight = FontWeight.Black, fontSize = 20.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = addonUrl,
                                onValueChange = { addonUrl = it },
                                placeholder = { Text("رابط JSON للإضافة...") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                            )
                            Button(
                                onClick = {
                                    if (addonUrl.isNotBlank()) {
                                        scope.launch(Dispatchers.IO) {
                                            try {
                                                val txt = URL(addonUrl).readText()
                                                val arr = JSONArray(txt)
                                                val items = (0 until arr.length()).map { i ->
                                                    val o = arr.getJSONObject(i)
                                                    MediaEntry(
                                                        id = "ext_${System.currentTimeMillis()}_$i",
                                                        title = o.optString("title", "عمل"),
                                                        type = o.optString("type", "movie"),
                                                        origin = o.optString("origin", "أجنبي"),
                                                        platform = o.optString("platform", "إضافة"),
                                                        year = o.optString("year", "2026"),
                                                        rating = o.optString("rating", "8.0"),
                                                        description = o.optString("description", ""),
                                                        posterUrl = o.optString("poster", "https://picsum.photos/400/600"),
                                                        streamUrl = o.optString("streamUrl", SAMPLE_MP4_1)
                                                    )
                                                }
                                                addons = addons + AddonEntry("ext_${System.currentTimeMillis()}", "إضافة خارجية", "${items.size} عمل", true, false, items)
                                                addonUrl = ""
                                                addonStatus = "تم تثبيت الإضافة بنجاح!"
                                            } catch (e: Exception) {
                                                addonStatus = "تعذر تحميل الإضافة: ${e.message}"
                                            }
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = NetflixRed)
                            ) { Text("تثبيت") }
                        }
                        if (addonStatus.isNotEmpty()) Text(addonStatus, color = Color(0xFF4ADE80), fontSize = 12.sp)
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(addons) { ad ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(CardBg).padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(ad.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text(ad.desc, color = Color.Gray, fontSize = 12.sp)
                                    }
                                    Switch(
                                        checked = ad.enabled,
                                        onCheckedChange = { checked ->
                                            addons = addons.map { if (it.id == ad.id) it.copy(enabled = checked) else it }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (selectedMedia != null) {
        val m = selectedMedia!!
        ModalBottomSheet(onDismissRequest = { selectedMedia = null }, containerColor = CardBg) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${m.platform} • ${m.origin} • ${m.year}", color = NetflixRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text(m.title, color = Color.White, fontWeight = FontWeight.Black, fontSize = 22.sp)
                Text(m.description, color = Color.LightGray, fontSize = 14.sp)
                Button(
                    onClick = { val target = m; selectedMedia = null; playingMedia = target },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = NetflixRed)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("تشغيل في المشغل الداخلي", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var stream by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = CardBg,
            title = { Text("إضافة فيلم أو رابط بث", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, placeholder = { Text("اسم العمل") }, singleLine = true)
                    OutlinedTextField(value = stream, onValueChange = { stream = it }, placeholder = { Text("رابط MP4 أو m3u8") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (title.isNotBlank()) {
                        customItems = listOf(
                            MediaEntry("c_${System.currentTimeMillis()}", title, "movie", "عربي", "خاص", "2026", "9.0", "مضاف بواسطة المستخدم", "https://picsum.photos/seed/user/400/600", stream.ifBlank { SAMPLE_MP4_1 })
                        ) + customItems
                        showAddDialog = false
                    }
                }, colors = ButtonDefaults.buttonColors(containerColor = NetflixRed)) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("إلغاء") } }
        )
    }
}

@Composable
fun PosterCard(entry: MediaEntry, onClick: () -> Unit, modifier: Modifier = Modifier.width(120.dp)) {
    Box(
        modifier = modifier.height(180.dp).clip(RoundedCornerShape(8.dp)).background(CardBg).clickable(onClick = onClick)
    ) {
        AsyncImage(model = entry.posterUrl, contentDescription = entry.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))))
        if (entry.platform.isNotBlank()) {
            Text(
                entry.platform,
                color = if (entry.platform.equals("Netflix", true)) NetflixRed else Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).background(Color(0xCC000000), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
        Text(
            entry.title,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
        )
    }
}

@Composable
fun NativeVideoPlayerScreen(media: MediaEntry, onClose: () -> Unit) {
    val context = LocalContext.current
    val exoPlayer = remember(media.streamUrl) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(media.streamUrl))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(Unit) {
        onDispose { exoPlayer.release() }
    }
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = {
                PlayerView(it).apply {
                    player = exoPlayer
                    layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        IconButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.TopStart).padding(16.dp).background(Color(0x99000000), RoundedCornerShape(50))
        ) {
            Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = Color.White)
        }
    }
}
