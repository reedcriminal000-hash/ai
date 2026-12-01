@file:OptIn(ExperimentalLayoutApi::class)

package com.jeetan.malara

import android.Manifest
import android.content.pm.PackageManager
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import kotlinx.coroutines.launch

@Composable
fun App(vm: MainVM) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { vm.toasts.collect { Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show() } }
    AppBackground {
        if (vm.session == null) LoginScreen(vm) else MainScreen(vm)
        val p = vm.pop
        if (p != null) PopDialog(p, vm)
    }
}

// ------------------------------------------------------------ Login
@Composable
fun LoginScreen(vm: MainVM) {
    var name by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(16.dp).widthIn(max = 440.dp).glass(RoundedCornerShape(24.dp), DialogBrush)
                .verticalScroll(rememberScrollState()).padding(22.dp)
        ) {
            Text("Jeetan Malara", color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Apna naam aur password daalo", color = Soft, fontSize = 14.sp)
            Lbl("Aapka naam (English mein)")
            GlassInput(name, { name = it }, "Jaise: Jeetan", Modifier.fillMaxWidth(), singleLine = true)
            Lbl("Password (kam se kam 6)")
            GlassInput(pass, { pass = it }, "", Modifier.fillMaxWidth(), password = true, singleLine = true)
            Text(vm.loginError, color = Color(0xFFFFB4B4), fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Login", { vm.login(name, pass, false) }, primary = true)
                Pill("Naya account banao", { vm.login(name, pass, true) })
            }
        }
    }
}

// ------------------------------------------------------------ Main
@Composable
fun MainScreen(vm: MainVM) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var ctlOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = ctlOpen) { ctlOpen = false }

    ModalNavigationDrawer(
        drawerState = drawer,
        scrimColor = Color(0x88000000),
        drawerContent = {
            Sidebar(vm, close = { scope.launch { drawer.close() } },
                openSettings = { scope.launch { drawer.close() }; settingsOpen = true })
        }
    ) {
        Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.fillMaxHeight().fillMaxWidth().widthIn(max = 900.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Header(vm, onMenu = { scope.launch { drawer.open() } }, onCtl = { ctlOpen = !ctlOpen })
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    ChatPane(vm, Modifier.fillMaxSize()) { preview = it }
                    if (ctlOpen) {
                        Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { ctlOpen = false })
                        ControlsPopup(vm, Modifier.align(Alignment.TopEnd)) { ctlOpen = false }
                    }
                }
                InputBar(vm)
            }
        }
    }
    if (settingsOpen) SettingsDialog(vm) { settingsOpen = false }
    val pv = preview
    if (pv != null) PreviewDialog(pv) { preview = null }
}

@Composable
fun Header(vm: MainVM, onMenu: () -> Unit, onCtl: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp)).padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Pill("☰", onMenu, padH = 12)
        Box(Modifier.size(36.dp).clip(CircleShape).background(PrimaryBrush), contentAlignment = Alignment.Center) {
            Text("JM", color = DarkInk, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
        }
        Column(Modifier.weight(1f)) {
            Text("Jeetan Malara", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Aapka Beta", color = Soft, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Pill("🎛️", onCtl, padH = 11)
        Pill(if (vm.speakOn) "🔊" else "🔇", { vm.toggleSpeak() }, primary = vm.speakOn, padH = 11)
    }
}

// ------------------------------------------------------------ Sidebar
@Composable
fun Sidebar(vm: MainVM, close: () -> Unit, openSettings: () -> Unit) {
    var find by remember { mutableStateOf("") }
    val f = find.trim().lowercase()
    val shown = vm.chats.filter { f.isEmpty() || chatTitle(it).lowercase().contains(f) || it.msgs.any { m -> m.text.lowercase().contains(f) } }
    ModalDrawerSheet(
        modifier = Modifier.width(290.dp),
        drawerShape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
        drawerContainerColor = Color(0xFF34373F),
        drawerContentColor = Ink
    ) {
        Column(Modifier.fillMaxHeight().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("＋ Nayi chat", { vm.newChat(); close() }, Modifier.fillMaxWidth(), primary = true)
            GlassInput(find, { find = it }, "Chat dhoondho", Modifier.fillMaxWidth(), singleLine = true, fs = 13.5f, pill = true)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                items(shown, key = { it.id }) { c ->
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Pill(chatTitle(c), { vm.selectChat(c); close() }, Modifier.weight(1f), primary = c.id == vm.currentId,
                            size = 13.5f, padH = 14, padV = 7, align = Alignment.CenterStart, ellipsize = true)
                        Pill("✏️", { vm.renameChat(c) }, size = 12.5f, padH = 10, padV = 7)
                        Pill("🗑️", { vm.deleteChat(c) }, size = 12.5f, padH = 10, padV = 7)
                    }
                }
            }
            val s = vm.session
            if (s != null) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x12FFFFFF))
                        .border(BorderStroke(1.dp, Color(0x20FFFFFF)), RoundedCornerShape(18.dp)).padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(PrimaryBrush), contentAlignment = Alignment.Center) {
                        Text(s.name.take(1).uppercase(), color = DarkInk, fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("${s.name} papa", color = Ink, fontSize = 13.5f.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Login hai", color = Soft, fontSize = 12.sp)
                    }
                    Pill("Logout", { close(); vm.logout() }, size = 12.5f, padH = 10, padV = 7)
                }
            }
            Pill("⚙️ Settings", openSettings, Modifier.fillMaxWidth())
        }
    }
}

