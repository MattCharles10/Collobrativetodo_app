package com.todoapp.data.models

import com.todoapp.data.DatabaseFactory
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.datetime
import java.time.Instant
import java.time.LocalDateTime
import java.util.*

object Tasks : Table("tasks") {
    val id = varchar("id", 36).clientDefault { UUID.randomUUID().toString() }
    val title = varchar("title", 255)
    val description = text("description").nullable()
    val completed = bool("completed").default(false)
    val ownerId = (varchar("owner_id", 36) references Users.id)
    val priority = integer("priority").default(0) // 0: Low, 1: Medium, 2: High
    val dueDate = datetime("due_date").nullable()
    val createdAt = datetime("created_at").clientDefault { LocalDateTime.now() }
    val updatedAt = datetime("updated_at").clientDefault { LocalDateTime.now() }

    override val primaryKey = PrimaryKey(id)
}

object SharedTasks : Table("shared_tasks") {
    val taskId = (varchar("task_id", 36) references Tasks.id)
    val userId = (varchar("user_id", 36) references Users.id)
    val canEdit = bool("can_edit").default(true)
    val sharedAt = datetime("shared_at").clientDefault { LocalDateTime.now() }

    override val primaryKey = PrimaryKey(taskId, userId)
}

object Sessions : Table("sessions") {
    val userId = (varchar("user_id", 36) references Users.id).uniqueIndex()
    val token = varchar("token", 500)
    val expiresAt = datetime("expires_at")
    val createdAt = datetime("created_at").clientDefault { LocalDateTime.now() }
}

data class Task(
    val id: String,
    val title: String,
    val description: String?,
    val completed: Boolean,
    val ownerId: String,
    val priority: Int,
    val dueDate: Instant?,
    val createdAt: Instant,
    val updatedAt: Instant,
    val sharedWith: List<String> = emptyList()
)

data class CreateTaskRequest(
    val title: String,
    val description: String? = null,
    val priority: Int = 0,
    val dueDate: Instant? = null,
    val sharedWith: List<String> = emptyList()
)

data class UpdateTaskRequest(
    val title: String? = null,
    val description: String? = null,
    val completed: Boolean? = null,
    val priority: Int? = null,
    val dueDate: Instant? = null
)

data class ShareTaskRequest(
    val userId: String,
    val canEdit: Boolean = true
)