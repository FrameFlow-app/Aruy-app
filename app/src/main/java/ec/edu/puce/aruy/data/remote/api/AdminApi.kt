package ec.edu.puce.aruy.data.remote.api

import ec.edu.puce.aruy.data.remote.dto.ResumenAdminDto
import ec.edu.puce.aruy.data.remote.dto.UsuarioAdminDto
import retrofit2.http.GET
import retrofit2.http.Query

/** Monitoreo del administrador. Con otro rol el servidor responde 403. */
interface AdminApi {

    @GET("admin/resumen")
    suspend fun resumen(): ResumenAdminDto

    /** Los últimos registros, del más nuevo al más antiguo. */
    @GET("admin/usuarios")
    suspend fun usuarios(@Query("limite") limite: Int = 20): List<UsuarioAdminDto>
}