// ------------------------------------------------------------ Chat
@Composable
fun ChatPane(vm: MainVM, modifier: Modifier, onPreview: (String) -> Unit) {
    val chat = vm.current
    val fs = vm.cfg.size.toFloat()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val welcome = chat.msgs.isEmpty() && vm.pending == null && vm.transient == null
    val total = (if (welcome) 2 else 0) + chat.msgs.size + (if (vm.pending != null) 1 else 0) +
        (if (vm.loading) 1 else 0) + (if (vm.transient != null) 1 else 0)
    LaunchedEffect(chat.id, total) { if (total > 0) listState.scrollToItem(total - 1) }
    val showDown by remember { derivedStateOf { listState.canScrollForward } }

    Box(modifier) {
        LazyColumn(
            state = listState, modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(6.dp), verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (welcome) {
                item {
                    MsgBubble(Msg("info", "Namaste ${vm.callName()}! 🙏 Main Jeetan Malara hoon. Batao, kya karna hai?"), vm, false, true, fs, onPreview)
                }
                item { Chips(vm) }
            }
            itemsIndexed(chat.msgs) { i, m ->
                MsgBubble(m, vm, i == chat.msgs.lastIndex && chat.msgs.size >= 2, false, fs, onPreview)
            }
            val p = vm.pending
            if (p != null) item { MsgBubble(p, vm, false, true, fs, onPreview) }
            if (vm.loading) item { WaitBubble(vm.waitText, fs) }
            val t = vm.transient
            if (t != null) item { MsgBubble(Msg("model", t), vm, false, true, fs, onPreview) }
        }
        if (showDown) {
            Pill("⬇", { scope.launch { listState.animateScrollToItem(maxOf(total - 1, 0)) } },
                Modifier.align(Alignment.BottomEnd).padding(8.dp), padH = 11, padV = 8)
        }
    }
}

@Composable
fun Chips(vm: MainVM) {
    val items = listOf(
        Triple("🌐 Website banao", "site", ""), Triple("🎨 Photo banao", "image", ""),
        Triple("📝 Aaj ka plan", "", "Aaj ka plan banao"),
        Triple("✉️ Email likho", "", "Ek professional email likhne mein meri madad karo. Mera maqsad: "),
        Triple("📄 Summary", "", "Ye text chhote mein samjhao:\n"),
        Triple("🌍 Translate", "", "Ise English mein translate karo:\n"),
        Triple("💻 Code madad", "", "Mere code mein madad karo:\n")
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (label, m, text) ->
            Pill(label, { if (vm.mode != m) vm.setMode(m); vm.input = text })
        }
    }
}

@Composable
fun WaitBubble(text: String, fs: Float) {
    val a by rememberInfiniteTransition(label = "w").animateFloat(
        1f, 0.45f, infiniteRepeatable(tween(1000), RepeatMode.Reverse), label = "a")
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        Box(
            Modifier.align(Alignment.CenterStart).widthIn(max = maxWidth * 0.94f).alpha(a)
                .glass(RoundedCornerShape(22.dp, 22.dp, 22.dp, 6.dp)).padding(horizontal = 16.dp, vertical = 12.dp)
        ) { Text(text, color = Ink, fontSize = fs.sp) }
    }
}

