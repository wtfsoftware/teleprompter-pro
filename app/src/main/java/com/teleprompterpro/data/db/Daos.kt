package com.teleprompterpro.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Upsert
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY name")
    fun observeAll(): Flow<List<FolderEntity>>

    @Insert
    suspend fun insert(entity: FolderEntity): Long

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ScriptDao {
    @Query(
        """SELECT * FROM scripts
           WHERE (:folderId IS NULL OR folderId = :folderId)
           ORDER BY updatedAt DESC""",
    )
    fun observeAll(folderId: Long?): Flow<List<ScriptEntity>>

    @Query("SELECT * FROM scripts WHERE id = :id")
    suspend fun byId(id: Long): ScriptEntity?

    @Upsert
    suspend fun upsert(entity: ScriptEntity): Long

    @Query("DELETE FROM scripts WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE scripts SET lastSegmentIndex = :index, updatedAt = :now WHERE id = :id")
    suspend fun setLastSegment(id: Long, index: Int, now: Long)

    /**
     * FTS4-реливантность: колонку `rank` Room не видит в компилируемом @Query
     * («no such column: rank»), поэтому запрос сырой, с параметром MATCH.
     */
    @RawQuery
    suspend fun searchRaw(supportQuery: SupportSQLiteQuery): List<ScriptEntity>

    suspend fun search(query: String): List<ScriptEntity> = searchRaw(
        SimpleSQLiteQuery(
            "SELECT s.* FROM scripts s JOIN scripts_fts f ON s.id = f.rowid" +
                " WHERE scripts_fts MATCH ? ORDER BY rank",
            arrayOf<Any>(query),
        ),
    )
}
