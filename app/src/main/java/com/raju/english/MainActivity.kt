package com.raju.english

import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

private val Navy = Color(0xFF101B35)
private val Blue = Color(0xFF4568F5)
private val Pale = Color(0xFFF3F6FF)

// Set this to your deployed HTTPS backend URL before building the release APK.
private const val API_BASE_URL = "https://raju-ai-apk.onrender.com"

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null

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
            }
        }
        setContent { RajuTutorApp(onSpeak = { speak(it) }) }
    }

    private fun speak(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "raju_tutor")
    }

    override fun onDestroy() {
        tts?.stop()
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
            reply = json.optString("reply", "Good effort! Let's try another sentence."),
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
fun RajuTutorApp(onSpeak: (String) -> Unit) {
    var heard by remember { mutableStateOf("") }
    var corrected by remember { mutableStateOf("তোমার ইংরেজি বলার পর এখানে সংশোধন দেখাবে।") }
    var explanation by remember { mutableStateOf("") }
    var bengali by remember { mutableStateOf("তোমার কথার বাংলা ব্যাখ্যা এখানে আসবে।") }
    var nextReply by remember { mutableStateOf("Hello! I'm Raju, your English coach. What is your name?") }
    var pronunciation by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("প্রস্তুত — মাইক্রোফোনে ইংরেজিতে উত্তর দাও।") }
    var loading by remember { mutableStateOf(false) }
    var conversationHistory by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
        if (spoken.isNotBlank()) {
            heard = spoken
            loading = true
            status = "AI শিক্ষক তোমার কথা বিশ্লেষণ করছে..."
            scope.launch {
                try {
                    val resultFromAi = askTutor(spoken, conversationHistory)
                    corrected = resultFromAi.corrected
                    explanation = resultFromAi.explanation
                    bengali = resultFromAi.bengali
                    nextReply = resultFromAi.reply
                    pronunciation = resultFromAi.pronunciation
                    conversationHistory = (conversationHistory + "\nStudent: " + spoken + "\nTutor: " + resultFromAi.reply).takeLast(2000)
                    status = "উত্তর তৈরি! সঠিক বাক্যটি শুনে আবার বলো।"
                } catch (e: Exception) {
                    status = "AI সার্ভারে সংযোগ হয়নি। ইন্টারনেট ও Backend URL পরীক্ষা করো।"
                    explanation = e.message ?: "Connection failed"
                } finally {
                    loading = false
                }
            }
        }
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
                    Image(
                        painter = painterResource(R.drawable.raju_profile),
                        contentDescription = "Raju profile photo",
                        modifier = Modifier.size(118.dp).clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("Your personal AI English coach", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text("Speak naturally. Learn from every mistake.", color = Color(0xFFD9E1FF), fontSize = 13.sp)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { onSpeak(nextReply) }, colors = ButtonDefaults.buttonColors(containerColor = Blue)) {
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
                    Button(
                        onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak in English")
                            }
                            speechLauncher.launch(intent)
                        },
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
                        TextButton(onClick = { onSpeak(pronunciation.ifBlank { corrected }) }) {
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