@Composable
fun MsgBubble(m: Msg, vm: MainVM, showRegen: Boolean, plain: Boolean, fs: Float, onPreview: (String) -> Unit) {
    val isUser = m.role == "user"
    val shape = if (isUser) RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp) else RoundedCornerShape(22.dp, 22.dp, 22.dp, 6.dp)
    val color = if (isUser) DarkInk else Ink
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val frame = if (isUser) Modifier.clip(shape).background(PrimaryBrush, shape) else Modifier.glass(shape)
        Column(
            Modifier.align(if (isUser) Alignment.CenterEnd else Alignment.CenterStart)
                .widthIn(max = maxWidth * 0.94f).then(frame).padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Markdown(m.text, fs, color, onPreview)
            if (m.image != null) ImageBlock(m, color, vm)
            if (m.role == "model" && m.image == null && !plain) {
                FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CopyPill(m.text)
                    Pill("🔊 Suno", { vm.speak(m.text) }, size = 12f, padH = 11, padV = 5)
                    Pill("⏹️", { vm.speaker.stop() }, size = 12f, padH = 11, padV = 5)
                    if (showRegen) Pill("🔁 Dobara", { vm.regenerate() }, size = 12f, padH = 11, padV = 5)
                }
            }
        }
    }
}

@Composable
fun ImageBlock(m: Msg, color: Color, vm: MainVM) {
    val ctx = LocalContext.current
    var retry by remember(m.image) { mutableStateOf(0) }
    val req = remember(m.image, retry) {
        val b = ImageRequest.Builder(ctx).data(m.image)
        if (retry > 0) b.memoryCachePolicy(CachePolicy.DISABLED).diskCachePolicy(CachePolicy.DISABLED)
        b.build()
    }
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SubcomposeAsyncImage(
            model = req, contentDescription = m.prompt, imageLoader = vm.imageLoader,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)),
            loading = { Text("Photo ban rahi hai ${vm.callName()}...", color = color, fontSize = 14.sp) },
            error = { Text("Photo nahi bani. Free photo service busy ho sakti hai, 20 second baad Retry karo.", color = color, fontSize = 14.sp) }
        )
        Text("Photo kholo / save karo", color = color, fontSize = 14.sp,
            modifier = Modifier.clickable { openUrl(ctx, m.image ?: "") })
        Pill("🔁 Retry", { retry++ }, size = 12f, padH = 11, padV = 5)
    }
}

// ------------------------------------------------------------ Input bar
@Composable
fun InputBar(vm: MainVM) {
    val ctx = LocalContext.current
    val mic = remember { Mic(ctx) }
    val micOk = remember { mic.available() }
    var listening by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { mic.destroy() } }

    fun startMic() {
        listening = true
        mic.start("hi-IN",
            { t -> vm.input = if (vm.input.isEmpty()) t else vm.input + " " + t },
            { e -> Toast.makeText(ctx, "Mic nahi chala: $e", Toast.LENGTH_SHORT).show() },
            { listening = false })
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startMic() else Toast.makeText(ctx, "Mic nahi chala: not-allowed", Toast.LENGTH_SHORT).show()
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) vm.attachFile(uri) }

    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(26.dp)).padding(10.dp)) {
        val f = vm.attached
        if (f != null) {
            Text("📎 ${f.name}  ✕", color = Ink, fontSize = 13.sp,
                modifier = Modifier.clickable { vm.clearFile() }.padding(start = 4.dp, bottom = 8.dp))
        }
        GlassInput(vm.input, { vm.input = it }, vm.placeholder(), Modifier.fillMaxWidth(), maxLines = 6, fs = vm.cfg.size.toFloat(), plain = true)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("📎", { picker.launch("*/*") }, padH = 12)
                Pill("🎨 Photo", { vm.setMode("image") }, primary = vm.mode == "image", padH = 11)
                Pill("🌐 Website", { vm.setMode("site") }, primary = vm.mode == "site", padH = 11)
                Pill("🔎 Search", { vm.setMode("search") }, primary = vm.mode == "search", padH = 11)
            }
            if (micOk) {
                Pill("🎤", {
                    if (listening) mic.stop()
                    else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startMic()
                    else perm.launch(Manifest.permission.RECORD_AUDIO)
                }, primary = listening, padH = 12)
            }
            Pill(if (vm.loading) "⏹" else "➤", { vm.submit() }, primary = true, padH = 14)
        }
    }
}

