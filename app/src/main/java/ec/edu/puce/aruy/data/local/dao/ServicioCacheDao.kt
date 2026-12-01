package ec.edu.puce.aruy.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import ec.edu.puce.aruy.data.local.entity.ServicioCacheEntity
import kotlinx.coroutines.flow.Flow

/** Acceso a la copia local del catálogo. Es una clase abstracta para poder usar @Transaction con cuerpo. */
@Dao
abstract class ServicioCacheDao {

    /** Flujo reactivo: la pantalla se actualiza sola cuando cambia la tabla. */
    @Query("SELECT * FROM servicios_cache ORDER BY id")
    abstract fun observarTodos(): Flow<List<ServicioCacheEntity>>

    @Query("SELECT * FROM servicios_cache ORDER BY id")
    abstract suspend fun leerTodos(): List<ServicioCacheEntity>

    @Insert
    abstract suspend fun insertarTodos(servicios: List<ServicioCacheEntity>)

    @Query("DELETE FROM servicios_cache")
    abstract suspend fun borrarTodo()

    /** Borra y guarda en una sola transacción: nunca se ve un catálogo a medias. */
    @Transaction
    open suspend fun reemplazarTodo(servicios: List<ServicioCacheEntity>) {
        borrarTodo()
        insertarTodos(servicios)
    }
}
