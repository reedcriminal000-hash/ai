package com.jeetan.malara

// Website ke config.js wali hi values: wahi Supabase project, wahi database.
object Config {
    const val SUPA = "https://hnafyxhtcisirjrtltdt.supabase.co"
    const val KEY = "sb_publishable_0ml8JcdS69Tvp0Td2KI29Q_LIh13vmi"   // sirf publishable key
    const val EMAIL_DOMAIN = "netlify.app"
    const val TTS_MODEL = "gemini-2.5-flash-preview-tts"
    const val DEFAULT_MODEL = "gemini-3.8-flash"
    const val CHAT_URL = "$SUPA/functions/v1/chat"
}
