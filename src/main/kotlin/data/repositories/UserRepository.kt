package com.todoapp.data.repositories

import com.todoapp.data.DatabaseFactory
import com.todoapp.data.models.*
import com.todoapp.security.HashService
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import java.time.Instant
import java.util.*

class UserRepository {
    private val hashService = HashService()

    suspend fun createUser(email: String, password: String, name: String?): User? =
        DatabaseFactory.dbQuery {
            // Check if user exists
            if (Users.select { Users.email eq email }.count() > 0) {
                return@dbQuery null
            }

            // Hash password
            val hashedPassword = hashService.hashPassword(password)

            // Insert user
            val userId = UUID.randomUUID().toString()
            Users.insert {
                it[id] = userId
                it[Users.email] = email
                it[Users.password] = hashedPassword
                it[Users.name] = name
            }

            // Return user without password
            getUserById(userId)
        }

    suspend fun authenticate(email: String, password: String): User? =
        DatabaseFactory.dbQuery {
            val user = Users.select { Users.email eq email }.singleOrNull()

            if (user != null && hashService.verifyPassword(password, user[Users.password])) {
                getUserById(user[Users.id])
            } else {
                null
            }
        }

    suspend fun getUserById(userId: String): User? =
        DatabaseFactory.dbQuery {
            Users.select { Users.id eq userId }.map {
                User(
                    id = it[Users.id],
                    email = it[Users.email],
                    name = it[Users.name],
                    profileImage = it[Users.profileImage],
                    createdAt = DatabaseFactory.toInstant(it[Users.createdAt])
                )
            }.singleOrNull()
        }

    suspend fun getUserByEmail(email: String): User? =
        DatabaseFactory.dbQuery {
            Users.select { Users.email eq email }.map {
                User(
                    id = it[Users.id],
                    email = it[Users.email],
                    name = it[Users.name],
                    profileImage = it[Users.profileImage],
                    createdAt = DatabaseFactory.toInstant(it[Users.createdAt])
                )
            }.singleOrNull()
        }

    suspend fun searchUsers(query: String): List<User> =
        DatabaseFactory.dbQuery {
            Users.select {
                (Users.email like "%$query%") or (Users.name like "%$query%")
            }.map {
                User(
                    id = it[Users.id],
                    email = it[Users.email],
                    name = it[Users.name],
                    profileImage = it[Users.profileImage],
                    createdAt = DatabaseFactory.toInstant(it[Users.createdAt])
                )
            }
        }

    suspend fun saveSession(userId: String, token: String, expiresAt: Instant) {
        DatabaseFactory.dbQuery {
            // Delete old session
            Sessions.deleteWhere { Sessions.userId eq userId }

            // Insert new session
            Sessions.insert {
                it[Sessions.userId] = userId
                it[Sessions.token] = token
                it[Sessions.expiresAt] = DatabaseFactory.toLocalDateTime(expiresAt)
            }
        }
    }

    suspend fun validateSession(token: String): User? =
        DatabaseFactory.dbQuery {
            val session = Sessions.select { Sessions.token eq token }.singleOrNull()

            if (session != null &&
                DatabaseFactory.toInstant(session[Sessions.expiresAt])
                    .isAfter(Instant.now())) {
                getUserById(session[Sessions.userId])
            } else {
                null
            }
        }

    suspend fun deleteSession(userId: String) {
        DatabaseFactory.dbQuery {
            Sessions.deleteWhere { Sessions.userId eq userId }
        }
    }
}