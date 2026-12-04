package ec.edu.puce.aruy.data.local

import android.content.Context
import androidx.room.Room

object DatabaseProvider {
    @Volatile
    private var INSTANCE: AruyDatabase? = null

    fun getDatabase(context: Context): AruyDatabase {
        return INSTANCE ?: synchronized(this) {
            val instance = Room.databaseBuilder(
                context.applicationContext,
                AruyDatabase::class.java,
                "aruy_local_db"
            )
                // 2 a 3 y 3 a 4 se migran de verdad (favoritos, bloqueados y vistos se conservan). Solo la versión 1,
                // que tenía favoritos de prueba sin cuenta, se descarta. De aquí en adelante, cada cambio
                // de esquema lleva su migración y su prueba.
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
                .fallbackToDestructiveMigrationFrom(1)
                .build()

            INSTANCE = instance
            instance
        }
    }
}
