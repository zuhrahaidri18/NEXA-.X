package com.nexa.assistant

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.core.content.ContextCompat
import java.util.Locale

private data class ChatLine(val text: String, val fromUser: Boolean)
private data class NexaPalette(
    val name: String, val accent: Color, val background: Color,
    val panel: Color, val secondary: Color, val glow: Color
)

private val palettes = listOf(
    NexaPalette("طلایی لوکس", Color(0xFFE0B85B), Color(0xFF090A0D), Color(0xFF191712), Color(0xFF292317), Color(0xFF6E5425)),
    NexaPalette("نقره‌ای", Color(0xFFD1D8E2), Color(0xFF0B0E13), Color(0xFF191E26), Color(0xFF252D38), Color(0xFF526174)),
    NexaPalette("اقیانوسی", Color(0xFF59C7E8), Color(0xFF061117), Color(0xFF10232B), Color(0xFF183744), Color(0xFF176078)),
    NexaPalette("بنفش سلطنتی", Color(0xFFC2A0FF), Color(0xFF100B18), Color(0xFF21172D), Color(0xFF30203F), Color(0xFF69428A)),
    NexaPalette("زمردی", Color(0xFF65D6A2), Color(0xFF07120E), Color(0xFF12241C), Color(0xFF1B3529), Color(0xFF286C4D)),
    NexaPalette("قرمز مخملی", Color(0xFFF08B91), Color(0xFF150A0D), Color(0xFF281419), Color(0xFF3B1D24), Color(0xFF7D3541)),
    NexaPalette("تیل نیمه‌شب", Color(0xFF65D5C9), Color(0xFF071211), Color(0xFF112321), Color(0xFF1B3532), Color(0xFF286D66)),
    NexaPalette("رز", Color(0xFFFFA9C8), Color(0xFF160C13), Color(0xFF281724), Color(0xFF3B2234), Color(0xFF854765))
)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var ttsReady = false
    private var pendingListen = false
    private var onNewMessage: ((String, String) -> Unit)? = null
    private var onSpeechState: ((String) -> Unit)? = null

    private val audioPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && pendingListen) {
            pendingListen = false
            startListening()
        } else if (!granted) showToast("برای فرمان صوتی، اجازه میکروفون لازم است.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        setContent {
            NexaScreen(
                onListen = { requestListening() },
                onSend = { handleUserText(it) }
            )
        }
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) {
            val result = tts?.setLanguage(Locale("fa", "IR"))
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale.US)
            }
        }
    }

    private fun speak(text: String) {
        if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nexa_reply")
    }

    private fun requestListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            showToast("تشخیص گفتار در این دستگاه در دسترس نیست.")
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingListen = true
            audioPermission.launch(Manifest.permission.RECORD_AUDIO)
        } else startListening()
    }

    private fun startListening() {
        try {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { runOnUiThread { onSpeechState?.invoke("گوش می‌دهم…") } }
                override fun onBeginningOfSpeech() { runOnUiThread { onSpeechState?.invoke("در حال شنیدن صدای تو…") } }
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() { runOnUiThread { onSpeechState?.invoke("در حال پردازش…") } }
                override fun onError(error: Int) {
                    runOnUiThread {
                        onSpeechState?.invoke("آماده به خدمت")
                        val message = when (error) {
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "اتصال اینترنت یا سرویس تشخیص گفتار مشکل دارد."
                            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "صدا واضح تشخیص نشد؛ دوباره تلاش کن."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "اجازه میکروفون داده نشده است."
                            else -> "تشخیص صدا انجام نشد؛ دوباره تلاش کن."
                        }
                        showToast(message)
                    }
                }
                override fun onResults(results: Bundle?) {
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    runOnUiThread {
                        onSpeechState?.invoke("آماده به خدمت")
                        if (!spoken.isNullOrBlank()) handleUserText(spoken)
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fa-IR")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "NEXA گوش می‌دهد…")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
            }
            onSpeechState?.invoke("در حال اتصال به میکروفون…")
            speechRecognizer?.startListening(intent)
        } catch (_: Exception) {
            onSpeechState?.invoke("آماده به خدمت")
            showToast("شروع تشخیص صدا ممکن نشد.")
        }
    }

    private fun handleUserText(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        val normalized = text.lowercase(Locale.ROOT)
        val reply = when {
            hasAny(normalized, "دوربین", "camera", "عکس بگیر", "عکس گرفتن") -> {
                launchIntent(Intent("android.media.action.IMAGE_CAPTURE"), "دوربین باز نشد.")
                "در حال باز کردن دوربین هستم."
            }
            hasAny(normalized, "تنظیمات", "settings") -> {
                launchIntent(Intent(Settings.ACTION_SETTINGS), "تنظیمات باز نشد.")
                "تنظیمات گوشی را باز کردم."
            }
            hasAny(normalized, "وای فای", "وایفای", "wifi", "wi-fi") -> {
                launchIntent(Intent(Settings.ACTION_WIFI_SETTINGS), "تنظیمات وای‌فای باز نشد.")
                "صفحه تنظیمات وای‌فای باز شد. به دلیل محدودیت اندروید، تغییر مستقیم وای‌فای از داخل برنامه مجاز نیست."
            }
            hasAny(normalized, "بلوتوث", "bluetooth") -> {
                launchIntent(Intent(Settings.ACTION_BLUETOOTH_SETTINGS), "تنظیمات بلوتوث باز نشد.")
                "صفحه تنظیمات بلوتوث باز شد."
            }
            hasAny(normalized, "یوتیوب", "youtube") -> {
                launchIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com")), "یوتیوب باز نشد.")
                "در حال باز کردن یوتیوب هستم."
            }
            hasAny(normalized, "تماس", "شماره گیری", "شماره‌گیری", "dialer", "call") -> {
                launchIntent(Intent(Intent.ACTION_DIAL), "صفحه تماس باز نشد.")
                "صفحه شماره‌گیری را باز کردم؛ تماس را خودت تأیید کن."
            }
            hasAny(normalized, "زنگ", "آلارم", "alarm", "ساعت") -> {
                launchIntent(Intent(AlarmClock.ACTION_SET_ALARM), "برنامه ساعت باز نشد.")
                "صفحه تنظیم زنگ هشدار باز شد."
            }
            hasAny(normalized, "جستجو", "سرچ", "search", "گوگل", "google") -> {
                val query = text.replace(Regex("(?i)^(جستجو کن|جستجو|سرچ کن|سرچ|search for|search|گوگل)\\s*"), "").ifBlank { text }
                launchIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")), "جستجو باز نشد.")
                "نتایج جستجو را برایت باز کردم."
            }
            hasAny(normalized, "سلام", "hello", "hi") -> "سلام! من نکسا هستم. چه کاری برایت انجام بدهم؟"
            hasAny(normalized, "اسم تو", "نام تو", "who are you", "your name") -> "من NEXA هستم؛ دستیار هوشمند تو."
            else -> "این فرمان را هنوز یاد نگرفته‌ام. فعلاً می‌توانم دوربین، تنظیمات، وای‌فای، بلوتوث، یوتیوب، شماره‌گیر، زنگ هشدار و جستجوی وب را باز کنم. قابلیت گفتگوی هوش مصنوعی آنلاین هنوز اضافه نشده است."
        }
        onNewMessage?.invoke(text, reply)
        speak(reply)
    }

    private fun hasAny(value: String, vararg terms: String) = terms.any { value.contains(it) }

    private fun launchIntent(intent: Intent, error: String) {
        try { startActivity(intent) }
        catch (_: ActivityNotFoundException) { showToast(error) }
        catch (_: Exception) { showToast(error) }
    }

    private fun showToast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    override fun onDestroy() {
        speechRecognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    @Composable
    private fun NexaScreen(onListen: () -> Unit, onSend: (String) -> Unit) {
        val messages = remember { mutableStateListOf(ChatLine("سلام! من NEXA هستم. برای شروع روی میکروفون بزن یا پیامت را بنویس.", false)) }
        var input by remember { mutableStateOf("") }
        var selectedIndex by remember { mutableIntStateOf(0) }
        var menuExpanded by remember { mutableStateOf(false) }
        var speechStatus by remember { mutableStateOf("آماده به خدمت") }
        val palette = palettes[selectedIndex]
        val clipboard = LocalClipboardManager.current

        onNewMessage = { userText, answer ->
            messages.add(ChatLine(userText, true))
            messages.add(ChatLine(answer, false))
        }
        onSpeechState = { speechStatus = it }

        Surface(modifier = Modifier.fillMaxSize(), color = palette.background) {
            Column(
                modifier = Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(palette.background, palette.panel.copy(alpha = 0.75f), palette.background))
                ).padding(horizontal = 17.dp, vertical = 13.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier.size(47.dp).background(
                            Brush.linearGradient(listOf(palette.secondary, palette.background)),
                            RoundedCornerShape(15.dp)
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("N", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Black)
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("NEXA", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                        Text("PERSONAL ASSISTANT", color = palette.accent, fontSize = 9.sp, letterSpacing = 1.6.sp)
                    }
                    Box {
                        TextButton(onClick = { menuExpanded = true }) { Text("تم‌ها  ▾", color = palette.accent, fontSize = 12.sp) }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            palettes.forEachIndexed { index, item ->
                                DropdownMenuItem(
                                    text = { Text(item.name) },
                                    leadingIcon = { Box(Modifier.size(13.dp).background(item.accent, CircleShape)) },
                                    onClick = { selectedIndex = index; menuExpanded = false }
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(15.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = palette.panel.copy(alpha = 0.94f)),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(vertical = 17.dp)) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(105.dp).background(palette.glow.copy(alpha = 0.20f), CircleShape)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(82.dp).background(palette.secondary, CircleShape)
                            ) {
                                Text("N", color = palette.accent, fontSize = 55.sp, fontWeight = FontWeight.Light)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(speechStatus, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text("فارسی  •  English", color = palette.accent.copy(alpha = 0.85f), fontSize = 11.sp)
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = onListen,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                            shape = CircleShape,
                            modifier = Modifier.size(59.dp),
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Icon(Icons.Outlined.Mic, contentDescription = "Voice", tint = palette.background, modifier = Modifier.size(27.dp))
                        }
                        Spacer(Modifier.height(5.dp))
                        Text("برای صحبت لمس کن", color = Color.Gray, fontSize = 10.sp)
                    }
                }

                Spacer(Modifier.height(13.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
                    QuickAction("وای‌فای", Icons.Outlined.Wifi, palette, Modifier.weight(1f)) { handleUserText("وای فای") }
                    QuickAction("بلوتوث", Icons.Outlined.Bluetooth, palette, Modifier.weight(1f)) { handleUserText("بلوتوث") }
                    QuickAction("دوربین", Icons.Outlined.CameraAlt, palette, Modifier.weight(1f)) { handleUserText("دوربین") }
                    QuickAction("تنظیمات", Icons.Outlined.Settings, palette, Modifier.weight(1f)) { handleUserText("تنظیمات") }
                }

                Spacer(Modifier.height(13.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("گفتگو", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    TextButton(onClick = { messages.clear(); messages.add(ChatLine("گفتگو پاک شد. چطور کمکت کنم؟", false)) }) {
                        Text("پاک‌کردن", color = palette.accent, fontSize = 11.sp)
                    }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(messages) { line ->
                        if (line.fromUser) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                Surface(
                                    color = palette.accent.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(17.dp, 17.dp, 5.dp, 17.dp),
                                    modifier = Modifier.fillMaxWidth(0.86f)
                                ) {
                                    Text(line.text, color = Color(0xFFF4F2EE), fontSize = 13.sp, modifier = Modifier.padding(12.dp))
                                }
                            }
                        } else {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                                Box(
                                    modifier = Modifier.padding(top = 2.dp).size(25.dp)
                                        .background(palette.secondary, RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("N", color = palette.accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.width(9.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("NEXA", color = palette.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                    Text(line.text, color = Color(0xFFE8E8E8), fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 3.dp))
                                    TextButton(
                                        onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(line.text)) },
                                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp)
                                    ) {
                                        Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy", tint = Color.Gray, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("کاپی", color = Color.Gray, fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().background(palette.panel, RoundedCornerShape(18.dp)).padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp),
                        decorationBox = { inner ->
                            Box { if (input.isEmpty()) Text("پیام خود را بنویس…", color = Color.Gray, fontSize = 13.sp); inner() }
                        }
                    )
                    Button(
                        onClick = { val value = input.trim(); if (value.isNotEmpty()) { onSend(value); input = "" } },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.size(38.dp),
                        shape = CircleShape
                    ) {
                        Icon(Icons.Outlined.Send, contentDescription = "Send", tint = palette.background, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(5.dp))
                Text("نسخه آغازین • فرمان‌های گوشی و تشخیص گفتار", color = Color(0xFF777777), fontSize = 9.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
    }

    @Composable
    private fun QuickAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, palette: NexaPalette, modifier: Modifier = Modifier, action: () -> Unit) {
        Surface(
            onClick = action,
            color = palette.panel,
            shape = RoundedCornerShape(13.dp),
            modifier = modifier
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 10.dp)) {
                Icon(icon, contentDescription = label, tint = palette.accent, modifier = Modifier.size(19.dp))
                Spacer(Modifier.height(4.dp))
                Text(label, color = Color.LightGray, fontSize = 9.sp)
            }
        }
    }
}
