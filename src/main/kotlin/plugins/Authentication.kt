package com.todoapp.plugins

import com.todoapp.security.JwtConfig
import io.ktor.server.application.*

fun Application.configureAuthentication() {
    JwtConfig.configure(this)
}