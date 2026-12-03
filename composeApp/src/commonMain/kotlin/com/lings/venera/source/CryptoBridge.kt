package com.lings.venera.source

import com.lings.venera.core.AppLogger
import java.nio.charset.Charset
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.interfaces.RSAKey
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

internal object CryptoBridge {
    fun convert(message: Map<String, Any?>): Any? =
        runCatching {
            val type = message["type"]?.toString().orEmpty()
            val encode = message["isEncode"] as? Boolean ?: false
            val value = message["value"]
            when (type) {
                "utf8" -> {
                    if (encode) {
                        value.toString().encodeToByteArray()
                    } else {
                        value.toBytes().decodeToString().removePrefix(UTF8_BOM)
                    }
                }

                "gbk" -> {
                    if (encode) {
                        value.toString().toByteArray(GBK)
                    } else {
                        value.toBytes().toString(GBK)
                    }
                }

                "base64" -> {
                    if (encode) {
                        Base64.getEncoder().encodeToString(value.toBytes())
                    } else {
                        decodeBase64(value.toString())
                    }
                }

                "md5" -> {
                    digest("MD5", value.toBytes())
                }

                "sha1" -> {
                    digest("SHA-1", value.toBytes())
                }

                "sha256" -> {
                    digest("SHA-256", value.toBytes())
                }

                "sha512" -> {
                    digest("SHA-512", value.toBytes())
                }

                "hmac" -> {
                    hmac(message)
                }

                "aes-ecb" -> {
                    aes("AES/ECB/NoPadding", value.toBytes(), message.bytes("key"), null, encode)
                }

                "aes-cbc" -> {
                    aes("AES/CBC/NoPadding", value.toBytes(), message.bytes("key"), message.bytes("iv"), encode)
                }

                "aes-cfb" -> {
                    val size = (message["blockSize"] as? Number)?.toInt() ?: 128
                    aes("AES/CFB$size/NoPadding", value.toBytes(), message.bytes("key"), message.bytes("iv"), encode)
                }

                "aes-ofb" -> {
                    val size = (message["blockSize"] as? Number)?.toInt() ?: 128
                    aes(
                        transformation = "AES/OFB$size/NoPadding",
                        value = value.toBytes(),
                        key = message.bytes("key"),
                        iv = message["iv"]?.toBytes() ?: ByteArray(16),
                        encode = encode,
                    )
                }

                "rsa" -> {
                    if (encode) null else rsaDecrypt(value.toBytes(), message["key"].toString())
                }

                else -> {
                    value
                }
            }
        }.onFailure { throwable ->
            throwable.rethrowIfFatal()
            AppLogger.warning("ComicSource", "Conversion failed: ${message["type"]}", throwable)
        }.getOrNull()

    private fun digest(algorithm: String, value: ByteArray): ByteArray =
        MessageDigest
            .getInstance(
                algorithm,
            ).digest(value)

    private fun hmac(message: Map<String, Any?>): Any {
        val algorithm =
            when (message["hash"]?.toString()?.lowercase()) {
                "md5" -> "HmacMD5"
                "sha1" -> "HmacSHA1"
                "sha256" -> "HmacSHA256"
                "sha512" -> "HmacSHA512"
                else -> error("Unsupported HMAC hash: ${message["hash"]}")
            }
        val mac = Mac.getInstance(algorithm)
        mac.init(SecretKeySpec(message.bytes("key"), algorithm))
        val result = mac.doFinal(message["value"].toBytes())
        return if (message["isString"] == true) result.toHexString() else result
    }

    private fun aes(
        transformation: String,
        value: ByteArray,
        key: ByteArray,
        iv: ByteArray?,
        encode: Boolean,
    ): ByteArray {
        val cipher = Cipher.getInstance(transformation)
        val mode = if (encode) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE
        if (iv == null) {
            cipher.init(mode, SecretKeySpec(key, "AES"))
        } else {
            cipher.init(mode, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        }
        return cipher.doFinal(value)
    }

    private fun rsaDecrypt(value: ByteArray, encodedKey: String): ByteArray {
        val keyBytes = Base64.getMimeDecoder().decode(encodedKey.removePemMarkers())
        val privateKey = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(keyBytes))
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.DECRYPT_MODE, privateKey)
        val blockSize = ((privateKey as RSAKey).modulus.bitLength() + 7) / 8
        return value
            .asList()
            .chunked(blockSize)
            .flatMap { chunk ->
                cipher.doFinal(chunk.toByteArray()).asList()
            }.toByteArray()
    }

    private fun decodeBase64(value: String): ByteArray {
        val normalized =
            value
                .filterNot(Char::isWhitespace)
                .replace('-', '+')
                .replace('_', '/')
                .let { encoded -> encoded + "=".repeat((4 - encoded.length % 4) % 4) }
        return Base64.getDecoder().decode(normalized)
    }

    private fun String.removePemMarkers(): String =
        lineSequence().filterNot { it.startsWith("---") }.joinToString("").filterNot(Char::isWhitespace)

    private fun Any?.toBytes(): ByteArray =
        when (this) {
            is ByteArray -> {
                this
            }

            is List<*> -> {
                ByteArray(size) { index ->
                    val number = get(index) as? Number ?: error("Byte value at index $index is not numeric")
                    val value = number.toDouble()
                    require(value.isFinite() && value % 1.0 == 0.0 && value in -128.0..255.0) {
                        "Byte value at index $index is out of range"
                    }
                    value.toInt().toByte()
                }
            }

            null -> {
                ByteArray(0)
            }

            else -> {
                toString().encodeToByteArray()
            }
        }

    private fun Map<String, Any?>.bytes(key: String): ByteArray = get(key).toBytes()

    private fun ByteArray.toHexString(): String = joinToString(separator = "") { byte -> "%02x".format(byte) }

    private val GBK = Charset.forName("GBK")
    private const val UTF8_BOM = "\uFEFF"
}
