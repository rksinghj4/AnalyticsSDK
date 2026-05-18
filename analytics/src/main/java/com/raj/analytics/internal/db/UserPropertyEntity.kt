package com.raj.analytics.internal.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_properties")
internal data class UserPropertyEntity(
    @PrimaryKey val key: String,
    val valueJson: String,
    val updatedAt: Long,
)