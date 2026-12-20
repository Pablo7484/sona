package com.sona.music

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import org.json.JSONArray

private val Bg = Color(0xFF101010)
private val Panel = Color(0xFF202020)
private val Green = Color(0xFF1ED760)
private val Muted = Color(0xFFB3B3B3)

data class Song(val uri: Uri, val title: String)

class MainActivity : ComponentActivity() {
    private lateinit var player: ExoPlayer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        player = ExoPlayer.Builder(this).build()
        setContent { SonaApp(this, player) }
    }

    override fun onStop() {
        super.onStop()
        player.pause()
    }

    override fun onDestroy() {
        player.release()
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SonaApp(context: Context, player: ExoPlayer) {
    val prefs = remember { context.getSharedPreferences("sona", Context.MODE_PRIVATE) }
    val songs = remember {
        mutableStateListOf<Song>().apply {
            val arr = runCatching { JSONArray(prefs.getString("songs", "[]")) }.getOrNull()
            if (arr != null) for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                val uri = runCatching { Uri.parse(s.optString("uri")) }.getOrNull() ?: continue
                add(Song(uri, s.optString("title", "Unknown track")))
            }
        }
    }
    val favorites = remember {
        mutableStateListOf<String>().apply {
            val arr = runCatching { JSONArray(prefs.getString("favorites", "[]")) }.getOrNull()
            if (arr != null) for (i in 0 until arr.length()) add(arr.optString(i))
        }
    }
    var tab by remember { mutableStateOf("Главная") }
    var query by remember { mutableStateOf("") }
    var currentTitle by remember { mutableStateOf("Выберите музыку") }
    var playing by remember { mutableStateOf(false) }
    var currentIndex by remember { mutableIntStateOf(-1) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentIndex = player.currentMediaItemIndex
                currentTitle = songs.getOrNull(currentIndex)?.title ?: "Sona"
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    fun persistSongs() {
        val arr = JSONArray()
        songs.forEach { arr.put(org.json.JSONObject().put("uri", it.uri.toString()).put("title", it.title)) }
        prefs.edit().putString("songs", arr.toString()).apply()
    }
    fun persistFavorites() {
        val arr = JSONArray()
        favorites.forEach { arr.put(it) }
        prefs.edit().putString("favorites", arr.toString()).apply()
    }
    fun play(index: Int) {
        if (index !in songs.indices) return
        currentIndex = index
        currentTitle = songs[index].title
        player.setMediaItems(songs.map { MediaItem.fromUri(it.uri) }, index, 0L)
        player.prepare()
        player.play()
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { uri ->
            runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            if (songs.none { it.uri == uri }) {
                val name = runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) it.getString(0) else null
                    }
                }.getOrNull() ?: "Без названия"
                songs.add(Song(uri, name.substringBeforeLast('.', name)))
            }
        }
        persistSongs()
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Bg, surface = Panel, primary = Green,
        onBackground = Color.White, onSurface = Color.White
    )) {
        Scaffold(
            containerColor = Bg,
            bottomBar = {
                Column {
                    if (currentIndex >= 0) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF282828)).clickable { }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(38.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFF444444)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.MusicNote, null, tint = Green)
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(currentTitle, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                            IconButton(onClick = {
                                if (player.isPlaying) player.pause() else player.play()
                            }) {
                                Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Color.White)
                            }
                            IconButton(onClick = { player.seekToNextMediaItem() }) {
                                Icon(Icons.Default.SkipNext, null, tint = Color.White)
                            }
                        }
                    }
                    NavigationBar(containerColor = Color(0xFF090909), contentColor = Color.White) {
                        listOf("Главная" to Icons.Default.Home, "Поиск" to Icons.Default.Search, "Медиатека" to Icons.Default.LibraryMusic).forEach { (name, icon) ->
                            NavigationBarItem(
                                selected = tab == name,
                                onClick = { tab = name },
                                icon = { Icon(icon, null) },
                                label = { Text(name, fontSize = 10.sp) },
                                colors = NavigationBarItemDefaults.colors(selectedIconColor = Green, selectedTextColor = Green, indicatorColor = Panel, unselectedIconColor = Muted, unselectedTextColor = Muted)
                            )
                        }
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
                when (tab) {
                    "Главная" -> {
                        Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("sona", fontSize = 30.sp, fontWeight = FontWeight.Black, color = Green)
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = { picker.launch(arrayOf("audio/*")) }) { Icon(Icons.Default.Add, "Добавить музыку", tint = Color.White) }
                        }
                        Text("С возвращением", color = Muted, fontSize = 14.sp)
                        Text("Твоя музыка.", fontSize = 27.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp, bottom = 18.dp))
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Panel).clickable { tab = "Медиатека" }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(52.dp).clip(RoundedCornerShape(7.dp)).background(Green), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Favorite, null, tint = Color.Black)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Любимые треки", fontWeight = FontWeight.Bold)
                                Text("${favorites.size} треков", color = Muted, fontSize = 12.sp)
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                        Text("Недавно добавленные", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        if (songs.isEmpty()) EmptyState { picker.launch(arrayOf("audio/*")) }
                        else SongList(songs, favorites, currentIndex, onPlay = ::play, onFavorite = { uri ->
                            if (favorites.contains(uri)) favorites.remove(uri) else favorites.add(uri)
                            persistFavorites()
                        })
                    }
                    "Поиск" -> {
                        Text("Поиск", fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 22.dp, bottom = 16.dp))
                        OutlinedTextField(
                            value = query, onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Что хочешь послушать?", color = Muted) },
                            leadingIcon = { Icon(Icons.Default.Search, null) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
                                focusedTextColor = Color.Black, unfocusedTextColor = Color.Black,
                                focusedBorderColor = Green, unfocusedBorderColor = Color.Transparent,
                                focusedLeadingIconColor = Color.DarkGray, unfocusedLeadingIconColor = Color.DarkGray
                            )
                        )
                        Spacer(Modifier.height(18.dp))
                        val filtered = songs.filter { it.title.contains(query, ignoreCase = true) }
                        SongList(filtered, favorites, currentIndex, onPlay = { song ->
                            val idx = songs.indexOf(song); if (idx >= 0) play(idx)
                        }, onFavorite = { uri ->
                            if (favorites.contains(uri)) favorites.remove(uri) else favorites.add(uri)
                            persistFavorites()
                        })
                    }
                    else -> {
                        Text("Медиатека", fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 22.dp, bottom = 16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AssistChip(onClick = { picker.launch(arrayOf("audio/*")) }, label = { Text("Добавить музыку") }, leadingIcon = { Icon(Icons.Default.Add, null) })
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("Любимые треки", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        val liked = songs.filter { favorites.contains(it.uri.toString()) }
                        SongList(liked, favorites, currentIndex, onPlay = { song ->
                            val idx = songs.indexOf(song); if (idx >= 0) play(idx)
                        }, onFavorite = { uri ->
                            favorites.remove(uri); persistFavorites()
                        })
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyState(onAdd: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 35.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.LibraryMusic, null, tint = Muted, modifier = Modifier.size(46.dp))
        Spacer(Modifier.height(12.dp))
        Text("Пока здесь тихо", fontWeight = FontWeight.Bold)
        Text("Добавь аудиофайлы со своего устройства.", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(14.dp))
        Button(onClick = onAdd, colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color.Black)) { Text("Выбрать музыку") }
    }
}

@Composable
fun SongList(
    songs: List<Song>,
    favorites: List<String>,
    currentIndex: Int,
    onPlay: (Int) -> Unit,
    onFavorite: (String) -> Unit
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        itemsIndexed(songs, key = { _, song -> song.uri.toString() }) { index, song ->
            Row(
                Modifier.fillMaxWidth().clickable { onPlay(index) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFF303030)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.MusicNote, null, tint = if (currentIndex == index) Green else Muted)
                }
                Spacer(Modifier.width(12.dp))
                Text(song.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                IconButton(onClick = { onFavorite(song.uri.toString()) }) {
                    Icon(Icons.Default.Favorite, null, tint = if (favorites.contains(song.uri.toString())) Green else Muted)
                }
                IconButton(onClick = { onPlay(index) }) { Icon(Icons.Default.PlayArrow, null, tint = Color.White) }
            }
        }
    }
}
