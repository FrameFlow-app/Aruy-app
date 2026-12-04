package ec.edu.puce.aruy.domain.repository

import ec.edu.puce.aruy.domain.model.ResumenAdmin
import ec.edu.puce.aruy.domain.model.UsuarioReciente

/** Contrato del monitoreo del administrador. */
interface AdminRepository {
    suspend fun resumen(): ResumenAdmin

    suspend fun ultimosRegistros(limite: Int = 20): List<UsuarioReciente>
}
