package com.mkoussa.mkprod

import com.mkoussa.mkprod.crypto.E2E
import com.mkoussa.mkprod.crypto.P256
import com.mkoussa.mkprod.data.Merge
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
private fun unhex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

class E2ETest {
    @Test fun pbkdf2MatchesRfc7914Vector() {
        // RFC 7914 §11: PBKDF2-HMAC-SHA256("passwd", "salt", 1, 64)
        val out = E2E.pbkdf2Sha256("passwd".toByteArray(), "salt".toByteArray(), 1, 64)
        assertEquals("55ac046e56e3089fec1691c22544b605f94185216dde0465e68b9d57c20dacbc49ca9cccf179b645991664b39d77ef317c71b845b1e30bd509112041d3a19783", hex(out))
    }

    @Test fun pbkdf2MatchesJcaAtManyRounds() {
        val pw = "correct horse"; val salt = "mkprod-v1:someone@example.com"
        val jca = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pw.toCharArray(), salt.toByteArray(), 5000, 512)).encoded
        assertArrayEquals(jca, E2E.pbkdf2Sha256(pw.toByteArray(), salt.toByteArray(), 5000, 64))
    }

    @Test fun hkdfMatchesRfc5869Case1() {
        val okm = E2E.hkdf(unhex("0b".repeat(22)), unhex("000102030405060708090a0b0c"), unhex("f0f1f2f3f4f5f6f7f8f9"), 42)
        assertEquals("3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865", hex(okm))
    }

    @Test fun aesGcmRoundTripAndAadBinding() {
        val key = E2E.randomBytes(32)
        val sealed = E2E.seal(key, "hello".toByteArray(), "ws|tasks|ID")
        assertEquals(12 + 5 + 16, E2E.unb64(sealed).size)
        assertEquals("hello", String(E2E.open(key, sealed, "ws|tasks|ID")))
        assertThrows(Exception::class.java) { E2E.open(key, sealed, "ws|tasks|OTHER") }
    }

    @Test fun publicKeyDerivationMatchesJca() {
        val g = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }
        repeat(3) {
            val kp = g.generateKeyPair()
            val d = (kp.private as ECPrivateKey).s
            val raw = d.toByteArray().let { if (it.size > 32) it.copyOfRange(it.size - 32, it.size) else ByteArray(32 - it.size) + it }
            val pub = kp.public as ECPublicKey
            assertArrayEquals(P256.encode(pub.w), P256.publicFromPrivate(raw))
        }
    }

    @Test fun wrapUnwrapAndPersonalKey() {
        val alice = E2E.KeyPair(P256.newPrivateKey())
        val ws = UUID.randomUUID(); val user = UUID.randomUUID()
        val wsKey = E2E.randomBytes(32)
        val wrapped = E2E.wrap(wsKey, alice.publicKey, ws, user, 2)
        assertArrayEquals(wsKey, E2E.unwrap(wrapped, alice, ws, user, 2))
        assertThrows(Exception::class.java) { E2E.unwrap(wrapped, alice, ws, user, 3) }
        val pk1 = E2E.personalKey(alice); val pk2 = E2E.personalKey(E2E.KeyPair(alice.privateKey.copyOf()))
        assertArrayEquals(pk1, pk2)
        assertNotEquals(hex(pk1), hex(E2E.personalKey(E2E.KeyPair(P256.newPrivateKey()))))
    }

    @Test fun privateKeySealAndRecoveryCode() {
        val kek = E2E.randomBytes(32)
        val (pair, enc) = E2E.newKeyPair(kek)
        assertArrayEquals(pair.privateKey, E2E.unlock(kek, enc).privateKey)
        val code = E2E.newRecoveryCode()
        assertEquals(39, code.length) // 32 Base32 chars in 8 groups of 4
    }

    @Test fun recordAadUsesUppercaseIds() {
        val ws = UUID.fromString("0a1b2c3d-0000-0000-0000-00000000abcd")
        assertEquals("0A1B2C3D-0000-0000-0000-00000000ABCD|tasks|ABC-DEF", E2E.recordAad(ws, "tasks", "abc-def"))
    }

    @Test fun mergeKeepsLocalFieldsAndMergesArrays() {
        val base = JSONObject("""{"title":"A","details":"x","comments":[{"id":"1","text":"one"}]}""")
        val local = JSONObject("""{"title":"B","details":"x","comments":[{"id":"1","text":"one"},{"id":"2","text":"mine"}]}""")
        val remote = JSONObject("""{"title":"A","details":"y","comments":[{"id":"1","text":"one"},{"id":"3","text":"theirs"}]}""")
        val m = Merge.merge(base, local, remote)
        assertEquals("B", m.getString("title"))
        assertEquals("y", m.getString("details"))
        assertEquals(3, m.getJSONArray("comments").length())
    }

    @Test fun hmacSanity() { Mac.getInstance("HmacSHA256") }
}
