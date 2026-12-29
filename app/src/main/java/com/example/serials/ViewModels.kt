package com.example.serials

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class CatalogState(val shows: List<ShowEntity> = emptyList(), val query: String = "", val loading: Boolean = false, val error: String? = null, val searching: Boolean = false)
class CatalogViewModel(private val repository: ShowsRepository) : ViewModel() {
    private val data = MutableStateFlow(CatalogState())
    val state: StateFlow<CatalogState> = data.asStateFlow()
    private var searchJob: Job? = null
    private var refreshJob: Job? = null
    init {
        viewModelScope.launch { repository.catalog().collect { list -> data.update { if (it.searching) it else it.copy(shows = list) } } }
        refresh()
    }
    fun queryChanged(value: String) { data.update { it.copy(query = value) } }
    fun refresh() {
        searchJob?.cancel()
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            data.update { it.copy(loading = true, error = null, searching = false, query = "") }
            val cached = repository.catalog().first()
            data.update { it.copy(shows = cached) }
            try { repository.refresh() } catch (e: Exception) { if (e is CancellationException) throw e; android.util.Log.e("Serials", "Ошибка загрузки каталога", e); data.update { it.copy(error = "Не удалось обновить каталог. Проверьте интернет.") } }
            data.update { it.copy(loading = false) }
        }
    }
    fun search() {
        val query = state.value.query.trim()
        if (query.isEmpty()) { refresh(); return }
        searchJob?.cancel()
        refreshJob?.cancel()
        searchJob = viewModelScope.launch {
            data.update { it.copy(loading = true, searching = true, error = null) }
            val cached = repository.searchCache(query)
            data.update { it.copy(shows = cached) }
            try { val found = repository.search(query); data.update { it.copy(shows = found) } }
            catch (e: Exception) { if (e is CancellationException) throw e; data.update { it.copy(error = "Нет соединения. Показаны сохранённые результаты.") } }
            data.update { it.copy(loading = false) }
        }
    }
}

data class FavoritesState(val shows: List<ShowEntity> = emptyList())
class FavoritesViewModel(repository: ShowsRepository) : ViewModel() {
    val state = repository.favorites().map { FavoritesState(it) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FavoritesState())
}
data class DetailsState(val show: ShowEntity? = null)
class DetailsViewModel(private val repository: ShowsRepository, id: Int) : ViewModel() {
    val state = repository.show(id).map { DetailsState(it) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DetailsState())
    fun toggleFavorite() { state.value.show?.let { show -> viewModelScope.launch { repository.setFavorite(show) } } }
}
class VmFactory(private val repository: ShowsRepository, private val id: Int = 0) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when (modelClass) {
        CatalogViewModel::class.java -> CatalogViewModel(repository)
        FavoritesViewModel::class.java -> FavoritesViewModel(repository)
        DetailsViewModel::class.java -> DetailsViewModel(repository, id)
        else -> error("Unknown ViewModel")
    } as T
}
