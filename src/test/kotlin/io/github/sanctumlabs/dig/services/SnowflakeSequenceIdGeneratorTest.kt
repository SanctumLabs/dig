package io.github.sanctumlabs.dig.services

import io.github.sanctumlabs.dig.exceptions.ClockMovedBackException
import io.github.sanctumlabs.dig.exceptions.NodeIdOutOfBoundsException
import io.github.sanctumlabs.dig.infra.config.DIG_EPOCH_MILLIS
import io.github.sanctumlabs.dig.infra.config.NODE_ID_BIT_LEN
import io.github.sanctumlabs.dig.infra.config.SEQUENCE_BIT_LEN
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

internal class SnowflakeSequenceIdGeneratorTest {
    private val sequenceMask = (1L shl SEQUENCE_BIT_LEN) - 1
    private val nodeMask = (1L shl NODE_ID_BIT_LEN) - 1
    private val sequencesPerMilli = 1 shl SEQUENCE_BIT_LEN

    private fun sequenceOf(id: Long) = id and sequenceMask
    private fun nodeOf(id: Long) = (id shr SEQUENCE_BIT_LEN) and nodeMask
    private fun timestampOf(id: Long) = id shr (NODE_ID_BIT_LEN + SEQUENCE_BIT_LEN)

    /**
     * A clock that returns [values] in order and then repeats the last one. It fails instead of
     * spinning forever if the generator keeps reading it, so a broken wait loop fails the test.
     */
    private class ScriptedClock(private val values: List<Long>, private val maxReads: Int) : () -> Long {
        var reads = 0
            private set

        override fun invoke(): Long {
            check(reads < maxReads) { "clock read $reads times; the generator is stuck waiting" }
            return values[minOf(reads++, values.lastIndex)]
        }
    }

    @Test
    fun `should generate unique ids when called in a tight loop`() {
        val generator = SnowflakeSequenceIdGenerator(nodeId = 1)
        val count = 50_000

        val ids = List(count) { generator.generateId() }

        assertEquals(count, ids.toSet().size, "expected every id to be unique")
    }

    @Test
    fun `should generate strictly increasing ids when called in a tight loop`() {
        val generator = SnowflakeSequenceIdGenerator(nodeId = 1)

        val ids = List(10_000) { generator.generateId() }

        ids.zipWithNext().forEach { (previous, next) ->
            assertTrue(next > previous, "id $next is not greater than the previous id $previous")
        }
    }

    @Test
    fun `should increment the sequence for ids in the same millisecond`() {
        val now = 1_700_000_000_000L
        val generator = SnowflakeSequenceIdGenerator(nodeId = 7, clock = ScriptedClock(listOf(now), maxReads = 10))

        val ids = List(5) { generator.generateId() }

        assertEquals(listOf(0L, 1L, 2L, 3L, 4L), ids.map(::sequenceOf))
        assertEquals(1, ids.map(::timestampOf).toSet().size, "expected one timestamp for all ids")
        ids.forEach { assertEquals(7L, nodeOf(it)) }
    }

    @Test
    fun `should wait for the next millisecond when the sequence is exhausted`() {
        val now = 1_700_000_000_000L
        // One read per call for the first sequencesPerMilli + 1 calls, then two polls inside the wait
        // that still see the same millisecond, then time moves on.
        val clockValues = List(sequencesPerMilli + 3) { now } + (now + 1)
        val clock = ScriptedClock(clockValues, maxReads = sequencesPerMilli + 100)
        val generator = SnowflakeSequenceIdGenerator(nodeId = 7, clock = clock)

        val ids = List(sequencesPerMilli + 1) { generator.generateId() }

        val firstMilli = ids.take(sequencesPerMilli)
        assertEquals((0L until sequencesPerMilli).toList(), firstMilli.map(::sequenceOf))
        assertEquals(1, firstMilli.map(::timestampOf).toSet().size)

        val overflow = ids.last()
        assertEquals(0L, sequenceOf(overflow), "expected the sequence to restart at 0 in the next millisecond")
        assertEquals(timestampOf(firstMilli.first()) + 1, timestampOf(overflow))
        assertEquals(ids.size, ids.toSet().size, "expected every id to be unique")
        assertEquals(clockValues.size, clock.reads, "expected the wait to poll until the clock moved on")
    }

    @Test
    fun `should fail instead of waiting when the clock moves back during the wait for the next millisecond`() {
        val now = 1_700_000_000_000L
        // Exhaust the sequence at `now`; on the overflow call the clock steps back while the generator waits.
        // The calls after that see `now` again and then `now + 1`.
        val clockValues = List(sequencesPerMilli + 1) { now } + listOf(now - 1, now, now + 1)
        val clock = ScriptedClock(clockValues, maxReads = sequencesPerMilli + 100)
        val generator = SnowflakeSequenceIdGenerator(nodeId = 7, clock = clock)
        val ids = List(sequencesPerMilli) { generator.generateId() }

        assertFailsWith<ClockMovedBackException> { generator.generateId() }

        // The failed call must not have used up a sequence number: the next id still waits for `now + 1`.
        val next = generator.generateId()
        assertEquals(0L, sequenceOf(next))
        assertEquals(timestampOf(ids.first()) + 1, timestampOf(next))
        assertTrue(next !in ids, "expected the id after the failure to be new")
    }

    @Test
    fun `should accept node ids from 0 to 1023`() {
        listOf(0, 1, 1_023).forEach { nodeId ->
            val id = SnowflakeSequenceIdGenerator(nodeId = nodeId).generateId()
            assertEquals(nodeId.toLong(), nodeOf(id))
        }
    }

    @Test
    fun `should reject node ids outside 0 to 1023`() {
        listOf(Int.MIN_VALUE, -1, 1_024, Int.MAX_VALUE).forEach { nodeId ->
            assertFailsWith<NodeIdOutOfBoundsException>("node id $nodeId") {
                SnowflakeSequenceIdGenerator(nodeId = nodeId)
            }
        }
    }

    @Test
    fun `should count the timestamp from the custom epoch`() {
        val generator = SnowflakeSequenceIdGenerator(nodeId = 1, clock = { DIG_EPOCH_MILLIS + 5 })

        assertEquals(5L, timestampOf(generator.generateId()))
    }

    @Test
    fun `should still generate positive, decodable ids after 2039`() {
        // 2^41 ms after 1970 is 2039-09-07, so counting from 1970 overflowed into the sign bit here.
        val in2040 = Instant.parse("2040-01-01T00:00:00Z").toEpochMilli()
        val generator = SnowflakeSequenceIdGenerator(nodeId = 1, clock = { in2040 })

        val id = generator.generateId()

        assertTrue(id > 0, "expected a positive id in 2040, got $id")
        assertEquals(in2040 - DIG_EPOCH_MILLIS, timestampOf(id))
    }
}
