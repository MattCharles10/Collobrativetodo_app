package com.todoapp.routes

import com.todoapp.data.models.*
import com.todoapp.data.repositories.TaskRepository
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.*

fun Route.taskRoutes(taskRepository: TaskRepository) {
    route("/tasks") {
        authenticate("auth-jwt") {
            // Get user's tasks with pagination
            get {
                coroutineScope {
                    try {
                        val userId = call.principal<JWTPrincipal>()?.payload?.getClaim("userId")?.asString()
                            ?: return@coroutineScope call.respond(HttpStatusCode.Unauthorized)

                        val page = call.request.queryParameters["page"]?.toIntOrNull() ?: 1
                        val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 20
                        val showCompleted = call.request.queryParameters["showCompleted"]?.toBooleanStrictOrNull() ?: false
                        val search = call.request.queryParameters["search"]

                        if (page < 1) {
                            call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid page number"))
                            return@coroutineScope
                        }

                        val tasks = taskRepository.getUserTasks(
                            userId = userId,
                            page = page,
                            pageSize = limit,
                            showCompleted = showCompleted,
                            searchQuery = search
                        )

                        call.respond(mapOf(
                            "success" to true,
                            "tasks" to tasks,
                            "page" to page,
                            "limit" to limit,
                            "hasMore" to (tasks.size == limit)
                        ))
                    } catch (e: Exception) {
                        call.respond(HttpStatusCode.InternalServerError, mapOf(
                            "error" to "Internal server error",
                            "message" to (e.message ?: "Unknown error")
                        ))
                    }
                }
            }

            // Get shared tasks
            get("/shared") {
                coroutineScope {
                    try {
                        val userId = call.principal<JWTPrincipal>()?.payload?.getClaim("userId")?.asString()
                            ?: return@coroutineScope call.respond(HttpStatusCode.Unauthorized)

                        val page = call.request.queryParameters["page"]?.toIntOrNull() ?: 1
                        val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 20

                        val tasks = taskRepository.getSharedTasks(
                            userId = userId,
                            page = page,
                            pageSize = limit
                        )

                        call.respond(mapOf(
                            "success" to true,
                            "tasks" to tasks,
                            "page" to page,
                            "limit" to limit,
                            "hasMore" to (tasks.size == limit)
                        ))
                    } catch (e: Exception) {
                        call.respond(HttpStatusCode.InternalServerError, mapOf(
                            "error" to "Internal server error",
                            "message" to (e.message ?: "Unknown error")
                        ))
                    }
                }
            }

            // Get single task by ID
            get("/{id}") {
                coroutineScope {
                    try {
                        val userId = call.principal<JWTPrincipal>()?.payload?.getClaim("userId")?.asString()
                            ?: return@coroutineScope call.respond(HttpStatusCode.Unauthorized)

                        val taskId = call.parameters["id"] ?: return@coroutineScope call.respond(
                            HttpStatusCode.BadRequest,
                            mapOf("error" to "Task ID is required")
                        )

                        val task = taskRepository.getTaskById(taskId, userId)

                        if (task == null) {
                            call.respond(HttpStatusCode.NotFound, mapOf("error" to "Task not found"))
                        } else {
                            call.respond(task)
                        }
                    } catch (e: Exception) {
                        call.respond(HttpStatusCode.InternalServerError, mapOf(
                            "error" to "Internal server error",
                            "message" to (e.message ?: "Unknown error")
                        ))
                    }
                }
            }

            // Create new task
            post {
                coroutineScope {
                    try {
                        val userId = call.principal<JWTPrincipal>()?.payload?.getClaim("userId")?.asString()
                            ?: return@coroutineScope call.respond(HttpStatusCode.Unauthorized)

                        val request = call.receive<CreateTaskRequest>()

                        if (request.title.isBlank()) {
                            call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Title is required"))
                            return@coroutineScope
                        }

                        if (request.priority !in 0..2) {
                            call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid priority value"))
                            return@coroutineScope
                        }

                        val task = taskRepository.createTask(
                            title = request.title,
                            description = request.description,
                            ownerId = userId,
                            priority = request.priority,
                            dueDate = request.dueDate,
                            sharedWith = request.sharedWith
                        )

                        if (task == null) {
                            call.respond(HttpStatusCode.InternalServerError, mapOf("error" to "Failed to create task"))
                        } else {
                            call.respond(HttpStatusCode.Created, mapOf(
                                "success" to true,
                                "task" to task,
                                "message" to "Task created successfully"
                            ))
                        }
                    } catch (e: Exception) {
                        call.respond(HttpStatusCode.InternalServerError, mapOf(
                            "error" to "Internal server error",
                            "message" to (e.message ?: "Unknown error")
                        ))
                    }
                }
            }

            // Update task
            put("/{id}") {
                coroutineScope {
                    try {
                        val userId = call.principal<JWTPrincipal>()?.payload?.getClaim("userId")?.asString()
                            ?: return@coroutineScope call.respond(HttpStatusCode.Unauthorized)

                        val taskId = call.parameters["id"] ?: return@coroutineScope call.respond(
                            HttpStatusCode.BadRequest,
                            mapOf("error" to "Task ID is required")
                        )

                        val request = call.receive<UpdateTaskRequest>()

                        // Validate priority if provided
                        request.priority?.let { priority ->
                            if (priority !in 0..2) {
                                call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid priority value"))
                                return@coroutineScope
                            }
                        }

                        val task = taskRepository.updateTask(
                            taskId = taskId,
                            requestingUserId = userId,
                            title = request.title,
                            description = request.description,
                            completed = request.completed,
                            priority = request.priority,
                            dueDate = request.dueDate
                        )

                        if (task == null) {
                            call.respond(HttpStatusCode.NotFound, mapOf("error" to "Task not found"))
                        } else {
                            call.respond(mapOf(
                                "success" to true,
                                "task" to task,
                                "message" to "Task updated successfully"
                            ))
                        }
                    } catch (e: Exception) {
                        call.respond(HttpStatusCode.InternalServerError, mapOf(
                            "error" to "Internal server error",
                            "message" to (e.message ?: "Unknown error")
                        ))
                    }
                }
            }

            // Delete task
            delete("/{id}") {
                coroutineScope {
                    try {
                        val userId = call.principal<JWTPrincipal>()?.payload?.getClaim("userId")?.asString()
                            ?: return@coroutineScope call.respond(HttpStatusCode.Unauthorized)

                        val taskId = call.parameters["id"] ?: return@coroutineScope call.respond(
                            HttpStatusCode.BadRequest,
                            mapOf("error" to "Task ID is required")
                        )

                        val deleted = taskRepository.deleteTask(taskId, userId)

                        if (deleted) {
                            call.respond(HttpStatusCode.OK, mapOf(
                                "success" to true,
                                "message" to "Task deleted successfully"
                            ))
                        } else {
                            call.respond(HttpStatusCode.NotFound, mapOf("error" to "Task not found"))
                        }
                    } catch (e: Exception) {
                        call.respond(HttpStatusCode.InternalServerError, mapOf(
                            "error" to "Internal server error",
                            "message" to (e.message ?: "Unknown error")
                        ))
                    }
                }
            }

            // Share task with another user
            post("/{id}/share") {
                coroutineScope {
                    try {
                        val ownerId = call.principal<JWTPrincipal>()?.payload?.getClaim("userId")?.asString()
                            ?: return@coroutineScope call.respond(HttpStatusCode.Unauthorized)

                        val taskId = call.parameters["id"] ?: return@coroutineScope call.respond(
                            HttpStatusCode.BadRequest,
                            mapOf("error" to "Task ID is required")
                        )

                        val request = call.receive<ShareTaskRequest>()

                        // Don't allow sharing with yourself
                        if (request.userId == ownerId) {
                            call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Cannot share task with yourself"))
                            return@coroutineScope
                        }

                        val shared = taskRepository.shareTask(
                            taskId = taskId,
                            ownerId = ownerId,
                            userId = request.userId,
                            canEdit = request.canEdit
                        )

                        if (shared) {
                            call.respond(HttpStatusCode.OK, mapOf(
                                "success" to true,
                                "message" to "Task shared successfully"
                            ))
                        } else {
                            call.respond(HttpStatusCode.NotFound, mapOf("error" to "Task not found"))
                        }
                    } catch (e: Exception) {
                        call.respond(HttpStatusCode.InternalServerError, mapOf(
                            "error" to "Internal server error",
                            "message" to (e.message ?: "Unknown error")
                        ))
                    }
                }
            }

            // Remove share from user
            delete("/{id}/share/{userId}") {
                coroutineScope {
                    try {
                        val ownerId = call.principal<JWTPrincipal>()?.payload?.getClaim("userId")?.asString()
                            ?: return@coroutineScope call.respond(HttpStatusCode.Unauthorized)

                        val taskId = call.parameters["id"] ?: return@coroutineScope call.respond(
                            HttpStatusCode.BadRequest,
                            mapOf("error" to "Task ID is required")
                        )

                        val userIdToRemove = call.parameters["userId"] ?: return@coroutineScope call.respond(
                            HttpStatusCode.BadRequest,
                            mapOf("error" to "User ID is required")
                        )

                        val removed = taskRepository.removeShare(taskId, ownerId, userIdToRemove)

                        if (removed) {
                            call.respond(HttpStatusCode.OK, mapOf(
                                "success" to true,
                                "message" to "Share removed successfully"
                            ))
                        } else {
                            call.respond(HttpStatusCode.NotFound, mapOf("error" to "Share not found"))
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