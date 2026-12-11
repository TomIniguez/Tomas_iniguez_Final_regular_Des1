package ar.edu.dai.robotmonitor.data

import android.content.Context
import ar.edu.dai.robotmonitor.local.RobotDatabase
import ar.edu.dai.robotmonitor.mock.MockSettings
import ar.edu.dai.robotmonitor.remote.ApiClient

/** Contenedor de dependencias: una sola instancia por proceso. */
class Servicios private constructor(context: Context) {
    private val client = ApiClient(MockSettings(context))
    val robots = RobotRepository(client.api, RobotDatabase.get(context).robotDao())
    val operador = OperadorRepository(client)

    companion object {
        @Volatile private var instancia: Servicios? = null
        fun de(context: Context): Servicios = instancia ?: synchronized(this) {
            instancia ?: Servicios(context.applicationContext).also { instancia = it }
        }
    }
}
