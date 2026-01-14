package com.todoapp.routes

import com.todoapp.data.repositories.UserRepository
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

fun Route.userRoutes(userRepository: UserRepository) {
    route("/users") {
        authenticate("auth-jwt") {
            // Get current user profile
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

            // Search users by email or name
            get("/search") {
                try {
                    val query = call.request.queryParameters["q"]

                    if (query.isNullOrBlank() || query.length < 2) {
                        call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Search query too short"))
                        return@get
                    }

                    val users = userRepository.searchUsers(query)
                    call.respond(mapOf(
                        "success" to true,
                        "users" to users
                    ))
                } catch (e: Exception) {
                    call.respond(HttpStatusCode.InternalServerError, mapOf("error" to "Internal server error"))
                }
            }

            // Get user by ID
            get("/{id}") {
                try {
                    val userId = call.parameters["id"] ?: return@get call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("error" to "User ID is required")
                    )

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