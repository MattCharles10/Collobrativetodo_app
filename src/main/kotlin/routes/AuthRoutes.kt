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
import java.time.Instant

fun Route.authRoutes(userRepository: UserRepository) {
    route("/auth") {
        post("/register") {
            try {
                val credentials = call.receive<UserCredentials>()

                if (credentials.email.isBlank() || credentials.password.isBlank()) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Email and password are required"))
                    return@post
                }

                if (credentials.password.length < 6) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Password must be at least 6 characters"))
                    return@post
                }

                val user = userRepository.createUser(
                    email = credentials.email,
                    password = credentials.password,
                    name = credentials.name
                )

                if (user == null) {
                    call.respond(HttpStatusCode.Conflict, mapOf("error" to "User with this email already exists"))
                    return@post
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
                call.respond(HttpStatusCode.InternalServerError, mapOf("error" to "Internal server error"))
            }
        }

        post("/login") {
            try {
                val credentials = call.receive<UserCredentials>()

                val user = userRepository.authenticate(credentials.email, credentials.password)

                if (user == null) {
                    call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Invalid email or password"))
                    return@post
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
                call.respond(HttpStatusCode.InternalServerError, mapOf("error" to "Internal server error"))
            }
        }

        post("/logout") {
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
                call.respond(HttpStatusCode.InternalServerError, mapOf("error" to "Internal server error"))
            }
        }

        get("/validate") {
            try {
                val token = call.request.headers["Authorization"]?.removePrefix("Bearer ")

                if (token == null) {
                    call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "No token provided"))
                    return@get
                }

                val decodedJWT = JwtConfig.validateToken(token)

                if (decodedJWT == null) {
                    call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Invalid or expired token"))
                    return@get
                }

                val userId = decodedJWT.getClaim("userId").asString()
                val email = decodedJWT.getClaim("email").asString()

                if (userId == null || email == null) {
                    call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Invalid token claims"))
                    return@get
                }

                val user = userRepository.getUserById(userId)

                if (user == null) {
                    call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "User not found"))
                    return@get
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
                call.respond(HttpStatusCode.InternalServerError, mapOf("error" to "Internal server error"))
            }
        }

        authenticate("auth-jwt") {
            get("/me") {
                try {
                    val userId = call.principal<JWTPrincipal>()?.payload?.getClaim("userId")?.asString()
                        ?: return@get call.respond(HttpStatusCode.Unauthorized)

                    val user = userRepository.getUserById(userId)

                    if (user == null) {
                        call.respond(HttpStatusCode.NotFound, mapOf("error" to "User not found"))
                    } else {
                        call.respond(user)
                    }
                } catch (e: Exception) {
                    call.respond(HttpStatusCode.InternalServerError, mapOf("error" to "Internal server error"))
                }
            }
        }
    }
}