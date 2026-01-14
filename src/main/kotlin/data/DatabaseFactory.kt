package com.todoapp.data

import com.todoapp.data.models.*
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import kotlinx.coroutines.*
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.transactions.experimental.newSuspendedTransaction
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.Instant
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicBoolean
import java.util.logging.Logger

object DatabaseFactory {
    private val logger = Logger.getLogger(DatabaseFactory::class.java.name)
    private val initialized = AtomicBoolean(false)
    private val initJob = CompletableDeferred<Boolean>()

    // Async initialization
    suspend fun init() = coroutineScope {
        if (initialized.get()) return@coroutineScope

        try {
            logger.info("🔄 Initializing database connection...")

            // Connect to database (non-blocking)
            withContext(Dispatchers.IO) {
                Database.connect(hikari())
                logger.info("✅ Database connection established")

                // Create tables in a separate thread
                transaction {
                    SchemaUtils.createMissingTablesAndColumns(Users, Tasks, SharedTasks, Sessions)
                    logger.info("✅ Database tables verified/created")
                }
            }

            initialized.set(true)
            initJob.complete(true)
            logger.info("✅ Database initialization completed successfully")

        } catch (e: Exception) {
            logger.severe("❌ Database initialization failed: ${e.message}")
            logger.severe("Stack trace: ${e.stackTraceToString()}")
            initJob.completeExceptionally(e)
            throw e
        }
    }

    // Wait for initialization to complete
    suspend fun awaitInitialization() {
        if (!initialized.get()) {
            initJob.await()
        }
    }

    private fun hikari(): HikariDataSource {
        val config = HikariConfig().apply {
            driverClassName = "com.mysql.cj.jdbc.Driver"
            jdbcUrl = System.getenv("JDBC_DATABASE_URL") ?:
                    "jdbc:mysql://localhost:3306/todo_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
            username = System.getenv("JDBC_DATABASE_USERNAME") ?: "todo_user"
            password = System.getenv("JDBC_DATABASE_PASSWORD") ?: "password123"
            maximumPoolSize = 10
            minimumIdle = 2
            isAutoCommit = false
            transactionIsolation = "TRANSACTION_REPEATABLE_READ"
            connectionTimeout = 30000 // 30 seconds
            validationTimeout = 5000  // 5 seconds
            maxLifetime = 600000      // 10 minutes
            idleTimeout = 300000      // 5 minutes

            // Connection pool optimization
            addDataSourceProperty("cachePrepStmts", "true")
            addDataSourceProperty("prepStmtCacheSize", "250")
            addDataSourceProperty("prepStmtCacheSqlLimit", "2048")
            addDataSourceProperty("useServerPrepStmts", "true")
            addDataSourceProperty("useLocalSessionState", "true")
            addDataSourceProperty("rewriteBatchedStatements", "true")
            addDataSourceProperty("cacheResultSetMetadata", "true")
            addDataSourceProperty("cacheServerConfiguration", "true")
            addDataSourceProperty("elideSetAutoCommits", "true")
            addDataSourceProperty("maintainTimeStats", "false")
        }
        return HikariDataSource(config)
    }

    suspend fun <T> dbQuery(block: suspend () -> T): T {
        // Ensure database is initialized
        awaitInitialization()

        return newSuspendedTransaction(Dispatchers.IO) {
            block()
        }
    }

    fun toInstant(localDateTime: LocalDateTime): Instant {
        return localDateTime.atZone(java.time.ZoneId.systemDefault()).toInstant()
    }

    fun toLocalDateTime(instant: Instant): LocalDateTime {
        return instant.atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()
    }

    fun isInitialized(): Boolean = initialized.get()
}