package ar.edu.dai.robotmonitor.data

import ar.edu.dai.robotmonitor.local.RobotDao
import ar.edu.dai.robotmonitor.local.RobotEntity
import ar.edu.dai.robotmonitor.remote.RobotApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException

/** Única puerta a la flota: Room es la fuente observable, la red solo la reemplaza. */
class RobotRepository(
    private val api: RobotApi,
    private val dao: RobotDao,
    private val reloj: () -> Long = { System.currentTimeMillis() }
) {
    val flota: Flow<FlotaLocal> =
        combine(dao.observarTodos(), dao.observarSincronizacion()) { entidades, marca ->
            FlotaLocal(
                robots = entidades.map { it.toRobot() },
                sincronizada = marca != null,
                ultimaSincronizacion = marca?.momento
            )
        }

    /**
     * Consulta la flota completa y la reemplaza atómicamente. Una lista vacía válida es una
     * flota vacía. Si la consulta falla, la excepción se propaga y Room queda intacto.
     */
    suspend fun sincronizar() {
        val robots = api.obtenerRobots()
        dao.reemplazarFlota(robots.map { it.toEntity() }, reloj())
    }

    /** Un único intento: nunca se reintenta una solicitud operativa. */
    suspend fun solicitarOperacion(id: String): ResultadoSolicitud = try {
        val respuesta = api.solicitarOperacion(id)
        if (respuesta.accepted) ResultadoSolicitud.Aceptada(respuesta.detail)
        else ResultadoSolicitud.Rechazada(respuesta.detail)
    } catch (e: CancellationException) {
        throw e
    } catch (e: SocketTimeoutException) {
        ResultadoSolicitud.Desconocida("tiempo de espera agotado (${e.message})")
    } catch (e: HttpException) {
        ResultadoSolicitud.Desconocida("error HTTP ${e.code()}")
    } catch (e: IOException) {
        ResultadoSolicitud.Desconocida("falla de comunicación (${e.message})")
    } catch (e: Exception) {
        ResultadoSolicitud.Desconocida("error inesperado (${e.message})")
    }
}

private fun RobotEntity.toRobot() = Robot(id, name, sector, battery, status, updatedAt)

private fun ar.edu.dai.robotmonitor.remote.RobotDto.toEntity() =
    RobotEntity(id, name, sector, battery, status, updatedAt)
