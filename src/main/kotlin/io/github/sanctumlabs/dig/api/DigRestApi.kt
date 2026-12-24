package io.github.sanctumlabs.dig.api

import io.github.sanctumlabs.dig.services.IdGenService
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import org.koin.ktor.ext.inject

fun Route.digRestApi() {
    val idGenService: IdGenService by inject()
    digRestApi(idGenService)
}

/** Serves `GET /dig` using [idGenService]; separate from the Koin lookup so it can be tested directly. */
fun Route.digRestApi(idGenService: IdGenService) {
    route("/dig") {
        get {
            runCatching { idGenService.generateId() }
                .mapCatching {
                    call.respond(status = HttpStatusCode.OK, message = IdResponseDto(id = it))
                }
                .getOrElse {
                    call.respond(
                        status = HttpStatusCode.BadRequest,
                        message = mapOf("message" to "Failed to generate ID")
                    )
                }
        }
    }
}
