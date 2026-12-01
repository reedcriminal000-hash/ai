package com.jeetan.malara

import android.content.Context
import org.json.JSONObject

// Phone ki local saving (website ke localStorage jaisi).
class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("jm", Context.MODE_PRIVATE)

    var session: Session?
        get() {
            val s = sp.getString("jm_session", null) ?: return null
            return try {
                val o = JSONObject(s)
                Session(o.getString("token"), o.optString("refresh"), o.optLong("until"), o.optString("name"), o.str("uid"))
            } catch (e: Exception) { null }
        }
        set(v) {
            val s = if (v == null) null else JSONObject()
                .put("token", v.token).put("refresh", v.refresh).put("until", v.until)
                .put("name", v.name).put("uid", v.uid ?: JSONObject.NULL).toString()
            sp.edit().putString("jm_session", s).apply()
        }

    var uid: String?
        get() = sp.getString("jm_user", null)
        set(v) { sp.edit().putString("jm_user", v).apply() }

    var speakOn: Boolean
        get() = sp.getBoolean("jm_speak", false)
        set(v) { sp.edit().putBoolean("jm_speak", v).apply() }

    var cfg: Cfg
        get() {
            val s = sp.getString("jm_cfg", null) ?: return Cfg()
            return try {
                val o = JSONObject(s)
                Cfg(o.optString("style", "normal"), o.optString("lang", "auto"), o.optInt("size", 15),
                    o.optString("voice", "g:Kore"), o.optDouble("rate", 1.0), o.optDouble("pitch", 1.0),
                    o.optString("key", ""), o.optString("model", Config.DEFAULT_MODEL))
            } catch (e: Exception) { Cfg() }
        }
        set(c) {
            sp.edit().putString("jm_cfg", JSONObject().put("style", c.style).put("lang", c.lang).put("size", c.size)
                .put("voice", c.voice).put("rate", c.rate).put("pitch", c.pitch).put("key", c.key).put("model", c.model).toString()).apply()
        }

    fun loadUser(id: String): UserData? {
        val s = sp.getString("jm_u_$id", null) ?: return null
        return try {
            val o = JSONObject(s)
            UserData(chatsFromJson(o.optJSONArray("chats")), o.optString("memo", ""), o.optLong("at"))
        } catch (e: Exception) { null }
    }

    fun saveUser(id: String, chats: List<Chat>, memo: String, at: Long) {
        sp.edit().putString("jm_u_$id", JSONObject().put("chats", chatsToJson(chats)).put("memo", memo).put("at", at).toString()).apply()
    }
}
