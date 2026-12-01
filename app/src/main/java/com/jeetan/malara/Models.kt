package com.jeetan.malara

import org.json.JSONArray
import org.json.JSONObject

data class Msg(val role: String, val text: String, val image: String? = null, val prompt: String? = null)
data class Chat(val id: Long, val title: String? = null, val msgs: List<Msg> = emptyList())
data class Session(val token: String, val refresh: String, val until: Long, val name: String, val uid: String?)
data class Cfg(
    val style: String = "normal",
    val lang: String = "auto",
    val size: Int = 15,
    val voice: String = "g:Kore",
    val rate: Double = 1.0,
    val pitch: Double = 1.0,
    val key: String = "",
    val model: String = Config.DEFAULT_MODEL
)
data class Attach(val name: String, val part: JSONObject)
data class UserData(val chats: List<Chat>, val memo: String, val at: Long)

fun JSONObject.str(k: String): String? {
    if (!has(k) || isNull(k)) return null
    val s = optString(k)
    return if (s.isEmpty()) null else s
}

// Website ke saath same JSON format, taaki cloud (user_data table) dono jagah chale.
fun Msg.toJson(): JSONObject {
    val o = JSONObject().put("role", role).put("text", text)
    if (image != null) o.put("image", image)
    if (prompt != null) o.put("prompt", prompt)
    return o
}

fun Chat.toJson(): JSONObject {
    val arr = JSONArray()
    msgs.forEach { arr.put(it.toJson()) }
    val o = JSONObject().put("id", id).put("msgs", arr)
    if (title != null) o.put("title", title)
    return o
}

fun chatsToJson(list: List<Chat>): JSONArray {
    val arr = JSONArray()
    list.forEach { arr.put(it.toJson()) }
    return arr
}

fun chatsFromJson(a: JSONArray?): List<Chat> {
    if (a == null) return emptyList()
    val out = ArrayList<Chat>()
    for (i in 0 until a.length()) {
        val o = a.optJSONObject(i) ?: continue
        val ms = ArrayList<Msg>()
        val ma = o.optJSONArray("msgs")
        if (ma != null) {
            for (j in 0 until ma.length()) {
                val m = ma.optJSONObject(j) ?: continue
                ms.add(Msg(m.str("role") ?: "user", if (m.isNull("text")) "" else m.optString("text", ""), m.str("image"), m.str("prompt")))
            }
        }
        out.add(Chat(o.optLong("id", System.currentTimeMillis() + i), o.str("title"), ms))
    }
    return out
}
