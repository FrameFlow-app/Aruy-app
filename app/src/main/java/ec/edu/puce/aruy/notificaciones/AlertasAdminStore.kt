package ec.edu.puce.aruy.notificaciones

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.almacenAlertasAdmin: DataStore<Preferences> by preferencesDataStore(name = "alertas_admin")

/** Último nivel de alerta (aviso = 1, crítico = 2) del que ya se avisó por cada recurso, para no repetir la notificación. */
class AlertasAdminStore(private val contexto: Context) {

    private val prefijo = "nivel_"

    suspend fun leer(): Map<String, Int> =
        contexto.almacenAlertasAdmin.data.first().asMap()
            .mapNotNull { (clave, valor) ->
                val nombre = clave.name
                if (nombre.startsWith(prefijo) && valor is Int) nombre.removePrefix(prefijo) to valor else null
            }
            .toMap()

    /** Reemplaza lo guardado: los recursos que ya no tienen alerta quedan olvidados. */
    suspend fun guardar(niveles: Map<String, Int>) {
        contexto.almacenAlertasAdmin.edit { p ->
            p.clear()
            niveles.forEach { (recurso, nivel) -> p[intPreferencesKey(prefijo + recurso)] = nivel }
        }
    }

    suspend fun borrar() {
        contexto.almacenAlertasAdmin.edit { it.clear() }
    }
}
