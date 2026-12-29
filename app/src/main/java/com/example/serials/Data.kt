package com.example.serials

import android.app.Application
import android.text.Html
import androidx.room.*
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import retrofit2.Retrofit
import retrofit2.http.GET

@Serializable data class ImageDto(val medium: String? = null, val original: String? = null)
@Serializable data class RatingDto(val average: Double? = null)
@Serializable data class ShowDto(val id: Int, val name: String, val image: ImageDto? = null, val summary: String? = null, val genres: List<String> = emptyList(), val premiered: String? = null, val status: String? = null, val rating: RatingDto? = null)
@Serializable data class SearchDto(val show: ShowDto)

interface ShowsApi {
    @GET("shows") suspend fun shows(@retrofit2.http.Query("page") page: Int = 0): List<ShowDto>
    @GET("search/shows") suspend fun search(@retrofit2.http.Query("q") query: String): List<SearchDto>
}

@Entity(tableName = "shows")
data class ShowEntity(@PrimaryKey val id: Int, val name: String, val image: String?, val summary: String, val genres: String, val premiered: String, val status: String, val rating: String, val inCatalog: Boolean = false, val favorite: Boolean = false)

@Dao interface ShowDao {
    @Query("SELECT * FROM shows WHERE inCatalog = 1 ORDER BY id") fun catalog(): Flow<List<ShowEntity>>
    @Query("SELECT * FROM shows WHERE favorite = 1 ORDER BY name") fun favorites(): Flow<List<ShowEntity>>
    @Query("SELECT * FROM shows WHERE id = :id") fun show(id: Int): Flow<ShowEntity?>
    @Query("SELECT * FROM shows WHERE id = :id") suspend fun get(id: Int): ShowEntity?
    @Query("SELECT * FROM shows WHERE name LIKE '%' || :query || '%' ORDER BY name LIMIT 100") suspend fun search(query: String): List<ShowEntity>
    @Upsert suspend fun upsert(show: ShowEntity)
    @Query("UPDATE shows SET favorite = :favorite WHERE id = :id") suspend fun setFavorite(id: Int, favorite: Boolean)
}

@Database(entities = [ShowEntity::class], version = 1, exportSchema = false)
abstract class ShowsDatabase : RoomDatabase() { abstract fun shows(): ShowDao }

class ShowsRepository(private val api: ShowsApi, private val dao: ShowDao) {
    private val writeMutex = Mutex()
    fun catalog() = dao.catalog()
    fun favorites() = dao.favorites()
    fun show(id: Int) = dao.show(id)
    suspend fun setFavorite(show: ShowEntity) = writeMutex.withLock { dao.get(show.id)?.let { dao.setFavorite(it.id, !it.favorite) } }

    // При обновлении сохраняем отметку пользователя и принадлежность к каталогу.
    private suspend fun save(dto: ShowDto, catalog: Boolean): ShowEntity = writeMutex.withLock {
        val old = dao.get(dto.id)
        val show = ShowEntity(dto.id, dto.name, dto.image?.medium, Html.fromHtml(dto.summary.orEmpty(), Html.FROM_HTML_MODE_LEGACY).toString().trim(), dto.genres.joinToString(", "), dto.premiered.orEmpty(), dto.status.orEmpty(), dto.rating?.average?.toString().orEmpty(), catalog || old?.inCatalog == true, old?.favorite == true)
        dao.upsert(show)
        show
    }
    suspend fun refresh() { api.shows().forEach { save(it, true) } }
    suspend fun search(query: String): List<ShowEntity> = api.search(query).map { save(it.show, false) }
    suspend fun searchCache(query: String): List<ShowEntity> = dao.search(query)
}

class SerialsApplication : Application() {
    val repository by lazy {
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
        val api = Retrofit.Builder().baseUrl("https://api.tvmaze.com/").addConverterFactory(json.asConverterFactory("application/json".toMediaType())).build().create(ShowsApi::class.java)
        val db = Room.databaseBuilder(this, ShowsDatabase::class.java, "serials.db").build()
        ShowsRepository(api, db.shows())
    }
}
