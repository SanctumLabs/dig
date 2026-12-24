package io.github.sanctumlabs.dig.infra.config

const val SIGN_BIT_LEN = 1
const val EPOCH_BIT_LEN = 41
const val NODE_ID_BIT_LEN = 10
const val SEQUENCE_BIT_LEN = 12

/**
 * The custom epoch IDs count milliseconds from: 2022-11-01T00:00:00Z, just after the project started.
 * The 41-bit timestamp field lasts about 69.7 years from here, until 2092. Changing it changes the
 * range of every new ID, so it must never change once IDs are in use.
 */
const val DIG_EPOCH_MILLIS = 1_667_260_800_000L
