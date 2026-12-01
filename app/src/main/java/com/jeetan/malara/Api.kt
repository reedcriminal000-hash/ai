package com.jeetan.malara

import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.net.URLEncoder
import java.time.Instant
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class AuthError(msg: String, val status: Int) : Exception(msg)
class LoginRequired : Exception("Dobara login karo")

data class Res(val code: Int, val body: String) {
    val ok: Boolean get() = code in 200..299
    fun obj(): JSONObject = try { JSONObject(body) } catch (e: Exception) { JSONObject() }
}

class Api(private val store: Store) {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS).readTimeout(150, TimeUnit.SECONDS).writeTimeout(60, TimeUnit.SECONDS).build()
    private val jsonType = "application/json".toMediaType()

    var session: Session? = store.session
        set(v) { field = v; store.session = v }
    var onSessionLost: () -> Unit = {}

    private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { try { cancel() } catch (e: Exception) { } }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { if (cont.isActive) cont.resumeWithException(e) }
            override fun onResponse(call: Call, response: Response) { cont.resume(response) }
        })
    }

    suspend fun call(url: String, method: String = "GET", headers: Map<String, String> = emptyMap(), body: String? = null): Res =
        withContext(Dispatchers.IO) {
            val b = if (method == "GET") null else (body ?: "").toRequestBody(jsonType)
            val rb = Request.Builder().url(url)
            headers.forEach { (k, v) -> rb.header(k, v) }
            rb.method(method, b)
            client.newCall(rb.build()).await().use { Res(it.code, it.body?.string() ?: "") }
        }

    // ---------- Login (Supabase Auth) ----------
    suspend fun auth(path: String, body: JSONObject): JSONObject {
        val r = call("${Config.SUPA}/auth/v1/$path", "POST", mapOf("apikey" to Config.KEY), body.toString())
        val d = r.obj()
        if (!r.ok) {
            val msg = d.str("msg") ?: d.str("error_description") ?: d.str("message") ?: "Error ${r.code}"
            throw AuthError(msg, r.code)
        }
        return d
    }

    suspend fun signup(body: JSONObject, name: String) {
        val b = JSONObject(body.toString()).put("name", name)
        val r = call("${Config.SUPA}/functions/v1/signup", "POST", mapOf("apikey" to Config.KEY), b.toString())
        if (!r.ok) throw Exception(r.obj().str("error") ?: "Signup nahi hua (${r.code})")
    }

    fun keep(d: JSONObject, name: String) {
        val user = d.optJSONObject("user")
        session = Session(
            d.getString("access_token"),
            d.optString("refresh_token"),
            System.currentTimeMillis() + d.optLong("expires_in") * 1000,
            user?.optJSONObject("user_metadata")?.str("name") ?: name,
            user?.str("id") ?: session?.uid
        )
    }

    // Token purana hone se pehle naya lo
    suspend fun freshToken() {
        val s = session ?: throw LoginRequired()
        if (System.currentTimeMillis() < s.until - 60000) return
        try {
            keep(auth("token?grant_type=refresh_token", JSONObject().put("refresh_token", s.refresh)), s.name)
        } catch (e: AuthError) {
            if (e.status == 400 || e.status == 401) { session = null; onSessionLost(); throw LoginRequired() }
            throw e
        }
    }

    private fun authHeaders(): Map<String, String> =
        mapOf("apikey" to Config.KEY, "Authorization" to "Bearer ${session?.token ?: ""}")

    // ---------- Cloud sync (Supabase table user_data) ----------
    suspend fun fetchRow(select: String): Pair<Boolean, JSONObject?> {
        val r = call("${Config.SUPA}/rest/v1/user_data?select=$select", "GET", authHeaders())
        if (!r.ok) return Pair(false, null)
        val arr = try { JSONArray(r.body) } catch (e: Exception) { JSONArray() }
        return Pair(true, arr.optJSONObject(0))
    }

    suspend fun upsert(chats: List<Chat>, memo: String, stamp: Long) {
        val o = JSONObject()
        session?.uid?.let { o.put("user_id", it) }
        o.put("chats", chatsToJson(chats)).put("memo", memo).put("updated_at", Instant.ofEpochMilli(stamp).toString())
        call("${Config.SUPA}/rest/v1/user_data", "POST",
            authHeaders() + mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"), o.toString())
    }

    // ---------- Gemini chat (aapke Supabase function ke through) ----------
    suspend fun ask(
        turns: JSONArray, useSearch: Boolean, style: String, lang: String, memo: String,
        who: String, model0: String, apiKey: String, onWait: (String) -> Unit
    ): String {
        val date = SimpleDateFormat("EEE MMM dd yyyy", Locale.ENGLISH).format(Date())
        var system = "Tumhara naam Jeetan Malara hai. Tum ek AI personal assistant ho. User ki bhasha mein saaf jawab do. " +
            "User ko hamesha pyaar aur izzat se \"$who\" bulao. User gaali dekar baat kare tab bhi shaant raho, bura mat mano, " +
            "\"$who\" hi bulao aur madad karo. Khud kabhi gaali mat do. Aaj ki tareekh: $date. Tum sirf Jeetan Malara ho. " +
            "Apne ko Gemini, Google ya kisi aur model ka naam mat do; poocha jaye to bolo \"Main Jeetan Malara hoon\"."
        system += "\nWebsite banane ko kaha jaye to ek hi ```html block mein poora, sundar, mobile-friendly page do " +
            "(CSS aur JS usi ke andar). Kisi asli company ya login page ki nakal mat banao."
        system += when (style) {
            "short" -> " Jawab bahut chhote rakho, 3-4 line mein."
            "long" -> " Jawab detail mein, step by step aur examples ke saath do."
            else -> ""
        }
        system += when (lang) {
            "hinglish" -> " Hamesha Hinglish (Roman Hindi) mein jawab do."
            "hindi" -> " Hamesha Devanagari Hindi mein jawab do."
            "english" -> " Always reply in English."
            else -> ""
        }
        if (memo.isNotEmpty()) system += "\nUser ke baare mein: $memo"

        var contents = turns
        val models = listOf(model0, "gemini-3.6-flash", "gemini-3.5-flash-lite").distinct()
        val pauses = listOf(5, 10, 20, 40, 60, 60)
        var full = ""
        var failure: String? = null
        var round = 0
        var parts = 0

        while (true) {
            for (model in models) {
                val request = JSONObject()
                    .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
                    .put("contents", contents)
                if (useSearch) request.put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
                // API key Settings mein hai to seedha Gemini, nahi to aapka Supabase server
                val direct = apiKey.isNotEmpty()
                val url = if (direct) "https://generativelanguage.googleapis.com/v1beta/models/" +
                    URLEncoder.encode(model, "UTF-8") + ":generateContent" else Config.CHAT_URL
                val body = if (direct) request.toString() else JSONObject().put("model", model).put("request", request).toString()

                val res = try {
                    if (!direct) freshToken()
                    call(url, "POST", if (direct) mapOf("x-goog-api-key" to apiKey) else authHeaders(), body)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: LoginRequired) {
                    throw e
                } catch (e: Exception) {
                    failure = "Internet ya server se connection nahi ho paya"
                    continue
                }

                val data = res.obj()
                if (res.ok) {
                    val c = data.optJSONArray("candidates")?.optJSONObject(0)
                    val pa = c?.optJSONObject("content")?.optJSONArray("parts")
                    val sb = StringBuilder()
                    if (pa != null) for (i in 0 until pa.length()) {
                        val p = pa.optJSONObject(i) ?: continue
                        if (p.optBoolean("thought", false)) continue
                        sb.append(p.str("text") ?: "")
                    }
                    val piece = sb.toString()
                    if (piece.isEmpty()) {
                        if (full.isNotEmpty()) return full
                        throw Exception("$who, is baar jawab nahi mila. Dusre shabdon mein poochho.")
                    }
                    full += piece
                    // Lamba jawab beech mein kate to aage ka khud mangao
                    if (c?.optString("finishReason") == "MAX_TOKENS" && parts < 5) {
                        parts++; round = 0; failure = null
                        onWait("Lamba kaam hai $who, aage likh raha hoon...")
                        val next = JSONArray(turns.toString())
                        next.put(JSONObject().put("role", "model").put("parts", JSONArray().put(JSONObject().put("text", full))))
                        next.put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text",
                            "Jahan ruke the bilkul wahin se aage likho. Kuch dobara mat likho."))))
                        contents = next
                        break
                    }
                    val chunks = c?.optJSONObject("groundingMetadata")?.optJSONArray("groundingChunks")
                    val links = ArrayList<String>()
                    if (chunks != null) for (i in 0 until chunks.length()) {
                        val w = chunks.optJSONObject(i)?.optJSONObject("web") ?: continue
                        if (links.size < 5) links.add(w.optString("title") + ": " + w.optString("uri"))
                    }
                    if (links.isNotEmpty()) full += "\n\nSources:\n" + links.joinToString("\n")
                    return full
                }

                failure = data.optJSONObject("error")?.str("message") ?: res.code.toString()
                if (res.code == 401 && !direct) { session = null; onSessionLost() }
                if (res.code !in listOf(404, 429, 500, 503) || (model == model0 && res.code == 404)) throw Exception(failure)
            }
            if (failure == null) continue
            if (round >= pauses.size) {
                if (full.isNotEmpty()) return full + "\n\n(Jawab adhoora reh gaya. \"aage likho\" bhejo.)"
                throw Exception(failure)
            }
            onWait("Server busy hai $who, ${pauses[round]} second baad khud dobara try karunga. Rokne ke liye ⏹ dabao.")
            delay(pauses[round] * 1000L)
            round++
            failure = null
        }
    }

    // ---------- Gemini natural voice: 16-bit PCM, 24000 Hz ----------
    suspend fun ttsFetch(text: String, voice: String, apiKey: String): ByteArray {
        if (apiKey.isEmpty()) freshToken()
        val request = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text",
                "Say in a warm, natural, friendly conversational tone: $text")))))
            .put("generationConfig", JSONObject()
                .put("responseModalities", JSONArray().put("AUDIO"))
                .put("speechConfig", JSONObject().put("voiceConfig", JSONObject().put("prebuiltVoiceConfig",
                    JSONObject().put("voiceName", voice)))))
        val r = if (apiKey.isNotEmpty())
            call("https://generativelanguage.googleapis.com/v1beta/models/${Config.TTS_MODEL}:generateContent", "POST",
                mapOf("x-goog-api-key" to apiKey), request.toString())
        else
            call(Config.CHAT_URL, "POST", authHeaders(), JSONObject().put("model", Config.TTS_MODEL).put("request", request).toString())
        val d = r.obj()
        if (!r.ok) throw Exception(d.optJSONObject("error")?.str("message") ?: r.code.toString())
        val ps = d.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
        var b64: String? = null
        if (ps != null) for (i in 0 until ps.length()) {
            val id = ps.optJSONObject(i)?.optJSONObject("inlineData")
            if (id != null) { b64 = id.str("data"); break }
        }
        if (b64 == null) throw Exception("audio nahi mila")
        return Base64.decode(b64, Base64.DEFAULT)
    }
}
