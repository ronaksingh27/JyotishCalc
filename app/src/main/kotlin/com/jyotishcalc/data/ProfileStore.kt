package com.jyotishcalc.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.util.Log
import com.jyotishcalc.engine.BirthData
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class Profile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val localDateTime: LocalDateTime,
    val zoneId: String,
    val latitude: Double,
    val longitude: Double,
    val placeName: String,
    val utcOffsetOverrideMinutes: Int? = null,
) {
    fun toBirthData() = BirthData(
        name, localDateTime, ZoneId.of(zoneId), latitude, longitude, placeName, utcOffsetOverrideMinutes,
    )

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("dt", localDateTime.toString()).put("zone", zoneId)
        .put("lat", latitude).put("lon", longitude).put("place", placeName)
        .apply { utcOffsetOverrideMinutes?.let { put("offset", it) } }

    companion object {
        fun fromJson(o: JSONObject) = Profile(
            id = o.getString("id"), name = o.getString("name"),
            localDateTime = LocalDateTime.parse(o.getString("dt")), zoneId = o.getString("zone"),
            latitude = o.getDouble("lat"), longitude = o.getDouble("lon"), placeName = o.optString("place"),
            utcOffsetOverrideMinutes = if (o.has("offset")) o.getInt("offset") else null,
        )
    }
}

/**
 * Saved charts, encrypted at rest with AES-256-GCM. The key lives in the Android Keystore
 * (hardware-backed where available) and never leaves it. Writes are atomic, so a crash or
 * power loss mid-save can never corrupt the file.
 */
class ProfileStore(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "profiles.bin"))

    @Synchronized
    fun load(): List<Profile> {
        if (!file.baseFile.exists()) return emptyList()
        return try {
            val json = String(Crypto.decrypt(file.readFully()), Charsets.UTF_8)
            val arr = JSONArray(json)
            List(arr.length()) { Profile.fromJson(arr.getJSONObject(it)) }
        } catch (e: Exception) {
            // Unreadable (e.g. keystore reset): keep the file for diagnosis, start fresh.
            Log.e("ProfileStore", "Could not read profiles", e)
            file.baseFile.renameTo(File(file.baseFile.parentFile, "profiles.unreadable.${System.currentTimeMillis()}"))
            emptyList()
        }
    }

    @Synchronized
    fun save(profiles: List<Profile>) {
        val arr = JSONArray().apply { profiles.forEach { put(it.toJson()) } }
        val blob = Crypto.encrypt(arr.toString().toByteArray(Charsets.UTF_8))
        val out = file.startWrite()
        try {
            out.write(blob)
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
    }
}

internal object Crypto {
    private const val ALIAS = "jyotish_profiles_v1"
    private const val TRANSFORM = "AES/GCM/NoPadding"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    /** Layout: [ivLength:1][iv][ciphertext+tag]. */
    fun encrypt(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance(TRANSFORM)
        c.init(Cipher.ENCRYPT_MODE, key())
        val iv = c.iv
        return byteArrayOf(iv.size.toByte()) + iv + c.doFinal(plain)
    }

    fun decrypt(blob: ByteArray): ByteArray {
        val ivLen = blob[0].toInt()
        val c = Cipher.getInstance(TRANSFORM)
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, blob, 1, ivLen))
        return c.doFinal(blob, 1 + ivLen, blob.size - 1 - ivLen)
    }
}
