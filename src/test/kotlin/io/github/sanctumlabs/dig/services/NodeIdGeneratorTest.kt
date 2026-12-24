package io.github.sanctumlabs.dig.services

import java.util.Random
import kotlin.test.Ignore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

internal class NodeIdGeneratorTest {
    private val nodeIdRange = 0 until 1024

    private fun assertInRange(nodeId: Int, input: Any) =
        assertTrue(nodeId in nodeIdRange, "node id $nodeId for $input is outside $nodeIdRange")

    @Test
    @Ignore("Will always generate the same node id on the same machine this test is running on")
    fun `should always generate a new random node id`() {
        val nodeIdOne = generateNodeId()
        val nodeIdTwo = generateNodeId()

        assertNotEquals(nodeIdOne, nodeIdTwo)
    }

    @Test
    fun `should keep node ids in range for negative, zero and large hashes`() {
        val hashes = listOf(Int.MIN_VALUE, -1_025, -1_024, -1, 0, 1, 1_023, 1_024, 1_025, Int.MAX_VALUE)

        hashes.forEach { assertInRange(nodeIdFromHash(it), it) }
    }

    @Test
    fun `should use the whole node id range for random hashes`() {
        val random = Random(SEED)

        val nodeIds = List(100_000) { random.nextInt() }.map { hash ->
            nodeIdFromHash(hash).also { assertInRange(it, hash) }
        }

        assertEquals(nodeIdRange.count(), nodeIds.toSet().size, "expected every node id to be reachable")
    }

    @Test
    fun `should keep node ids in range for hardware addresses`() {
        val addresses = listOf("", "0242AC110002", "FFFFFFFFFFFF", "A4C3F0E1B2D3" + "0242AC110002".repeat(4))

        addresses.forEach { address -> assertInRange(generateNodeId(hardwareAddresses = { address }), address) }
    }

    @Test
    fun `should keep the random fallback in range when it draws a negative number`() {
        // Every draw is all one bits, so nextInt() returns -1.
        val allOnes = object : Random() {
            override fun next(bits: Int): Int = -1 ushr (32 - bits)
        }

        val nodeId = generateNodeId(hardwareAddresses = { error("no network interfaces") }, random = allOnes)

        assertInRange(nodeId, "the fallback")
    }

    @Test
    fun `should use the configured node id instead of deriving one`() {
        listOf("0", "7", "1023", " 42 ").forEach { configured ->
            val nodeId = resolveNodeId(configured) { error("should not derive a node id when $configured is set") }
            assertEquals(configured.trim().toInt(), nodeId)
        }
    }

    @Test
    fun `should derive the node id when none is configured`() {
        listOf(null, "", "   ").forEach { configured ->
            assertEquals(17, resolveNodeId(configured) { 17 }, "for configured value <$configured>")
        }
    }

    @Test
    fun `should reject a configured node id that is not a number in range`() {
        listOf("-1", "1024", "abc", "1.5", "99999999999").forEach { configured ->
            val error = assertFailsWith<IllegalArgumentException>("for configured value <$configured>") {
                resolveNodeId(configured) { 0 }
            }
            assertTrue(NODE_ID_ENV_VAR in error.message.orEmpty(), "expected the message to name $NODE_ID_ENV_VAR")
        }
    }

    @Test
    fun `should use the random fallback when no hardware address can be read`() {
        // An empty address string hashes to 0, which every host without readable addresses would share.
        val fixed = object : Random() {
            override fun nextInt(bound: Int): Int = 777
        }

        assertEquals(777, generateNodeId(hardwareAddresses = { "" }, random = fixed))
    }

    private companion object {
        const val SEED = 144L
    }
}
