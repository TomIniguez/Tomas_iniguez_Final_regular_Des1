package ar.edu.dai.robotmonitor.data

import ar.edu.dai.robotmonitor.mock.OperatorSource
import ar.edu.dai.robotmonitor.remote.ApiClient

/** Consulta auxiliar del directorio ficticio. No autentica ni autoriza operaciones. */
class OperadorRepository(private val client: ApiClient) {
    suspend fun consultar(): FichaOperador {
        val publico = client.operatorSource() == OperatorSource.PUBLIC
        val api = if (publico) client.publicOperator else client.mockOperator
        val dto = api.consultarOperador()
        return FichaOperador(
            origen = if (publico) "HTTPS público" else "Mock local",
            nombre = dto.name,
            usuario = dto.username
        )
    }
}
