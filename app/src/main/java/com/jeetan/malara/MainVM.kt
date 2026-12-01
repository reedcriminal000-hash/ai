package com.jeetan.malara

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil.ImageLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import kotlin.random.Random

class PopState(
    val title: String,
    val text: String = "",
    val input: String? = null,
    val ok: String = "Theek hai",
    val cancel: String? = null,
    val onOk: (String) -> Unit
)

class MainVM(private val app: Application) : AndroidViewModel(app) {
    val store = Store(app)
    val api = Api(store)

    var cfg by mutableStateOf(store.cfg)
    var session by mutableStateOf<Session?>(api.session)
    var chats by mutableStateOf<List<Chat>>(emptyList())
    var currentId by mutableStateOf(0L)
    var memo by mutableStateOf("")
    var speakOn by mutableStateOf(store.speakOn)
    var mode by mutableStateOf("")
    var input by mutableStateOf("")
    var attached by mutableStateOf<Attach?>(null)
    var loading by mutableStateOf(false)
    var waitText by mutableStateOf("")
    var pending by mutableStateOf<Msg?>(null)
    var transient by mutableStateOf<String?>(null)
    var loginError by mutableStateOf("")
    var pop by mutableStateOf<PopState?>(null)

    val speaker = Speaker(app, api) { cfg.key }
    val imageLoader: ImageLoader = ImageLoader.Builder(app).okHttpClient(api.client).build()
    val toasts = MutableSharedFlow<String>(extraBufferCapacity = 8)

    private var uid: String? = store.uid
    private var stamp = 0L
    private var job: Job? = null
    private var pushJob: Job? = null

    init {
        api.onSessionLost = { session = null }
        val id = uid
        if (api.session != null && id != null) loadUser(id) else resetBlank()
    }

    val current: Chat get() = chats.firstOrNull { it.id == currentId } ?: chats.first()

    private fun blank() = Chat(System.currentTimeMillis())
    private fun resetBlank() { chats = listOf(blank()); currentId = chats[0].id }
    fun toast(s: String) { toasts.tryEmit(s) }
    fun callName(): String = session?.name?.let { "$it papa" } ?: "papa"

    fun placeholder(): String = when (mode) {
        "image" -> "Kaisi photo chahiye?"
        "site" -> "Kaisi website chahiye?"
        "search" -> "Internet par kya dhoondhna hai?"
        else -> "Kuch bhi poochho ${callName()}..."
    }

    fun setMode(next: String) { mode = if (mode == next) "" else next }

    // ---------- save + cloud ----------
    private fun updateChat(id: Long, f: (Chat) -> Chat) { chats = chats.map { if (it.id == id) f(it) else it } }

    private fun loadUser(id: String) {
        val d = store.loadUser(id)
        chats = if (d != null && d.chats.isNotEmpty()) d.chats else listOf(blank())
        currentId = chats[0].id
        memo = d?.memo ?: ""
        stamp = d?.at ?: 0L
        transient = null
    }

    private fun persist() {
        val id = uid
        if (api.session == null || id == null) return   // logout ke baad khali chat se data mat bigaado
        stamp = System.currentTimeMillis()
        store.saveUser(id, chats.take(30), memo, stamp)
        push()
    }

    private fun push() {
        pushJob?.cancel()
        pushJob = viewModelScope.launch { delay(1500); pushNow() }
    }

    private suspend fun pushNow() {
        if (api.session == null || stamp == 0L) return
        try {
            api.freshToken()
            val (_, row) = api.fetchRow("updated_at")
            val cloudAt = row?.str("updated_at")?.let { parseTime(it) } ?: 0L
            // Dusre device par naya data ho to usse purane data se mat dabao
            if (row != null && cloudAt > stamp) { pull(); return }
            api.upsert(chats.take(30), memo, stamp)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) { }
    }

