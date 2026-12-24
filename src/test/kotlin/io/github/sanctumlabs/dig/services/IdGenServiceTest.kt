package io.github.sanctumlabs.dig.services

import io.github.sanctumlabs.dig.core.SequenceIdGenerator
import io.github.sanctumlabs.dig.exceptions.ClockMovedBackException
import io.github.sanctumlabs.dig.exceptions.NodeIdOutOfBoundsException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class IdGenServiceTest {
    private fun sequenceGenerator(generate: () -> Long) = object : SequenceIdGenerator {
        override fun generateId(): Long = generate()
    }

    @Test
    fun `should return the sequence id as a string`() {
        val service = IdGenService(sequenceGenerator { 1_234_567_890_123L })

        assertEquals("1234567890123", service.generateId())
    }

    @Test
    fun `should fail instead of returning a uuid when the clock moves back`() {
        val service = IdGenService(sequenceGenerator { throw ClockMovedBackException("Clock moved back") })

        assertFailsWith<ClockMovedBackException> { service.generateId() }
    }

    @Test
    fun `should fail instead of returning a uuid when the node id is out of bounds`() {
        val service = IdGenService(sequenceGenerator { throw NodeIdOutOfBoundsException("NodeId 1024") })

        assertFailsWith<NodeIdOutOfBoundsException> { service.generateId() }
    }
}
