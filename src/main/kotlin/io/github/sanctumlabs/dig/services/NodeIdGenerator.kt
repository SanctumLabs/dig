package io.github.sanctumlabs.dig.services

import io.github.sanctumlabs.dig.infra.config.NODE_ID_BIT_LEN
import java.net.NetworkInterface
import java.security.SecureRandom
import java.util.Locale
import java.util.Random
import org.slf4j.LoggerFactory

private val logger = LoggerFactory.getLogger("io.github.sanctumlabs.dig.services.NodeIdGenerator")

/** The number of distinct node IDs the [NODE_ID_BIT_LEN]-bit node field can hold. */
internal const val MAX_NODE_IDS = 1 shl NODE_ID_BIT_LEN

/**
 * Derives this instance's node ID from the hash of its network interfaces' hardware addresses,
 * falling back to a random value if they can't be read or there are none. (An empty address string
 * would hash to 0, which every host without readable addresses would then share.)
 *
 * @param hardwareAddresses the hardware addresses to hash; injectable for tests
 * @param random the source for the fallback; injectable for tests
 */
fun generateNodeId(
    hardwareAddresses: () -> String = ::readHardwareAddresses,
    random: Random = SecureRandom(),
): Int {
    val addresses = runCatching(hardwareAddresses).getOrNull()
    if (addresses.isNullOrEmpty()) {
        return random.nextInt(MAX_NODE_IDS).also {
            logger.warn(
                "No hardware address could be read; using random node ID {}. Set {} to fix it.",
                it,
                NODE_ID_ENV_VAR,
            )
        }
    }
    return nodeIdFromHash(addresses.hashCode())
}

/** The environment variable that sets this instance's node ID explicitly. */
const val NODE_ID_ENV_VAR = "DIG_NODE_ID"

/**
 * Chooses this instance's node ID: the value of [NODE_ID_ENV_VAR] if it is set, otherwise one derived
 * from this host. Instances that share a node ID can generate the same IDs, so set it explicitly when
 * running more than one instance.
 *
 * @param configured the value of [NODE_ID_ENV_VAR], or null if it isn't set
 * @param derive derives a node ID when none is configured
 * @throws IllegalArgumentException if [configured] is set but is not an integer in `0 until MAX_NODE_IDS`
 */
fun resolveNodeId(
    configured: String? = System.getenv(NODE_ID_ENV_VAR),
    derive: () -> Int = { generateNodeId() },
): Int {
    if (configured.isNullOrBlank()) {
        val nodeId = derive()
        logger.info("Using node ID {} derived from this host ({} is not set)", nodeId, NODE_ID_ENV_VAR)
        return nodeId
    }
    val nodeId = configured.trim().toIntOrNull()
    require(nodeId != null && nodeId in 0 until MAX_NODE_IDS) {
        "$NODE_ID_ENV_VAR must be an integer from 0 to ${MAX_NODE_IDS - 1}, but was '$configured'"
    }
    logger.info("Using node ID {} from {}", nodeId, NODE_ID_ENV_VAR)
    return nodeId
}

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
