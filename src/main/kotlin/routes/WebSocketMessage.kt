package com.todoapp.routes

import com.todoapp.security.JwtConfig
import io.ktor.server.application.*
import io.ktor.server.response.respond
import io.ktor.server.routing.*
import io.ktor.server.websocket.*
import io.ktor.websocket.*
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.*
import kotlin.collections.LinkedHashSet

data class WebSocketMessage(
    val type: String,
    val taskId: String? = null,
    val userId: String? = null,
    val data: Any? = null
)

data class ConnectionInfo(
    val userId: String,
    val session: DefaultWebSocketSession
)

object WebSocketManager {
    private val connections = Collections.synchronizedSet<ConnectionInfo>(LinkedHashSet())

    fun addConnection(connection: ConnectionInfo) {
        connections.add(connection)
    }

    fun removeConnection(userId: String, session: DefaultWebSocketSession) {
        connections.removeIf { it.userId == userId && it.session == session }
    }

    fun sendToUser(userId: String, message: WebSocketMessage) {
        val jsonMessage = Json.encodeToString(message)
        connections.forEach { connection ->
            if (connection.userId == userId) {
                try {
                    // FIXED: Remove the custom sendToUser function call
                    connection.session.outgoing.trySend(Frame.Text(jsonMessage))
                } catch (e: Exception) {
                    // Connection might be closed
                }
            }
        }
    }

    fun sendToAll(message: WebSocketMessage, excludeUserId: String? = null) {
        val jsonMessage = Json.encodeToString(message)
        connections.forEach { connection ->
            if (connection.userId != excludeUserId) {
                try {
                    connection.session.outgoing.trySend(Frame.Text(jsonMessage))
                } catch (e: Exception) {
                    // Connection might be closed
                }
            }
        }
    }

    fun getConnectedUsers(): List<String> {
        return connections.map { it.userId }.distinct()
    }
}


fun Route.webSocketRoutes() {
    webSocket("/ws") {
        try {
            // Authenticate via query parameter
            val token = call.request.queryParameters["token"]
            if (token == null) {
                close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "No token provided"))
                return@webSocket
            }

            val decodedJWT = JwtConfig.validateToken(token)
            val userId = decodedJWT?.getClaim("userId")?.asString()

            if (userId == null) {
                close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Invalid token"))
                return@webSocket
            }

            // Add connection
            val connection = ConnectionInfo(userId, this)
            WebSocketManager.addConnection(connection)

            // Send connection confirmation
            outgoing.send(Frame.Text(Json.encodeToString(WebSocketMessage(
                type = "connected",
                data = mapOf("userId" to userId, "message" to "WebSocket connected")
            ))))

            // Handle incoming messages
            for (frame in incoming) {
                if (frame is Frame.Text) {
                    val receivedText = frame.readText()

                    try {
                        val message = Json.decodeFromString<WebSocketMessage>(receivedText)

                        when (message.type) {
                            "ping" -> {
                                // Respond to ping
                                outgoing.send(Frame.Text(Json.encodeToString(WebSocketMessage(
                                    type = "pong",
                                    userId = userId
                                ))))
                            }

                            "task_updated" -> {
                                val taskId = message.taskId
                                if (taskId != null) {
                                    // Notify all users about task update
                                    WebSocketManager.sendToAll(
                                        WebSocketMessage(
                                            type = "task_updated",
                                            taskId = taskId,
                                            userId = userId,
                                            data = message.data
                                        ),
                                        excludeUserId = userId
                                    )
                                }
                            }

                            "task_shared" -> {
                                val taskId = message.taskId
                                val sharedWithUserId = message.data as? String

                                if (taskId != null && sharedWithUserId != null) {
                                    // Notify the user who received the shared task
                                    WebSocketManager.sendToUser(
                                        sharedWithUserId,
                                        WebSocketMessage(
                                            type = "task_shared",
                                            taskId = taskId,
                                            userId = userId,
                                            data = mapOf("sharedBy" to userId)
                                        )
                                    )
                                }
                            }

                            "task_deleted" -> {
                                val taskId = message.taskId
                                if (taskId != null) {
                                    WebSocketManager.sendToAll(
                                        WebSocketMessage(
                                            type = "task_deleted",
                                            taskId = taskId,
                                            userId = userId
                                        ),
                                        excludeUserId = userId
                                    )
                                }
                            }
                        }
                    } catch (e: Exception) {
                        outgoing.send(Frame.Text(Json.encodeToString(WebSocketMessage(
                            type = "error",
                            data = mapOf("message" to "Invalid message format")
                        ))))
                    }
                }
            }
        } catch (e: Exception) {
            println("WebSocket error: Connection closed")
        } finally {
            // Remove connection when closed
            val token = call.request.queryParameters["token"]
            val decodedJWT = token?.let { JwtConfig.validateToken(it) }
            val userId = decodedJWT?.getClaim("userId")?.asString()

            if (userId != null) {
                WebSocketManager.removeConnection(userId, this)
            }
        }
    }

    // Get connected users (for debugging)
    get("/ws/connections") {
        try {
            val connectedUsers = WebSocketManager.getConnectedUsers()
            call.respond(mapOf(
                "success" to true,
                "connectedUsers" to connectedUsers,
                "count" to connectedUsers.size
            ))
        } catch (e: Exception) {
            call.respond(io.ktor.http.HttpStatusCode.InternalServerError, mapOf("error" to "Internal server error"))
        }
    }
}