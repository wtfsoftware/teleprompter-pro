package com.teleprompterpro.data.db

import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * FTS5 external-content title+body с префиксным индексом и bm25-ранжированием.
 * Комната не аннотирует FTS5, поэтому таблица и триггеры — ручной SQL.
 * Обязана вызываться на ОБОИХ путях создания схемы: onCreate (чистая установка —
 * миграции не выполняются, регрессия e2e «no such table: scripts_fts») и миграция v1→v2.
 */
fun installFts5(db: SupportSQLiteDatabase) {
    db.execSQL(
        "CREATE VIRTUAL TABLE scripts_fts USING fts5(" +
            "title, body, content='scripts', content_rowid='id', " +
            "tokenize='unicode61 remove_diacritics 2', prefix='2 3')",
    )
    db.execSQL(
        "CREATE TRIGGER scripts_fts_ai AFTER INSERT ON scripts BEGIN " +
            "INSERT INTO scripts_fts(rowid, title, body) VALUES (new.id, new.title, new.body); END",
    )
    db.execSQL(
        "CREATE TRIGGER scripts_fts_ad AFTER DELETE ON scripts BEGIN " +
            "INSERT INTO scripts_fts(scripts_fts, rowid, title, body) " +
            "VALUES('delete', old.id, old.title, old.body); END",
    )
    db.execSQL(
        "CREATE TRIGGER scripts_fts_au AFTER UPDATE ON scripts BEGIN " +
            "INSERT INTO scripts_fts(scripts_fts, rowid, title, body) " +
            "VALUES('delete', old.id, old.title, old.body); " +
            "INSERT INTO scripts_fts(rowid, title, body) VALUES (new.id, new.title, new.body); END",
    )
    db.execSQL("INSERT INTO scripts_fts(scripts_fts) VALUES('rebuild')")
}

/** Чистая установка: Room создаёт таблицы из аннотаций, FTS5 донавешивается здесь. */
val Fts5OnCreate = object : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) = installFts5(db)
}

/**
 * v1→v2: Room-FTS4 (только body, триггеры Room) → FTS5 (см. installFts5).
 * Старые Room-триггеры снимаются по sqlite_master (имена генерируются Room), иначе
 * они продолжат писать в новую таблицу без title.
 */
val Fts5Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        val oldTriggers = db
            .query("SELECT name FROM sqlite_master WHERE type='trigger' AND tbl_name='scripts'")
            .use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
        oldTriggers.forEach { db.execSQL("DROP TRIGGER IF EXISTS $it") }
        db.execSQL("DROP TABLE IF EXISTS scripts_fts")
        installFts5(db)
    }
}
