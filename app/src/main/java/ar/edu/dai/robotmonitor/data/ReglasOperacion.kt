package ar.edu.dai.robotmonitor.data

/** Reglas de negocio puras: sin Android, sin corrutinas, fáciles de probar. */
object ReglasOperacion {
    const val BATERIA_MINIMA = 20
    const val ANTIGUEDAD_MAXIMA_MS = 30_000L

    fun esCritico(robot: Robot): Boolean =
        robot.status == "ERROR" || robot.battery < BATERIA_MINIMA

    fun antiguedadMs(robot: Robot, ahora: Long): Long =
        (ahora - robot.updatedAt).coerceAtLeast(0)

    /** Un motivo por cada condición que falla. Lista vacía = se puede solicitar. */
    fun motivosBloqueo(robot: Robot, solicitudEnCurso: Boolean, ahora: Long): List<String> {
        val motivos = mutableListOf<String>()
        if (solicitudEnCurso) motivos += "Ya hay una solicitud en curso para este robot"
        if (robot.status != "IDLE") motivos += "Estado ${robot.status}: se requiere IDLE"
        if (robot.battery < BATERIA_MINIMA) motivos += "Batería ${robot.battery}%: se requiere al menos $BATERIA_MINIMA%"
        val antiguedad = antiguedadMs(robot, ahora)
        if (antiguedad > ANTIGUEDAD_MAXIMA_MS) {
            motivos += "Telemetría de ${antiguedad / 1000}s: se requiere no más de ${ANTIGUEDAD_MAXIMA_MS / 1000}s"
        }
        return motivos
    }
}
