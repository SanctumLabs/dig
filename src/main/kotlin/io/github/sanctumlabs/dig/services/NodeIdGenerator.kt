package io.github.sanctumlabs.dig.services

import io.github.sanctumlabs.dig.infra.config.NODE_ID_BIT_LEN
import java.net.NetworkInterface
import java.security.SecureRandom
import java.util.Locale
import java.util.Random
import kotlin.math.pow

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
    val nodeId = runCatching { hardwareAddresses().hashCode() }
        .getOrElse { random.nextInt() % 2.0.pow(NODE_ID_BIT_LEN).toInt() }
    return nodeIdFromHash(nodeId)
}

/** Reduces [hash] to a node ID. */
internal fun nodeIdFromHash(hash: Int): Int {
    val maxNodeVal = 2.0.pow(NODE_ID_BIT_LEN).toInt()
    return hash and maxNodeVal
}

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
