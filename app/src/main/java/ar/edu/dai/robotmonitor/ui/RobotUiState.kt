package ar.edu.dai.robotmonitor.ui

import ar.edu.dai.robotmonitor.data.FichaOperador

enum class Filtro { TODOS, CRITICOS }

/** Resultado de la última sincronización con la red (independiente de lo guardado en Room). */
sealed interface EstadoSincronizacion {
    data object Inactiva : EstadoSincronizacion
    data object Cargando : EstadoSincronizacion
    data object Ok : EstadoSincronizacion
    data class Error(val mensaje: String) : EstadoSincronizacion
}

sealed interface EstadoOperador {
    data object Inactivo : EstadoOperador
    data object Cargando : EstadoOperador
    data class Ok(val ficha: FichaOperador) : EstadoOperador
    data class Error(val mensaje: String) : EstadoOperador
}

/** Qué mostrar en la zona de la flota. */
sealed interface PantallaFlota {
    /** Room todavía no respondió, o nunca hubo una consulta exitosa y hay una en curso. */
    data object CargaInicial : PantallaFlota

    /** Nunca hubo una consulta exitosa y la última falló. */
    data class ErrorSinDatos(val mensaje: String) : PantallaFlota

    /** El servidor confirmó una flota vacía. */
    data class FlotaVacia(val avisoError: String?) : PantallaFlota

    /** [robots] ya filtrados; [totalGuardados] es la flota completa almacenada. */
    data class ConRobots(
        val robots: List<RobotItem>,
        val totalGuardados: Int,
        val avisoError: String?
    ) : PantallaFlota
}

data class RobotItem(
    val id: String,
    val nombre: String,
    val sector: String,
    val bateria: Int,
    val estado: String,
    val antiguedadSeg: Long,
    val critico: Boolean,
    val motivosBloqueo: List<String>,
    val puedeSolicitar: Boolean,
    val resultado: ResultadoTexto?
)

/** Resultado de solicitud listo para mostrar; [tipo] permite elegir color sin lógica en la UI. */
data class ResultadoTexto(val tipo: TipoResultado, val texto: String)

enum class TipoResultado { EN_CURSO, ACEPTADA, RECHAZADA, DESCONOCIDA }

data class RobotUiState(
    val pantalla: PantallaFlota = PantallaFlota.CargaInicial,
    val actualizando: Boolean = false,
    val filtro: Filtro = Filtro.TODOS,
    val busqueda: String = "",
    val operador: EstadoOperador = EstadoOperador.Inactivo
)
