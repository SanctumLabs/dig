package io.github.sanctumlabs.dig.services

import io.github.sanctumlabs.dig.infra.config.NODE_ID_BIT_LEN
import java.net.NetworkInterface
import java.security.SecureRandom
import java.util.Locale
import java.util.Random

/** The number of distinct node IDs the [NODE_ID_BIT_LEN]-bit node field can hold. */
internal const val MAX_NODE_IDS = 1 shl NODE_ID_BIT_LEN

/**
 * Derives this instance's node ID from the hash of its network interfaces' hardware addresses,
 * falling back to a random value if they can't be read.
 *
 * @param hardwareAddresses the hardware addresses to hash; injectable for tests
 * @param random the source for the fallback; injectable for tests
 */
fun generateNodeId(
    hardwareAddresses: () -> String = ::readHardwareAddresses,
    random: Random = SecureRandom(),
): Int {
    return runCatching { nodeIdFromHash(hardwareAddresses().hashCode()) }
        .getOrElse { random.nextInt(MAX_NODE_IDS) }
}

/** The environment variable that sets this instance's node ID explicitly. */
const val NODE_ID_ENV_VAR = "DIG_NODE_ID"

/**
 * Chooses this instance's node ID.
 *
 * @param configured the value of [NODE_ID_ENV_VAR], or null if it isn't set
 * @param derive derives a node ID when none is configured
 */
fun resolveNodeId(configured: String? = System.getenv(NODE_ID_ENV_VAR), derive: () -> Int = { generateNodeId() }): Int =
    derive()

/** Reduces any [hash], including a negative one, to a node ID in `0 until MAX_NODE_IDS`. */
internal fun nodeIdFromHash(hash: Int): Int = hash and (MAX_NODE_IDS - 1)

private fun readHardwareAddresses(): String {
    val sb = StringBuilder()
    val networkInterfaces = NetworkInterface.getNetworkInterfaces()
    while (networkInterfaces.hasMoreElements()) {
        val networkInterface = networkInterfaces.nextElement()
        networkInterface.hardwareAddress?.forEach {
            sb.append(String.format(Locale.getDefault(), "%02X", it))
        }
    }
    return sb.toString()
}
