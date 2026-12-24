package io.github.sanctumlabs.dig.api

import io.github.sanctumlabs.dig.exceptions.ClockMovedBackException
import io.github.sanctumlabs.dig.services.IdGenService
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.log
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import org.koin.ktor.ext.inject

/** Seconds a client should wait before retrying after the clock moved back. */
private const val CLOCK_MOVED_BACK_RETRY_AFTER_SECONDS = 1

fun Route.digRestApi() {
    val idGenService: IdGenService by inject()
    digRestApi(idGenService)
}

/**
 * Serves `GET /dig` using [idGenService]; separate from the Koin lookup so it can be tested directly.
 *
 * The request takes no input, so a failure is the server's: `503` with `Retry-After` when the clock
 * moved back, which is transient, and `500` for anything else.
 */
fun Route.digRestApi(idGenService: IdGenService) {
    route("/dig") {
        get {
            runCatching { idGenService.generateId() }
                .onSuccess { call.respond(status = HttpStatusCode.OK, message = IdResponseDto(id = it)) }
                .onFailure { error ->
                    call.application.log.error("Failed to generate ID", error)
                    val status = if (error is ClockMovedBackException) {
                        call.response.header(HttpHeaders.RetryAfter, CLOCK_MOVED_BACK_RETRY_AFTER_SECONDS)
                        HttpStatusCode.ServiceUnavailable
                    } else {
                        HttpStatusCode.InternalServerError
                    }
                    call.respond(status = status, message = mapOf("message" to "Failed to generate ID"))
                }
        }
    }
}
