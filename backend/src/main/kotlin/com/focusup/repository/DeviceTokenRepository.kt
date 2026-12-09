package com.focusup.repository

import com.focusup.database.DatabaseFactory
import java.util.concurrent.ConcurrentHashMap

/**
 * Repositorio para la gestión de tokens FCM de dispositivos de usuarios.
 * Soporta persistencia MySQL y almacenamiento en memoria para modo fallback/testing.
 */
object DeviceTokenRepository {

    // Almacenamiento en memoria para modo sin MySQL (Key: Pair(usuarioId, plataforma), Value: token)
    private val memoryTokens = ConcurrentHashMap<Pair<Int, String>, String>()

    fun guardarOActualizarToken(usuarioId: Int, token: String, plataforma: String): Boolean {
        val platUpper = plataforma.uppercase()
        val ds = DatabaseFactory.dataSource
        if (ds == null) {
            memoryTokens[Pair(usuarioId, platUpper)] = token
            return true
        }

        return ds.connection.use { c ->
            c.prepareStatement(
                """
                INSERT INTO dispositivo_tokens (usuario_id, token, plataforma, fecha_actualizacion)
                VALUES (?, ?, ?, NOW())
                ON DUPLICATE KEY UPDATE token = VALUES(token), fecha_actualizacion = NOW()
                """.trimIndent()
            ).use { ps ->
                ps.setInt(1, usuarioId)
                ps.setString(2, token)
                ps.setString(3, platUpper)
                ps.executeUpdate() > 0
            }
        }
    }

    fun obtenerTokensDeUsuario(usuarioId: Int): List<String> {
        val ds = DatabaseFactory.dataSource
        if (ds == null) {
            return memoryTokens.entries
                .filter { it.key.first == usuarioId }
                .map { it.value }
                .distinct()
        }

        return ds.connection.use { c ->
            c.prepareStatement("SELECT token FROM dispositivo_tokens WHERE usuario_id = ?").use { ps ->
                ps.setInt(1, usuarioId)
                ps.executeQuery().use { rs ->
                    buildList {
                        while (rs.next()) {
                            add(rs.getString("token"))
                        }
                    }
                }
            }
        }
    }

    fun eliminarToken(token: String): Boolean {
        val ds = DatabaseFactory.dataSource
        if (ds == null) {
            val keysToRemove = memoryTokens.filterValues { it == token }.keys
            keysToRemove.forEach { memoryTokens.remove(it) }
            return keysToRemove.isNotEmpty()
        }

        return ds.connection.use { c ->
            c.prepareStatement("DELETE FROM dispositivo_tokens WHERE token = ?").use { ps ->
                ps.setString(1, token)
                ps.executeUpdate() > 0
            }
        }
    }

    fun eliminarTokensDeUsuario(usuarioId: Int): Boolean {
        val ds = DatabaseFactory.dataSource
        if (ds == null) {
            val keysToRemove = memoryTokens.keys.filter { it.first == usuarioId }
            keysToRemove.forEach { memoryTokens.remove(it) }
            return keysToRemove.isNotEmpty()
        }

        return ds.connection.use { c ->
            c.prepareStatement("DELETE FROM dispositivo_tokens WHERE usuario_id = ?").use { ps ->
                ps.setInt(1, usuarioId)
                ps.executeUpdate() > 0
            }
        }
    }

    fun limpiarMemoria() {
        memoryTokens.clear()
    }
}
