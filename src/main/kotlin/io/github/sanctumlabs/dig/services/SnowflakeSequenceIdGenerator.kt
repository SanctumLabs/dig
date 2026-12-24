package io.github.sanctumlabs.dig.services

import io.github.sanctumlabs.dig.core.SequenceIdGenerator
import io.github.sanctumlabs.dig.exceptions.ClockMovedBackException
import io.github.sanctumlabs.dig.exceptions.NodeIdOutOfBoundsException
import io.github.sanctumlabs.dig.infra.config.NODE_ID_BIT_LEN
import io.github.sanctumlabs.dig.infra.config.SEQUENCE_BIT_LEN
import java.time.Instant
import kotlin.math.pow

/**
 * Generates 64-bit, time-ordered IDs: 1 sign bit, 41 bits of milliseconds since [epochStart],
 * 10 bits of node ID and a 12-bit sequence for IDs within the same millisecond.
 *
 * @param nodeId the node ID to embed; defaults to one derived from this host
 * @param clock the current time in epoch milliseconds; injectable for tests
 */
class SnowflakeSequenceIdGenerator(
    private val nodeId: Int = generateNodeId(),
    private val clock: () -> Long = { Instant.now().toEpochMilli() },
) : SequenceIdGenerator {
    private val sequenceMask = (1L shl SEQUENCE_BIT_LEN) - 1
    private val maxNodeVal = 2.0.pow(NODE_ID_BIT_LEN).toInt()
    private val epochStart = Instant.EPOCH.toEpochMilli()

    @Volatile
    private var currentSequence = -1L

    @Volatile
    private var lastTimestamp = -1L
    private val lock = Any()

    init {
        checkNodeIdBounds()
    }

    @Throws(NodeIdOutOfBoundsException::class)
    fun checkNodeIdBounds() {
        require(nodeId > 0 || nodeId < maxNodeVal) {
            throw NodeIdOutOfBoundsException("NodeId is < 0 or > $maxNodeVal")
        }
    }

    private fun getTimestamp(): Long = clock() - epochStart

    /**
     * Spins until the clock moves past [lastTimestamp] and returns the new timestamp.
     *
     * @throws ClockMovedBackException if the clock moves back while waiting, rather than spinning
     * while holding the lock until it catches up again
     */
    private fun waitNextMillis(): Long {
        var timestamp = getTimestamp()
        while (timestamp <= lastTimestamp) {
            if (timestamp < lastTimestamp) {
                throw ClockMovedBackException("Clock moved back while waiting for the next millisecond")
            }
            timestamp = getTimestamp()
        }
        return timestamp
    }

    override fun generateId(): Long {
        checkNodeIdBounds()
        synchronized(lock) {
            var currentTimeStamp: Long = getTimestamp()
            if (currentTimeStamp < lastTimestamp) {
                throw ClockMovedBackException("Clock moved back")
            }
            var sequence = 0L
            if (currentTimeStamp == lastTimestamp) {
                sequence = (currentSequence + 1) and sequenceMask
                if (sequence == 0L) {
                    // All sequence numbers for this millisecond are used: wait for the next one.
                    currentTimeStamp = waitNextMillis()
                }
            }
            // Commit only once nothing can throw, so a failed call doesn't use up a sequence number.
            currentSequence = sequence
            lastTimestamp = currentTimeStamp
            return (currentTimeStamp shl (NODE_ID_BIT_LEN + SEQUENCE_BIT_LEN)) or
                (nodeId.toLong() shl SEQUENCE_BIT_LEN) or
                currentSequence
        }
    }
}
