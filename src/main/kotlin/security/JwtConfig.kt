package com.todoapp.security

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm

import com.auth0.jwt.interfaces.DecodedJWT
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*

import java.util.*

object JwtConfig {
    private val SECRET = System.getenv("JWT_SECRET")
        ?: throw IllegalStateException("JWT_SECRET environment variable is not set")
    private const val ISSUER = "todo-app-backend"
    private const val AUDIENCE = "todo-app-users"
    private const val REALM = "todo app"

    val algorithm = Algorithm.HMAC256(SECRET)

    fun makeToken(userId: String, email: String): String {
        return JWT.create()
            .withIssuer(ISSUER)
            .withAudience(AUDIENCE)
            .withClaim("userId", userId)
            .withClaim("email", email)
            .withExpiresAt(Date(System.currentTimeMillis() + 7 * 24 * 60 * 60 * 1000))
            .sign(algorithm)
    }

    fun validateToken(token: String): DecodedJWT? {
        return try {
            val verifier = JWT.require(algorithm)
                .withIssuer(ISSUER)
                .withAudience(AUDIENCE)
                .build()

            verifier.verify(token)
        } catch (e: Exception) {
            null
        }
    }

    fun configure(application: Application) {
        application.install(Authentication) {
            jwt("auth-jwt") {
                realm = REALM
                verifier {
                    JWT.require(algorithm)
                        .withIssuer(ISSUER)
                        .withAudience(AUDIENCE)
                        .build()
                }
                validate { credential ->
                    val userId = credential.payload.getClaim("userId").asString()
                    val email = credential.payload.getClaim("email").asString()

                    if (userId != null && email != null) {
                        JWTPrincipal(credential.payload)
                    } else {
                        null
                    }
                }
            }
        }
    }
}