package com.todoapp.plugins

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.plugins.cors.*

fun Application.configureCORS() {
    install(CORS) {
        allowMethod(HttpMethod.Options)
        allowMethod(HttpMethod.Get)
        allowMethod(HttpMethod.Post)
        allowMethod(HttpMethod.Put)
        allowMethod(HttpMethod.Delete)
        allowMethod(HttpMethod.Patch)

        allowHeader(HttpHeaders.Authorization)
        allowHeader(HttpHeaders.ContentType)
        allowHeader(HttpHeaders.Accept)
        allowHeader(HttpHeaders.AccessControlAllowOrigin)

        allowCredentials = true
        allowNonSimpleContentTypes = true

        // Allow all origins for development
        // In production, specify your domains
        anyHost()

        // Or specify specific hosts for production:
        // host("yourdomain.com")
        // host("app.yourdomain.com")
        // host("localhost:8080")
        // host("localhost:3000")

        // Maximum age for preflight requests
        maxAgeInSeconds = 24 * 60 * 60
    }
}