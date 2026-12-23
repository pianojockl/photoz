package org.pianojockl.photoz.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

data class RatingCount(
    val shareId: String,
    val rating: Rating,
    val count: Int,
)

@Dao
interface PhotoDao {

    @Query("SELECT * FROM photos WHERE shareId = :shareId AND path = :path")
    suspend fun find(shareId: String, path: String): PhotoEntity?

    @Query("SELECT * FROM photos")
    suspend fun findAll(): List<PhotoEntity>

    @Query("SELECT * FROM photos WHERE shareId = :shareId AND folder = :folder ORDER BY name")
    fun observeFolder(shareId: String, folder: String): Flow<List<PhotoEntity>>

    @Query(
        "SELECT shareId, rating, COUNT(*) AS count FROM photos " +
            "WHERE rating != 'NONE' GROUP BY shareId, rating",
    )
    fun observeRatingCounts(): Flow<List<RatingCount>>

    @Query(
        "SELECT * FROM photos WHERE shareId = :shareId AND rating = :rating " +
            "ORDER BY modifiedAt DESC",
    )
    fun observeByRating(shareId: String, rating: Rating): Flow<List<PhotoEntity>>

    @Upsert
    suspend fun upsert(photos: List<PhotoEntity>)

    @Upsert
    suspend fun upsert(photo: PhotoEntity)

    @Query("UPDATE photos SET status = :status WHERE shareId = :shareId AND path = :path")
    suspend fun setStatus(shareId: String, path: String, status: ReviewStatus)

    @Query("UPDATE photos SET rating = :rating WHERE shareId = :shareId AND path = :path")
    suspend fun setRating(shareId: String, path: String, rating: Rating)
}