    fun pull() {
        val id = uid
        if (api.session == null || id == null || loading) return
        viewModelScope.launch {
            try {
                api.freshToken()
                val (ok, row) = api.fetchRow("chats,memo,updated_at")
                if (!ok) return@launch
                val at = row?.str("updated_at")?.let { parseTime(it) } ?: 0L
                if (row != null && at > stamp) {
                    val cl = chatsFromJson(row.optJSONArray("chats"))
                    chats = if (cl.isEmpty()) listOf(blank()) else cl
                    currentId = chats[0].id
                    memo = row.str("memo") ?: ""
                    stamp = at
                    transient = null
                    store.saveUser(id, chats, memo, at)
                } else if (stamp > at) pushNow()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { }
        }
    }

    fun onForeground() { pull() }
    fun onBackground() { viewModelScope.launch { pushNow() } }

    // ---------- login ----------
    fun login(nameRaw: String, pass: String, signup: Boolean) {
        val name = nameRaw.trim().replace(Regex("\\s+"), " ")
        if (!Regex("^[A-Za-z][A-Za-z0-9 ]{1,19}$").matches(name)) { loginError = "Naam English akshar mein likho (2 se 20)"; return }
        if (pass.length < 6) { loginError = "Password kam se kam 6 akshar ka rakho"; return }
        val id = name.lowercase().replace(' ', '.')
        val body = JSONObject().put("email", id + "@" + Config.EMAIL_DOMAIN).put("password", pass)
        loginError = "Check ho raha hai..."
        viewModelScope.launch {
            try {
                if (signup) api.signup(body, name)
                val data = api.auth("token?grant_type=password", body)
                api.keep(data, name)
                uid = id; store.uid = id
                loadUser(id)
                session = api.session
                loginError = ""
                toast("Swagat hai ${callName()}!")
                pull()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val m = e.message ?: ""
                loginError = when {
                    Regex("already registered", RegexOption.IGNORE_CASE).containsMatchIn(m) -> "Ye naam pehle se liya hua hai. Login karo ya dusra naam likho."
                    Regex("invalid login", RegexOption.IGNORE_CASE).containsMatchIn(m) -> "Naam ya password galat hai"
                    Regex("rate limit", RegexOption.IGNORE_CASE).containsMatchIn(m) -> "Thodi der baad try karo"
                    e is java.io.IOException -> "Internet check karo"
                    else -> m
                }
            }
        }
    }

    fun logout() {
        if (loading) return
        pop = PopState("Logout karna hai?", "Aapki chats aur yaad saved rahengi. Dobara login karoge to wapas mil jayengi.",
            ok = "Logout", cancel = "Raho") {
            viewModelScope.launch {
                pushNow()   // logout se pehle cloud mein save
                speaker.stop()
                api.session = null; session = null
                resetBlank(); memo = ""; transient = null; input = ""; attached = null
            }
        }
    }

    // ---------- chats ----------
    fun newChat() {
        if (loading) return
        if (current.msgs.isNotEmpty()) {
            val c = blank()
            chats = listOf(c) + chats
            currentId = c.id
            persist()
        }
        transient = null
    }

    fun selectChat(c: Chat) { if (loading) return; currentId = c.id; transient = null }

    fun renameChat(c: Chat) {
        pop = PopState("Chat ka naam", input = chatTitle(c), ok = "Save", cancel = "Raho") { t ->
            updateChat(c.id) { it.copy(title = t.trim().take(40)) }; persist()
        }
    }

    fun deleteChat(c: Chat) {
        if (loading) return
        pop = PopState("Chat mitani hai?", "Ye chat hamesha ke liye hat jayegi.", ok = "Mita do", cancel = "Raho") {
            var l = chats.filter { x -> x.id != c.id }
            if (l.isEmpty()) l = listOf(blank())
            chats = l
            if (c.id == currentId) currentId = l[0].id
            transient = null
            persist()
        }
    }

    fun clearChat() {
        if (loading || current.msgs.isEmpty()) return
        pop = PopState("Chat saaf karein?", "Is chat ke saare message hat jayenge.", ok = "Saaf karo", cancel = "Raho") {
            updateChat(currentId) { it.copy(msgs = emptyList()) }; transient = null; persist()
        }
    }

    fun exportChat() {
        val c = current
        if (c.msgs.isEmpty()) { toast("Abhi chat khali hai"); return }
        val txt = c.msgs.joinToString("\n\n---\n\n") { (if (it.role == "user") "Aap" else "Jeetan Malara") + ":\n" + it.text }
        toast(if (saveDownload(app, "jeetan-malara-chat.txt", "text/plain", txt.toByteArray())) "Downloads mein save ho gaya" else "Save nahi hua")
    }

    // ---------- settings ----------
    fun setCfg(c: Cfg) { cfg = c; store.cfg = c }

    fun saveSettings(key: String, model: String, memoNew: String) {
        setCfg(cfg.copy(key = key.trim(), model = model.trim().ifEmpty { Config.DEFAULT_MODEL }))
        memo = memoNew.trim()
        persist()
    }

    fun toggleSpeak() { speakOn = !speakOn; store.speakOn = speakOn; if (!speakOn) speaker.stop() }
    fun speak(text: String) { speaker.speak(viewModelScope, text, cfg.voice, cfg.rate.toFloat(), cfg.pitch.toFloat()) { toast(it) } }

    // ---------- file attach ----------
    fun attachFile(uri: Uri) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                try {
                    val cr = app.contentResolver
                    var name = "file"
                    var size = 0L
                    cr.query(uri, null, null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val s = c.getColumnIndex(OpenableColumns.SIZE)
                            if (i >= 0) name = c.getString(i) ?: "file"
                            if (s >= 0 && !c.isNull(s)) size = c.getLong(s)
                        }
                    }
                    if (size > 8_000_000L) return@withContext "big"
                    val bytes = cr.openInputStream(uri)!!.use { it.readBytes() }
                    if (bytes.size > 8_000_000) return@withContext "big"
                    val t = cr.getType(uri) ?: ""
                    val type = if (t.startsWith("image/") || t == "application/pdf") t else "text/plain"
                    Attach(name, JSONObject().put("inline_data", JSONObject()
                        .put("mime_type", type).put("data", Base64.encodeToString(bytes, Base64.NO_WRAP))))
                } catch (e: Exception) { null }
            }
            when (res) {
                is Attach -> attached = res
                "big" -> toast("File 8 MB se chhoti honi chahiye")
                else -> toast("File nahi khuli")
            }
        }
    }

    fun clearFile() { attached = null }

    // ---------- send ----------
    fun submit() {
        if (loading) { job?.cancel(); return }
        val file = attached
        val text = input.trim().ifEmpty { if (file != null) "Is file ko samjhao" else "" }
        if (text.isEmpty()) return
        if (api.session == null) return
        transient = null
        val chat = current
        val useFile = if (mode == "image") null else file
        val mine = Msg("user", text + (if (useFile != null) "\n📎 " + useFile.name else ""))
        input = ""

        if (mode == "image") {
            val url = "https://image.pollinations.ai/prompt/" + URLEncoder.encode(text, "UTF-8").replace("+", "%20") +
                "?width=1024&height=1024&safe=true&seed=" + Random.nextInt(1_000_000)
            val reply = Msg("model", "Ye lo ${callName()}:", url, text)
            updateChat(chat.id) { it.copy(msgs = it.msgs + mine + reply) }
            persist()
            return
        }

        pending = mine
        loading = true
        waitText = "Soch raha hoon ${callName()}..."
        val turns = JSONArray()
        chat.msgs.takeLast(20).forEach {
            turns.put(JSONObject().put("role", it.role).put("parts", JSONArray().put(JSONObject().put("text", it.text))))
        }
        val prompt = if (mode == "site") "Is website ka poora HTML banao: $text" else text
        val parts = JSONArray().put(JSONObject().put("text", prompt))
        if (useFile != null) parts.put(useFile.part)
        turns.put(JSONObject().put("role", "user").put("parts", parts))
        val search = mode == "search"
        val c = cfg
        val who = callName()

        job = viewModelScope.launch {
            try {
                val reply = Msg("model", api.ask(turns, search, c.style, c.lang, memo, who, c.model, c.key) { waitText = it })
                updateChat(chat.id) { it.copy(msgs = it.msgs + mine + reply) }
                persist()
                attached = null
                if (speakOn) speak(reply.text)
            } catch (e: CancellationException) {
                transient = "Rok diya $who."
                input = text   // message input mein wapas
            } catch (e: Exception) {
                transient = "Error: " + (e.message ?: "kuch gadbad hui")
                input = text
            } finally {
                pending = null
                loading = false
            }
        }
    }

    fun regenerate() {
        if (loading) return
        val c = current
        val last = c.msgs.getOrNull(c.msgs.size - 2)
        if (last == null || last.role != "user") return
        updateChat(c.id) { it.copy(msgs = it.msgs.dropLast(2)) }
        persist()
        input = last.text.replace(Regex("\\n📎 .*$"), "")
        submit()
    }

    override fun onCleared() { speaker.stop(); super.onCleared() }
}
