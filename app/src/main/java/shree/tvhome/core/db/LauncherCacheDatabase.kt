// Important instructions:
// - Bind Room exclusively to applicationContext so Activity lifecycle transitions never leak memory.

package shree.tvhome.core.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [BackgroundConfigEntity::class, UserPresetEntity::class],
    version = 1,
    exportSchema = false
)
abstract class LauncherCacheDatabase : RoomDatabase() {

    abstract fun launcherCacheDao(): LauncherCacheDao

    companion object {
        private const val DB_NAME = "tvhome_cache.db"

        @Volatile
        private var instance: LauncherCacheDatabase? = null

        fun getInstance(context: Context): LauncherCacheDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    LauncherCacheDatabase::class.java,
                    DB_NAME
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
        }
    }
}
