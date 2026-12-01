package com.teleprompterpro.data.repository

import com.teleprompterpro.data.db.FolderDao
import com.teleprompterpro.data.db.FolderEntity
import com.teleprompterpro.data.db.ScriptDao
import com.teleprompterpro.data.db.ScriptEntity
import com.teleprompterpro.domain.model.Folder
import com.teleprompterpro.domain.model.Script
import com.teleprompterpro.domain.repository.FolderRepository
import com.teleprompterpro.domain.repository.ScriptRepository
import com.teleprompterpro.domain.text.FtsQuery
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ScriptRepositoryImpl @Inject constructor(
    private val dao: ScriptDao,
) : ScriptRepository {

    override fun observeAll(folderId: Long?): Flow<List<Script>> =
        dao.observeAll(folderId).map { rows -> rows.map(::toDomain) }

    override suspend fun byId(id: Long): Script? = dao.byId(id)?.let(::toDomain)

    override suspend fun save(script: Script): Long {
        val now = System.currentTimeMillis()
        return if (script.id == 0L) {
            dao.upsert(script.copy(updatedAt = now).toEntity(id = 0L))
        } else {
            dao.upsert(script.copy(updatedAt = now).toEntity(script.id))
            script.id
        }
    }

    override suspend fun delete(id: Long) = dao.deleteById(id)

    override suspend fun search(query: String): List<Script> {
        val fts = FtsQuery.build(query) ?: return emptyList()
        return dao.search(fts).map(::toDomain)
    }

    override suspend fun setLastSegment(id: Long, index: Int) =
        dao.setLastSegment(id, index, System.currentTimeMillis())

    override suspend fun setFolder(id: Long, folderId: Long?) =
        dao.setFolder(id, folderId, System.currentTimeMillis())

    private fun Script.toEntity(id: Long) = ScriptEntity(
        id = id,
        folderId = folderId,
        title = title,
        body = body,
        lastSegmentIndex = lastSegmentIndex,
        updatedAt = updatedAt,
    )

    private fun toDomain(e: ScriptEntity) = Script(
        id = e.id,
        folderId = e.folderId,
        title = e.title,
        body = e.body,
        lastSegmentIndex = e.lastSegmentIndex,
        updatedAt = e.updatedAt,
    )
}

@Singleton
class FolderRepositoryImpl @Inject constructor(
    private val dao: FolderDao,
) : FolderRepository {

    override fun observeAll(): Flow<List<Folder>> =
        dao.observeAll().map { rows -> rows.map { Folder(it.id, it.name) } }

    override suspend fun create(name: String): Long = dao.insert(FolderEntity(name = name))

    override suspend fun delete(id: Long) = dao.deleteById(id)
}
