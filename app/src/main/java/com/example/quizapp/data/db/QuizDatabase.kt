package com.example.quizapp.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        QuestionEntity::class,
        QuestionProgressEntity::class,
        FavoriteEntity::class,
        SessionPositionEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class QuizDatabase : RoomDatabase() {

    abstract fun quizDao(): QuizDao

    companion object {
        private const val DB_NAME = "quiz.db"

        @Volatile
        private var instance: QuizDatabase? = null

        /** v1 → v2：新增“续做位置”表，保留用户已有的答题记录与收藏 */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `session_positions` (" +
                        "`sessionKey` TEXT NOT NULL, " +
                        "`questionId` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`sessionKey`))",
                )
            }
        }

        fun getInstance(context: Context): QuizDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    QuizDatabase::class.java,
                    DB_NAME,
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
    }
}
