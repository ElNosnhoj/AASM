package dev.aas.patcher

import java.security.MessageDigest
import java.util.zip.Adler32
import java.nio.ByteBuffer
import java.nio.ByteOrder

// Keep the same byte length and common prefix so DEX offsets and string order stay intact.
internal const val DIRECT_TEMPLATE = "$BASE.car.DirectService_000000000000000000000000"
internal fun directName(pkg: String): String {
    val id = MessageDigest.getInstance("SHA-256").digest(pkg.toByteArray())
        .take(12).joinToString("") { "%02x".format(it) }
    return "$BASE.car.DirectService_$id"
}

// Only called on our own Direct template. Rename the service and its nested host together.
internal fun directDex(bytes: ByteArray, pkg: String): ByteArray {
    val marker = DIRECT_TEMPLATE.replace('.', '/').toByteArray()
    val name = directName(pkg).replace('.', '/').toByteArray()
    require(marker.size == name.size && bytes.size >= 112 && bytes[0] == 100.toByte())
    var changed = false
    var i = 112
    while (i <= bytes.size - marker.size) {
        if (bytes[i] == marker[0] && marker.indices.all { bytes[i + it] == marker[it] }) {
            name.copyInto(bytes, i)
            changed = true
            i += marker.size
        } else i++
    }
    if (changed) {
        val hash = MessageDigest.getInstance("SHA-1")
        hash.update(bytes, 32, bytes.size - 32)
        hash.digest().copyInto(bytes, 12)
        val sum = Adler32()
        sum.update(bytes, 12, bytes.size - 12)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).putInt(8, sum.value.toInt())
    }
    return bytes
}
