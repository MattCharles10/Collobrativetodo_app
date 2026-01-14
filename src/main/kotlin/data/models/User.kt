package com.todoapp.data.models

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.datetime
import java.time.Instant
import java.time.LocalDateTime
import java.util.*

object Users : Table("users") {
    val id = varchar("id", 36).clientDefault { UUID.randomUUID().toString() }
    val email = varchar("email", 255).uniqueIndex()
    val password = varchar("password", 255)
    val name = varchar("name", 100).nullable()
    val profileImage = text("profile_image").nullable()
    val createdAt = datetime("created_at").clientDefault { LocalDateTime.now() }

    override val primaryKey = PrimaryKey(id)
}

data class User(
    val id: String,
    val email: String,
    val name: String?,
    val profileImage: String?,
    val createdAt: Instant
)

data class UserCredentials(
    val email: String,
    val password: String,
    val name: String? = null
)