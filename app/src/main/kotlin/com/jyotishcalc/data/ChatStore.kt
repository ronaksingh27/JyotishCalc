package com.jyotishcalc.data

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One chat message. [fixed] marks built-in replies that never went to the model. */
data class ChatMessage(val fromUser: Boolean, val text: String, val fixed: Boolean = false)

/**
 * Per-chart chat history, encrypted with the same Keystore key as the charts and written atomically.
 * Kept short on purpose (last 40 messages): it is private, and the model only uses recent turns.
 */
class ChatStore(context: Context) {
    private val dir = File(context.filesDir, "chats").apply { mkdirs() }
    private fun file(profileId: String) = AtomicFile(File(dir, profileId.filter { it.isLetterOrDigit() || it == '-' } + ".bin"))

    @Synchronized
    fun load(profileId: String): List<ChatMessage> {
        val f = file(profileId)
        if (!f.baseFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(String(Crypto.decrypt(f.readFully()), Charsets.UTF_8))
            List(arr.length()) { i ->
                arr.getJSONObject(i).let { ChatMessage(it.getBoolean("u"), it.getString("t"), it.optBoolean("f")) }
            }
        }.getOrElse { emptyList() }
    }

    @Synchronized
    fun save(profileId: String, messages: List<ChatMessage>) {
        val arr = JSONArray()
        messages.takeLast(40).forEach { arr.put(JSONObject().put("u", it.fromUser).put("t", it.text).put("f", it.fixed)) }
        val f = file(profileId)
        val out = f.startWrite()
        try {
            out.write(Crypto.encrypt(arr.toString().toByteArray(Charsets.UTF_8)))
            f.finishWrite(out)
        } catch (e: Exception) {
            f.failWrite(out)
            throw e
        }
    }

    @Synchronized
    fun delete(profileId: String) {
        file(profileId).delete()
    }
}
