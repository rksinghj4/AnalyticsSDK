package com.raj.analytics.internal.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
internal interface UserPropertyDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(property: UserPropertyEntity)

    @Query("SELECT * FROM user_properties")
    suspend fun all(): List<UserPropertyEntity>

    @Query("DELETE FROM user_properties")
    suspend fun deleteAll()
}