package com.todoapp

import com.todoapp.data.DatabaseFactory
import com.todoapp.data.repositories.UserRepository
import com.todoapp.data.repositories.TaskRepository
import com.todoapp.routes.authRoutes
import com.todoapp.routes.userRoutes
import com.todoapp.routes.taskRoutes
import com.todoapp.routes.webSocketRoutes
import com.todoapp.security.JwtConfig
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.plugins.contentnegotiation.*
import kotlinx.serialization.json.Json
import io.ktor.http.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.websocket.*
import kotlinx.coroutines.runBlocking
import java.text.SimpleDateFormat
import java.util.*

fun main() {
    println("🚀 Starting Collaborative Todo Backend...")

    try {
        embeddedServer(Netty, port = 8080, host = "0.0.0.0", module = Application::module)
            .start(wait = true)
    } catch (e: Exception) {
        println("❌ Server failed to start: ${e.message}")
        e.printStackTrace()
    }
}

fun Application.module() {
    // Install StatusPages for error handling
    install(StatusPages) {
        exception<Throwable> { call, cause ->
            call.respond(HttpStatusCode.InternalServerError, cause.message ?: "Unknown error")
            println("❌ Unhandled exception: ${cause.message}")
        }
    }

    // Install Authentication with JWT using your JwtConfig.configure()
    JwtConfig.configure(this)

    // Install ContentNegotiation for JSON
    install(ContentNegotiation) {
        json(Json {
            prettyPrint = true
            isLenient = true
        })
    }

    // Install WebSockets plugin
    install(WebSockets) {
        pingPeriod = java.time.Duration.ofSeconds(15)
        timeout = java.time.Duration.ofSeconds(15)
        maxFrameSize = Long.MAX_VALUE
        masking = false
    }

    val dateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")

    // Initialize Database FIRST
    try {
        println("🔄 Initializing database...")
        runBlocking {
            DatabaseFactory.init()
        }
        println("✅ Database initialized successfully")
    } catch (e: Exception) {
        println("❌ Database initialization failed: ${e.message}")
        println("⚠️ Some features may not work without database connection")
    }

    // Initialize repositories AFTER database
    val userRepository = UserRepository()
    val taskRepository = TaskRepository()

    // Main routing setup
    routing {
        // Basic test endpoints
        get("/") {
            val dbStatus = if (DatabaseFactory.isInitialized()) "connected" else "disconnected"

            call.respondText("""
                {
                    "message": "Collaborative Todo API",
                    "version": "1.0.0",
                    "status": "running",
                    "timestamp": "${dateFormat.format(Date())}",
                    "database": "$dbStatus",
                    "endpoints": [
                        {"path": "/test", "method": "GET", "description": "Test endpoint"},
                        {"path": "/health", "method": "GET", "description": "Health check"},
                        {"path": "/info", "method": "GET", "description": "Server info"},
                        {"path": "/auth/register", "method": "POST", "description": "Register user"},
                        {"path": "/auth/login", "method": "POST", "description": "Login user"},
                        {"path": "/auth/logout", "method": "POST", "description": "Logout user"},
                        {"path": "/auth/validate", "method": "GET", "description": "Validate token"},
                        {"path": "/auth/me", "method": "GET", "description": "Get current user (requires auth)"},
                        {"path": "/tasks", "method": "GET", "description": "Get all tasks (requires auth)"},
                        {"path": "/tasks", "method": "POST", "description": "Create task (requires auth)"},
                        {"path": "/tasks/{id}", "method": "PUT", "description": "Update task (requires auth)"},
                        {"path": "/tasks/{id}", "method": "DELETE", "description": "Delete task (requires auth)"},
                        {"path": "/tasks/shared", "method": "GET", "description": "Get shared tasks (requires auth)"},
                        {"path": "/users/search", "method": "GET", "description": "Search users (requires auth)"},
                        {"path": "/users/{id}", "method": "GET", "description": "Get user by ID (requires auth)"},
                        {"path": "/ws", "method": "GET", "description": "WebSocket connection"},
                        {"path": "/ws/connections", "method": "GET", "description": "Get connected users"}
                    ]
                }
            """.trimIndent(), ContentType.Application.Json)
        }

        get("/test") {
            val dbStatus = if (DatabaseFactory.isInitialized()) "connected" else "disconnected"

            call.respondText("""
                {
                    "success": true,
                    "message": "Server is working perfectly!",
                    "kotlinVersion": "1.9.22",
                    "ktorVersion": "2.3.7",
                    "database": "$dbStatus",
                    "timestamp": "${dateFormat.format(Date())}",
                    "features": [
                        {"name": "Authentication", "status": "${if (DatabaseFactory.isInitialized()) "ready" else "pending"}"},
                        {"name": "Database", "status": "${if (DatabaseFactory.isInitialized()) "ready" else "disconnected"}"},
                        {"name": "WebSockets", "status": "ready"},
                        {"name": "Real-time updates", "status": "ready"},
                        {"name": "Task sharing", "status": "${if (DatabaseFactory.isInitialized()) "ready" else "pending"}"}
                    ]
                }
            """.trimIndent(), ContentType.Application.Json)
        }

        get("/health") {
            val dbStatus = if (DatabaseFactory.isInitialized()) "connected" else "disconnected"

            call.respondText("""
                {
                    "status": "${if (DatabaseFactory.isInitialized()) "healthy" else "degraded"}",
                    "service": "todo-backend",
                    "timestamp": "${dateFormat.format(Date())}",
                    "checks": {
                        "server": "running",
                        "api": "responding",
                        "dependencies": "loaded",
                        "database": "$dbStatus",
                        "auth": "${if (DatabaseFactory.isInitialized()) "ready" else "pending"}",
                        "websockets": "ready"
                    }
                }
            """.trimIndent(), ContentType.Application.Json)
        }

        get("/info") {
            call.respondText("""
                {
                    "name": "Collaborative Todo App",
                    "description": "Real-time task management with sharing",
                    "technology": {
                        "backend": "Ktor",
                        "language": "Kotlin",
                        "database": "MySQL",
                        "auth": "JWT",
                        "realtime": "WebSockets"
                    },
                    "timestamp": "${dateFormat.format(Date())}"
                }
            """.trimIndent(), ContentType.Application.Json)
        }

        // Add ALL your route registrations here
        authRoutes(userRepository)       // Authentication routes
        userRoutes(userRepository)       // User management routes
        taskRoutes(taskRepository)       // Task management routes
        webSocketRoutes()                // WebSocket routes
    }

    println("========================================")
    println("✅ Server started successfully!")
    println("📍 URL: http://localhost:8080")
    println("📊 Database: ${if (DatabaseFactory.isInitialized()) "Connected ✅" else "Disconnected ⚠️"}")
    println("📡 Test endpoints:")
    println("   • http://localhost:8080/")
    println("   • http://localhost:8080/test")
    println("   • http://localhost:8080/health")
    println("📱 Auth endpoints:")
    println("   • POST http://localhost:8080/auth/register")
    println("   • POST http://localhost:8080/auth/login")
    println("🔌 WebSocket:")
    println("   • GET http://localhost:8080/ws/connections")
    println("========================================")
}