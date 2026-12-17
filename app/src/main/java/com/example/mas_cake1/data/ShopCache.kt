package com.example.mas_cake1.data

import android.content.Context
import androidx.room.*
import com.example.mas_cake1.BuildConfig
import com.example.mas_cake1.data.remote.SessionUser
import com.example.mas_cake1.data.remote.SettingsDto
import com.google.gson.Gson

// One row per item keeps large histories out of a single SQLite cursor cell.
// Position -1 marks a complete snapshot, including a successfully fetched empty list.
@Entity(primaryKeys = ["server", "owner", "resource", "position"])
internal data class CacheRow(
    val server: String,
    val owner: String,
    val resource: String,
    val position: Int,
    val payload: String
)

@Dao
internal abstract class CacheDao {
    @Query("SELECT * FROM CacheRow WHERE server=:server AND owner=:owner AND resource=:resource ORDER BY position")
    abstract fun rows(server: String, owner: String, resource: String): List<CacheRow>

    @Query("DELETE FROM CacheRow WHERE server=:server AND owner=:owner AND resource=:resource")
    abstract fun remove(server: String, owner: String, resource: String)

    @Query("DELETE FROM CacheRow WHERE owner != '' AND (owner != :keep OR server != :server)")
    abstract fun purge(server: String, keep: String)

    @Insert
    abstract fun insert(rows: List<CacheRow>)

    @Transaction
    open fun replace(rows: List<CacheRow>) {
        val key = rows.first()
        if (rows == rows(key.server, key.owner, key.resource)) return
        remove(key.server, key.owner, key.resource)
        insert(rows)
    }
}

@Database(entities = [CacheRow::class], version = 1, exportSchema = false)
internal abstract class ShopDatabase : RoomDatabase() {
    abstract fun cache(): CacheDao
}

internal class Resource<T : Any>(val name: String, val type: Class<T>, val personal: Boolean = false)

internal object Resources {
    val catalog = Resource("catalog", Cake::class.java)
    val categories = Resource("categories", CakeCategory::class.java)
    val settings = Resource("settings", SettingsDto::class.java)
    val profile = Resource("profile", SessionUser::class.java, true)
    val history = Resource("history", Order::class.java, true)
    val products = Resource("admin.products", Cake::class.java, true)
    val orders = Resource("admin.orders", Order::class.java, true)
    val customers = Resource("admin.customers", Customer::class.java, true)
    val analytics = Resource("admin.analytics", Analytics::class.java, true)
}

/** Called on IO. Only fully fetched, validated pages replace the last complete snapshot. */
internal class ShopCache(context: Context) {
    private val db = Room.databaseBuilder(context, ShopDatabase::class.java, "shop.db").build()
    private val dao = db.cache()
    private val gson = Gson()
    private val server = BuildConfig.BASE_URL

    fun purgeExcept(owner: String?) = dao.purge(server, owner.orEmpty())

    fun <T : Any> read(resource: Resource<T>, owner: String): List<T>? {
        require(resource.personal == owner.isNotEmpty())
        val rows = dao.rows(server, owner, resource.name)
        if (rows.isEmpty()) return null
        return rows.drop(1).map { requireNotNull(gson.fromJson(it.payload, resource.type)) }
    }

    fun <T : Any> save(resource: Resource<T>, owner: String, values: List<T>): List<T> {
        require(resource.personal == owner.isNotEmpty())
        val marker = CacheRow(server, owner, resource.name, -1, "")
        val rows = listOf(marker) + values.mapIndexed { index, value ->
            marker.copy(position = index, payload = gson.toJson(value))
        }
        db.runInTransaction {
            if (resource === Resources.catalog) save(Resources.categories, "", CakeCategory.entries)
            dao.replace(rows)
        }
        return requireNotNull(read(resource, owner))
    }
}
