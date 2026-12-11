package ar.edu.dai.robotmonitor.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import ar.edu.dai.robotmonitor.data.FlotaLocal
import ar.edu.dai.robotmonitor.data.ReglasOperacion
import ar.edu.dai.robotmonitor.data.ResultadoSolicitud
import ar.edu.dai.robotmonitor.data.Robot
import ar.edu.dai.robotmonitor.data.Servicios
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RobotViewModel(
    app: Application,
    private val guardado: SavedStateHandle
) : AndroidViewModel(app) {

    private val servicios = Servicios.de(app)
    private val repo = servicios.robots
    private val operadorRepo = servicios.operador

    // Filtro y búsqueda en SavedStateHandle: sobreviven rotación y muerte del proceso.
    private val filtro: StateFlow<Filtro> = guardado.getStateFlow(CLAVE_FILTRO, Filtro.TODOS)
    private val busqueda: StateFlow<String> = guardado.getStateFlow(CLAVE_BUSQUEDA, "")

    /** null = Room todavía no emitió. */
    private val flotaLocal: StateFlow<FlotaLocal?> =
        repo.flota.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val sincronizacion = MutableStateFlow<EstadoSincronizacion>(EstadoSincronizacion.Inactiva)
    private var jobSincronizacion: Job? = null

    /** Resultado de la última solicitud por id de robot. Vive mientras viva el ViewModel. */
    private val solicitudes = MutableStateFlow<Map<String, ResultadoSolicitud>>(emptyMap())

    private val _operador = MutableStateFlow<EstadoOperador>(EstadoOperador.Inactivo)

    /** Recalcula la antigüedad de la telemetría aunque no llegue información nueva. */
    private val ticker = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1_000)
        }
    }

    private data class Entradas(
        val flota: FlotaLocal?,
        val sincronizacion: EstadoSincronizacion,
        val filtro: Filtro,
        val busqueda: String,
        val solicitudes: Map<String, ResultadoSolicitud>
    )

    private val entradas = combine(flotaLocal, sincronizacion, filtro, busqueda, solicitudes) { f, s, fi, b, so ->
        Entradas(f, s, fi, b, so)
    }

    val uiState: StateFlow<RobotUiState> =
        combine(entradas, _operador, ticker) { e, operador, ahora -> construirEstado(e, operador, ahora) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RobotUiState())

    init {
        // Carga inicial única: vive en el ViewModel, por lo que rotar no vuelve a consultar.
        actualizar()
    }

    fun actualizar() {
        if (jobSincronizacion?.isActive == true) return
        sincronizacion.value = EstadoSincronizacion.Cargando
        jobSincronizacion = viewModelScope.launch {
            sincronizacion.value = try {
                repo.sincronizar()
                EstadoSincronizacion.Ok
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                EstadoSincronizacion.Error(describirError(e))
            }
        }
    }

    fun cambiarFiltro(nuevo: Filtro) {
        guardado[CLAVE_FILTRO] = nuevo
    }

    fun cambiarBusqueda(texto: String) {
        guardado[CLAVE_BUSQUEDA] = texto
    }

    fun solicitar(id: String) {
        // Validación de negocio también aquí, no solo en el botón.
        val robot = flotaLocal.value?.robots?.firstOrNull { it.id == id } ?: return
        var permitido = false
        // Comprobar y marcar EnCurso en una sola operación atómica: un doble toque no duplica.
        solicitudes.update { actuales ->
            val enCurso = actuales[id] is ResultadoSolicitud.EnCurso
            val motivos = ReglasOperacion.motivosBloqueo(robot, enCurso, System.currentTimeMillis())
            if (motivos.isEmpty()) {
                permitido = true
                actuales + (id to ResultadoSolicitud.EnCurso)
            } else {
                permitido = false
                actuales
            }
        }
        if (!permitido) return
        viewModelScope.launch {
            // El repositorio hace un único intento y nunca reenvía.
            val resultado = repo.solicitarOperacion(id)
            solicitudes.update { it + (id to resultado) }
        }
    }

    fun consultarOperador() {
        if (_operador.value is EstadoOperador.Cargando) return
        _operador.value = EstadoOperador.Cargando
        viewModelScope.launch {
            _operador.value = try {
                EstadoOperador.Ok(operadorRepo.consultar())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                EstadoOperador.Error("No se pudo consultar el operador: ${describirError(e)}")
            }
        }
    }

    private fun construirEstado(e: Entradas, operador: EstadoOperador, ahora: Long): RobotUiState {
        val flota = e.flota
        val sinc = e.sincronizacion
        val pantalla = when {
            flota == null -> PantallaFlota.CargaInicial
            !flota.sincronizada -> when (sinc) {
                is EstadoSincronizacion.Error -> PantallaFlota.ErrorSinDatos(sinc.mensaje)
                else -> PantallaFlota.CargaInicial
            }
            else -> {
                val aviso = if (sinc is EstadoSincronizacion.Error) {
                    "No se pudo actualizar (${sinc.mensaje}): se muestran los últimos datos guardados " +
                        "(${formatoHora(flota.ultimaSincronizacion)})"
                } else null
                if (flota.robots.isEmpty()) {
                    PantallaFlota.FlotaVacia(aviso)
                } else {
                    val visibles = flota.robots
                        .filter { coincideBusqueda(it, e.busqueda) }
                        .filter { e.filtro == Filtro.TODOS || ReglasOperacion.esCritico(it) }
                        .map { aItem(it, e.solicitudes[it.id], ahora) }
                    PantallaFlota.ConRobots(visibles, flota.robots.size, aviso)
                }
            }
        }
        return RobotUiState(
            pantalla = pantalla,
            actualizando = sinc is EstadoSincronizacion.Cargando,
            filtro = e.filtro,
            busqueda = e.busqueda,
            operador = operador
        )
    }

    private fun aItem(robot: Robot, resultado: ResultadoSolicitud?, ahora: Long): RobotItem {
        val motivos = ReglasOperacion.motivosBloqueo(
            robot, resultado is ResultadoSolicitud.EnCurso, ahora
        )
        return RobotItem(
            id = robot.id,
            nombre = robot.name,
            sector = robot.sector,
            bateria = robot.battery,
            estado = robot.status,
            antiguedadSeg = ReglasOperacion.antiguedadMs(robot, ahora) / 1000,
            critico = ReglasOperacion.esCritico(robot),
            motivosBloqueo = motivos,
            puedeSolicitar = motivos.isEmpty(),
            resultado = resultado?.let(::aTexto)
        )
    }

    private fun aTexto(r: ResultadoSolicitud): ResultadoTexto = when (r) {
        ResultadoSolicitud.EnCurso ->
            ResultadoTexto(TipoResultado.EN_CURSO, "Solicitud en curso…")
        is ResultadoSolicitud.Aceptada ->
            ResultadoTexto(TipoResultado.ACEPTADA, "Aceptada por el gateway (no confirma ejecución física)")
        is ResultadoSolicitud.Rechazada ->
            ResultadoTexto(TipoResultado.RECHAZADA, "Rechazada: ${r.detalle}")
        is ResultadoSolicitud.Desconocida ->
            ResultadoTexto(
                TipoResultado.DESCONOCIDA,
                "Resultado desconocido: ${r.motivo}. No se reenvía automáticamente; " +
                    "verificar el estado antes de volver a solicitar"
            )
    }

    private fun coincideBusqueda(robot: Robot, texto: String): Boolean {
        val t = texto.trim()
        return t.isEmpty() || robot.name.contains(t, ignoreCase = true) || robot.id.contains(t, ignoreCase = true)
    }

    private fun describirError(e: Exception): String = when (e) {
        is HttpException -> "error HTTP ${e.code()}"
        is SocketTimeoutException -> "tiempo de espera agotado"
        is IOException -> e.message ?: "falla de comunicación"
        else -> e.message ?: e.javaClass.simpleName
    }

    private fun formatoHora(momento: Long?): String =
        momento?.let { SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(it)) } ?: "--:--:--"

    private companion object {
        const val CLAVE_FILTRO = "filtro"
        const val CLAVE_BUSQUEDA = "busqueda"
    }
}
