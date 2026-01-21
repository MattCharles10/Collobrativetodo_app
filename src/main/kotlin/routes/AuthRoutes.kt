package com.todoapp.routes

import com.todoapp.data.models.UserCredentials
import com.todoapp.data.repositories.UserRepository
import com.todoapp.security.JwtConfig
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.*
import java.time.Instant

fun Route.authRoutes(userRepository: UserRepository) {
    route("/auth") {
        post("/register") {
            coroutineScope {
                try {
                    val credentials = call.receive<UserCredentials>()

                    if (credentials.email.isBlank() || credentials.password.isBlank()) {
                        call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Email and password are required"))
                        return@coroutineScope
                    }

                    if (credentials.password.length < 6) {
                        call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Password must be at least 6 characters"))
                        return@coroutineScope
                    }

                    val user = userRepository.createUser(
                        email = credentials.email,
                        password = credentials.password,
                        name = credentials.name
                    )

                    if (user == null) {
                        call.respond(HttpStatusCode.Conflict, mapOf("error" to "User with this email already exists"))
                        return@coroutineScope
                    }

                    val token = JwtConfig.makeToken(user.id, user.email)
                    val expiresAt = Instant.now().plusSeconds(7 * 24 * 60 * 60)
                    userRepository.saveSession(user.id, token, expiresAt)

                    call.respond(HttpStatusCode.Created, mapOf(
                        "success" to true,
                        "token" to token,
                        "user" to user,
                        "expiresAt" to expiresAt.toString()
                    ))
                } catch (e: Exception) {
                    call.respond(HttpStatusCode.InternalServerError, mapOf(
                        "error" to "Internal server error",
                        "message" to (e.message ?: "Unknown error")
                    ))
                }
            }
        }

        post("/login") {
            coroutineScope {
                try {
                    val credentials = call.receive<UserCredentials>()

                    val user = userRepository.authenticate(credentials.email, credentials.password)

                    if (user == null) {
                        call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Invalid email or password"))
                        return@coroutineScope
                    }

                    val token = JwtConfig.makeToken(user.id, user.email)
                    val expiresAt = Instant.now().plusSeconds(7 * 24 * 60 * 60)
                    userRepository.saveSession(user.id, token, expiresAt)

                    call.respond(mapOf(
                        "success" to true,
                        "token" to token,
                        "user" to user,
                        "expiresAt" to expiresAt.toString()
                    ))
                } catch (e: Exception) {
                    call.respond(HttpStatusCode.InternalServerError, mapOf(
                        "error" to "Internal server error",
                        "message" to (e.message ?: "Unknown error")
                    ))
                }
            }
        }

        post("/logout") {
            coroutineScope {
                try {
                    val authHeader = call.request.headers["Authorization"]
                    val token = authHeader?.removePrefix("Bearer ")

                    if (token != null) {
                        val decodedJWT = JwtConfig.validateToken(token)
                        decodedJWT?.getClaim("userId")?.asString()?.let { userId ->
                            userRepository.deleteSession(userId)
                        }
                    }

                    call.respond(mapOf("success" to true))
                } catch (e: Exception) {
                    call.respond(HttpStatusCode.InternalServerError, mapOf(
                        "error" to "Internal server error",
                        "message" to (e.message ?: "Unknown error")
                    ))
                }
            }
        }

        get("/validate") {
            coroutineScope {
                try {
                    val token = call.request.headers["Authorization"]?.removePrefix("Bearer ")

                    if (token == null) {
                        call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "No token provided"))
                        return@coroutineScope
                    }

                    val decodedJWT = JwtConfig.validateToken(token)

                    if (decodedJWT == null) {
                        call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Invalid or expired token"))
                        return@coroutineScope
                    }

                    val userId = decodedJWT.getClaim("userId").asString()
                    val email = decodedJWT.getClaim("email").asString()

                    if (userId == null || email == null) {
                        call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Invalid token claims"))
                        return@coroutineScope
                    }

                    val user = userRepository.getUserById(userId)

                    if (user == null) {
                        call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "User not found"))
                        return@coroutineScope
                    }

                    val newToken = JwtConfig.makeToken(user.id, user.email)
                    val expiresAt = Instant.now().plusSeconds(7 * 24 * 60 * 60)
                    userRepository.saveSession(user.id, newToken, expiresAt)

                    call.respond(mapOf(
                        "success" to true,
                        "token" to newToken,
                        "user" to user,
                        "expiresAt" to expiresAt.toString()
                    ))
                } catch (e: Exception) {
                    call.respond(HttpStatusCode.InternalServerError, mapOf(
                        "error" to "Internal server error",
                        "message" to (e.message ?: "Unknown error")
                    ))
                }
            }
        }

        authenticate("auth-jwt") {
            get("/me") {
                coroutineScope {
                    try {
                        val userId = call.principal<JWTPrincipal>()?.payload?.getClaim("userId")?.asString()
                            ?: return@coroutineScope call.respond(HttpStatusCode.Unauthorized)

                        val user = userRepository.getUserById(userId)

                        if (user == null) {
                            call.respond(HttpStatusCode.NotFound, mapOf("error" to "User not found"))
                        } else {
                            call.respond(user)
                        }
                    } catch (e: Exception) {
                        call.respond(HttpStatusCode.InternalServerError, mapOf(
                            "error" to "Internal server error",
                            "message" to (e.message ?: "Unknown error")
                        ))
                    }
                }
            }
        }
    }
}