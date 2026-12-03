package com.suvojeet.suvmusic.core.data.di

import android.content.Context
import androidx.room.Room
import com.suvojeet.suvmusic.core.data.local.AppDatabase
import com.suvojeet.suvmusic.core.data.local.dao.LibraryDao
import com.suvojeet.suvmusic.core.data.local.dao.ListeningHistoryDao
import com.suvojeet.suvmusic.core.data.local.dao.DislikedItemDao
import com.suvojeet.suvmusic.core.data.local.dao.LyricsDao
import com.suvojeet.suvmusic.core.data.local.dao.SongGenreDao
import com.suvojeet.suvmusic.core.data.local.dao.PlayEventDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "suvmusic_database"
        )
        .addMigrations(
            AppDatabase.MIGRATION_11_12,
            AppDatabase.MIGRATION_12_13,
            AppDatabase.MIGRATION_13_14
        )
        // No fallbackToDestructiveMigration(): a schema mismatch must fail loudly
        // (IllegalStateException at open) rather than silently wiping the user's
        // entire library/history/playlists DB. Every schema bump REQUIRES an
        // explicit Migration registered above.
        .build()
    }

    @Provides
    fun provideLibraryDao(database: AppDatabase): LibraryDao {
        return database.libraryDao()
    }
    
    @Provides
    fun provideListeningHistoryDao(database: AppDatabase): ListeningHistoryDao {
        return database.listeningHistoryDao()
    }

    @Provides
    fun provideDislikedItemDao(database: AppDatabase): DislikedItemDao {
        return database.dislikedItemDao()
    }

    @Provides
    fun provideSongGenreDao(database: AppDatabase): SongGenreDao {
        return database.songGenreDao()
    }

    @Provides
    fun provideLyricsDao(database: AppDatabase): LyricsDao {
        return database.lyricsDao()
    }

    @Provides
    fun providePlayEventDao(database: AppDatabase): PlayEventDao {
        return database.playEventDao()
    }
}
