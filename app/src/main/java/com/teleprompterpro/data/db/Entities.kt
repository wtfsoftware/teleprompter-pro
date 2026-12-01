package com.teleprompterpro.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "folders",
)
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,
)

@Entity(
    tableName = "scripts",
    foreignKeys = [
        ForeignKey(
            entity = FolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("folderId")],
)
data class ScriptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val folderId: Long?,
    val title: String,
    val body: String,
    val lastSegmentIndex: Int = 0,
    val updatedAt: Long = 0L,
)

/** Внешний FTS4-индекс по телу сценария (триггеры синхронизации генерирует Room). */
@Fts4(contentEntity = ScriptEntity::class)
@Entity(tableName = "scripts_fts")
data class ScriptFtsEntity(val body: String)
