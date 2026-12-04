package ec.edu.puce.aruy.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigracionTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AruyDatabase::class.java
    )

    @Test
    fun migracion2a3_conservaFavoritosBloqueadosYVistos() {
        helper.createDatabase("migracion_test", 2).apply {
            execSQL("INSERT INTO favoritos (usuarioId, servicioId, fechaGuardado) VALUES ('u1', 's1', 100), ('u1', 's2', 200)")
            execSQL("INSERT INTO bloqueados (usuarioId, prestadorId, nombre, fecha) VALUES ('u1', 'p1', 'Ana', 300)")
            execSQL("INSERT INTO vistos (usuarioId, servicioId, fecha) VALUES ('u2', 's9', 400)")
            close()
        }

        val db = helper.runMigrationsAndValidate("migracion_test", 3, true, MIGRATION_2_3)

        db.query("SELECT servicioId, fechaGuardado FROM favoritos ORDER BY fechaGuardado").use {
            assertEquals(2, it.count)
            it.moveToFirst()
            assertEquals("s1", it.getString(0))
            assertEquals(100L, it.getLong(1))
        }
        db.query("SELECT nombre FROM bloqueados WHERE prestadorId = 'p1'").use {
            assertEquals(1, it.count)
            it.moveToFirst()
            assertEquals("Ana", it.getString(0))
        }
        db.query("SELECT fecha FROM vistos WHERE usuarioId = 'u2'").use {
            assertEquals(1, it.count)
            it.moveToFirst()
            assertEquals(400L, it.getLong(0))
        }
        db.query("SELECT COUNT(*) FROM servicios_cache").use {
            it.moveToFirst()
            assertEquals(0, it.getInt(0))
        }
    }
}
