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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.util.Locale

private data class ChatLine(val text: String, val fromUser: Boolean)
private data class NexaPalette(val name: String, val accent: Color)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var ttsReady = false
    private var pendingListen = false

    private val audioPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && pendingListen) {
            pendingListen = false
            startListening()
        } else if (!granted) {
            showToast("برای فرمان صوتی، اجازه میکروفون لازم است.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        setContent {
            NexaScreen(
                onListen = { requestListening() },
                onSend = { handleUserText(it) },
                onSpeak = { speak(it) }
            )
        }
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) {
            val fa = tts?.setLanguage(Locale("fa", "IR"))
            if (fa == TextToSpeech.LANG_MISSING_DATA || fa == TextToSpeech.LANG_NOT_SUPPORTED) {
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
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onError(error: Int) { showToast("صدا تشخیص نشد؛ دوباره تلاش کن.") }
                override fun onResults(results: Bundle?) {
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!spoken.isNullOrBlank()) handleUserText(spoken)
                }
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-AF")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fa-AF")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "NEXA گوش می‌دهد…")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
            speechRecognizer?.startListening(intent)
        } catch (_: Exception) {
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
                "صفحه تنظیمات وای‌فای باز شد."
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
            else -> "این فرمان را هنوز یاد نگرفته‌ام. فعلاً می‌توانم دوربین، تنظیمات، وای‌فای، بلوتوث، یوتیوب، شماره‌گیر، زنگ هشدار و جستجوی وب را باز کنم."
        }
        onNewMessage?.invoke(text, reply)
        speak(reply)
    }

    private var onNewMessage: ((String, String) -> Unit)? = null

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
    private fun NexaScreen(onListen: () -> Unit, onSend: (String) -> Unit, onSpeak: (String) -> Unit) {
        val messages = remember { mutableStateListOf(ChatLine("سلام! من NEXA هستم. برای شروع روی میکروفون بزن یا پیامت را بنویس.", false)) }
        var input by remember { mutableStateOf("") }
        var selectedPalette by remember { mutableStateOf(NexaPalette("طلایی", Color(0xFFD8B45A))) }
        var menuExpanded by remember { mutableStateOf(false) }
        var listening by remember { mutableStateOf(false) }

        onNewMessage = { userText, answer ->
            messages.add(ChatLine(userText, true))
            messages.add(ChatLine(answer, false))
        }

        val bg = Color(0xFF08090B)
        val panel = Color(0xFF15171B)
        Surface(modifier = Modifier.fillMaxSize(), color = bg) {
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.size(42.dp).background(Color.White, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                        Text("N", color = Color.Black, fontSize = 29.sp, fontWeight = FontWeight.Black)
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("NEXA", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                        Text("PERSONAL AI ASSISTANT", color = selectedPalette.accent, fontSize = 9.sp, letterSpacing = 1.5.sp)
                    }
                    Box {
                        TextButton(onClick = { menuExpanded = true }) { Text("تم  ▾", color = selectedPalette.accent) }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            listOf(NexaPalette("طلایی", Color(0xFFD8B45A)), NexaPalette("نقره‌ای", Color(0xFFC5CCD5)), NexaPalette("آبی", Color(0xFF65A9FF)), NexaPalette("بنفش", Color(0xFFB69CFF))).forEach { palette ->
                                DropdownMenuItem(text = { Text(palette.name) }, onClick = { selectedPalette = palette; menuExpanded = false })
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp)) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(116.dp).background(selectedPalette.accent.copy(alpha = 0.10f), CircleShape)) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(88.dp).background(selectedPalette.accent.copy(alpha = 0.16f), CircleShape)) {
                                Text("N", color = selectedPalette.accent, fontSize = 58.sp, fontWeight = FontWeight.Light)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("${if (listening) "در حال گوش دادن…" else "آماده به خدمت"}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text("فارسی  •  English", color = Color.Gray, fontSize = 12.sp)
                        Spacer(Modifier.height(13.dp))
                        Button(onClick = { listening = true; onListen(); listening = false }, colors = ButtonDefaults.buttonColors(containerColor = selectedPalette.accent), shape = CircleShape, modifier = Modifier.size(66.dp)) {
                            Icon(Icons.Outlined.Mic, contentDescription = "Voice", tint = Color.Black, modifier = Modifier.size(29.dp))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("برای صحبت لمس کن", color = Color.Gray, fontSize = 11.sp)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    QuickAction("وای‌فای", Icons.Outlined.Wifi, selectedPalette.accent, Modifier.weight(1f)) { handleUserText("وای فای") }
                    QuickAction("بلوتوث", Icons.Outlined.Bluetooth, selectedPalette.accent, Modifier.weight(1f)) { handleUserText("بلوتوث") }
                    QuickAction("دوربین", Icons.Outlined.CameraAlt, selectedPalette.accent, Modifier.weight(1f)) { handleUserText("دوربین") }
                    QuickAction("تنظیمات", Icons.Outlined.Settings, selectedPalette.accent, Modifier.weight(1f)) { handleUserText("تنظیمات") }
                }
                Spacer(Modifier.height(14.dp))
                Text("گفتگو", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(messages) { line ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = if (line.fromUser) Arrangement.End else Arrangement.Start) {
                            Surface(color = if (line.fromUser) selectedPalette.accent.copy(alpha = 0.18f) else panel, shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth(0.88f)) {
                                Text(line.text, color = Color(0xFFEDEDED), fontSize = 13.sp, modifier = Modifier.padding(12.dp))
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().background(panel, RoundedCornerShape(18.dp)).padding(horizontal = 12.dp, vertical = 10.dp)) {
                    BasicTextField(value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f), singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp), decorationBox = { inner ->
                        Box { if (input.isEmpty()) Text("پیام خود را بنویس…", color = Color.Gray, fontSize = 13.sp); inner() }
                    })
                    Button(onClick = { val value = input.trim(); if (value.isNotEmpty()) { onSend(value); input = "" } }, colors = ButtonDefaults.buttonColors(containerColor = selectedPalette.accent), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp), modifier = Modifier.size(38.dp), shape = CircleShape) {
                        Icon(Icons.Outlined.Send, contentDescription = "Send", tint = Color.Black, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(5.dp))
                Text("نسخه آغازین • فرمان‌های گوشی و تشخیص گفتار", color = Color(0xFF777777), fontSize = 9.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
    }

    @Composable
    private fun QuickAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, accent: Color, modifier: Modifier = Modifier, action: () -> Unit) {
        Surface(onClick = action, color = Color(0xFF15171B), shape = RoundedCornerShape(13.dp), modifier = modifier) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 11.dp)) {
                Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.height(4.dp))
                Text(label, color = Color.LightGray, fontSize = 10.sp)
            }
        }
    }
}
