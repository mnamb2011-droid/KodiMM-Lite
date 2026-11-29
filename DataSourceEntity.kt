package com.tmmdroid.ultimate.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.tmmdroid.ultimate.core.model.DataSourceScope
import com.tmmdroid.ultimate.core.model.NfoStandard
import com.tmmdroid.ultimate.core.model.StorageProtocol

@Entity(
    tableName = "data_sources",
    indices = [Index(value = ["rootUri"], unique = true)]
)
data class DataSourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val protocol: StorageProtocol,
    val scope: DataSourceScope,
    val rootUri: String,
    val host: String? = null,
    val port: Int? = null,
    val shareName: String? = null,
    val domain: String? = null,
    val username: String? = null,
    val encryptedPasswordRef: String? = null,
    val nfoStandard: NfoStandard = NfoStandard.KODI_V21,
    val isEnabled: Boolean = true,
    val lastScannedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)
