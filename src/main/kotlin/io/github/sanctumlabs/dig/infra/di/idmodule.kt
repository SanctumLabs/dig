package io.github.sanctumlabs.dig.infra.di

import io.github.sanctumlabs.dig.core.IdGenerator
import io.github.sanctumlabs.dig.core.SequenceIdGenerator
import io.github.sanctumlabs.dig.services.IdGenService
import io.github.sanctumlabs.dig.services.SnowflakeSequenceIdGenerator
import io.github.sanctumlabs.dig.services.UUIDGenerator
import io.github.sanctumlabs.dig.services.resolveNodeId
import org.koin.dsl.module

val idGeneratorModule = module {
    single<IdGenerator> { UUIDGenerator() }
}

val sequenceGeneratorModule = module {
    // Created at start so an invalid DIG_NODE_ID stops the service before it takes requests.
    single<SequenceIdGenerator>(createdAtStart = true) { SnowflakeSequenceIdGenerator(nodeId = resolveNodeId()) }
}

val idGenServiceModule = module {
    single { IdGenService(get()) }
}
