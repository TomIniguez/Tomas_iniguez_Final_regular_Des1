package ar.edu.dai.robotmonitor.data

/** Robot de dominio: independiente de Retrofit (DTO) y de Room (entidad). */
data class Robot(
    val id: String,
    val name: String,
    val sector: String,
    val battery: Int,
    val status: String,
    val updatedAt: Long
)

/**
 * Contenido de Room. [sincronizada] indica que existe una flota completa válida guardada
 * (permite distinguir "flota vacía confirmada" de "nunca hubo una consulta exitosa").
 */
data class FlotaLocal(
    val robots: List<Robot>,
    val sincronizada: Boolean,
    val ultimaSincronizacion: Long?
)

sealed interface ResultadoSolicitud {
    data object EnCurso : ResultadoSolicitud
    data class Aceptada(val detalle: String) : ResultadoSolicitud
    data class Rechazada(val detalle: String) : ResultadoSolicitud
    data class Desconocida(val motivo: String) : ResultadoSolicitud
}

data class FichaOperador(val origen: String, val nombre: String, val usuario: String)
