package com.raju.english

import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

private val Navy = Color(0xFF101B35)
private val Blue = Color(0xFF4568F5)
private val Pale = Color(0xFFF3F6FF)

private const val API_BASE_URL = "https://raju-ai-apk.onrender.com"

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null
    private var ttsDone: (() -> Unit)? = null
    private var player: MediaPlayer? = null
    private var speakId = 0
    private var speaking by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
                val maleVoices = listOf(
                    "en-us-x-iom-local", "en-us-x-iol-local", "en-us-x-tpd-local",
                    "en-us-x-iom-network", "en-us-x-iol-network", "en-us-x-tpd-network"
                )
                val voice = tts?.voices?.firstOrNull { it.name in maleVoices }
                if (voice != null) tts?.voice = voice else tts?.setPitch(0.75f)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        runOnUiThread { speaking = true }
                    }

                    override fun onDone(utteranceId: String?) {
                        runOnUiThread {
                            speaking = false
                            val done = ttsDone
                            ttsDone = null
                            done?.invoke()
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        runOnUiThread {
                            speaking = false
                            val done = ttsDone
                            ttsDone = null
                            done?.invoke()
                        }
                    }
                })
            }
        }
        setContent {
            RajuTutorApp(
                onSpeak = { text, done -> speak(text, done) },
                onStop = { stopSpeaking() },
                speaking = speaking
            )
        }
    }

    private fun stopSpeaking() {
        speakId++
        player?.release()
        player = null
        tts?.stop()
        ttsDone = null
        speaking = false
    }

    private suspend fun fetchVoice(text: String): File? = withContext(Dispatchers.IO) {
        try {
            val url = URL("$API_BASE_URL/api/tutor/speak?text=" + URLEncoder.encode(text, "UTF-8"))
            val c = url.openConnection() as HttpURLConnection
            c.connectTimeout = 20000
            c.readTimeout = 60000
            if (c.responseCode !in 200..299) {
                c.disconnect()
                return@withContext null
            }
            val f = File(cacheDir, "voice_" + System.currentTimeMillis() + ".wav")
            c.inputStream.use { input -> f.outputStream().use { output -> input.copyTo(output) } }
            c.disconnect()
            f
        } catch (e: Exception) {
            null
        }
    }

    private fun speakWithPhone(text: String, done: () -> Unit) {
        val engine = tts
        if (engine == null) {
            speaking = false
            done()
            return
        }
        ttsDone = done
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "raju_tutor")
    }

    private fun speak(text: String, done: () -> Unit) {
        stopSpeaking()
        val id = speakId
        speaking = true
        lifecycleScope.launch {
            val file = fetchVoice(text)
            if (id != speakId) {
                file?.delete()
                return@launch
            }
            if (file == null) {
                speakWithPhone(text, done)
                return@launch
            }
            try {
                val mp = MediaPlayer()
                player = mp
                mp.setDataSource(file.absolutePath)
                mp.setOnCompletionListener {
                    speaking = false
                    it.release()
                    if (player === it) player = null
                    file.delete()
                    done()
                }
                mp.setOnErrorListener { m, _, _ ->
                    speaking = false
                    m.release()
                    if (player === m) player = null
                    file.delete()
                    done()
                    true
                }
                mp.prepare()
                mp.start()
            } catch (e: Exception) {
                speaking = false
                done()
            }
        }
    }

    override fun onDestroy() {
        stopSpeaking()
        tts?.shutdown()
        super.onDestroy()
    }
}

private data class TutorReply(
    val reply: String,
    val corrected: String,
    val explanation: String,
    val bengali: String,
    val pronunciation: String
)

private suspend fun askTutor(userText: String, history: String): TutorReply = withContext(Dispatchers.IO) {
    val url = URL("$API_BASE_URL/api/tutor/chat")
    val connection = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 20000
        readTimeout = 45000
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=utf-8")
    }
    try {
        val body = JSONObject().put("message", userText).put("history", history)
        connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
        val responseText = stream.bufferedReader().use { it.readText() }
        if (connection.responseCode !in 200..299) throw IllegalStateException("Backend error: $responseText")
        val json = JSONObject(responseText)
        TutorReply(
            reply = json.optString("reply", "ভালো চেষ্টা! আরেকটা বাক্য বলো।"),
            corrected = json.optString("corrected", userText),
            explanation = json.optString("explanation", "Keep practicing."),
            bengali = json.optString("bengali", "আরও অনুশীলন করো।"),
            pronunciation = json.optString("pronunciation_text", json.optString("corrected", userText))
        )
    } finally {
        connection.disconnect()
    }
}

@Composable
fun TeacherVideo(speaking: Boolean) {
    val glowTransition = rememberInfiniteTransition(label = "glow")
    val glow by glowTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "glowAlpha"
    )
    val glowAlpha = if (speaking) glow else 0.15f

    Box(
        modifier = Modifier
            .background(Blue.copy(alpha = glowAlpha), RoundedCornerShape(26.dp))
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            modifier = Modifier
                .width(200.dp)
                .aspectRatio(480f / 592f)
                .clip(RoundedCornerShape(20.dp)),
            factory = { ctx ->
                VideoView(ctx).apply {
                    setVideoURI(Uri.parse("android.resource://${ctx.packageName}/${R.raw.teacher_loop}"))
                    setOnPreparedListener { mp ->
                        mp.isLooping = true
                        mp.setVolume(0f, 0f)
                        seekTo(100)
                    }
                }
            },
            update = { view ->
                if (speaking) {
                    if (!view.isPlaying) view.start()
                } else {
                    if (view.isPlaying) view.pause()
                }
            }
        )
    }
}

