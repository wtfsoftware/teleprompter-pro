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
     * FTS4: сортировки `rank` как в FTS5 здесь нет (краш «no such column: rank» на планшете),
     * а идиома rank=matchinfo требует опции таблицы rank=matchinfo, которую Room задать не умеет.
     * Порядок результатов — updatedAt, как в основном списке. Room не видит JOIN c fts в @Query,
     * поэтому запрос сырой, с параметром MATCH (вход санитизирован FtsQuery.build).
     */
    @RawQuery
    suspend fun searchRaw(supportQuery: SupportSQLiteQuery): List<ScriptEntity>

    suspend fun search(query: String): List<ScriptEntity> = searchRaw(
        SimpleSQLiteQuery(
            "SELECT s.* FROM scripts s JOIN scripts_fts f ON s.id = f.rowid" +
                " WHERE scripts_fts MATCH ? ORDER BY s.updatedAt DESC",
            arrayOf<Any>(query),
        ),
    )
}
