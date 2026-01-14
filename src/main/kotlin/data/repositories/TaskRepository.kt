package com.todoapp.data.repositories

import com.todoapp.data.DatabaseFactory
import com.todoapp.data.models.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import java.time.Instant
import java.util.*

class TaskRepository {

    suspend fun createTask(
        title: String,
        description: String?,
        ownerId: String,
        priority: Int = 0,
        dueDate: Instant? = null,
        sharedWith: List<String> = emptyList()
    ): Task? = DatabaseFactory.dbQuery {
        val taskId = UUID.randomUUID().toString()

        // Insert task
        Tasks.insert {
            it[Tasks.id] = taskId
            it[Tasks.title] = title
            it[Tasks.description] = description
            it[Tasks.ownerId] = ownerId
            it[Tasks.priority] = priority
            dueDate?.let { date ->
                it[Tasks.dueDate] = DatabaseFactory.toLocalDateTime(date)
            }
        }

        // Share with users if specified
        sharedWith.forEach { userId ->
            SharedTasks.insert {
                it[SharedTasks.taskId] = taskId
                it[SharedTasks.userId] = userId
                it[SharedTasks.canEdit] = true
            }
        }

        getTaskById(taskId, ownerId)
    }

    suspend fun getTaskById(taskId: String, requestingUserId: String): Task? =
        DatabaseFactory.dbQuery {
            // Check if user has access to task
            val hasAccess = Tasks.select {
                (Tasks.id eq taskId) and
                        (
                                (Tasks.ownerId eq requestingUserId) or
                                        exists(
                                            SharedTasks.select {
                                                (SharedTasks.taskId eq Tasks.id) and
                                                        (SharedTasks.userId eq requestingUserId)
                                            }
                                        )
                                )
            }.count() > 0

            if (!hasAccess) return@dbQuery null

            // Get task details
            val task = Tasks.select { Tasks.id eq taskId }.map {
                Task(
                    id = it[Tasks.id],
                    title = it[Tasks.title],
                    description = it[Tasks.description],
                    completed = it[Tasks.completed],
                    ownerId = it[Tasks.ownerId],
                    priority = it[Tasks.priority],
                    dueDate = it[Tasks.dueDate]?.let { DatabaseFactory.toInstant(it) },
                    createdAt = DatabaseFactory.toInstant(it[Tasks.createdAt]),
                    updatedAt = DatabaseFactory.toInstant(it[Tasks.updatedAt])
                )
            }.singleOrNull()

            // Get shared users
            val sharedUsers = SharedTasks.select { SharedTasks.taskId eq taskId }
                .map { it[SharedTasks.userId] }

            task?.copy(sharedWith = sharedUsers)
        }

    suspend fun getUserTasks(
        userId: String,
        page: Int = 1,
        pageSize: Int = 20,
        showCompleted: Boolean = false,
        searchQuery: String? = null
    ): List<Task> = DatabaseFactory.dbQuery {
        val query = when {
            searchQuery != null -> {
                Tasks.select {
                    (Tasks.ownerId eq userId) and
                            (Tasks.completed eq showCompleted) and
                            (Tasks.title like "%$searchQuery%")
                }
            }
            else -> {
                Tasks.select {
                    (Tasks.ownerId eq userId) and
                            (Tasks.completed eq showCompleted)
                }
            }
        }

        query
            .limit(pageSize, (page - 1) * pageSize.toLong())
            .orderBy(Tasks.priority, SortOrder.DESC)
            .orderBy(Tasks.dueDate, SortOrder.ASC_NULLS_LAST)
            .map { row ->
                Task(
                    id = row[Tasks.id],
                    title = row[Tasks.title],
                    description = row[Tasks.description],
                    completed = row[Tasks.completed],
                    ownerId = row[Tasks.ownerId],
                    priority = row[Tasks.priority],
                    dueDate = row[Tasks.dueDate]?.let { DatabaseFactory.toInstant(it) },
                    createdAt = DatabaseFactory.toInstant(row[Tasks.createdAt]),
                    updatedAt = DatabaseFactory.toInstant(row[Tasks.updatedAt])
                )
            }
    }