// ------------------------------------------------------------ Controls popup
@Composable
fun Seg(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) { content() }
}

@Composable
fun ControlsPopup(vm: MainVM, modifier: Modifier, dismiss: () -> Unit) {
    val c = vm.cfg
    var voiceOpen by remember { mutableStateOf(false) }
    val phone = remember { vm.speaker.phoneVoices() }
    val voiceLabel = when {
        c.voice.startsWith("g:") -> GVOICES.firstOrNull { "g:" + it.first == c.voice }?.second ?: c.voice
        c.voice.isEmpty() -> "Default awaaz"
        else -> phone.firstOrNull { it.first == c.voice }?.second ?: c.voice
    }
    fun near(a: Double, b: Double) = kotlin.math.abs(a - b) < 0.001
    Column(
        modifier.fillMaxWidth(0.94f).widthIn(max = 330.dp).heightIn(max = 520.dp).glass(RoundedCornerShape(20.dp), DialogBrush)
            .verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Lbl("Jawab ka tareeka")
        Seg {
            listOf("short" to "Chhota", "normal" to "Normal", "long" to "Detail").forEach { (k, l) ->
                Pill(l, { vm.setCfg(c.copy(style = k)) }, primary = c.style == k, size = 12.5f, padH = 11, padV = 6)
            }
        }
        Lbl("Bhasha")
        Seg {
            listOf("auto" to "Auto", "hinglish" to "Hinglish", "hindi" to "Hindi", "english" to "English").forEach { (k, l) ->
                Pill(l, { vm.setCfg(c.copy(lang = k)) }, primary = c.lang == k, size = 12.5f, padH = 11, padV = 6)
            }
        }
        Lbl("Likhai ka size")
        Seg {
            Pill("A −", { vm.setCfg(c.copy(size = maxOf(13, c.size - 1))) }, size = 12.5f, padH = 11, padV = 6)
            Pill("A +", { vm.setCfg(c.copy(size = minOf(20, c.size + 1))) }, size = 12.5f, padH = 11, padV = 6)
        }
        Lbl("Awaaz")
        Box {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x40000000))
                    .border(BorderStroke(1.dp, Color(0x22FFFFFF)), RoundedCornerShape(12.dp))
                    .clickable { voiceOpen = true }.padding(horizontal = 10.dp, vertical = 8.dp)
            ) { Text(voiceLabel + "  ▾", color = Ink, fontSize = 13.sp) }
            DropdownMenu(expanded = voiceOpen, onDismissRequest = { voiceOpen = false }) {
                DropdownMenuItem(text = { Text("Natural AI awaaz (best)", fontWeight = FontWeight.Bold) }, onClick = {}, enabled = false)
                GVOICES.forEach { (k, l) ->
                    DropdownMenuItem(text = { Text(l) }, onClick = { vm.setCfg(c.copy(voice = "g:$k")); voiceOpen = false })
                }
                DropdownMenuItem(text = { Text("Phone ki awaaz", fontWeight = FontWeight.Bold) }, onClick = {}, enabled = false)
                DropdownMenuItem(text = { Text("Default awaaz") }, onClick = { vm.setCfg(c.copy(voice = "")); voiceOpen = false })
                phone.forEach { (n, l) ->
                    DropdownMenuItem(text = { Text(l) }, onClick = { vm.setCfg(c.copy(voice = n)); voiceOpen = false })
                }
            }
        }
        Lbl("Awaaz ki raftaar")
        Seg {
            listOf(0.8 to "Dheere", 1.0 to "Normal", 1.25 to "Tez").forEach { (v, l) ->
                Pill(l, { vm.setCfg(c.copy(rate = v)) }, primary = near(c.rate, v), size = 12.5f, padH = 11, padV = 6)
            }
        }
        Lbl("Awaaz ka sur (sirf phone ki awaaz)")
        Seg {
            listOf(0.7 to "Bhaari", 1.0 to "Normal", 1.4 to "Patli").forEach { (v, l) ->
                Pill(l, { vm.setCfg(c.copy(pitch = v)) }, primary = near(c.pitch, v), size = 12.5f, padH = 11, padV = 6)
            }
            Pill("▶ Test", { vm.speak("Namaste papa, main Jeetan Malara hoon. Ye meri awaaz hai.") }, size = 12.5f, padH = 11, padV = 6)
        }
        Lbl("Chat")
        Seg {
            Pill("💾 Save karo", { dismiss(); vm.exportChat() }, size = 12.5f, padH = 11, padV = 6)
            Pill("🧹 Saaf karo", { dismiss(); vm.clearChat() }, size = 12.5f, padH = 11, padV = 6)
        }
    }
}

