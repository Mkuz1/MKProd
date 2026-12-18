package com.mkoussa.mkprod.crypto

import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPrivateKeySpec
import java.security.spec.ECPublicKeySpec
import java.util.Base64
import java.util.Locale
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class CryptoError(message: String) : Exception(message)

/**
 * End-to-end encryption, byte-compatible with the Mac/iPhone app (Sources/MKProd/E2E.swift)
 * and the website (web/src/crypto.ts). Formats are specified in SECURITY.md.
 */
object E2E {
    const val PASSWORD_ROUNDS = 600_000
    const val RECOVERY_ROUNDS = 100_000
    private val random = SecureRandom()

    fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    fun unb64(s: String): ByteArray = try { Base64.getDecoder().decode(s) } catch (e: IllegalArgumentException) { throw CryptoError("Corrupt encrypted data") }
    fun randomBytes(n: Int): ByteArray = ByteArray(n).also { random.nextBytes(it) }

    // MARK: Password stretching

    class Stretched(val authKey: String, val kek: ByteArray)

    /** PBKDF2-HMAC-SHA256, 64 bytes: [0,32) = auth key (sent to the server), [32,64) = key-encryption key. */
    fun stretch(secret: String, salt: String, rounds: Int): Stretched {
        val out = pbkdf2Sha256(secret.toByteArray(Charsets.UTF_8), salt.toByteArray(Charsets.UTF_8), rounds, 64)
        return Stretched(b64(out.copyOfRange(0, 32)), out.copyOfRange(32, 64)).also { out.fill(0) }
    }

    fun passwordKeys(email: String, password: String) =
        stretch(password, "mkprod-v1:" + email.trim().lowercase(Locale.ROOT), PASSWORD_ROUNDS)

    fun recoveryKeys(email: String, code: String): Stretched {
        val clean = code.uppercase(Locale.ROOT).filter { it in BASE32 }
        return stretch(clean, "mkprod-v1-recovery:" + email.trim().lowercase(Locale.ROOT), RECOVERY_ROUNDS)
    }

    fun pbkdf2Sha256(password: ByteArray, salt: ByteArray, rounds: Int, length: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        // HMAC with an empty key is not allowed by SecretKeySpec; PBKDF2 with an empty password never happens here.
        mac.init(SecretKeySpec(if (password.isEmpty()) ByteArray(1) else password, "HmacSHA256"))
        val out = ByteArray(length)
        var block = 1
        var pos = 0
        while (pos < length) {
            mac.update(salt)
            mac.update(byteArrayOf((block ushr 24).toByte(), (block ushr 16).toByte(), (block ushr 8).toByte(), block.toByte()))
            var u = mac.doFinal()
            val t = u.copyOf()
            for (i in 1 until rounds) {
                u = mac.doFinal(u)
                for (j in t.indices) t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
            }
            val n = minOf(t.size, length - pos)
            System.arraycopy(t, 0, out, pos, n)
            pos += n
            block++
        }
        return out
    }

    // MARK: AES-256-GCM (nonce ‖ ciphertext ‖ tag)

    fun sealRaw(key: ByteArray, plain: ByteArray, aad: ByteArray): ByteArray {
        val nonce = randomBytes(12)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        c.updateAAD(aad)
        return nonce + c.doFinal(plain)
    }

