package ec.edu.puce.aruy.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Versión 2 a 3: nace el catálogo en Room (`servicios_cache`) y las tablas de actividad por cuenta
 * (favoritos, bloqueados, vistos) pasan a tener un `id` propio con índice único por (usuario, elemento).
 * Las tablas se reconstruyen copiando sus filas, así nadie pierde sus favoritos, bloqueados ni vistos.
 * Contactos y reportes no cambiaron. El SQL de cada CREATE TABLE es el `createSql` de schemas/.../3.json.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `servicios_cache` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`servicioId` TEXT NOT NULL, `prestadorPerfilId` TEXT NOT NULL, `titulo` TEXT NOT NULL, " +
                "`descripcion` TEXT NOT NULL, `categoria` TEXT NOT NULL, `precioReferencial` REAL, " +
                "`disponible` INTEGER NOT NULL, `tienePrestador` INTEGER NOT NULL, `prestadorUsuarioId` TEXT, " +
                "`prestadorNombre` TEXT, `prestadorTelefono` TEXT, `prestadorFoto` TEXT, " +
                "`prestadorVerificado` INTEGER NOT NULL, `prestadorOficio` TEXT, `prestadorDescripcion` TEXT, " +
                "`prestadorZona` TEXT, `prestadorAnios` INTEGER, `prestadorDisponible` INTEGER NOT NULL, " +
                "`prestadorPromedio` REAL, `prestadorTotalCalificaciones` INTEGER NOT NULL)"
        )

        reconstruir(
            db,
            tabla = "favoritos",
            columnas = "`usuarioId` TEXT NOT NULL, `servicioId` TEXT NOT NULL, `fechaGuardado` INTEGER NOT NULL",
            copiar = "`usuarioId`, `servicioId`, `fechaGuardado`",
            indice = "`usuarioId`, `servicioId`"
        )
        reconstruir(
            db,
            tabla = "bloqueados",
            columnas = "`usuarioId` TEXT NOT NULL, `prestadorId` TEXT NOT NULL, `nombre` TEXT NOT NULL, `fecha` INTEGER NOT NULL",
            copiar = "`usuarioId`, `prestadorId`, `nombre`, `fecha`",
            indice = "`usuarioId`, `prestadorId`"
        )
        reconstruir(
            db,
            tabla = "vistos",
            columnas = "`usuarioId` TEXT NOT NULL, `servicioId` TEXT NOT NULL, `fecha` INTEGER NOT NULL",
            copiar = "`usuarioId`, `servicioId`, `fecha`",
            indice = "`usuarioId`, `servicioId`"
        )
    }

    /** Crea la tabla nueva (con `id` autoincremental), copia las filas, borra la vieja, renombra y crea el índice. */
    private fun reconstruir(db: SupportSQLiteDatabase, tabla: String, columnas: String, copiar: String, indice: String) {
        val nueva = "${tabla}_nueva"
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `$nueva` ($columnas, `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL)"
        )
        db.execSQL("INSERT INTO `$nueva` ($copiar) SELECT $copiar FROM `$tabla`")
        db.execSQL("DROP TABLE `$tabla`")
        db.execSQL("ALTER TABLE `$nueva` RENAME TO `$tabla`")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_${tabla}_${indice.replace("`", "").replace(", ", "_")}` ON `$tabla` ($indice)")
    }
}

/**
 * Versión 3 a 4: el catálogo guarda el texto de "Otros" (`categoriaOtro`) y todos los oficios del
 * prestador (`prestadorOficios`). Son columnas nuevas que aceptan NULL: las filas existentes se conservan.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `servicios_cache` ADD COLUMN `categoriaOtro` TEXT")
        db.execSQL("ALTER TABLE `servicios_cache` ADD COLUMN `prestadorOficios` TEXT")
    }
}
