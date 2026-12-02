package com.teleprompterpro.data.db

import androidx.sqlite.db.SupportSQLiteDatabase
import android.database.Cursor
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Регрессия e2e на планшете: при чистой установке Room строит схему v2 из аннотаций,
 * миграции не выполнялись — поиск падал с "no such table: scripts_fts" (FATAL на устройстве).
 * Robolectric не собирает SQLite с модулем FTS5 (robolectric/robolectric#4002), поэтому
 * тест проверяет проводку на pure-JVM: callback onCreate выдаёт полный FTS5-DDL,
 * миграция снимает старые Room-триггеры и пересоздаёт индекс. Реальный поиск FTS5
 * доказан e2e на планшете (APK v1.1.0).
 */
class Fts5InstallTest {
    private fun logDb(log: MutableList<String>, oldTriggers: List<String>): SupportSQLiteDatabase {
        var row = -1
        val cursor = Proxy.newProxyInstance(Cursor::class.java.classLoader, arrayOf(Cursor::class.java)) { _, m, _ ->
            when (m.name) {
                "moveToNext" -> { row++; row < oldTriggers.size }
                "getString" -> oldTriggers[row]
                else -> null
            }
        } as Cursor
        return Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, m, args ->
            when (m.name) {
                "execSQL" -> { log += args[0] as String; null }
                "query" -> cursor
                else -> null
            }
        } as SupportSQLiteDatabase
    }

    @Test
    fun `onCreate installs full fts5 schema`() {
        val log = mutableListOf<String>()
        Fts5OnCreate.onCreate(logDb(log, emptyList()))
        assertTrue(log[0].startsWith("CREATE VIRTUAL TABLE scripts_fts USING fts5("))
        assertEquals(3, log.count { it.startsWith("CREATE TRIGGER scripts_fts_") })
        assertEquals("INSERT INTO scripts_fts(scripts_fts) VALUES('rebuild')", log.last())
        assertEquals(5, log.size)
    }

    @Test
    fun `migration drops old room triggers then reinstalls fts5`() {
        val old = listOf("room_fts_content_sync_scripts_fts", "room_fts_content_sync_scripts_fts_deleted")
        val log = mutableListOf<String>()
        Fts5Migration.migrate(logDb(log, old))
        assertEquals(
            listOf(
                "DROP TRIGGER IF EXISTS ${old[0]}",
                "DROP TRIGGER IF EXISTS ${old[1]}",
                "DROP TABLE IF EXISTS scripts_fts",
            ),
            log.take(3),
        )
        assertTrue(log[3].startsWith("CREATE VIRTUAL TABLE scripts_fts USING fts5("))
        assertEquals(8, log.size)
    }
}
