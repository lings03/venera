package com.lings.venera.source

import java.security.KeyPairGenerator
import java.security.interfaces.RSAKey
import java.util.Base64
import javax.crypto.Cipher
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CryptoBridgeTest {
    @Test
    fun decryptsMultiBlockRsaWithTheActualModulusSize() {
        val keyPair =
            KeyPairGenerator.getInstance("RSA").apply { initialize(2_048) }.generateKeyPair()
        val modulusBytes = ((keyPair.public as RSAKey).modulus.bitLength() + 7) / 8
        val cipher =
            Cipher.getInstance("RSA/ECB/PKCS1Padding").apply {
                init(Cipher.ENCRYPT_MODE, keyPair.public)
            }
        val plain = ByteArray(600) { index -> (index * 31).toByte() }
        val encrypted =
            plain
                .asList()
                .chunked(modulusBytes - 11)
                .flatMap { chunk -> cipher.doFinal(chunk.toByteArray()).asList() }
                .toByteArray()

        val result =
            CryptoBridge.convert(
                mapOf(
                    "type" to "rsa",
                    "isEncode" to false,
                    "value" to encrypted,
                    "key" to Base64.getEncoder().encodeToString(keyPair.private.encoded),
                ),
            ) as ByteArray

        assertContentEquals(plain, result)
    }

    @Test
    fun decodesUrlSafeUnpaddedBase64WithWhitespace() {
        val plain = ByteArray(65) { index -> (index * 13).toByte() }
        val encoded =
            Base64
                .getUrlEncoder()
                .withoutPadding()
                .encodeToString(plain)
                .chunked(11)
                .joinToString("\n")

        val result =
            CryptoBridge.convert(
                mapOf("type" to "base64", "isEncode" to false, "value" to encoded),
            ) as ByteArray

        assertContentEquals(plain, result)
    }

    @Test
    fun rejectsUnknownHmacAlgorithms() {
        assertNull(
            CryptoBridge.convert(
                mapOf(
                    "type" to "hmac",
                    "value" to byteArrayOf(1),
                    "key" to byteArrayOf(2),
                    "hash" to "unknown",
                ),
            ),
        )
    }

    @Test
    fun decodesUtf8TextWithoutItsByteOrderMark() {
        val encoded = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "payload".encodeToByteArray()

        val result =
            CryptoBridge.convert(
                mapOf("type" to "utf8", "isEncode" to false, "value" to encoded),
            )

        assertEquals("payload", result)
    }

    @Test
    fun acceptsSignedAndUnsignedByteLists() {
        val values = listOf(0, 127, 128, 255, -1, -128)
        val expected = Base64.getEncoder().encodeToString(values.map(Int::toByte).toByteArray())

        val result =
            CryptoBridge.convert(
                mapOf("type" to "base64", "isEncode" to true, "value" to values),
            )

        assertEquals(expected, result)
    }

    @Test
    fun rejectsMalformedByteLists() {
        listOf(
            listOf(256),
            listOf(-129),
            listOf(1.5),
            listOf("1"),
        ).forEach { value ->
            assertNull(
                CryptoBridge.convert(
                    mapOf("type" to "utf8", "isEncode" to false, "value" to value),
                ),
            )
        }
    }
}
