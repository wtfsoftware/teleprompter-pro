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

    @Query("UPDATE scripts SET folderId = :folderId, updatedAt = :now WHERE id = :id")
    suspend fun setFolder(id: Long, folderId: Long?, now: Long)

    /**
     * FTS5 external-content: ранжирование bm25 (title весит больше body), префиксный
     * поиск поддерживает сама таблица (prefix='2 3'). Room не видит JOIN с fts-таблицей
     * в @Query, поэтому запрос сырой, с параметром MATCH (вход санитизирован FtsQuery.build).
     */
    @RawQuery
    suspend fun searchRaw(supportQuery: SupportSQLiteQuery): List<ScriptEntity>

    suspend fun search(query: String): List<ScriptEntity> = searchRaw(
        SimpleSQLiteQuery(
            "SELECT s.* FROM scripts_fts f JOIN scripts s ON s.id = f.rowid" +
                " WHERE scripts_fts MATCH ? ORDER BY bm25(scripts_fts, 5.0, 1.0) LIMIT 100",
            arrayOf<Any>(query),
        ),
    )
}
