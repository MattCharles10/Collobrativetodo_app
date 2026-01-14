package com.todoapp.plugins

import com.todoapp.data.repositories.TaskRepository
import com.todoapp.data.repositories.UserRepository
import com.todoapp.routes.*
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Application.configureRouting(
    userRepository: UserRepository,
    taskRepository: TaskRepository
) {
    routing {
        // Root endpoint
        get("/") {
            call.respond(mapOf(
                "success" to true,
                "message" to "Collaborative Todo API",
                "version" to "1.0.0",
                "status" to "running",
                "documentation" to mapOf(
                    "authentication" to listOf(
                        "POST /auth/register - Register new user",
                        "POST /auth/login - Login user",
                        "POST /auth/logout - Logout user",
                        "GET /auth/validate - Validate/refresh token",
                        "GET /auth/me - Get current user info"
                    ),
                    "tasks" to listOf(
                        "GET /tasks - Get user's tasks (with pagination)",
                        "GET /tasks/shared - Get shared tasks",
                        "GET /tasks/{id} - Get single task",
                        "POST /tasks - Create new task",
                        "PUT /tasks/{id} - Update task",
                        "DELETE /tasks/{id} - Delete task",
                        "POST /tasks/{id}/share - Share task with user",
                        "DELETE /tasks/{id}/share/{userId} - Remove share"
                    ),
                    "users" to listOf(
                        "GET /users/me - Get current user",
                        "GET /users/search - Search users",
                        "GET /users/{id} - Get user by ID"
                    ),
                    "websocket" to listOf(
                        "GET /ws - WebSocket connection (token required)",
                        "GET /ws/connections - Get connected users (debug)"
                    )
                )
            ))
        }

        // Health check endpoint
        get("/health") {
            call.respond(mapOf(
                "success" to true,
                "status" to "healthy",
                "timestamp" to System.currentTimeMillis()
            ))
        }

        // Include all routes
        authRoutes(userRepository)
        userRoutes(userRepository)
        taskRoutes(taskRepository)
        webSocketRoutes()
    }
}