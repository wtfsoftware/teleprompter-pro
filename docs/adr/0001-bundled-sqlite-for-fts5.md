# ADR 0001: Bundled SQLite for FTS5 search

Date: 2026-12-02
Status: Accepted

## Context

v1.1 search was migrated from FTS4 to FTS5 (external-content index over title+body, bm25
ranking, prefix matching). Room opens the database with the operating system's SQLite
unless another `SupportSQLiteOpenHelper.Factory` is provided.

Device e2e found a real ROM without the FTS5 module compiled in (Lenovo tablet,
Android 11): every search failed with `no such module: fts5`. The system `libsqlite.so`
is vendor-owned; no app code can add a compile-time module to it. The observed failure
proves Room 2.8's default path reads the ROM library, so the app must supply its own.

## Decision

Open the database through the bundled SQLite of
`com.osmerion.sqlite.android:sqlite-android:0.4.0` (Apache-2.0, SQLite 3.49.2 built
with FTS5): set `OsmerionSQLiteOpenHelperFactory` in `di/AppModule` on top of the
existing `Fts5Migration`.

Rejected alternatives:

- keep the framework SQLite — search stays broken on such ROMs (observed on a real
  device, not theoretical);
- build SQLite via NDK ourselves — full control, but toolchain maintenance for four
  ABIs and owning every upstream CVE fix;
- degrade search to LIKE queries — loses bm25 ranking and prefix behavior that v1.1
  search is specified around (§2).

## Consequences

- APK grows ~8 MB (`libsqlite3x.so` for 4 ABIs; release APK 28.7 → 36.9 MB).
- Fresh-install schema: `onCreate` does not run migrations, so the FTS tables on a new
  database are created by the `Fts5OnCreate` callback (see `data/db/Migrations.kt`);
  without it a fresh install has no `scripts_fts` and search silently returns nothing.
- Upgrades keep running `Fts5Migration` (v1→v2).
- The on-disk format is plain SQLite: removing the factory later (or opening the same
  file with framework SQLite on a ROM that does have FTS5) still works; the FTS tables
  are rebuildable from triggers/content table.
- Every future schema change must stay inside the one migration path — the factory
  change proved schema creation already had two code paths (migration vs onCreate).
