package com.example.musicplayerapp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.core.app.NotificationCompat
import java.util.Locale

class AiService : Service(), TextToSpeech.OnInitListener {

    companion object {
        const val CHANNEL_ID = "SkyAiChannel"
        const val NOTIFICATION_ID = 1001
        
        private var sleepTimerHandler: Handler? = null
        private var sleepTimerRunnable: Runnable? = null
        private var pendingSongCandidates: List<Song>? = null
    }

    private var wakeLock: PowerManager.WakeLock? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var isListening = false
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Songbirds:SkyAiWakeLock").apply {
            acquire(10 * 60 * 1000L)
        }

        createNotificationChannel()
        startForeground(NOTIFICATION_ID, createNotification())

        tts = TextToSpeech(this, this)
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
                    handler.post { startBackgroundListening() }
                }
                override fun onError(utteranceId: String?) {
                    handler.post { startBackgroundListening() }
                }
            })
            startBackgroundListening()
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
        params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "SkyServiceSpeechUtterance")
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, "SkyServiceSpeechUtterance")
    }

    private fun startBackgroundListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return

        handler.post {
            try {
                speechRecognizer?.destroy()
                speechRecognizer = null
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            isListening = true
                        }
                        override fun onBeginningOfSpeech() {}
                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}
                        override fun onEndOfSpeech() {}
                        override fun onError(error: Int) {
                            isListening = false
                            val delayMs = if (error == 8 || error == 9) 3000L else 1200L
                            handler.postDelayed({ startBackgroundListening() }, delayMs)
                        }
                        override fun onResults(results: Bundle?) {
                            isListening = false
                            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            if (!matches.isNullOrEmpty()) {
                                handleBackgroundVoiceCommand(matches[0])
                            } else {
                                handler.postDelayed({ startBackgroundListening() }, 1000L)
                            }
                        }
                        override fun onPartialResults(partialResults: Bundle?) {}
                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                }
                speechRecognizer?.startListening(intent)
            } catch (e: Exception) {
                e.printStackTrace()
                handler.postDelayed({ startBackgroundListening() }, 2000L)
            }
        }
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

    private fun handleBackgroundVoiceCommand(message: String) {
        val userName = getSharedPreferences("MusicPlayerPrefs", MODE_PRIVATE).getString("user_name", "User") ?: "User"
        val lower = message.lowercase().trim()
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        // 1. Stop speech
        if (lower == "stop" || lower == "stop talking" || lower == "be quiet" || lower == "shh" || lower == "shut up") {
            tts?.stop()
            pendingSongCandidates = null
            handler.postDelayed({ startBackgroundListening() }, 1000L)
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
                MusicPlayer.playSong(chosen, applicationContext)
                speak("Playing option ${selectedIndex + 1}, ${chosen.title} by ${chosen.artist}! 🎶")
                return
            } else {
                pendingSongCandidates = null // reset on mismatch
            }
        }

        // 3. Volume controls
        if (lower.contains("volume up") || lower.contains("louder") || lower.contains("turn it up")) {
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            speak("Turning volume up for you, $userName! 🔊")
            return
        }

        if (lower.contains("volume down") || lower.contains("quieter") || lower.contains("turn it down")) {
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            speak("Turning volume down, $userName! 🔉")
            return
        }

        if (lower.contains("mute") || lower.contains("silence")) {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI)
            speak("Muted music audio, $userName! 🔇")
            return
        }

        // 4. Sleep timer
        if (lower.contains("sleep timer") || lower.contains("timer for") || (lower.contains("stop") && lower.contains("minute"))) {
            val digits = Regex("\\d+").find(lower)?.value?.toIntOrNull() ?: 15
            sleepTimerHandler?.removeCallbacks(sleepTimerRunnable ?: Runnable {})
            sleepTimerRunnable = Runnable {
                MusicPlayer.pause()
                speak("Sleep timer finished, $userName! Pausing music. Nighty night! 🌙")
            }
            sleepTimerHandler = Handler(Looper.getMainLooper())
            sleepTimerHandler?.postDelayed(sleepTimerRunnable!!, digits * 60 * 1000L)
            speak("Sleep timer set for $digits minutes, $userName! 🌙")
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
                MusicPlayer.playSong(playlistSongs[0], applicationContext)
            }
            speak("Created your '$playlistTitle' playlist with ${playlistSongs.size} songs, $userName! 🎶")
            return
        }

        // 6. What's playing
        if (lower.contains("what's playing") || lower.contains("what song") || lower.contains("who sings") || lower.contains("current song")) {
            val current = MusicPlayer.currentSong
            if (current != null) {
                speak("Currently playing ${current.title} by ${current.artist}, $userName! 🎶")
            } else {
                speak("No song is currently playing, $userName!")
            }
            return
        }

        // 7. Pause
        if (lower.contains("pause") || lower.contains("stop music") || lower.contains("stop playing")) {
            MusicPlayer.pause()
            speak("Paused the music for you, $userName! ⏸️")
            return
        }

        // 8. Next
        if (lower.contains("next") || lower.contains("skip") || lower.contains("skip song")) {
            MusicPlayer.playNext()
            val songName = MusicPlayer.currentSong?.let { "${it.title} by ${it.artist}" } ?: ""
            speak("Skipping to the next song, $userName! $songName ⏭️")
            return
        }

        // 9. Previous
        if (lower.contains("previous") || lower.contains("go back") || lower.contains("back song") || lower == "back") {
            MusicPlayer.playPrevious()
            val songName = MusicPlayer.currentSong?.let { "${it.title} by ${it.artist}" } ?: ""
            speak("Going back to the previous track, $userName! $songName ⏮️")
            return
        }

        // 10. Roll the dice
        if (lower.contains("roll the dice") || lower.contains("roll dice") || lower.contains("play random") || lower.contains("random song") || lower.contains("shuffle")) {
            if (MusicPlayer.songList.isNotEmpty()) {
                val randomSong = MusicPlayer.songList.random()
                MusicPlayer.playSong(randomSong, applicationContext)
                speak("Rolling the dice $userName! 🎲 Playing ${randomSong.title} by ${randomSong.artist}")
            } else {
                speak("Your music library is empty, $userName! Please scan music first.")
            }
            return
        }

        // 11. Smart Disambiguation Play Match
        val matches = findTopMatchingSongs(message, MusicPlayer.songList, limit = 3)
        if (matches.isNotEmpty() && (lower.contains("play") || lower.contains("sky") || lower.contains("listen") || matches[0].second >= 0.50)) {
            if (matches.size > 1 && matches[0].second < 0.75 && (matches[0].second - matches[1].second < 0.15)) {
                // Ambiguous matches! Ask user to choose 1, 2, 3...
                pendingSongCandidates = matches.map { it.first }
                val listText = matches.mapIndexed { index, pair -> "${index + 1}: ${pair.first.title} by ${pair.first.artist}" }.joinToString(", ")
                speak("I found a few close matches, $userName! Did you mean: $listText? Say 1, 2, or 3.")
                return
            } else {
                pendingSongCandidates = null
                val chosen = matches[0].first
                MusicPlayer.playSong(chosen, applicationContext)
                val funPhrases = listOf(
                    "Ooh, absolute banger $userName! Spinning ${chosen.title} by ${chosen.artist} right now 🎶",
                    "Dropping the beat for ${chosen.title} by ${chosen.artist}! Enjoy the tunes, $userName 🎧",
                    "You got it, $userName! Turning up ${chosen.title} by ${chosen.artist} 🎵"
                )
                speak(funPhrases.random())
                return
            }
        }

        handler.postDelayed({ startBackgroundListening() }, 1000L)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "action_talk" -> {
                val aiIntent = Intent(this, ai::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                startActivity(aiIntent)
            }
            "action_dice" -> {
                if (MusicPlayer.songList.isNotEmpty()) {
                    val randomSong = MusicPlayer.songList.random()
                    MusicPlayer.playSong(randomSong, applicationContext)
                    val userName = getSharedPreferences("MusicPlayerPrefs", MODE_PRIVATE).getString("user_name", "User") ?: "User"
                    speak("Rolling the dice $userName! 🎲 Playing ${randomSong.title} by ${randomSong.artist}")
                }
            }
            "action_pause" -> {
                MusicPlayer.togglePlayPause()
            }
            "action_next" -> {
                MusicPlayer.playNext()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Sky AI Assistant",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Sky AI is running in the background listening for voice commands."
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        val activityIntent = Intent(this, ai::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val activityPending = PendingIntent.getActivity(
            this, 0, activityIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val talkIntent = Intent(this, AiService::class.java).apply { action = "action_talk" }
        val talkPending = PendingIntent.getService(this, 1, talkIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        val diceIntent = Intent(this, AiService::class.java).apply { action = "action_dice" }
        val dicePending = PendingIntent.getService(this, 2, diceIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        val pauseIntent = Intent(this, AiService::class.java).apply { action = "action_pause" }
        val pausePending = PendingIntent.getService(this, 3, pauseIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        val nextIntent = Intent(this, AiService::class.java).apply { action = "action_next" }
        val nextPending = PendingIntent.getService(this, 4, nextIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Sky AI Voice Assistant Active 🤖")
            .setContentText("Tap 'Talk' or use quick controls below")
            .setSmallIcon(R.drawable.logo_app)
            .setContentIntent(activityPending)
            .addAction(android.R.drawable.ic_btn_speak_now, "🎤 Talk", talkPending)
            .addAction(android.R.drawable.ic_media_play, "🎲 Dice", dicePending)
            .addAction(android.R.drawable.ic_media_pause, "⏯️ Pause", pausePending)
            .addAction(android.R.drawable.ic_media_next, "⏭️ Next", nextPending)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        speechRecognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
        if (wakeLock?.isHeld == true) {
            wakeLock?.release()
        }
    }
}