    fun openRaw(key: ByteArray, sealed: ByteArray, aad: ByteArray): ByteArray {
        if (sealed.size < 28) throw CryptoError("Corrupt encrypted data")
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, sealed, 0, 12))
        c.updateAAD(aad)
        return try { c.doFinal(sealed, 12, sealed.size - 12) } catch (e: Exception) { throw CryptoError("Could not decrypt") }
    }

    fun seal(key: ByteArray, plain: ByteArray, aad: String): String = b64(sealRaw(key, plain, aad.toByteArray()))
    fun open(key: ByteArray, sealed: String, aad: String): ByteArray = openRaw(key, unb64(sealed), aad.toByteArray())

    // MARK: P-256 key pair

    /** `privateKey` is the 32-byte scalar; `publicKey` the 65-byte uncompressed point, base64. */
    class KeyPair(val privateKey: ByteArray) {
        val publicRaw: ByteArray by lazy { P256.publicFromPrivate(privateKey) }
        val publicKey: String get() = b64(publicRaw)
    }

    fun newKeyPair(kek: ByteArray): Pair<KeyPair, String> {
        val pair = KeyPair(P256.newPrivateKey())
        return pair to seal(kek, pair.privateKey, "mkprod-v1:privkey")
    }

    fun unlock(kek: ByteArray, encPrivateKey: String): KeyPair = KeyPair(open(kek, encPrivateKey, "mkprod-v1:privkey"))

    fun sealPrivateKey(pair: KeyPair, kek: ByteArray): String = seal(kek, pair.privateKey, "mkprod-v1:privkey")

    /** HKDF-SHA256(ECDH(own, own)), salt "mkprod-v1-personal", info "personal": the inbox and reminders key. */
    fun personalKey(pair: KeyPair): ByteArray =
        hkdf(P256.ecdh(pair.privateKey, pair.publicRaw), "mkprod-v1-personal".toByteArray(), "personal".toByteArray(), 32)

    fun fingerprint(publicKey: String): String {
        val raw = try { unb64(publicKey) } catch (e: Exception) { return "—" }
        val hex = MessageDigest.getInstance("SHA-256").digest(raw).take(8).joinToString("") { "%02X".format(it) }
        return hex.chunked(4).joinToString(" ")
    }

    // MARK: Workspace keys

    private fun wrapInfo(ws: UUID, user: UUID, version: Int) = "${id(ws)}|${id(user)}|$version"

    fun wrap(workspaceKey: ByteArray, memberPublicKey: String, ws: UUID, user: UUID, version: Int): String {
        val info = wrapInfo(ws, user, version).toByteArray()
        val member = unb64(memberPublicKey)
        val eph = P256.newPrivateKey()
        val shared = P256.ecdh(eph, member)
        val key = hkdf(shared, "mkprod-v1-wrap".toByteArray(), info, 32)
        return b64(P256.publicFromPrivate(eph) + sealRaw(key, workspaceKey, info))
    }

    fun unwrap(wrapped: String, pair: KeyPair, ws: UUID, user: UUID, version: Int): ByteArray {
        val info = wrapInfo(ws, user, version).toByteArray()
        val all = unb64(wrapped)
        if (all.size <= 65) throw CryptoError("Bad wrapped key")
        val shared = P256.ecdh(pair.privateKey, all.copyOfRange(0, 65))
        val key = hkdf(shared, "mkprod-v1-wrap".toByteArray(), info, 32)
        return openRaw(key, all.copyOfRange(65, all.size), info)
    }

    // MARK: Records

    fun recordAad(ws: UUID, kind: String, id: String) = "${id(ws)}|$kind|${id.uppercase(Locale.ROOT)}"

    fun encryptRecord(plain: ByteArray, key: ByteArray, ws: UUID, kind: String, id: String): String = seal(key, plain, recordAad(ws, kind, id))
    fun decryptRecord(sealed: String, key: ByteArray, ws: UUID, kind: String, id: String): ByteArray = open(key, sealed, recordAad(ws, kind, id))

    // MARK: HKDF-SHA256 (RFC 5869)

    fun hkdf(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(if (salt.isEmpty()) ByteArray(32) else salt, "HmacSHA256"))
        val prk = mac.doFinal(ikm)
        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        val out = ByteArray(length)
        var prev = ByteArray(0)
        var pos = 0
        var i = 1
        while (pos < length) {
            mac.update(prev); mac.update(info); mac.update(i.toByte())
            prev = mac.doFinal()
            val n = minOf(prev.size, length - pos)
            System.arraycopy(prev, 0, out, pos, n)
            pos += n; i++
        }
        return out
    }

    // MARK: Codes

    private const val BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    fun newRecoveryCode(): String {
        val bytes = randomBytes(20)
        var bits = 0
        var value = 0
        val out = StringBuilder()
        for (b in bytes) {
            value = (value shl 8) or (b.toInt() and 0xFF)
            bits += 8
            while (bits >= 5) {
                out.append(BASE32[(value shr (bits - 5)) and 31])
                bits -= 5
            }
            value = value and ((1 shl bits) - 1)
        }
        return out.chunked(4).joinToString("-")
    }

    /** UUIDs on the wire are uppercase, as Swift's uuidString writes them. */
    fun id(u: UUID): String = u.toString().uppercase(Locale.ROOT)
}

