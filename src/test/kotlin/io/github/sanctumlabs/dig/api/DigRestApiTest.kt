package io.github.sanctumlabs.dig.api

import io.github.sanctumlabs.dig.core.IdGenerator
import io.github.sanctumlabs.dig.core.SequenceIdGenerator
import io.github.sanctumlabs.dig.exceptions.ClockMovedBackException
import io.github.sanctumlabs.dig.exceptions.NodeIdOutOfBoundsException
import io.github.sanctumlabs.dig.infra.plugins.configureSerialization
import io.github.sanctumlabs.dig.services.IdGenService
import io.github.sanctumlabs.dig.services.SnowflakeSequenceIdGenerator
import io.github.sanctumlabs.dig.services.UUIDGenerator
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import io.mockk.every
import io.mockk.mockk
import kotlinx.serialization.json.Json
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.koin.test.KoinTest
import org.koin.test.get
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

internal class DigRestApiTest : KoinTest {
    @BeforeTest
    fun setup() {
        startKoin {
            modules(
                module {
                    single<IdGenerator> { UUIDGenerator() }
                    single<SequenceIdGenerator> { SnowflakeSequenceIdGenerator() }
                    single { IdGenService(get(), get()) }
                })
        }
    }

    @AfterTest
    fun tearDown() {
        stopKoin()
    }

    private fun serviceReturning(block: () -> String): IdGenService = mockk {
        every { generateId() } answers { block() }
    }

    private fun getDig(service: IdGenService, assertions: suspend (HttpResponse) -> Unit) = testApplication {
        application {
            configureSerialization()
            routing { digRestApi(service) }
        }
        assertions(client.get("/dig"))
    }

    @Test
    fun `should inject id generator service`() {
        assertNotNull(get<IdGenService>())
    }

    @Test
    fun `should respond with id generated`() = getDig(serviceReturning { "123456789" }) { response ->
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(IdResponseDto(id = "123456789"), Json.decodeFromString(response.bodyAsText()))
    }

    @Test
    fun `should respond 503 when the clock moved back`() =
        getDig(serviceReturning { throw ClockMovedBackException("Clock moved back") }) { response ->
            assertEquals(HttpStatusCode.ServiceUnavailable, response.status)
            assertEquals("1", response.headers["Retry-After"])
        }

    @Test
    fun `should respond 500 when generation fails for any other reason`() =
        getDig(serviceReturning { throw NodeIdOutOfBoundsException("NodeId 1024") }) { response ->
            assertEquals(HttpStatusCode.InternalServerError, response.status)
        }
}
