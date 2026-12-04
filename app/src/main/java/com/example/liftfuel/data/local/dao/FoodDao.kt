package com.example.liftfuel.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.liftfuel.data.local.entity.Food
import kotlinx.coroutines.flow.Flow

/** The food table is shared by all users (it is a catalog, not personal data). */
@Dao
interface FoodDao {

    /** Case-insensitive search by name or brand. */
    @Query(
        """
        SELECT * FROM foods
        WHERE name LIKE '%' || :query || '%' OR brand LIKE '%' || :query || '%'
        ORDER BY (CASE WHEN name LIKE :query || '%' THEN 0 ELSE 1 END), name COLLATE NOCASE ASC
        LIMIT :limit
        """,
    )
    fun search(query: String, limit: Int): Flow<List<Food>>

    @Query(
        """
        SELECT * FROM foods
        WHERE name LIKE '%' || :query || '%' OR brand LIKE '%' || :query || '%'
        ORDER BY (CASE WHEN name LIKE :query || '%' THEN 0 ELSE 1 END), name COLLATE NOCASE ASC
        LIMIT :limit
        """,
    )
    suspend fun searchOnce(query: String, limit: Int): List<Food>

    /** Foods this user logged most recently ("Recent" on the Add food sheet). */
    @Query(
        """
        SELECT f.* FROM foods f
        INNER JOIN (
            SELECT foodId, MAX(loggedAt) AS lastLogged FROM meal_entries
            WHERE userId = :userId AND foodId IS NOT NULL
            GROUP BY foodId
        ) recent ON recent.foodId = f.id
        ORDER BY recent.lastLogged DESC
        LIMIT :limit
        """,
    )
    fun observeRecentForUser(userId: Long, limit: Int): Flow<List<Food>>

    /** Exact, case-insensitive match; first step when matching AI photo items. */
    @Query("SELECT * FROM foods WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByName(name: String): Food?

    @Query("SELECT * FROM foods WHERE barcode = :barcode LIMIT 1")
    suspend fun findByBarcode(barcode: String): Food?

    @Query("SELECT * FROM foods WHERE id = :id")
    suspend fun getById(id: Long): Food?

    /** Built-in foods found by their Ukrainian name (see FoodNames.search). */
    @Query("SELECT * FROM foods WHERE name IN (:names)")
    fun observeByNames(names: List<String>): Flow<List<Food>>

    @Query("SELECT * FROM foods ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAll(): List<Food>

    @Query("SELECT COUNT(*) FROM foods")
    suspend fun count(): Int

    @Insert
    suspend fun insert(food: Food): Long

    @Insert
    suspend fun insertAll(foods: List<Food>): List<Long>

    @Update
    suspend fun update(food: Food)
}