@Composable
fun RajuTutorApp(onSpeak: (String, () -> Unit) -> Unit, onStop: () -> Unit, speaking: Boolean) {
    var heard by remember { mutableStateOf("") }
    var corrected by remember { mutableStateOf("তোমার ইংরেজি বলার পর এখানে সংশোধন দেখাবে।") }
    var explanation by remember { mutableStateOf("") }
    var bengali by remember { mutableStateOf("তোমার কথার বাংলা ব্যাখ্যা এখানে আসবে।") }
    var nextReply by remember { mutableStateOf("হ্যালো! আমি রাজু, তোমার ইংরেজি শিক্ষক। তোমার নাম কী? ইংরেজিতে বলো: My name is...") }
    var pronunciation by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("প্রস্তুত — স্বয়ংক্রিয় কথোপকথন শুরু করো।") }
    var loading by remember { mutableStateOf(false) }
    var autoMode by remember { mutableStateOf(false) }
    var conversationHistory by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val listenHolder = remember { arrayOf<() -> Unit>({}) }

    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
        if (spoken.isBlank()) {
            autoMode = false
            status = "কথা শোনা যায়নি। আবার শুরু করো।"
        } else {
            heard = spoken
            loading = true
            status = "AI শিক্ষক তোমার কথা বিশ্লেষণ করছে..."
            scope.launch {
                try {
                    val r = askTutor(spoken, conversationHistory)
                    corrected = r.corrected
                    explanation = r.explanation
                    bengali = r.bengali
                    nextReply = r.reply
                    pronunciation = r.pronunciation
                    conversationHistory = (conversationHistory + "\nStudent: " + spoken + "\nTutor: " + r.reply).takeLast(2000)
                    if (autoMode) {
                        status = "শিক্ষক কথা বলছেন..."
                        onSpeak(r.reply) {
                            if (autoMode) {
                                status = "এবার তুমি বলো..."
                                listenHolder[0]()
                            }
                        }
                    } else {
                        status = "উত্তর তৈরি! সঠিক বাক্যটি শুনে আবার বলো।"
                    }
                } catch (e: Exception) {
                    autoMode = false
                    status = "AI সার্ভারে সংযোগ হয়নি। ইন্টারনেট ও Backend URL পরীক্ষা করো।"
                    explanation = e.message ?: "Connection failed"
                } finally {
                    loading = false
                }
            }
        }
    }

    listenHolder[0] = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak in English")
        }
        speechLauncher.launch(intent)
    }

    MaterialTheme(colorScheme = lightColorScheme(primary = Blue, background = Pale)) {
        Column(Modifier.fillMaxSize().background(Pale).verticalScroll(rememberScrollState()).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("RAJU AI", color = Navy, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                    Text("ENGLISH SPEAKING TUTOR", color = Blue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Text("বাংলা • English", color = Navy, fontSize = 12.sp)
            }
            Spacer(Modifier.height(18.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Navy), shape = RoundedCornerShape(26.dp)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    TeacherVideo(speaking = speaking)
                    Spacer(Modifier.height(12.dp))
                    Text("Your personal AI English coach", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text("Speak naturally. Learn from every mistake.", color = Color(0xFFD9E1FF), fontSize = 13.sp)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { onSpeak(nextReply) {} }, colors = ButtonDefaults.buttonColors(containerColor = Blue)) {
                        Icon(Icons.Default.VolumeUp, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("শিক্ষকের কথা শুনুন")
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text("কথোপকথন", color = Navy, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("AI Teacher", color = Blue, fontWeight = FontWeight.Bold)
                    Text("“$nextReply”", color = Navy, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(10.dp))
                    Text(status, color = Navy)
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            if (autoMode) {
                                autoMode = false
                                onStop()
                                status = "কথোপকথন বন্ধ।"
                            } else {
                                autoMode = true
                                status = "শিক্ষক কথা বলছেন..."
                                onSpeak(nextReply) {
                                    if (autoMode) {
                                        status = "এবার তুমি বলো..."
                                        listenHolder[0]()
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = if (autoMode) Color(0xFFD64545) else Navy)
                    ) {
                        Text(if (autoMode) "কথোপকথন বন্ধ করুন" else "স্বয়ংক্রিয় কথোপকথন শুরু করুন")
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { listenHolder[0]() },
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Blue)
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("মাইক্রোফোনে উত্তর দিন")
                    }
                    if (loading) {
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            }
            if (heard.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("তুমি বলেছ", color = Color.Gray, fontWeight = FontWeight.Bold)
                        Text(heard, color = Navy, fontSize = 18.sp)
                        Divider(Modifier.padding(vertical = 10.dp))
                        Text("সঠিক বাক্য", color = Blue, fontWeight = FontWeight.Bold)
                        Text(corrected, color = Navy, fontSize = 18.sp)
                        TextButton(onClick = { onSpeak(pronunciation.ifBlank { corrected }) {} }) {
                            Icon(Icons.Default.VolumeUp, contentDescription = null)
                            Text("সঠিক উচ্চারণ শুনুন")
                        }
                        Text("কেন ভুল হয়েছে", color = Blue, fontWeight = FontWeight.Bold)
                        Text(explanation, color = Navy)
                        Spacer(Modifier.height(8.dp))
                        Text("বাংলা অর্থ ও ব্যাখ্যা", color = Color.Gray, fontWeight = FontWeight.Bold)
                        Text(bengali, color = Navy)
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            Text("Created by Raju", color = Navy, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterHorizontally))
            Text("Practice a little every day.", color = Color.Gray, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(16.dp))
        }
    }
}
