package com.example.musicplayerapp

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.ai.client.generativeai.GenerativeModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

class ai : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var rvChat: RecyclerView
    private lateinit var etMessage: EditText
    private lateinit var btnSend: ImageButton
    private lateinit var btnMic: ImageButton
    private lateinit var btnApiKey: android.widget.Button
    private lateinit var tvSubtitle: TextView

    private val chatList = mutableListOf<ChatMessage>()
    private lateinit var chatAdapter: ChatAdapter

    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListeningLoopActive = false
    private var pendingSongCandidates: List<Song>? = null

    private val RECORD_AUDIO_REQUEST_CODE = 101

    data class ChatMessage(val text: String, val isUser: Boolean, val isTyping: Boolean = false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Wake up screen and show over lock screen
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val keyguardManager = getSystemService(KeyguardManager::class.java)
            keyguardManager?.requestDismissKeyguard(this, null)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }

        val prefs = getSharedPreferences("MusicPlayerPrefs", MODE_PRIVATE)
        val userProvidedKey = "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"
        if (prefs.getString("sky_api_key", "").isNullOrBlank() || !prefs.getString("sky_api_key", "")!!.startsWith("sk-or-v1")) {
            prefs.edit().putString("sky_api_key", userProvidedKey).apply()
        }

        enableEdgeToEdge()
        setContentView(R.layout.activity_ai)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val serviceIntent = Intent(this, AiService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }

        tts = TextToSpeech(this, this)

        rvChat = findViewById(R.id.rvChat)
        etMessage = findViewById(R.id.etMessage)
        btnSend = findViewById(R.id.btnSend)
        btnMic = findViewById(R.id.btnMic)
        btnApiKey = findViewById(R.id.btnApiKey)
        tvSubtitle = findViewById(R.id.tvSubtitle)

        chatAdapter = ChatAdapter(chatList)
        rvChat.layoutManager = LinearLayoutManager(this).apply { stackFromEnd = true }
        rvChat.adapter = chatAdapter

        val userName = getSharedPreferences("MusicPlayerPrefs", MODE_PRIVATE).getString("user_name", "User") ?: "User"
        addSkyMessage("Hey $userName! 🎧 I'm Sky, your music-obsessed AI companion! Ask me for recommendations, song stats, create playlists, or say 'Hey Sky, play [song name]'!")

        btnSend.setOnClickListener {
            val text = etMessage.text.toString().trim()
            if (text.isNotEmpty()) {
                etMessage.setText("")
                handleUserMessage(text)
            }
        }

        btnMic.setOnClickListener {
            checkAudioPermissionAndStartListening(showToast = true)
        }

        btnApiKey.setOnClickListener {
            showApiKeyDialog()
        }

        isListeningLoopActive = true
        checkAudioPermissionAndStartListening(showToast = false)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.getDefault()
            tts?.setSpeechRate(0.98f)
            tts?.setPitch(1.05f)
            selectHumanVoice()
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    runOnUiThread { restartContinuousListening() }
                }
                override fun onError(utteranceId: String?) {
                    runOnUiThread { restartContinuousListening() }
                }
            })
        }
    }

    private fun selectHumanVoice() {
        tts?.let { t ->
            try {
                val voices = t.voices
                if (!voices.isNullOrEmpty()) {
                    val bestVoice = voices.find { voice ->
                        voice.quality >= Voice.QUALITY_HIGH &&
                        voice.locale.language == Locale.getDefault().language
                    } ?: voices.find { voice ->
                        voice.name.contains("en-us", ignoreCase = true) ||
                        voice.name.contains("neural", ignoreCase = true) ||
                        voice.name.contains("network", ignoreCase = true)
                    }
                    bestVoice?.let { t.voice = it }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun speak(text: String) {
        val params = Bundle()
        params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "SkySpeechUtterance")
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, "SkySpeechUtterance")
    }

    private fun checkAudioPermissionAndStartListening(showToast: Boolean = false) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), RECORD_AUDIO_REQUEST_CODE)
        } else {
            startVoiceRecognition(showToast)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == RECORD_AUDIO_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startVoiceRecognition(showToast = true)
            } else {
                Toast.makeText(this, "Microphone permission is required for voice commands.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun startVoiceRecognition(showToast: Boolean = false) {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            if (showToast) Toast.makeText(this, "Speech recognition is not available on this device.", Toast.LENGTH_SHORT).show()
            return
        }

        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    tvSubtitle.text = "🟢 Listening for commands..."
                    if (showToast) Toast.makeText(this@ai, "Listening for commands...", Toast.LENGTH_SHORT).show()
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    tvSubtitle.text = "Online & Active (Hands-free)"
                    restartContinuousListening()
                }
                override fun onResults(results: Bundle?) {
                    tvSubtitle.text = "Online & Active (Hands-free)"
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    if (!matches.isNullOrEmpty()) {
                        val spokenText = matches[0]
                        handleUserMessage(spokenText)
                    } else {
                        restartContinuousListening()
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
        }
        speechRecognizer?.startListening(intent)
    }

    private fun restartContinuousListening() {
        if (isListeningLoopActive && !isFinishing && !isDestroyed) {
            window.decorView.postDelayed({
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    startVoiceRecognition(showToast = false)
                }
            }, 800)
        }
    }

    private fun findSimilarSong(current: Song?): Song? {
        if (current == null) return MusicPlayer.songList.randomOrNull()
        
        val otherSongs = MusicPlayer.songList.filter { it.path != current.path }
        if (otherSongs.isEmpty()) return null

        if (!current.genre.isNullOrBlank()) {
            val sameGenre = otherSongs.filter { it.genre?.equals(current.genre, ignoreCase = true) == true }
            if (sameGenre.isNotEmpty()) return sameGenre.random()
        }

        if (!current.mood.isNullOrBlank()) {
            val sameMood = otherSongs.filter { it.mood?.equals(current.mood, ignoreCase = true) == true }
            if (sameMood.isNotEmpty()) return sameMood.random()
        }

        val sameArtist = otherSongs.filter { it.artist.equals(current.artist, ignoreCase = true) || it.artist.contains(current.artist, ignoreCase = true) }
        if (sameArtist.isNotEmpty()) return sameArtist.random()

        return otherSongs.randomOrNull()
    }

    private fun findTopMatchingSongs(query: String, songs: List<Song>, limit: Int = 3): List<Pair<Song, Double>> {
        if (query.isBlank() || songs.isEmpty()) return emptyList()
        val cleanQuery = cleanText(query)

        val scoredList = mutableListOf<Pair<Song, Double>>()
        for (song in songs) {
            val titleClean = cleanText(song.title)
            val artistClean = cleanText(song.artist)
            val fullClean = "$titleClean $artistClean"

            val titleScore = similarityScore(cleanQuery, titleClean)
            val artistScore = similarityScore(cleanQuery, artistClean)
            val fullScore = similarityScore(cleanQuery, fullClean)

            val maxScore = maxOf(titleScore, artistScore, fullScore)
            if (maxScore >= 0.22) {
                scoredList.add(Pair(song, maxScore))
            }
        }

        return scoredList.sortedByDescending { it.second }.take(limit)
    }

    private fun cleanText(input: String): String {
        return input.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), "")
            .replace(Regex("\\s+"), " ")
            .replace(Regex("^(play|listen to|put on|song|track|music|by|the|a|an|sky)\\s+"), "")
            .trim()
    }

    private fun similarityScore(s1: String, s2: String): Double {
        if (s1.isBlank() || s2.isBlank()) return 0.0
        if (s1 == s2) return 1.0

        val tokens1 = s1.split(" ").filter { it.isNotBlank() }.toSet()
        val tokens2 = s2.split(" ").filter { it.isNotBlank() }.toSet()
        val intersection = tokens1.intersect(tokens2).size
        val union = tokens1.union(tokens2).size
        val jaccard = if (union > 0) intersection.toDouble() / union else 0.0

        val distance = levenshteinDistance(s1, s2)
        val maxLen = maxOf(s1.length, s2.length)
        val levSim = if (maxLen > 0) 1.0 - (distance.toDouble() / maxLen) else 0.0

        return maxOf(jaccard, levSim)
    }

    private fun levenshteinDistance(lhs: CharSequence, rhs: CharSequence): Int {
        val lhsLength = lhs.length
        val rhsLength = rhs.length
        var cost = IntArray(lhsLength + 1) { it }
        var newCost = IntArray(lhsLength + 1) { 0 }

        for (i in 1..rhsLength) {
            newCost[0] = i
            for (j in 1..lhsLength) {
                val match = if (lhs[j - 1] == rhs[i - 1]) 0 else 1
                val costReplace = cost[j - 1] + match
                val costInsert = cost[j] + 1
                val costDelete = newCost[j - 1] + 1
                newCost[j] = minOf(costInsert, minOf(costDelete, costReplace))
            }
            val swap = cost
            cost = newCost
            newCost = swap
        }
        return cost[lhsLength]
    }

    private fun getMusicContextSummary(): String {
        val songs = MusicPlayer.songList
        val totalSongs = songs.size
        val currentSong = MusicPlayer.currentSong
        val currentSongInfo = currentSong?.let { "${it.title} by ${it.artist} (Genre: ${it.genre ?: "Unknown"}, Mood: ${it.mood ?: "Unknown"})" } ?: "No song playing currently"
        val topSongs = songs.sortedByDescending { it.playCount }.take(10)
            .joinToString("; ") { "${it.title} by ${it.artist} (${it.playCount} plays)" }
        val recentlyPlayed = MusicPlayer.recentlyPlayed.take(5)
            .joinToString("; ") { "${it.title} by ${it.artist}" }
        val playlists = PlaylistManager.playlists
            .joinToString("; ") { "${it.title} (${it.songs.size} songs)" }
        val sampleSongs = songs.take(30).joinToString("; ") { "${it.title} by ${it.artist}" }

        return """
            User's Music Library & Statistics:
            - Currently Playing Song Right Now: $currentSongInfo
            - Total Songs in Library: $totalSongs
            - Top Played Songs: [${if (topSongs.isBlank()) "None played yet" else topSongs}]
            - Recently Played Songs: [${if (recentlyPlayed.isBlank()) "None" else recentlyPlayed}]
            - Playlists: [${if (playlists.isBlank()) "None" else playlists}]
            - Songs in Library: [$sampleSongs]
        """.trimIndent()
    }

    private fun handleUserMessage(message: String) {
        addUserMessage(message)

        val userName = getSharedPreferences("MusicPlayerPrefs", MODE_PRIVATE).getString("user_name", "User") ?: "User"
        val lower = message.lowercase().trim()
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        // 1. Stop command
        if (lower == "stop" || lower == "stop talking" || lower == "be quiet" || lower == "shh" || lower == "shut up") {
            tts?.stop()
            pendingSongCandidates = null
            addSkyMessage("Got it $userName, zip it! 🤐 I'm all ears when you need me.")
            restartContinuousListening()
            return
        }

        // 2. Check if waiting for number selection (1, 2, 3...)
        if (pendingSongCandidates != null && pendingSongCandidates!!.isNotEmpty()) {
            val candidates = pendingSongCandidates!!
            val selectedIndex = when {
                lower.contains("1") || lower.contains("one") || lower.contains("first") -> 0
                lower.contains("2") || lower.contains("two") || lower.contains("second") -> 1
                lower.contains("3") || lower.contains("three") || lower.contains("third") -> 2
                lower.contains("4") || lower.contains("four") || lower.contains("fourth") -> 3
                else -> null
            }

            if (selectedIndex != null && selectedIndex < candidates.size) {
                val chosen = candidates[selectedIndex]
                pendingSongCandidates = null
                MusicPlayer.playSong(chosen, this)
                val responseText = "Playing option ${selectedIndex + 1}, ${chosen.title} by ${chosen.artist}! 🎶"
                addSkyMessage(responseText)
                speak(responseText)
                return
            } else {
                pendingSongCandidates = null
            }
        }

        // 3. Volume controls
        if (lower.contains("volume up") || lower.contains("louder") || lower.contains("turn it up")) {
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            val responseText = "Turning volume up for you, $userName! 🔊"
            addSkyMessage(responseText)
            speak(responseText)
            return
        }

        if (lower.contains("volume down") || lower.contains("quieter") || lower.contains("turn it down")) {
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            val responseText = "Turning volume down, $userName! 🔉"
            addSkyMessage(responseText)
            speak(responseText)
            return
        }

        if (lower.contains("mute") || lower.contains("silence")) {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI)
            val responseText = "Muted music audio, $userName! 🔇"
            addSkyMessage(responseText)
            speak(responseText)
            return
        }

        // 4. Sleep timer
        if (lower.contains("sleep timer") || lower.contains("timer for") || (lower.contains("stop") && lower.contains("minute"))) {
            val digits = Regex("\\d+").find(lower)?.value?.toIntOrNull() ?: 15
            Handler(Looper.getMainLooper()).postDelayed({
                MusicPlayer.pause()
                val finishMsg = "Sleep timer finished, $userName! Pausing music. Nighty night! 🌙"
                addSkyMessage(finishMsg)
                speak(finishMsg)
            }, digits * 60 * 1000L)

            val responseText = "Sleep timer set for $digits minutes, $userName! 🌙"
            addSkyMessage(responseText)
            speak(responseText)
            return
        }

        // 5. Create AI playlist
        if (lower.contains("create playlist") || lower.contains("make a playlist") || lower.contains("make playlist")) {
            val theme = lower.replace("create playlist", "").replace("make a playlist", "").replace("make playlist", "").trim()
            val playlistTitle = if (theme.isNotBlank()) theme.replaceFirstChar { it.uppercase() } else "AI Mix"
            
            val matchingSongs = if (theme.isNotBlank()) {
                MusicPlayer.songList.filter { 
                    it.title.contains(theme, ignoreCase = true) || 
                    it.artist.contains(theme, ignoreCase = true) || 
                    it.genre?.contains(theme, ignoreCase = true) == true || 
                    it.mood?.contains(theme, ignoreCase = true) == true 
                }
            } else emptyList()

            val playlistSongs = if (matchingSongs.isNotEmpty()) matchingSongs.toMutableList() else MusicPlayer.songList.shuffled().take(10).toMutableList()

            val newPlaylist = PlaylistData(
                id = "ai_playlist_${System.currentTimeMillis()}",
                title = "$playlistTitle (Sky AI)",
                songs = playlistSongs
            )
            PlaylistManager.playlists.add(newPlaylist)
            PlaylistManager.savePlaylists(applicationContext)

            if (playlistSongs.isNotEmpty()) {
                MusicPlayer.playSong(playlistSongs[0], this)
            }
            val responseText = "Created your '$playlistTitle' playlist with ${playlistSongs.size} songs, $userName! 🎶"
            addSkyMessage(responseText)
            speak(responseText)
            return
        }

        // 6. What's playing
        if (lower.contains("what's playing") || lower.contains("what song") || lower.contains("who sings") || lower.contains("current song")) {
            val current = MusicPlayer.currentSong
            if (current != null) {
                val responseText = "Currently playing ${current.title} by ${current.artist}, $userName! 🎶"
                addSkyMessage(responseText)
                speak(responseText)
            } else {
                val responseText = "No song is currently playing, $userName!"
                addSkyMessage(responseText)
                speak(responseText)
            }
            return
        }

        // 7. Play similar
        if (lower.contains("similar") || lower.contains("something like") || lower.contains("like this")) {
            val current = MusicPlayer.currentSong
            val similar = findSimilarSong(current)
            if (similar != null) {
                MusicPlayer.playSong(similar, this)
                val currentText = current?.let { "since you like ${it.title}, " } ?: ""
                val responseText = "Ooh, $currentText I picked ${similar.title} by ${similar.artist} for you, $userName! 🎵"
                addSkyMessage(responseText)
                speak(responseText)
            } else {
                val responseText = "I couldn't find a similar song in your library, $userName!"
                addSkyMessage(responseText)
                speak(responseText)
            }
            return
        }

        // 8. Pause
        if (lower.contains("pause") || lower.contains("stop music") || lower.contains("stop playing")) {
            MusicPlayer.pause()
            val responseText = "Paused the music for you, $userName! ⏸️"
            addSkyMessage(responseText)
            speak(responseText)
            return
        }

        // 9. Next
        if (lower.contains("next") || lower.contains("skip") || lower.contains("skip song")) {
            MusicPlayer.playNext()
            val songName = MusicPlayer.currentSong?.let { "${it.title} by ${it.artist}" } ?: ""
            val responseText = "Skipping to the next song, $userName! $songName ⏭️"
            addSkyMessage(responseText)
            speak(responseText)
            return
        }

        // 10. Previous
        if (lower.contains("previous") || lower.contains("go back") || lower.contains("back song") || lower == "back") {
            MusicPlayer.playPrevious()
            val songName = MusicPlayer.currentSong?.let { "${it.title} by ${it.artist}" } ?: ""
            val responseText = "Going back to the previous track, $userName! $songName ⏮️"
            addSkyMessage(responseText)
            speak(responseText)
            return
        }

        // 11. Roll the dice
        if (lower.contains("roll the dice") || lower.contains("roll dice") || lower.contains("play random") || lower.contains("random song") || lower.contains("shuffle")) {
            if (MusicPlayer.songList.isNotEmpty()) {
                val randomSong = MusicPlayer.songList.random()
                MusicPlayer.playSong(randomSong, this)
                val responseText = "Rolling the dice $userName! 🎲 Playing ${randomSong.title} by ${randomSong.artist}"
                addSkyMessage(responseText)
                speak(responseText)
            } else {
                val responseText = "Your music library is empty, $userName! Please scan music first."
                addSkyMessage(responseText)
                speak(responseText)
            }
            return
        }

        // 12. Smart Disambiguation Match
        val matches = findTopMatchingSongs(message, MusicPlayer.songList, limit = 3)
        if (matches.isNotEmpty() && (lower.contains("play") || lower.contains("sky") || lower.contains("listen") || matches[0].second >= 0.50)) {
            if (matches.size > 1 && matches[0].second < 0.75 && (matches[0].second - matches[1].second < 0.15)) {
                pendingSongCandidates = matches.map { it.first }
                val listText = matches.mapIndexed { index, pair -> "${index + 1}: ${pair.first.title} by ${pair.first.artist}" }.joinToString(", ")
                val responseText = "I found a few close matches, $userName! Did you mean: $listText? Say 1, 2, or 3."
                addSkyMessage(responseText)
                speak(responseText)
                return
            } else {
                pendingSongCandidates = null
                val chosen = matches[0].first
                MusicPlayer.playSong(chosen, this)
                val funPhrases = listOf(
                    "Ooh, absolute banger $userName! Spinning ${chosen.title} by ${chosen.artist} right now 🎶",
                    "Dropping the beat for ${chosen.title} by ${chosen.artist}! Enjoy the tunes, $userName 🎧",
                    "You got it, $userName! Turning up ${chosen.title} by ${chosen.artist} 🎵"
                )
                val responseText = funPhrases.random()
                addSkyMessage(responseText)
                speak(responseText)
                return
            }
        }

        queryAiWithLoading(message, userName)
    }

    private fun queryAiWithLoading(prompt: String, userName: String) {
        val prefs = getSharedPreferences("MusicPlayerPrefs", MODE_PRIVATE)
        val apiKey = prefs.getString("sky_api_key", "").orEmpty()

        if (apiKey.isBlank()) {
            val defaultMsg = "Hello $userName! To chat with me using AI, please set your free API key (OpenRouter starting with sk-or-v1, Gemini starting with AIza, or Groq starting with gsk_) by clicking 'API Key' above."
            addSkyMessage(defaultMsg)
            speak(defaultMsg)
            return
        }

        val typingIndex = addTypingIndicator()
        val musicContext = getMusicContextSummary()

        lifecycleScope.launch(Dispatchers.IO) {
            var aiReply: String
            try {
                if (apiKey.startsWith("AIza")) {
                    // Google Gemini API
                    val generativeModel = GenerativeModel(
                        modelName = "gemini-1.5-flash",
                        apiKey = apiKey
                    )
                    val systemPrompt = "You are Sky, a vibrant, music-obsessed, witty AI music assistant and companion inside Songbirds. The user's name is $userName. Address them as $userName. Your vibe: energetic like a cool radio DJ and best friend! Use fun music slang/emojis, keep responses punchy, clever, and brief. Here is their full music library & song stats:\n$musicContext\nAnswer their question with enthusiasm and personality!"
                    val response = generativeModel.generateContent("$systemPrompt\nUser: $prompt")
                    aiReply = response.text ?: "I'm here for you, $userName!"
                } else if (apiKey.startsWith("sk-or-v1")) {
                    // OpenRouter API
                    val openRouterModelsToTry = listOf(
                        "openrouter/auto",
                        "deepseek/deepseek-r1:free",
                        "deepseek/deepseek-chat:free",
                        "meta-llama/llama-3.1-8b-instruct:free",
                        "qwen/qwen-2.5-72b-instruct:free"
                    )

                    var responseText: String? = null
                    var lastErrorMsg = ""

                    for (model in openRouterModelsToTry) {
                        try {
                            val url = URL("https://openrouter.ai/api/v1/chat/completions")
                            val conn = url.openConnection() as HttpURLConnection
                            conn.requestMethod = "POST"
                            conn.setRequestProperty("Authorization", "Bearer $apiKey")
                            conn.setRequestProperty("Content-Type", "application/json")
                            conn.doOutput = true

                            val jsonBody = JSONObject().apply {
                                put("model", model)
                                val messages = JSONArray().apply {
                                    put(JSONObject().apply {
                                        put("role", "system")
                                        put("content", "You are Sky, a vibrant, music-obsessed, witty AI music assistant and companion inside Songbirds. The user's name is $userName. Address them as $userName. Your vibe: energetic like a cool radio DJ and best friend! Use fun music slang/emojis, keep responses punchy, clever, and brief. Here is their full music library & song stats:\n$musicContext\nAnswer their question with enthusiasm and personality!")
                                    })
                                    put(JSONObject().apply {
                                        put("role", "user")
                                        put("content", prompt)
                                    })
                                }
                                put("messages", messages)
                            }

                            conn.outputStream.use { os ->
                                val input = jsonBody.toString().toByteArray(Charsets.UTF_8)
                                os.write(input, 0, input.size)
                            }

                            val responseCode = conn.responseCode
                            if (responseCode == 200) {
                                val responseString = conn.inputStream.bufferedReader().use { it.readText() }
                                val jsonResponse = JSONObject(responseString)
                                val choices = jsonResponse.getJSONArray("choices")
                                if (choices.length() > 0) {
                                    val messageObj = choices.getJSONObject(0).getJSONObject("message")
                                    responseText = messageObj.getString("content").trim()
                                    if (!responseText.isNullOrEmpty()) break
                                }
                            } else {
                                val errorString = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: "HTTP error $responseCode"
                                lastErrorMsg = errorString
                            }
                        } catch (e: Exception) {
                            lastErrorMsg = e.localizedMessage ?: "Unknown error"
                        }
                    }

                    aiReply = responseText ?: "OpenRouter Error: $lastErrorMsg"
                } else {
                    // Groq API
                    val modelsToTry = listOf(
                        "llama-3.3-70b-versatile",
                        "llama-3.2-3b-preview",
                        "llama-3.2-1b-preview",
                        "gemma2-9b-it"
                    )

                    var responseText: String? = null
                    var lastErrorMsg = ""

                    for (model in modelsToTry) {
                        try {
                            val url = URL("https://api.groq.com/openai/v1/chat/completions")
                            val conn = url.openConnection() as HttpURLConnection
                            conn.requestMethod = "POST"
                            conn.setRequestProperty("Authorization", "Bearer $apiKey")
                            conn.setRequestProperty("Content-Type", "application/json")
                            conn.doOutput = true

                            val jsonBody = JSONObject().apply {
                                put("model", model)
                                val messages = JSONArray().apply {
                                    put(JSONObject().apply {
                                        put("role", "system")
                                        put("content", "You are Sky, a vibrant, music-obsessed, witty AI music assistant and companion inside Songbirds. The user's name is $userName. Address them as $userName. Your vibe: energetic like a cool radio DJ and best friend! Use fun music slang/emojis, keep responses punchy, clever, and brief. Here is their full music library & song stats:\n$musicContext\nAnswer their question with enthusiasm and personality!")
                                    })
                                    put(JSONObject().apply {
                                        put("role", "user")
                                        put("content", prompt)
                                    })
                                }
                                put("messages", messages)
                            }

                            conn.outputStream.use { os ->
                                val input = jsonBody.toString().toByteArray(Charsets.UTF_8)
                                os.write(input, 0, input.size)
                            }

                            val responseCode = conn.responseCode
                            if (responseCode == 200) {
                                val responseString = conn.inputStream.bufferedReader().use { it.readText() }
                                val jsonResponse = JSONObject(responseString)
                                val choices = jsonResponse.getJSONArray("choices")
                                if (choices.length() > 0) {
                                    val messageObj = choices.getJSONObject(0).getJSONObject("message")
                                    responseText = messageObj.getString("content").trim()
                                    if (!responseText.isNullOrEmpty()) break
                                }
                            } else {
                                val errorString = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: "HTTP error $responseCode"
                                lastErrorMsg = errorString
                            }
                        } catch (e: Exception) {
                            lastErrorMsg = e.localizedMessage ?: "Unknown error"
                        }
                    }

                    aiReply = responseText ?: "Groq Error: $lastErrorMsg"
                }
            } catch (e: Exception) {
                aiReply = "Error: ${e.localizedMessage}"
            }

            withContext(Dispatchers.Main) {
                removeTypingIndicator(typingIndex)
                addSkyMessage(aiReply)
                speak(aiReply)
            }
        }
    }

    private fun addUserMessage(text: String) {
        chatList.add(ChatMessage(text, true))
        chatAdapter.notifyItemInserted(chatList.size - 1)
        rvChat.scrollToPosition(chatList.size - 1)
    }

    private fun addSkyMessage(text: String) {
        chatList.add(ChatMessage(text, false))
        chatAdapter.notifyItemInserted(chatList.size - 1)
        rvChat.scrollToPosition(chatList.size - 1)
    }

    private fun addTypingIndicator(): Int {
        val message = ChatMessage("Sky is thinking...", false, isTyping = true)
        chatList.add(message)
        chatAdapter.notifyItemInserted(chatList.size - 1)
        rvChat.scrollToPosition(chatList.size - 1)
        return chatList.size - 1
    }

    private fun removeTypingIndicator(index: Int) {
        if (index in 0 until chatList.size && chatList[index].isTyping) {
            chatList.removeAt(index)
            chatAdapter.notifyItemRemoved(index)
        } else {
            val typingIndex = chatList.indexOfFirst { it.isTyping }
            if (typingIndex != -1) {
                chatList.removeAt(typingIndex)
                chatAdapter.notifyItemRemoved(typingIndex)
            }
        }
    }

    private fun showApiKeyDialog() {
        val input = EditText(this).apply {
            hint = "Enter API Key (sk-or-v1..., AIza..., or gsk_...)"
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            val prefs = getSharedPreferences("MusicPlayerPrefs", MODE_PRIVATE)
            setText(prefs.getString("sky_api_key", ""))
        }

        AlertDialog.Builder(this)
            .setTitle("Sky AI - API Key")
            .setMessage("Get a free API key from:\n• OpenRouter (openrouter.ai) - starts with sk-or-v1...\n• Google AI Studio (aistudio.google.com) - starts with AIza...\n• Groq Console (console.groq.com) - starts with gsk_")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val key = input.text.toString().trim()
                getSharedPreferences("MusicPlayerPrefs", MODE_PRIVATE).edit().putString("sky_api_key", key).apply()
                Toast.makeText(this, "API Key saved!", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        isListeningLoopActive = false
        tts?.stop()
        tts?.shutdown()
        speechRecognizer?.destroy()
    }

    class ChatAdapter(private val list: List<ChatMessage>) : RecyclerView.Adapter<ChatAdapter.ChatViewHolder>() {

        class ChatViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val tvMessage: TextView = view.findViewById(R.id.tvMessage)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChatViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_chat_message, parent, false)
            return ChatViewHolder(view)
        }

        override fun onBindViewHolder(holder: ChatViewHolder, position: Int) {
            val chat = list[position]
            holder.tvMessage.text = chat.text
            val layoutParams = holder.tvMessage.layoutParams as ViewGroup.MarginLayoutParams
            if (chat.isUser) {
                holder.tvMessage.setBackgroundResource(R.drawable.bg_user_bubble)
                layoutParams.marginStart = 100
                layoutParams.marginEnd = 16
            } else {
                holder.tvMessage.setBackgroundResource(R.drawable.bg_sky_bubble)
                if (chat.isTyping) {
                    holder.tvMessage.text = "Sky is thinking... 💭"
                }
                layoutParams.marginStart = 16
                layoutParams.marginEnd = 100
            }
            holder.tvMessage.layoutParams = layoutParams
        }

        override fun getItemCount(): Int = list.size
    }
}
