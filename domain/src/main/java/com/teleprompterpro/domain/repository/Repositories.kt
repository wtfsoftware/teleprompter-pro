package com.teleprompterpro.domain.repository

import com.teleprompterpro.domain.model.Folder
import com.teleprompterpro.domain.model.Script
import kotlinx.coroutines.flow.Flow

interface ScriptRepository {
    fun observeAll(folderId: Long?): Flow<List<Script>>
    suspend fun byId(id: Long): Script?

    /** Upsert; присваивает новый id и обновляет updatedAt. Возвращает id. */
    suspend fun save(script: Script): Long
    suspend fun delete(id: Long)
    suspend fun search(query: String): List<Script>
    suspend fun setLastSegment(id: Long, index: Int)
    suspend fun setFolder(id: Long, folderId: Long?)
}

interface FolderRepository {
    fun observeAll(): Flow<List<Folder>>
    suspend fun create(name: String): Long
    suspend fun delete(id: Long)
}
