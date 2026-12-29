package com.example.serials

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import coil.compose.AsyncImage

private val Palette = lightColorScheme(primary = Color(0xFF51439B), secondary = Color(0xFF635B82), surface = Color(0xFFFFFBFF), background = Color(0xFFF7F5FC))

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = (application as SerialsApplication).repository
        setContent { MaterialTheme(colorScheme = Palette) { App(repo) } }
    }
}

@Composable fun App(repo: ShowsRepository) {
    val nav = rememberNavController()
    NavHost(nav, startDestination = "catalog") {
        composable("catalog") {
            val vm: CatalogViewModel = viewModel(factory = VmFactory(repo))
            CatalogScreen(vm, onOpen = { nav.navigate("details/$it") }, onFavorites = { nav.navigate("favorites") })
        }
        composable("favorites") {
            val vm: FavoritesViewModel = viewModel(factory = VmFactory(repo))
            FavoritesScreen(vm, onBack = { nav.popBackStack() }, onOpen = { nav.navigate("details/$it") })
        }
        composable("details/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { entry ->
            val id = entry.arguments?.getInt("id") ?: return@composable
            val vm: DetailsViewModel = viewModel(factory = VmFactory(repo, id))
            DetailsScreen(vm, onBack = { nav.popBackStack() })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun CatalogScreen(vm: CatalogViewModel, onOpen: (Int) -> Unit, onFavorites: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    Scaffold(topBar = { TopAppBar(title = { Text("Сериалы", fontWeight = FontWeight.Bold) }, actions = { IconButton(onClick = onFavorites) { Icon(Icons.Default.Bookmark, contentDescription = "Буду смотреть") } }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            OutlinedTextField(value = state.query, onValueChange = vm::queryChanged, modifier = Modifier.fillMaxWidth(), label = { Text("Название сериала") }, singleLine = true)
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = vm::search, modifier = Modifier.weight(1f)) { Text("Найти") }
                OutlinedButton(onClick = vm::refresh, modifier = Modifier.weight(1f)) { Text("Каталог") }
            }
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp)) }
            if (!state.loading && state.shows.isEmpty()) EmptyMessage(if (state.searching) "Ничего не найдено" else "Пока нет сохранённых сериалов")
            ShowList(state.shows, onOpen)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun FavoritesScreen(vm: FavoritesViewModel, onBack: () -> Unit, onOpen: (Int) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    Scaffold(topBar = { TopAppBar(title = { Text("Буду смотреть") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") } }) }) { padding ->
        Column(Modifier.padding(padding).padding(horizontal = 16.dp)) {
            if (state.shows.isEmpty()) EmptyMessage("Здесь появятся сохранённые сериалы")
            ShowList(state.shows, onOpen)
        }
    }
}

@Composable fun EmptyMessage(message: String) { Text(message, modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }

@Composable fun ShowList(shows: List<ShowEntity>, onOpen: (Int) -> Unit) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
        items(shows, key = { it.id }) { show ->
            ElevatedCard(modifier = Modifier.fillMaxWidth().clickable { onOpen(show.id) }, shape = RoundedCornerShape(16.dp)) {
                Row(Modifier.height(116.dp).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (show.image != null) AsyncImage(model = show.image, contentDescription = null, modifier = Modifier.width(68.dp).fillMaxHeight())
                    else Icon(Icons.Default.Movie, null, Modifier.size(68.dp), tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(show.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(5.dp))
                        Text(show.genres.ifEmpty { "Жанр не указан" }, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                        if (show.rating.isNotEmpty()) Text("Рейтинг: ${show.rating}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun DetailsScreen(vm: DetailsViewModel, onBack: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    Scaffold(topBar = { TopAppBar(title = { Text("О сериале") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") } }) }) { padding ->
        val show = state.show
        if (show == null) { Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        else LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { if (show.image != null) AsyncImage(model = show.image, contentDescription = "Постер", modifier = Modifier.fillMaxWidth().height(240.dp)) }
            item { Text(show.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
            item { Button(onClick = vm::toggleFavorite, modifier = Modifier.fillMaxWidth()) { Text(if (show.favorite) "Убрать из списка" else "Буду смотреть") } }
            item { Text("Жанры: ${show.genres.ifEmpty { "не указаны" }}") }
            item { Text("Премьера: ${show.premiered.ifEmpty { "не указана" }}") }
            item { Text("Статус: ${show.status.ifEmpty { "не указан" }}") }
            item { Text("Рейтинг: ${show.rating.ifEmpty { "нет оценки" }}") }
            item { Text("Описание", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            item { Text(show.summary.ifEmpty { "Описание отсутствует" }) }
        }
    }
}
