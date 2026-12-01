JEETAN MALARA - NATIVE ANDROID APP (Kotlin + Jetpack Compose)
=============================================================
Ye asli Android app hai (WebView/website nahi). UI wahi glass-dark look, features wahi.
Database wahi Supabase (Config.kt mein wahi URL/key): login, chats, yaad - website ke saath sync.

JO KAAM KARTA HAI
 - Login / Naya account (naam + password), cloud sync (user_data table), logout
 - Chat: AI jawab, markdown, code block (Copy / Preview / Download), "Dobara", copy, suno/stop
 - Modes: Photo banao, Website banao, Search (sources ke saath), file/photo attach (8 MB tak), mic
 - Sidebar: chats list, search, rename, delete, nayi chat
 - Controls (🎛️): jawab ka tareeka, bhasha, text size, awaaz (Gemini natural + phone), speed, pitch, chat save/saaf
 - SETTINGS mein 2 naye change:
     1) Gemini API key daalo  -> AI seedha Gemini se chalega (khali = aapka Supabase server)
     2) Model select/likho    -> dropdown se chuno ya apna model naam likho
   + "Mere baare mein yaad rakho" (cloud mein sync)

APK KAISE BANAYE
 A) GitHub (sabse aasaan): is folder ki saari files (hidden .github samet) naye repo mein daalo >
    Actions > "Build APK" > Run workflow > 5-8 min baad Artifacts se app-debug.apk download > phone mein install.
 B) Android Studio: File > Open > is folder > Gradle sync > Build > Build APK(s).

NOTE
 - Android 10+ (API 29). Debug-signed APK install ke liye theek; Play Store ke liye release signing chahiye.
 - Pehli baar build mein agar koi compile error aaye to error text bhej do, theek kar denge.
 - API key sirf phone ke andar save hoti hai, cloud mein nahi jaati.
