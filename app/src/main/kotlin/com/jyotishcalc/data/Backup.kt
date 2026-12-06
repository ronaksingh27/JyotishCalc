package com.jyotishcalc.data

import org.json.JSONArray
import org.json.JSONObject
import java.security.GeneralSecurityException
import java.time.ZoneId

class BackupException(message: String) : Exception(message)

/**
 * Backup file = {"schema":"jyotishcalc.backup/1","profiles":[…]} as readable JSON,
 * or the same bytes wrapped by [BackupCrypto] when the user sets a password.
 */
object Backup {
    private const val SCHEMA = "jyotishcalc.backup/1"

    fun encode(profiles: List<Profile>, password: String?): ByteArray {
        val json = JSONObject()
            .put("schema", SCHEMA)
            .put("profiles", JSONArray().apply { profiles.forEach { put(it.toJson()) } })
            .toString(2)
            .toByteArray(Charsets.UTF_8)
        return if (password.isNullOrEmpty()) json else BackupCrypto.encrypt(json, password.toCharArray())
    }

    fun isEncrypted(bytes: ByteArray) = BackupCrypto.isEncrypted(bytes)

    /** Returns the valid profiles in the file; malformed entries are skipped, not fatal. */
    fun decode(bytes: ByteArray, password: String?): List<Profile> {
        val plain = if (isEncrypted(bytes)) {
            try {
                BackupCrypto.decrypt(bytes, (password ?: "").toCharArray())
            } catch (e: GeneralSecurityException) {
                throw BackupException("Wrong password, or the file is damaged.")
            }
        } else bytes
        val root = try {
            JSONObject(String(plain, Charsets.UTF_8))
        } catch (e: Exception) {
            throw BackupException("This isn't a Jyotish Calc backup file.")
        }
        if (!root.optString("schema").startsWith("jyotishcalc.backup/")) {
            throw BackupException("This isn't a Jyotish Calc backup file.")
        }
        val arr = root.optJSONArray("profiles") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            runCatching {
                Profile.fromJson(arr.getJSONObject(i)).also {
                    ZoneId.of(it.zoneId)
                    require(it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0)
                }
            }.getOrNull()
        }
    }
}
