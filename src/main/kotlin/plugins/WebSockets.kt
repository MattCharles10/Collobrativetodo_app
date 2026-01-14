package com.todoapp.plugins

import io.ktor.server.application.*
import io.ktor.server.websocket.*
import io.ktor.websocket.*
import java.time.Duration

fun Application.configureWebSockets() {
    install(WebSockets) {
        // Ping every 15 seconds to keep connection alive
        pingPeriod = Duration.ofSeconds(15)

        // Timeout if no response after 15 seconds
        timeout = Duration.ofSeconds(15)

        // Maximum frame size (unlimited for our use case)
        maxFrameSize = Long.MAX_VALUE

        // Disable masking (better performance)
        masking = false
    }
}