    suspend fun getSharedTasks(userId: String, page: Int = 1, pageSize: Int = 20): List<Task> =
        DatabaseFactory.dbQuery {
            Tasks.innerJoin(SharedTasks)
                .select { SharedTasks.userId eq userId }
                .limit(pageSize, (page - 1) * pageSize.toLong())
                .orderBy(Tasks.updatedAt, SortOrder.DESC)
                .map { row ->
                    Task(
                        id = row[Tasks.id],
                        title = row[Tasks.title],
                        description = row[Tasks.description],
                        completed = row[Tasks.completed],
                        ownerId = row[Tasks.ownerId],
                        priority = row[Tasks.priority],
                        dueDate = row[Tasks.dueDate]?.let { DatabaseFactory.toInstant(it) },
                        createdAt = DatabaseFactory.toInstant(row[Tasks.createdAt]),
                        updatedAt = DatabaseFactory.toInstant(row[Tasks.updatedAt])
                    )
                }
        }

    suspend fun updateTask(
        taskId: String,
        requestingUserId: String,
        title: String? = null,
        description: String? = null,
        completed: Boolean? = null,
        priority: Int? = null,
        dueDate: Instant? = null
    ): Task? = DatabaseFactory.dbQuery {
        // Check permissions
        val canEdit = Tasks.select {
            (Tasks.id eq taskId) and
                    (
                            (Tasks.ownerId eq requestingUserId) or
                                    exists(
                                        SharedTasks.select {
                                            (SharedTasks.taskId eq taskId) and
                                                    (SharedTasks.userId eq requestingUserId) and
                                                    (SharedTasks.canEdit eq true)
                                        }
                                    )
                            )
        }.count() > 0

        if (!canEdit) return@dbQuery null

        // Update task
        Tasks.update({ Tasks.id eq taskId }) {
            title?.let { t -> it[Tasks.title] = t }
            description?.let { d -> it[Tasks.description] = d }
            completed?.let { c -> it[Tasks.completed] = c }
            priority?.let { p -> it[Tasks.priority] = p }
            dueDate?.let { d ->
                it[Tasks.dueDate] = DatabaseFactory.toLocalDateTime(d)
            }
            it[Tasks.updatedAt] = java.time.LocalDateTime.now()
        }

        getTaskById(taskId, requestingUserId)
    }

    suspend fun deleteTask(taskId: String, requestingUserId: String): Boolean =
        DatabaseFactory.dbQuery {
            // Only owner can delete
            val isOwner = Tasks.select {
                (Tasks.id eq taskId) and (Tasks.ownerId eq requestingUserId)
            }.count() > 0

            if (!isOwner) return@dbQuery false

            // Delete shared entries first
            SharedTasks.deleteWhere { SharedTasks.taskId eq taskId }

            // Delete task
            Tasks.deleteWhere { Tasks.id eq taskId } > 0
        }

    suspend fun shareTask(taskId: String, ownerId: String, userId: String, canEdit: Boolean = true): Boolean =
        DatabaseFactory.dbQuery {
            // Verify owner
            val isOwner = Tasks.select {
                (Tasks.id eq taskId) and (Tasks.ownerId eq ownerId)
            }.count() > 0

            if (!isOwner) return@dbQuery false

            // Check if already shared
            val existingCount = SharedTasks.select {
                (SharedTasks.taskId eq taskId) and (SharedTasks.userId eq userId)
            }.count()

            return@dbQuery if (existingCount > 0) {
                // Update existing share
                val updatedRows = SharedTasks.update({ (SharedTasks.taskId eq taskId) and (SharedTasks.userId eq userId) }) {
                    it[SharedTasks.canEdit] = canEdit
                    it[SharedTasks.sharedAt] = java.time.LocalDateTime.now()
                }
                updatedRows > 0
            } else {
                // Insert new share
                try {
                    SharedTasks.insert {
                        it[SharedTasks.taskId] = taskId
                        it[SharedTasks.userId] = userId
                        it[SharedTasks.canEdit] = canEdit
                        it[SharedTasks.sharedAt] = java.time.LocalDateTime.now()
                    }
                    true
                } catch (e: Exception) {
                    false
                }
            }
        }

    suspend fun removeShare(taskId: String, ownerId: String, userId: String): Boolean =
        DatabaseFactory.dbQuery {
            // Verify owner
            val isOwner = Tasks.select {
                (Tasks.id eq taskId) and (Tasks.ownerId eq ownerId)
            }.count() > 0

            if (!isOwner) return@dbQuery false

            val deletedRows = SharedTasks.deleteWhere {
                (SharedTasks.taskId eq taskId) and (SharedTasks.userId eq userId)
            }

            deletedRows > 0
        }

    suspend fun getTaskUsers(taskId: String): List<String> =
        DatabaseFactory.dbQuery {
            SharedTasks.select { SharedTasks.taskId eq taskId }
                .map { it[SharedTasks.userId] }
        }
}