// ------------------------------------------------------------ Dialogs
@Composable
fun PopDialog(p: PopState, vm: MainVM) {
    var text by remember(p) { mutableStateOf(p.input ?: "") }
    Dialog(onDismissRequest = { vm.pop = null }) {
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp), DialogBrush).padding(20.dp)) {
            Text(p.title, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (p.text.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(p.text, color = Ink, fontSize = 15.sp)
            }
            if (p.input != null) {
                Spacer(Modifier.height(10.dp))
                GlassInput(text, { text = it }, "", Modifier.fillMaxWidth(), singleLine = true)
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                if (p.cancel != null) Pill(p.cancel, { vm.pop = null })
                Pill(p.ok, { vm.pop = null; p.onOk(text) }, primary = true)
            }
        }
    }
}

// SETTINGS: yahan API key aur model select hai
@Composable
fun SettingsDialog(vm: MainVM, onClose: () -> Unit) {
    var key by remember { mutableStateOf(vm.cfg.key) }
    var model by remember { mutableStateOf(vm.cfg.model) }
    var memo by remember { mutableStateOf(vm.memo) }
    var showKey by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val presets = listOf("gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.5-flash-lite", "gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash")
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp), DialogBrush)
                .verticalScroll(rememberScrollState()).padding(20.dp)
        ) {
            Text("⚙️ Settings", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)

            Lbl("Gemini API key (aistudio.google.com se free milti hai)")
            GlassInput(key, { key = it }, "AIza...", Modifier.fillMaxWidth(), password = !showKey, singleLine = true)
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill(if (showKey) "Chhupao" else "Dikhao", { showKey = !showKey }, size = 12.5f, padH = 11, padV = 6)
                Pill("Hatao", { key = "" }, size = 12.5f, padH = 11, padV = 6)
            }
            Text("Key sirf aapke phone mein rahegi. Key daaloge to AI seedha Gemini se chalega, khali chhodoge to aapka server chalega.",
                color = Soft, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))

            Lbl("Model chuno")
            Box {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0x30000000))
                        .border(BorderStroke(1.dp, Color(0x22FFFFFF)), RoundedCornerShape(16.dp))
                        .clickable { menu = true }.padding(horizontal = 14.dp, vertical = 12.dp)
                ) { Text(model + "  ▾", color = Ink, fontSize = 15.sp) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    presets.forEach { p -> DropdownMenuItem(text = { Text(p) }, onClick = { model = p; menu = false }) }
                }
            }
            Text("Ya apna model ka naam yahan likho:", color = Soft, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
            GlassInput(model, { model = it }, Config.DEFAULT_MODEL, Modifier.fillMaxWidth(), singleLine = true)

            Lbl("Mere baare mein yaad rakho (naam, pasand, kaam...)")
            GlassInput(memo, { memo = it }, "Jaise: Main Delhi mein rehta hoon", Modifier.fillMaxWidth(), minLines = 3, maxLines = 6)

            if (vm.session != null) {
                Row(Modifier.padding(top = 12.dp)) { Pill("Logout", { onClose(); vm.logout() }, size = 12.5f) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                Pill("Raho", onClose)
                Pill("Save", { vm.saveSettings(key, model, memo); onClose() }, primary = true)
            }
        }
    }
}

@Composable
fun PreviewDialog(code: String, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth(0.96f).fillMaxHeight(0.9f).glass(RoundedCornerShape(24.dp), DialogBrush).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Website preview", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Pill("✕", onClose, padH = 12)
            }
            AndroidView(
                factory = { c ->
                    WebView(c).apply {
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        setBackgroundColor(android.graphics.Color.WHITE)
                        webViewClient = WebViewClient()
                        loadDataWithBaseURL(null, code, "text/html", "utf-8", null)
                    }
                },
                modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(14.dp))
            )
        }
    }
}
