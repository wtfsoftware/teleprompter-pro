package com.teleprompterpro.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v1→v2: Room-FTS4 (только body, триггеры Room) → FTS5 external-content title+body
 * с префиксным индексом и bm25-ранжированием. Комната не аннотирует FTS5, поэтому
 * таблица и триггеры — ручной SQL; 'rebuild' наполняет индекс существующими строками.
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
}
