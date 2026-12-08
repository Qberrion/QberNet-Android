package ru.qbernet.mobile.data

import java.math.BigInteger
import java.security.SecureRandom

/**
 * Minimal X25519 (Curve25519 Diffie-Hellman) implementation.
 *
 * WireGuard needs only a key pair: a random 32-byte private key and its
 * public counterpart. Android's platform XDH provider is not available on
 * every supported API level, so the Montgomery ladder from RFC 7748 is used.
 */
object Curve25519 {

    private val P = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
    private val A24 = BigInteger.valueOf(121665)
    private val BASE_POINT = ByteArray(32).also { it[0] = 9 }

    fun generatePrivateKey(): ByteArray = ByteArray(32).also { random.nextBytes(it) }

    fun publicKey(privateKey: ByteArray): ByteArray = scalarMult(privateKey, BASE_POINT)

    fun scalarMult(scalar: ByteArray, point: ByteArray): ByteArray {
        require(scalar.size == 32) { "scalar must be 32 bytes" }
        require(point.size == 32) { "point must be 32 bytes" }

        val k = clamp(scalar)
        val u = point.copyOf()
        u[31] = (u[31].toInt() and 127).toByte()

        val x1 = decodeLittleEndian(u).mod(P)
        var x2 = BigInteger.ONE
        var z2 = BigInteger.ZERO
        var x3 = x1
        var z3 = BigInteger.ONE
        var swap = 0

        for (t in 254 downTo 0) {
            val bit = (k[t ushr 3].toInt() ushr (t and 7)) and 1
            swap = swap xor bit
            if (swap == 1) {
                val tx = x2
                x2 = x3
                x3 = tx
                val tz = z2
                z2 = z3
                z3 = tz
            }
            swap = bit

            val a = x2.add(z2).mod(P)
            val aa = a.multiply(a).mod(P)
            val b = x2.subtract(z2).mod(P)
            val bb = b.multiply(b).mod(P)
            val e = aa.subtract(bb).mod(P)
            val c = x3.add(z3).mod(P)
            val d = x3.subtract(z3).mod(P)
            val da = d.multiply(a).mod(P)
            val cb = c.multiply(b).mod(P)

            x3 = da.add(cb).mod(P).pow(2).mod(P)
            z3 = x1.multiply(da.subtract(cb).mod(P).pow(2)).mod(P)
            x2 = aa.multiply(bb).mod(P)
            z2 = e.multiply(aa.add(A24.multiply(e)).mod(P)).mod(P)
        }

        if (swap == 1) {
            x2 = x3
            z2 = z3
        }
        return encodeLittleEndian(x2.multiply(z2.modInverse(P)).mod(P))
    }

    private fun clamp(key: ByteArray): ByteArray {
        val e = key.copyOf()
        e[0] = (e[0].toInt() and 248).toByte()
        e[31] = (e[31].toInt() and 127).toByte()
        e[31] = (e[31].toInt() or 64).toByte()
        return e
    }

    private fun decodeLittleEndian(bytes: ByteArray): BigInteger =
        BigInteger(1, bytes.reversedArray())

    private fun encodeLittleEndian(value: BigInteger): ByteArray {
        val source = value.toByteArray()
        val result = ByteArray(32)
        for (index in 0 until minOf(32, source.size)) {
            result[index] = source[source.size - 1 - index]
        }
        return result
    }

    private val random = SecureRandom()
}
