package com.nexora.jarvis.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Small encrypted, device-local store. Nothing is synced or uploaded by this class.
 * If the Android Keystore key is unavailable (for example after a device restore),
 * reads fail closed and the app can continue with an empty local history.
 */
class LocalDataVault(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    data class Memory(val id: String, val text: String, val updatedAt: Long)

    @Synchronized
    fun loadConversation(): List<AiMessage> = readState().optJSONArray(KEY_CONVERSATION)
        ?.let { array ->
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val role = runCatching { AiRole.valueOf(item.optString("role")) }.getOrNull()
                    ?: return@mapNotNull null
                if (role == AiRole.SYSTEM) return@mapNotNull null
                val text = item.optString("content").take(MAX_MESSAGE_CHARS)
                if (text.isBlank()) null else AiMessage(role, text)
            }
        }.orEmpty().takeLast(MAX_HISTORY_MESSAGES)

    @Synchronized
    fun saveConversation(messages: List<AiMessage>) {
        val bounded = messages.asSequence()
            .filter { it.role != AiRole.SYSTEM && it.content.isNotBlank() }
            .map { it.copy(content = it.content.trim().take(MAX_MESSAGE_CHARS)) }
            .toList()
            .takeLast(MAX_HISTORY_MESSAGES)
        val array = JSONArray()
        bounded.forEach { array.put(JSONObject().put("role", it.role.name).put("content", it.content)) }
        val state = readState().put(KEY_CONVERSATION, array)
        writeState(state)
    }

    @Synchronized
    fun memories(): List<Memory> {
        val array = readState().optJSONArray(KEY_MEMORIES) ?: JSONArray()
        return (0 until array.length()).mapNotNull { i ->
            val item = array.optJSONObject(i) ?: return@mapNotNull null
            val id = item.optString("id")
            val text = item.optString("text").trim().take(MAX_MEMORY_CHARS)
            if (id.isBlank() || text.isBlank()) null
            else Memory(id, text, item.optLong("updated_at"))
        }.take(MAX_MEMORIES)
    }

    @Synchronized
    fun addMemory(text: String): Memory? {
        val clean = text.trim().take(MAX_MEMORY_CHARS)
        if (clean.isBlank()) return null
        val all = memories().toMutableList()
        if (all.size >= MAX_MEMORIES) return null
        if (all.any { it.text.equals(clean, ignoreCase = true) }) return null
        val item = Memory(UUID.randomUUID().toString(), clean, System.currentTimeMillis())
        all.add(item)
        return if (writeMemories(all)) item else null
    }

    @Synchronized
    fun updateMemory(id: String, text: String): Boolean {
        val clean = text.trim().take(MAX_MEMORY_CHARS)
        if (clean.isBlank()) return false
        val all = memories().toMutableList()
        val index = all.indexOfFirst { it.id == id }
        if (index < 0) return false
        if (all.any { it.id != id && it.text.equals(clean, ignoreCase = true) }) return false
        all[index] = all[index].copy(text = clean, updatedAt = System.currentTimeMillis())
        return writeMemories(all)
    }

    @Synchronized
    fun deleteMemory(id: String): Boolean {
        val all = memories().toMutableList()
        val removed = all.removeAll { it.id == id }
        return removed && writeMemories(all)
    }

    @Synchronized
    fun saveStudyContext(snapshot: JSONObject): Boolean {
        if (snapshot.optInt("schema_version") != 1) return false
        val generatedAt = snapshot.optLong("generated_at_ms")
        val now = System.currentTimeMillis()
        if (generatedAt <= 0L || generatedAt > now + 5 * 60 * 1000L || now - generatedAt > STUDY_CONTEXT_MAX_AGE_MS) return false
        if (snapshot.toString().length > MAX_STUDY_CONTEXT_CHARS) return false
        val safe = JSONObject()
            .put("schema_version", 1)
            .put("generated_at_ms", generatedAt)
        val focus = snapshot.optJSONObject("focus") ?: JSONObject()
        safe.put("focus", JSONObject()
            .put("active", focus.optBoolean("active"))
            .put("title", focus.optString("title").take(160))
            .put("detail", focus.optString("detail").take(240))
            .put("kind", focus.optString("kind").take(40)))
        val timetable = snapshot.optJSONObject("timetable") ?: JSONObject()
        val windows = JSONArray()
        val sourceWindows = timetable.optJSONArray("windows") ?: JSONArray()
        for (i in 0 until minOf(sourceWindows.length(), 12)) {
            val item = sourceWindows.optJSONObject(i) ?: continue
            val start = item.optInt("start_minute", -1)
            val end = item.optInt("end_minute", -1)
            if (start in 0..1439 && end in 1..1440 && end > start) {
                windows.put(JSONObject().put("start_minute", start).put("end_minute", end))
            }
        }
        safe.put("timetable", JSONObject()
            .put("day_type", timetable.optString("day_type").take(20))
            .put("current_minute", timetable.optInt("current_minute", -1))
            .put("windows", windows))
        val missions = JSONArray()
        val sourceMissions = snapshot.optJSONArray("missions") ?: JSONArray()
        for (i in 0 until minOf(sourceMissions.length(), 15)) {
            val item = sourceMissions.optJSONObject(i) ?: continue
            val title = item.optString("title").trim().take(160)
            if (title.isNotBlank()) missions.put(JSONObject()
                .put("title", title)
                .put("priority", item.optString("priority").take(20))
                .put("due_ymd", item.optInt("due_ymd"))
                .put("planned_day_ymd", item.optInt("planned_day_ymd"))
                .put("planned_window_minute", item.optInt("planned_window_minute", -1)))
        }
        safe.put("missions", missions)
        val progress = snapshot.optJSONObject("progress") ?: JSONObject()
        safe.put("progress", JSONObject()
            .put("completed_focus_sessions_today", progress.optLong("completed_focus_sessions_today").coerceAtLeast(0))
            .put("focus_seconds_today", progress.optLong("focus_seconds_today").coerceAtLeast(0))
            .put("protected_seconds_today", progress.optLong("protected_seconds_today").coerceAtLeast(0))
            .put("completed_missions_today", progress.optLong("completed_missions_today").coerceAtLeast(0)))
        return writeState(readState().put(KEY_STUDY_CONTEXT, safe))
    }

    @Synchronized
    fun setStudyContextSharingEnabled(enabled: Boolean): Boolean =
        writeState(readState().put(KEY_STUDY_CONTEXT_SHARING, enabled))

    @Synchronized
    fun isStudyContextSharingEnabled(): Boolean =
        readState().optBoolean(KEY_STUDY_CONTEXT_SHARING, false)

    @Synchronized
    fun clearStudyContext(): Boolean {
        val state = readState()
        state.remove(KEY_STUDY_CONTEXT)
        return writeState(state)
    }

    @Synchronized
    fun studyContextForPrompt(): String? {
        if (!isStudyContextSharingEnabled()) return null
        val context = readState().optJSONObject(KEY_STUDY_CONTEXT) ?: return null
        val generatedAt = context.optLong("generated_at_ms")
        val age = System.currentTimeMillis() - generatedAt
        if (generatedAt <= 0L || age < 0L || age > STUDY_CONTEXT_MAX_AGE_MS) return null
        return context.toString().take(MAX_STUDY_CONTEXT_CHARS)
    }

    @Synchronized
    fun appendActionAudit(planTitle: String, outcome: String, completedSteps: Int): Boolean {
        val safeTitle = planTitle.trim().take(100)
        val safeOutcome = outcome.trim().take(40)
        if (safeTitle.isBlank() || safeOutcome.isBlank()) return false
        val state = readState()
        val old = state.optJSONArray(KEY_ACTION_AUDIT) ?: JSONArray()
        val next = JSONArray()
        for (i in (old.length() - 49).coerceAtLeast(0) until old.length()) {
            old.optJSONObject(i)?.let(next::put)
        }
        next.put(JSONObject()
            .put("at", System.currentTimeMillis())
            .put("plan", safeTitle)
            .put("outcome", safeOutcome)
            .put("completed_steps", completedSteps.coerceIn(0, 5)))
        return writeState(state.put(KEY_ACTION_AUDIT, next))
    }

    @Synchronized
    fun recentActionAudit(): List<String> {
        val array = readState().optJSONArray(KEY_ACTION_AUDIT) ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val item = array.optJSONObject(i) ?: return@mapNotNull null
            val title = item.optString("plan").take(100)
            val outcome = item.optString("outcome").take(40)
            val steps = item.optInt("completed_steps").coerceIn(0, 5)
            if (title.isBlank() || outcome.isBlank()) null
            else "$outcome · $title · $steps steps"
        }.takeLast(10).reversed()
    }

    @Synchronized
    fun clearConversation() {
        writeState(readState().put(KEY_CONVERSATION, JSONArray()))
    }

    private fun writeMemories(memories: List<Memory>): Boolean {
        val array = JSONArray()
        memories.take(MAX_MEMORIES).forEach {
            array.put(JSONObject().put("id", it.id).put("text", it.text).put("updated_at", it.updatedAt))
        }
        return writeState(readState().put(KEY_MEMORIES, array))
    }

    private fun readState(): JSONObject {
        val encoded = prefs.getString(STATE, null) ?: return JSONObject()
        return runCatching {
            val packed = Base64.decode(encoded, Base64.NO_WRAP)
            require(packed.size > GCM_IV_BYTES)
            val iv = packed.copyOfRange(0, GCM_IV_BYTES)
            val cipherText = packed.copyOfRange(GCM_IV_BYTES, packed.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            JSONObject(String(cipher.doFinal(cipherText), Charsets.UTF_8))
        }.getOrElse { JSONObject() }
    }

    private fun writeState(state: JSONObject): Boolean {
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getKey())
            val encrypted = cipher.doFinal(state.toString().toByteArray(Charsets.UTF_8))
            val packed = cipher.iv + encrypted
            prefs.edit().putString(STATE, Base64.encodeToString(packed, Base64.NO_WRAP)).commit()
        }.getOrDefault(false)
    }

    private fun getKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    companion object {
        const val MAX_MEMORIES = 30
        const val MAX_MEMORY_CHARS = 240
        const val MAX_HISTORY_MESSAGES = 40
        const val MAX_MESSAGE_CHARS = 8_000
        private const val PREFS = "jarvis_private_local_data"
        private const val STATE = "encrypted_state_v1"
        private const val KEY_CONVERSATION = "conversation"
        private const val KEY_MEMORIES = "memories"
        private const val KEY_STUDY_CONTEXT = "holdfast_study_context"
        private const val KEY_ACTION_AUDIT = "action_audit"
        private const val KEY_STUDY_CONTEXT_SHARING = "holdfast_context_sharing"
        private const val MAX_STUDY_CONTEXT_CHARS = 8_000
        private const val STUDY_CONTEXT_MAX_AGE_MS = 12 * 60 * 60 * 1000L
        private const val KEY_ALIAS = "jarvis_local_vault_v1"
        private const val ANDROID_KEY_STORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
    }
}