/** P-256 through the platform's JCA, plus point multiplication for deriving a public key from its scalar. */
object P256 {
    private val params: ECParameterSpec by lazy {
        val p = AlgorithmParameters.getInstance("EC")
        p.init(ECGenParameterSpec("secp256r1"))
        p.getParameterSpec(ECParameterSpec::class.java)
    }
    private val prime: BigInteger by lazy { (params.curve.field as java.security.spec.ECFieldFp).p }
    private val order: BigInteger by lazy { params.order }
    private val TWO: BigInteger = BigInteger.valueOf(2)

    fun newPrivateKey(): ByteArray {
        val rnd = SecureRandom()
        while (true) {
            val d = BigInteger(1, ByteArray(32).also { rnd.nextBytes(it) })
            if (d.signum() > 0 && d < order) return fixed32(d)
        }
    }

    fun publicFromPrivate(priv: ByteArray): ByteArray {
        val q = multiply(params.generator, BigInteger(1, priv)) ?: throw CryptoError("Bad private key")
        return encode(q)
    }

    /** Raw ECDH shared secret (the x coordinate), as CryptoKit's SharedSecret and WebCrypto's deriveBits. */
    fun ecdh(priv: ByteArray, peerPublic: ByteArray): ByteArray {
        val kf = KeyFactory.getInstance("EC")
        val privKey = kf.generatePrivate(ECPrivateKeySpec(BigInteger(1, priv), params))
        val pubKey = kf.generatePublic(ECPublicKeySpec(decode(peerPublic), params)) as ECPublicKey
        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(privKey)
        ka.doPhase(pubKey, true)
        return ka.generateSecret()
    }

    fun encode(p: ECPoint): ByteArray = byteArrayOf(4) + fixed32(p.affineX) + fixed32(p.affineY)

    fun decode(raw: ByteArray): ECPoint {
        if (raw.size != 65 || raw[0] != 4.toByte()) throw CryptoError("Bad public key")
        val x = BigInteger(1, raw.copyOfRange(1, 33))
        val y = BigInteger(1, raw.copyOfRange(33, 65))
        // y² = x³ + ax + b
        val a = params.curve.a; val b = params.curve.b
        if (y.modPow(TWO, prime) != x.modPow(BigInteger.valueOf(3), prime).add(a.multiply(x)).add(b).mod(prime)) throw CryptoError("Bad public key")
        return ECPoint(x, y)
    }

    private fun fixed32(v: BigInteger): ByteArray {
        val b = v.toByteArray()
        return when {
            b.size == 32 -> b
            b.size > 32 -> b.copyOfRange(b.size - 32, b.size)
            else -> ByteArray(32 - b.size) + b
        }
    }

    // Affine double-and-add; used only to derive public keys, never on secret-dependent hot paths
    // that an attacker can time remotely.
    private fun add(p: ECPoint?, q: ECPoint?): ECPoint? {
        if (p == null) return q
        if (q == null) return p
        val m: BigInteger
        if (p.affineX == q.affineX) {
            if ((p.affineY + q.affineY).mod(prime).signum() == 0) return null
            val three = BigInteger.valueOf(3)
            m = (three * p.affineX.pow(2) + params.curve.a).multiply((TWO * p.affineY).modInverse(prime)).mod(prime)
        } else {
            m = (q.affineY - p.affineY).multiply((q.affineX - p.affineX).modInverse(prime)).mod(prime)
        }
        val x = (m.pow(2) - p.affineX - q.affineX).mod(prime)
        val y = (m * (p.affineX - x) - p.affineY).mod(prime)
        return ECPoint(x, y)
    }

    private fun multiply(p: ECPoint, k: BigInteger): ECPoint? {
        var r: ECPoint? = null
        var addend: ECPoint? = p
        for (i in 0 until k.bitLength()) {
            if (k.testBit(i)) r = add(r, addend)
            addend = add(addend, addend)
        }
        return r
    }
}
