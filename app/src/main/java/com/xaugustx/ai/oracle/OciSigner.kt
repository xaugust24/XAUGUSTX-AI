package com.xaugustx.ai.oracle

import java.math.BigInteger
import java.security.MessageDigest
import java.security.interfaces.RSAPrivateKey
import java.util.Base64

/**
 * Firma OCI Signature Version 1 (rsa-sha256) — portada conceptual de
 * AgentHub (`agenthub/oci.py`, repo xaugust24/AgentHub): mismo EMSA
 * PKCS#1 v1.5 + SHA-256 determinista y mismo parseo PEM/DER minimo.
 * Solo se usa para peticiones GET de solo lectura; jamas aprovisiona.
 * Logica pura (BigInteger/Base64 de JVM): testeable sin red.
 */
class OciSigningException(message: String) : Exception(message)

object OciSigner {

    private val SHA256_DIGEST_INFO_PREFIX =
        byteArrayOf(0x30, 0x31, 0x30, 0x0d, 0x06, 0x09, 0x60, 0x86.toByte(), 0x48u.toByte(), 0x01u.toByte(), 0x65u.toByte(), 0x03u.toByte(), 0x04u.toByte(), 0x02u.toByte(), 0x01u.toByte(), 0x05u.toByte(), 0x00u.toByte(), 0x04u.toByte(), 0x20u.toByte())

    /** Firma RSA PKCS#1 v1.5 + SHA-256 (determinista): misma entrada -> misma firma. */
    fun rsaSignPkcs1V15Sha256(message: ByteArray, n: BigInteger, d: BigInteger): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256").digest(message)
        val t = SHA256_DIGEST_INFO_PREFIX + digest
        val k = (n.bitLength() + 7) / 8
        if (k < t.size + 11) throw OciSigningException("La clave RSA es demasiado pequena para SHA-256.")
        val ps = ByteArray(k - t.size - 3) { 0xFF.toByte() }
        val em = byteArrayOf(0x00, 0x01) + ps + byteArrayOf(0x00) + t
        val m = BigInteger(1, em)
        val s = m.modPow(d, n)
        var out = s.toByteArray()
        if (out.size > k) out = out.copyOfRange(out.size - k, out.size)
        if (out.size < k) out = ByteArray(k - out.size) + out
        return out
    }

    fun rsaSignPkcs1V15Sha256(message: ByteArray, privateKey: RSAPrivateKey): ByteArray =
        rsaSignPkcs1V15Sha256(message, privateKey.modulus, privateKey.privateExponent)

    /**
     * Cadena a firmar para un GET sin cuerpo. `requestTarget` es ruta+query
     * (p. ej. "/20160918/instances?..."); OCI firma "<metodo> <ruta>".
     */
    fun buildSigningString(method: String, requestTarget: String, host: String, date: String): String {
        var target = requestTarget.trim()
        val first = target.substringBefore(" ", "")
        val rest = target.substringAfter(" ", "")
        if (first.equals(method, ignoreCase = true) && rest.startsWith("/")) target = rest
        return "${method.lowercase()} $target\nhost: $host\ndate: $date"
    }

    fun buildAuthorizationHeader(
        method: String,
        requestTarget: String,
        host: String,
        date: String,
        userOcid: String,
        fingerprint: String,
        n: BigInteger,
        d: BigInteger,
    ): String {
        val signing = buildSigningString(method, requestTarget, host, date)
        val signature = rsaSignPkcs1V15Sha256(signing.toByteArray(Charsets.UTF_8), n, d)
        val sigB64 = Base64.getEncoder().encodeToString(signature)
        return "Signature version=\"1\",keyId=\"$userOcid/$fingerprint\"," +
            "algorithm=\"rsa-sha256\",headers=\"(request-target) host date\"," +
            "signature=\"$sigB64\""
    }

    fun buildAuthorizationHeader(
        method: String,
        requestTarget: String,
        host: String,
        date: String,
        userOcid: String,
        fingerprint: String,
        privateKey: RSAPrivateKey,
    ): String = buildAuthorizationHeader(
        method, requestTarget, host, date, userOcid, fingerprint,
        privateKey.modulus, privateKey.privateExponent,
    )

    // ---- Parseo PEM/DER minimo (PKCS#1 y PKCS#8), como en AgentHub ----

    private data class Tlv(val tag: Int, val value: ByteArray, val nextPos: Int)

    private fun readLength(data: ByteArray, posIn: Int): Pair<Int, Int> {
        var pos = posIn
        val first = data[pos].toInt() and 0xFF
        pos++
        if (first < 0x80) return first to pos
        val nBytes = first and 0x7F
        var length = 0
        repeat(nBytes) {
            length = (length shl 8) or (data[pos].toInt() and 0xFF)
            pos++
        }
        return length to pos
    }

    private fun readTlv(data: ByteArray, posIn: Int): Tlv {
        var pos = posIn
        val tag = data[pos].toInt() and 0xFF
        pos++
        val (length, afterLen) = readLength(data, pos)
        pos = afterLen
        val value = data.copyOfRange(pos, pos + length)
        return Tlv(tag, value, pos + length)
    }

    private fun parsePkcs1(seqValue: ByteArray): Pair<BigInteger, BigInteger> {
        val integers = mutableListOf<BigInteger>()
        var pos = 0
        while (pos < seqValue.size) {
            val tlv = readTlv(seqValue, pos)
            if (tlv.tag == 0x02) integers += BigInteger(1, tlv.value)
            pos = tlv.nextPos
        }
        if (integers.size < 4) throw OciSigningException("La clave privada RSA no tiene el formato esperado (PKCS#1).")
        // SEQUENCE { version, n, e, d, ... }
        return integers[1] to integers[3]
    }

    /** Extrae (n, d) de un PEM PKCS#8 o PKCS#1. Nunca registra el contenido. */
    fun loadRsaPrivateKey(pemText: String): Pair<BigInteger, BigInteger> {
        val regex = Regex("""-----BEGIN ([^-]+)-----([A-Za-z0-9+/=\s\r\n]+?)-----END \1-----""")
        val m = regex.find(pemText) ?: throw OciSigningException("No se encontro un bloque PEM valido en el fichero de clave.")
        val label = m.groupValues[1].trim()
        val der = try {
            Base64.getDecoder().decode(m.groupValues[2].replace(Regex("\\s+"), ""))
        } catch (e: Exception) {
            throw OciSigningException("La clave PEM no es base64 valido.")
        }
        val outer = readTlv(der, 0)
        if (outer.tag != 0x30) throw OciSigningException("La clave DER no empieza por una SEQUENCE.")
        val upper = label.uppercase()
        if (upper == "PRIVATE KEY" || upper.contains("PKCS8")) {
            var pos = 0
            var octets: ByteArray? = null
            while (pos < outer.value.size) {
                val inner = readTlv(outer.value, pos)
                if (inner.tag == 0x04) { octets = inner.value; break }
                pos = inner.nextPos
            }
            if (octets == null) throw OciSigningException("PKCS#8 sin OCTET STRING de clave privada.")
            val innerSeq = readTlv(octets, 0)
            if (innerSeq.tag != 0x30) throw OciSigningException("La clave PKCS#1 interna no es una SEQUENCE.")
            return parsePkcs1(innerSeq.value)
        }
        if (upper.contains("RSA")) return parsePkcs1(outer.value)
        throw OciSigningException("Tipo de clave PEM no soportado: $label")
    }
}
