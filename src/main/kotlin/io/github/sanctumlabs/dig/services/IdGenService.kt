package io.github.sanctumlabs.dig.services

import io.github.sanctumlabs.dig.core.IdGenerator
import io.github.sanctumlabs.dig.core.SequenceIdGenerator

class IdGenService(
    private val sequenceIdGenerator: SequenceIdGenerator,
    private val uuidGenerator: IdGenerator = UUIDGenerator(),
) {
    fun generateId(): String = runCatching { sequenceIdGenerator.generateId() }
        .mapCatching { it.toString() }
        .getOrElse { uuidGenerator.generateId() }
}
