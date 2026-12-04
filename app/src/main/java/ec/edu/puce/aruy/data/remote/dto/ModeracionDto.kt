package ec.edu.puce.aruy.data.remote.dto

import com.google.gson.annotations.SerializedName

/** Cuerpo de `POST /moderacion/eventos`: solo desde dónde se bloqueó la foto. */
data class EventoModeracionDto(@SerializedName("origen") val origen: String)
