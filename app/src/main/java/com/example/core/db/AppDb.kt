package com.example.core.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Playlist::class, PlaylistItem::class, HiddenVideo::class, Recent::class, Label::class, SavedStream::class, VideoEntity::class, PlayedVideo::class, FavoriteVideo::class, SavedLink::class],
    version = 4,
    exportSchema = false
)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): LibraryDao

    companion object {
        /** Adds the video index. Playlists, history and everything else are kept as they are. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `video` (`mediaId` INTEGER NOT NULL, `uri` TEXT NOT NULL, `path` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `sizeBytes` INTEGER NOT NULL, `mime` TEXT NOT NULL, " +
                        "`addedMs` INTEGER NOT NULL, `modifiedSec` INTEGER NOT NULL, PRIMARY KEY(`mediaId`))"
                )
            }
        }

        /** Adds "played" (for the new-video dot) and "favorite". Nothing existing is touched. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `played` (`uri` TEXT NOT NULL, `at` INTEGER NOT NULL, PRIMARY KEY(`uri`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `favorite` (`uri` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`uri`))")
            }
        }

        /** Adds "saved_link" (channels and playlists saved in the Network section). Nothing existing is touched. */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `saved_link` (`url` TEXT NOT NULL, `name` TEXT NOT NULL, `logo` TEXT NOT NULL, " +
                        "`isList` INTEGER NOT NULL, `count` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`url`))"
                )
            }
        }

        fun create(context: Context): AppDb =
            Room.databaseBuilder(context.applicationContext, AppDb::class.java, "sk_player.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .addCallback(object : RoomDatabase.Callback() {
                    // The old built-in "TV" playlist is gone. Remove it (and its items) from phones that already have it.
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        db.execSQL("DELETE FROM playlist_item WHERE playlistId IN (SELECT id FROM playlist WHERE kind = 1)")
                        db.execSQL("DELETE FROM playlist WHERE kind = 1")
                    }
                })
                .build()
    }
}
