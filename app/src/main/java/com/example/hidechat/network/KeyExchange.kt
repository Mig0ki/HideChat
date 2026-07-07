package com.example.hidechat.network

import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonObject
import java.io.BufferedReader
import java.io.PrintWriter
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

object KeyExchange {
    private val gson = Gson()

    private fun ecKeyPair() = KeyPairGenerator.getInstance("EC")
        .apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

    private fun hmac(key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(data)

    private fun aesGcmEncrypt(key: ByteArray, data: ByteArray): String {
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c  = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        return Base64.getEncoder().encodeToString(iv + c.doFinal(data))
    }

    private fun aesGcmDecrypt(key: ByteArray, encoded: String): ByteArray {
        val b = Base64.getDecoder().decode(encoded)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, b.copyOfRange(0, 12)))
        return c.doFinal(b.copyOfRange(12, b.size))
    }

    private fun b64(b: ByteArray): String  = Base64.getEncoder().encodeToString(b)
    private fun deb64(s: String): ByteArray = Base64.getDecoder().decode(s)

    private fun deriveKeys(z: ByteArray, password: String?, roomId: String): Pair<ByteArray, ByteArray> {
        val pw = password?.toByteArray(Charsets.UTF_8) ?: ByteArray(0)
        val md = MessageDigest.getInstance("SHA-256")
        val base = md.digest(z + pw + roomId.toByteArray(Charsets.UTF_8) + "hidechat-v1".toByteArray())
        return Pair(md.digest(base + byteArrayOf(1)), md.digest(base + byteArrayOf(2)))
    }

    fun serverHandshake(
        reader: BufferedReader, writer: PrintWriter,
        roomId: String, password: String?, groupKey: ByteArray
    ): Boolean = runCatching {
        val m1 = gson.fromJson(reader.readLine() ?: return false, JsonObject::class.java)
        val cPubBytes = deb64(m1.get("pub").asString)
        val cPub = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(cPubBytes))

        val sKP = ecKeyPair()
        val sPubBytes = sKP.public.encoded
        val z = KeyAgreement.getInstance("ECDH")
            .also { it.init(sKP.private); it.doPhase(cPub, true) }.generateSecret()
        val (linkKey, confirmKey) = deriveKeys(z, password, roomId)
        val transcript = cPubBytes + sPubBytes
        writer.println(gson.toJson(JsonObject().apply {
            addProperty("pub",     b64(sPubBytes))
            addProperty("confirm", b64(hmac(confirmKey, "server".toByteArray() + transcript)))
        }))

        val m3 = gson.fromJson(reader.readLine() ?: return false, JsonObject::class.java)
        if (!MessageDigest.isEqual(
                deb64(m3.get("confirm").asString),
                hmac(confirmKey, "client".toByteArray() + transcript)))
            return false

        writer.println(gson.toJson(JsonObject().apply {
            addProperty("data", aesGcmEncrypt(linkKey, groupKey))
        }))
        true
    }.getOrElse { Log.e("KEY_EXCHANGE", "[S] ${it.message}"); false }

    fun clientHandshake(
        reader: BufferedReader, writer: PrintWriter,
        roomId: String, password: String?
    ): ByteArray? = runCatching {
        val cKP = ecKeyPair()
        val cPubBytes = cKP.public.encoded
        writer.println(gson.toJson(JsonObject().apply { addProperty("pub", b64(cPubBytes)) }))

        val m2 = gson.fromJson(reader.readLine() ?: return null, JsonObject::class.java)
        val sPubBytes = deb64(m2.get("pub").asString)
        val sPub = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(sPubBytes))
        val z = KeyAgreement.getInstance("ECDH")
            .also { it.init(cKP.private); it.doPhase(sPub, true) }.generateSecret()
        val (linkKey, confirmKey) = deriveKeys(z, password, roomId)
        val transcript = cPubBytes + sPubBytes
        if (!MessageDigest.isEqual(
                deb64(m2.get("confirm").asString),
                hmac(confirmKey, "server".toByteArray() + transcript)))
            return null

        writer.println(gson.toJson(JsonObject().apply {
            addProperty("confirm", b64(hmac(confirmKey, "client".toByteArray() + transcript)))
        }))

        val m4 = gson.fromJson(reader.readLine() ?: return null, JsonObject::class.java)
        aesGcmDecrypt(linkKey, m4.get("data").asString)
    }.getOrElse { Log.e("KEY_EXCHANGE", "[C] ${it.message}"); null }
}
