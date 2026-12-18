package org.pianojockl.photoz.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PhotoDao {

    @Query("SELECT * FROM photos WHERE shareId = :shareId AND path = :path")
    suspend fun find(shareId: String, path: String): PhotoEntity?

    @Query("SELECT * FROM photos")
    suspend fun findAll(): List<PhotoEntity>

    @Query("SELECT * FROM photos WHERE shareId = :shareId AND folder = :folder ORDER BY name")
    fun observeFolder(shareId: String, folder: String): Flow<List<PhotoEntity>>

    @Upsert
    suspend fun upsert(photos: List<PhotoEntity>)

    @Upsert
    suspend fun upsert(photo: PhotoEntity)

    @Query("UPDATE photos SET status = :status WHERE shareId = :shareId AND path = :path")
    suspend fun setStatus(shareId: String, path: String, status: ReviewStatus)

    @Query("UPDATE photos SET rating = :rating WHERE shareId = :shareId AND path = :path")
    suspend fun setRating(shareId: String, path: String, rating: Rating)
}
