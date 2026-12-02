package com.teleprompterpro.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import com.teleprompterpro.data.db.AppDatabase
import com.teleprompterpro.data.db.FolderDao
import com.teleprompterpro.data.db.Fts5Migration
import com.teleprompterpro.data.db.Fts5OnCreate
import com.teleprompterpro.data.db.ScriptDao
import com.teleprompterpro.data.repository.FolderRepositoryImpl
import com.teleprompterpro.data.repository.ScriptRepositoryImpl
import com.teleprompterpro.domain.repository.FolderRepository
import com.teleprompterpro.domain.repository.ScriptRepository
import com.osmerion.android.database.sqlite.OsmerionSQLiteOpenHelperFactory
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "teleprompter.db")
            // Системный SQLite вендоров (проверено: Lenovo Android 11) без FTS5 — открываем
            // БД бандлом SQLite 3.50 (osmerion/sqlite-android), FTS5 есть на всех устройствах.
            .openHelperFactory(OsmerionSQLiteOpenHelperFactory())
            .addMigrations(Fts5Migration)
            .addCallback(Fts5OnCreate)
            .build()

    @Provides
    fun provideScriptDao(db: AppDatabase): ScriptDao = db.scriptDao()

    @Provides
    fun provideFolderDao(db: AppDatabase): FolderDao = db.folderDao()

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { File(context.filesDir, "settings.preferences_pb") }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindScriptRepository(impl: ScriptRepositoryImpl): ScriptRepository

    @Binds
    @Singleton
    abstract fun bindFolderRepository(impl: FolderRepositoryImpl): FolderRepository
}
