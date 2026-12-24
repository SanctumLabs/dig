package io.github.sanctumlabs.dig.services

import io.github.sanctumlabs.dig.core.SequenceIdGenerator
import io.github.sanctumlabs.dig.exceptions.ClockMovedBackException
import io.github.sanctumlabs.dig.exceptions.NodeIdOutOfBoundsException

/**
 * Generates IDs for `GET /dig`.
 *
 * A failure is passed on to the caller rather than replaced with an ID in another format, so
 * every ID it returns is a 64-bit, time-ordered sequence ID.
 */
class IdGenService(private val sequenceIdGenerator: SequenceIdGenerator) {
    @Throws(ClockMovedBackException::class, NodeIdOutOfBoundsException::class)
    fun generateId(): String = sequenceIdGenerator.generateId().toString()
}
