package com.example.musicplayerapp

import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import android.util.Base64
import org.json.JSONObject
import org.json.JSONArray
import java.io.File
import kotlin.concurrent.thread
import kotlin.random.Random

class HomeActivity : AppCompatActivity(), SensorEventListener {
    private lateinit var sensorManager: SensorManager
    private var lastShakeTime: Long = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager.init(this)
        
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        
        enableEdgeToEdge()
        setContentView(R.layout.activity_home)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        ThemeManager.applyTheme(this)
        checkUserGreeting()

        intent?.let { handleIncomingShareIntent(it) }

        findViewById<View>(R.id.btnMoodButton).setOnClickListener {
            ThemeManager.showMoodDialog(this) {}
        }

        findViewById<View>(R.id.btnMoodButtonDuplicate).setOnClickListener {
            val intent = Intent(this, settings::class.java)
            startActivity(intent)
        }

        findViewById<Button>(R.id.btnScanMusic).setOnClickListener {
            MusicPlayer.scanMusic(this)
            Toast.makeText(this, "Music Scanned Successfully! (${MusicPlayer.songList.size} songs)", Toast.LENGTH_SHORT).show()
            val intent = Intent(this, SongListActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            startActivity(intent)
        }

        findViewById<Button>(R.id.btnSearchSong).setOnClickListener {
            val intent = Intent(this, SearchSong::class.java)
            startActivity(intent)
        }

        findViewById<Button>(R.id.btnPlaylists).setOnClickListener {
            val intent = Intent(this, Playlist::class.java)
            startActivity(intent)
        }

        findViewById<Button>(R.id.btnSkyAi).setOnClickListener {
            val intent = Intent(this, ai::class.java)
            startActivity(intent)
        }

        findViewById<LinearLayout>(R.id.navSongList).setOnClickListener {
            val intent = Intent(this, SongListActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            startActivity(intent)
        }

        findViewById<LinearLayout>(R.id.navSongPlaying).setOnClickListener {
            if (MusicPlayer.currentSong != null) {
                val intent = Intent(this, SongPlaying::class.java)
                intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                startActivity(intent)
            } else {
                Toast.makeText(this, "Please select a song from the list first", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.btnDice).setOnClickListener {
            if (MusicPlayer.songList.isNotEmpty()) {
                showDiceAnimation()
            } else {
                Toast.makeText(this, "Please scan music first!", Toast.LENGTH_SHORT).show()
            }
        }



        setupRecentlyPlayed()
        setupRecentlyAdded()
        setupTopTen()
        setupMountRushmore()
    }

    private fun setupMountRushmore() {
        val topArtists = MusicPlayer.getTopFourArtists(this)
        val slots = listOf(
            findViewById<View>(R.id.slot1),
            findViewById<View>(R.id.slot2),
            findViewById<View>(R.id.slot3),
            findViewById<View>(R.id.slot4)
        )

        slots.forEachIndexed { index, slot ->
            if (slot == null) return@forEachIndexed
            
            val tvSlotNumber = slot.findViewById<TextView>(R.id.tvSlotNumber)
            val layoutHidden = slot.findViewById<View>(R.id.layoutHidden)
            val layoutRevealed = slot.findViewById<View>(R.id.layoutRevealed)
            val ivArtistThumb = slot.findViewById<ImageView>(R.id.ivArtistThumb)
            val tvRevealedRank = slot.findViewById<TextView>(R.id.tvRevealedRank)
            val tvRevealedName = slot.findViewById<TextView>(R.id.tvRevealedName)
            val tvRevealedStats = slot.findViewById<TextView>(R.id.tvRevealedStats)

            tvSlotNumber.text = (index + 1).toString()
            
            // Set up data if artist exists for this rank
            if (index < topArtists.size) {
                val artist = topArtists[index]
                tvRevealedRank.text = "#${index + 1}"
                tvRevealedName.text = artist.name
                tvRevealedStats.text = "${artist.songCount} plays"
                
                if (artist.imageUri != null) {
                    Glide.with(this).load(artist.imageUri).circleCrop().into(ivArtistThumb)
                } else {
                    ivArtistThumb.setImageResource(R.drawable.iv_big_album_art)
                }

                tvRevealedName.setOnClickListener {
                    val intent = Intent(this, ArtistList::class.java)
                    intent.putExtra("ARTIST_NAME", artist.name)
                    startActivity(intent)
                }

                tvSlotNumber.setOnClickListener {
                    showRushmoreReveal(artist, index + 1, layoutHidden, layoutRevealed)
                }
            } else {
                // If no artist for this rank, clicking does nothing or shows "Empty"
                tvSlotNumber.setOnClickListener {
                    Toast.makeText(this, "Keep listening to fill this slot!", Toast.LENGTH_SHORT).show()
                }
            }
        }

        findViewById<View>(R.id.tvCheckArtists)?.setOnClickListener {
            val intent = Intent(this, SearchSong::class.java)
            // Ideally we'd tell SearchSong to filter by artist, but for now just open it
            startActivity(intent)
        }
    }

    private fun showRushmoreReveal(
        artist: ArtistSearchInfo,
        rank: Int,
        hiddenView: View,
        revealedView: View
    ) {
        val dialog = android.app.Dialog(this, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen)
        dialog.setContentView(R.layout.dialog_rushmore_reveal)
        dialog.show()

        val rvAnim = dialog.findViewById<RecyclerView>(R.id.rvRushmoreAnimation)
        val finalResult = dialog.findViewById<View>(R.id.llFinalResult)
        val blurredBg = dialog.findViewById<ImageView>(R.id.ivFinalBlurredBg)
        val darkOverlay = dialog.findViewById<View>(R.id.vDarkOverlay)
        val ivConfetti = dialog.findViewById<ImageView>(R.id.ivConfetti)
        
        dialog.findViewById<TextView>(R.id.tvFinalRank).text = "#$rank"
        dialog.findViewById<TextView>(R.id.tvFinalTitle).text = artist.name
        dialog.findViewById<TextView>(R.id.tvFinalPlays).text = "Total Plays: ${artist.songCount}"
        
        val finalArtView = dialog.findViewById<ImageView>(R.id.ivFinalArt)
        
        // Try to get a high quality image for the reveal
        if (artist.imageUri != null) {
            Glide.with(this).load(artist.imageUri).into(finalArtView)
            Glide.with(this).load(artist.imageUri).into(blurredBg)
        } else {
            val songByArtist = MusicPlayer.songList.find { it.artist.contains(artist.name, ignoreCase = true) }
            MusicPlayer.loadAlbumArt(songByArtist, finalArtView)
            MusicPlayer.loadAlbumArt(songByArtist, blurredBg)
        }
        
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            blurredBg.setRenderEffect(
                android.graphics.RenderEffect.createBlurEffect(60f, 60f, android.graphics.Shader.TileMode.CLAMP)
            )
        }

        // Horizontal Scroll Animation
        val animSongs = (MusicPlayer.songList.shuffled() + MusicPlayer.songList.shuffled()).take(40)
        val adapter = AnimationAdapter(animSongs)
        rvAnim.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        rvAnim.adapter = adapter
        
        val scrollDuration = 2500L
        val scrollDistance = 10000 

        // Dim background first
        darkOverlay.animate().alpha(1f).setDuration(400).start()
        
        // Start high speed horizontal scroll
        rvAnim.smoothScrollBy(scrollDistance, 0, android.view.animation.DecelerateInterpolator(), scrollDuration.toInt())
        
        Handler(Looper.getMainLooper()).postDelayed({
            rvAnim.animate().alpha(0f).scaleY(0.5f).setDuration(400).withEndAction {
                rvAnim.visibility = View.GONE
                
                // Show final result
                blurredBg.animate().alpha(0.6f).setDuration(800).start()
                
                finalResult.visibility = View.VISIBLE
                finalResult.alpha = 0f
                finalResult.translationY = 150f
                finalResult.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(700)
                    .setInterpolator(android.view.animation.OvershootInterpolator())
                    .withEndAction {
                        // Reveal on main screen
                        hiddenView.visibility = View.GONE
                        revealedView.visibility = View.VISIBLE
                        revealedView.alpha = 1f
                        
                        if (rank == 1 && ivConfetti != null) {
                            showConfettiEffect(ivConfetti)
                        }
                    }
                    .start()
            }.start()
        }, scrollDuration)

        dialog.findViewById<Button>(R.id.btnViewArtist).setOnClickListener {
            val intent = Intent(this, ArtistList::class.java)
            intent.putExtra("ARTIST_NAME", artist.name)
            startActivity(intent)
            dialog.dismiss()
        }

        dialog.findViewById<View>(R.id.dialogRoot).setOnClickListener { dialog.dismiss() }
    }

    private fun checkUserGreeting() {
        val prefs = getSharedPreferences("UserPrefs", MODE_PRIVATE)
        val name = prefs.getString("user_name", null)
        val tvGreeting = findViewById<TextView>(R.id.tvUserGreeting)

        if (name == null) {
            askForUserName()
        } else {
            tvGreeting.text = "Hey $name,"
        }
    }

    private fun askForUserName() {
        val editText = android.widget.EditText(this)
        editText.setHint("Enter your name")
        val container = LinearLayout(this)
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.setMargins(60, 20, 60, 20)
        editText.layoutParams = params
        container.addView(editText)

        android.app.AlertDialog.Builder(this)
            .setTitle("Welcome to Songbirds!")
            .setMessage("What's your name?")
            .setView(container)
            .setCancelable(false)
            .setPositiveButton("Start Listening") { _, _ ->
                val name = editText.text.toString().trim()
                if (name.isNotEmpty()) {
                    getSharedPreferences("UserPrefs", MODE_PRIVATE).edit()
                        .putString("user_name", name)
                        .apply()
                    findViewById<TextView>(R.id.tvUserGreeting).text = "Hey $name,"
                } else {
                    askForUserName() // Keep asking if empty
                }
            }
            .show()
    }

    private fun setupRecentlyPlayed() {
        val layoutRecent = findViewById<View>(R.id.layoutRecentlyPlayed) ?: return
        val rv = findViewById<RecyclerView>(R.id.rvRecentlyPlayed) ?: return
        
        val recentSongs = MusicPlayer.recentlyPlayed
        if (recentSongs.isEmpty()) {
            layoutRecent.visibility = View.GONE
            return
        }

        layoutRecent.visibility = View.VISIBLE
        
        rv.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        val adapter = RecentlyPlayedAdapter(recentSongs) { song ->
            MusicPlayer.playSong(song, this)
            val intent = Intent(this, SongPlaying::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            startActivity(intent)
        }
        rv.adapter = adapter
    }

    private fun setupRecentlyAdded() {
        val layoutAdded = findViewById<View>(R.id.layoutRecentlyAdded) ?: return
        val rv = findViewById<RecyclerView>(R.id.rvRecentlyAdded) ?: return
        
        val recentlyAddedSongs = MusicPlayer.getRecentlyAddedSongs()
        if (recentlyAddedSongs.isEmpty()) {
            layoutAdded.visibility = View.GONE
            return
        }

        layoutAdded.visibility = View.VISIBLE
        
        rv.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        val adapter = RecentlyPlayedAdapter(recentlyAddedSongs) { song ->
            MusicPlayer.playSong(song, this)
            val intent = Intent(this, SongPlaying::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            startActivity(intent)
        }
        rv.adapter = adapter
    }

    private fun setupTopTen() {
        val topSongs = MusicPlayer.getTopTenSongs()
        val layoutTopTen = findViewById<View>(R.id.layoutTopTen)
        
        if (topSongs.isEmpty()) {
            layoutTopTen.visibility = View.GONE
            return
        }
        
        layoutTopTen.visibility = View.VISIBLE
        
        // Setup Podium
        if (topSongs.size >= 1) {
            findViewById<View>(R.id.rank1).setOnClickListener { showTopReveal(topSongs[0], 1) }
            findViewById<View>(R.id.rank1).visibility = View.VISIBLE
        } else {
            findViewById<View>(R.id.rank1).visibility = View.INVISIBLE
        }
        
        if (topSongs.size >= 2) {
            findViewById<View>(R.id.rank2).setOnClickListener { showTopReveal(topSongs[1], 2) }
            findViewById<View>(R.id.rank2).visibility = View.VISIBLE
        } else {
            findViewById<View>(R.id.rank2).visibility = View.INVISIBLE
        }
        
        if (topSongs.size >= 3) {
            findViewById<View>(R.id.rank3).setOnClickListener { showTopReveal(topSongs[2], 3) }
            findViewById<View>(R.id.rank3).visibility = View.VISIBLE
        } else {
            findViewById<View>(R.id.rank3).visibility = View.INVISIBLE
        }
        
        // Setup List 4-10
        val container = findViewById<LinearLayout>(R.id.llTopRemaining)
        container.removeAllViews()
        
        for (i in 3 until topSongs.size) {
            val song = topSongs[i]
            val itemView = LayoutInflater.from(this).inflate(R.layout.item_top_list, container, false)
            
            itemView.findViewById<TextView>(R.id.tvRank).text = (i + 1).toString()
            itemView.findViewById<TextView>(R.id.tvSongTitle).text = song.title
            MusicPlayer.loadAlbumArt(song, itemView.findViewById(R.id.ivSongArt))
            
            val spacer = itemView.findViewById<View>(R.id.vSpacer)
            val params = spacer.layoutParams as LinearLayout.LayoutParams
            params.width = (i - 3) * 40
            spacer.layoutParams = params
            
            itemView.setOnClickListener { showTopReveal(song, i + 1) }
            container.addView(itemView)
        }
    }

    private fun showTopReveal(song: Song, rank: Int) {
        val dialog = android.app.Dialog(this, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen)
        dialog.setContentView(R.layout.dialog_top_reveal)
        dialog.show()

        val rv = dialog.findViewById<RecyclerView>(R.id.rvAnimation)
        val finalResult = dialog.findViewById<View>(R.id.llFinalResult)
        val blurredBg = dialog.findViewById<ImageView>(R.id.ivFinalBlurredBg)
        val darkOverlay = dialog.findViewById<View>(R.id.vDarkOverlay)
        val ivConfetti = dialog.findViewById<ImageView>(R.id.ivConfetti)
        
        dialog.findViewById<TextView>(R.id.tvFinalRank).text = "#$rank"
        dialog.findViewById<TextView>(R.id.tvFinalTitle).text = song.title
        dialog.findViewById<TextView>(R.id.tvFinalArtist).text = song.artist
        dialog.findViewById<TextView>(R.id.tvFinalPlays).text = "Plays: ${song.playCount}"
        
        val finalArtView = dialog.findViewById<ImageView>(R.id.ivFinalArt)
        MusicPlayer.loadAlbumArt(song, finalArtView)
        
        // Prepare blurred background early but keep hidden
        MusicPlayer.loadAlbumArt(song, blurredBg)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            blurredBg.setRenderEffect(
                android.graphics.RenderEffect.createBlurEffect(60f, 60f, android.graphics.Shader.TileMode.CLAMP)
            )
        }

        // Animation logic: 30 songs for a denser scroll
        val animSongs = (MusicPlayer.songList.shuffled() + MusicPlayer.songList.shuffled()).take(30)
        val adapter = AnimationAdapter(animSongs)
        rv.layoutManager = LinearLayoutManager(this, LinearLayoutManager.VERTICAL, false)
        rv.adapter = adapter
        
        val scrollDuration = 2000L // Faster (2 seconds)
        val scrollDistance = 8000 // Further distance for high speed
        
        rv.smoothScrollBy(0, scrollDistance, android.view.animation.DecelerateInterpolator(), scrollDuration.toInt())
        
        Handler(Looper.getMainLooper()).postDelayed({
            rv.animate().alpha(0f).scaleX(0.8f).scaleY(0.8f).setDuration(400).withEndAction {
                rv.visibility = View.GONE
                
                // Show final result with blurred background
                blurredBg.animate().alpha(0.6f).setDuration(800).start()
                darkOverlay.animate().alpha(1f).setDuration(800).start()
                
                finalResult.visibility = View.VISIBLE
                finalResult.alpha = 0f
                finalResult.translationY = 100f
                finalResult.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(600)
                    .setInterpolator(android.view.animation.OvershootInterpolator())
                    .withEndAction {
                        // Confetti for top 3
                        if (rank <= 3) {
                            showConfettiEffect(ivConfetti)
                        }
                    }
                    .start()
            }.start()
        }, scrollDuration)

        // Play Now Button
        dialog.findViewById<Button>(R.id.btnPlayFinal).setOnClickListener {
            MusicPlayer.playSong(song, this)
            val intent = Intent(this, SongPlaying::class.java)
            startActivity(intent)
            dialog.dismiss()
        }

        dialog.findViewById<View>(R.id.dialogRoot).setOnClickListener { dialog.dismiss() }
    }

    private fun showConfettiEffect(iv: ImageView) {
        // Since we don't have a specific confetti asset, we'll simulate it with a fade/pulse
        // of a gold-tinted star drawable if possible, or just a toast
        iv.visibility = View.VISIBLE
        iv.setImageResource(android.R.drawable.btn_star_big_on)
        iv.setColorFilter(android.graphics.Color.parseColor("#FFD700")) // Gold
        iv.alpha = 0f
        iv.scaleX = 0.5f
        iv.scaleY = 0.5f
        
        iv.animate()
            .alpha(0.5f)
            .scaleX(2f)
            .scaleY(2f)
            .setDuration(1000)
            .withEndAction {
                iv.animate().alpha(0f).setDuration(1000).start()
            }
            .start()
            
        Toast.makeText(this, "🏆 TOP $1 PERFORMANCE! 🏆", Toast.LENGTH_SHORT).show()
    }

    private fun showDiceAnimation() {
        val dialog = android.app.Dialog(this, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen)
        dialog.setContentView(R.layout.layout_dice_dialog)
        dialog.setCancelable(false)

        val ivDiceGif = dialog.findViewById<ImageView>(R.id.ivDiceGif)

        dialog.window?.let { window ->
            window.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
            window.setFlags(android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        }

        dialog.show()

        val gifResource = resources.getIdentifier("dice_action", "drawable", packageName)
        if (gifResource != 0) {
            Glide.with(this).asGif().load(gifResource).into(ivDiceGif)
        }

        val soundResource = resources.getIdentifier("rollingdicesound", "raw", packageName)
        if (soundResource != 0) {
            val mediaPlayer = MediaPlayer.create(this, soundResource)
            mediaPlayer.start()
            mediaPlayer.setOnCompletionListener { it.release() }
        }

        Handler(Looper.getMainLooper()).postDelayed({
            dialog.dismiss()
            
            val randomIndex = Random.nextInt(MusicPlayer.songList.size)
            val randomSong = MusicPlayer.songList[randomIndex]
            
            MusicPlayer.currentQueue = MusicPlayer.songList.toMutableList()
            MusicPlayer.playSong(randomSong, this)
            
            val intent = Intent(this, SongPlaying::class.java)
            startActivity(intent)
        }, 3000)
    }

    override fun onResume() {
        super.onResume()
        ThemeManager.applyTheme(this)
        setupRecentlyPlayed()
        setupRecentlyAdded()
        setupTopTen()
        
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }

        intent?.let { handleIncomingShareIntent(it) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent) {
        val action = intent.action
        val type = intent.type

        if (Intent.ACTION_SEND == action && type != null) {
            if ("text/plain" == type) {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT) ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
                if (!sharedText.isNullOrBlank()) {
                    val urlRegex = Regex("(https?://[^\\s]+)")
                    val match = urlRegex.find(sharedText)
                    val extractedUrl = match?.value ?: sharedText.trim()

                    val prefs = getSharedPreferences("MusicPlayerPrefs", MODE_PRIVATE)
                    prefs.edit().putString("pending_shared_video_url", extractedUrl).apply()

                    val current = MusicPlayer.currentSong
                    if (current != null) {
                        Toast.makeText(this, "Updating background video for ${current.title}! 🎬", Toast.LENGTH_SHORT).show()
                        val detailsIntent = Intent(this, SongDetails::class.java)
                        startActivity(detailsIntent)
                    } else {
                        Toast.makeText(this, "Press the 3-dots (Song details) on any song to set as background!", Toast.LENGTH_LONG).show()
                        val listIntent = Intent(this, SongListActivity::class.java)
                        startActivity(listIntent)
                    }
                    return
                }
            }
        }

        val uri = intent.data ?: return
        if (action == Intent.ACTION_VIEW || action == Intent.ACTION_SEND) {
            intent.data = null
            importSharedSongFromUri(uri)
        }
    }

    private fun importSharedSongFromUri(uri: android.net.Uri) {
        val progressDialog = android.app.AlertDialog.Builder(this)
            .setMessage("Importing shared song...")
            .setCancelable(false)
            .create()
        progressDialog.show()

        thread {
            try {
                val jsonString = contentResolver.openInputStream(uri)?.use { input ->
                    input.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } ?: ""

                if (jsonString.isBlank()) {
                    runOnUiThread {
                        progressDialog.dismiss()
                        Toast.makeText(this, "Import failed: Shared file is empty.", Toast.LENGTH_SHORT).show()
                    }
                    return@thread
                }

                val obj = JSONObject(jsonString)
                val fileName = obj.optString("file_name", "shared_song.mp3")
                val audioBase64 = obj.optString("audio_base64", "")
                
                if (audioBase64.isBlank()) {
                    runOnUiThread {
                        progressDialog.dismiss()
                        Toast.makeText(this, "Import failed: No audio data found.", Toast.LENGTH_SHORT).show()
                    }
                    return@thread
                }

                val audioBytes = Base64.decode(audioBase64, Base64.DEFAULT)
                val outFile = File(filesDir, fileName)
                outFile.writeBytes(audioBytes)

                val title = obj.optString("title", "Imported Song")
                val artist = obj.optString("artist", "Unknown Artist")
                val lyrics = obj.optString("lyrics", "").takeIf { it.isNotEmpty() }
                val youtubeUrl = obj.optString("youtube_url", "").takeIf { it.isNotEmpty() }
                val genre = obj.optString("genre", "").takeIf { it.isNotEmpty() }
                val mood = obj.optString("mood", "").takeIf { it.isNotEmpty() }
                val songColor = obj.optInt("song_color", -1).takeIf { it != -1 }
                val songCenterColor = obj.optInt("song_center_color", -1).takeIf { it != -1 }

                // Custom art
                var customArtUriStr: String? = null
                val artBase64 = obj.optString("custom_art_base64", "")
                val artName = obj.optString("custom_art_name", "art_imported.jpg")
                if (artBase64.isNotBlank()) {
                    val artBytes = Base64.decode(artBase64, Base64.DEFAULT)
                    val artFile = File(filesDir, artName)
                    artFile.writeBytes(artBytes)
                    customArtUriStr = androidx.core.content.FileProvider.getUriForFile(
                        this,
                        "${packageName}.fileprovider",
                        artFile
                    ).toString()
                }

                // Save to overrides
                val path = outFile.absolutePath
                val musicPrefs = getSharedPreferences("MusicPlayerPrefs", Context.MODE_PRIVATE)
                val jsonStringOverrides = musicPrefs.getString("song_overrides", "[]") ?: "[]"
                val jsonArray = JSONArray(jsonStringOverrides)
                
                val newArray = JSONArray()
                for (i in 0 until jsonArray.length()) {
                    val item = jsonArray.getJSONObject(i)
                    if (item.optString("path") != path) {
                        newArray.put(item)
                    }
                }

                val newObj = JSONObject().apply {
                    put("path", path)
                    put("title", title)
                    put("artist", artist)
                    put("customArt", customArtUriStr ?: "")
                    put("lyrics", lyrics ?: "")
                    put("playCount", 0)
                    put("youtubeVideoUrl", youtubeUrl ?: "")
                    put("genre", genre ?: "")
                    put("mood", mood ?: "")
                    put("songColor", songColor ?: -1)
                    put("songCenterColor", songCenterColor ?: -1)
                }
                newArray.put(newObj)
                musicPrefs.edit().putString("song_overrides", newArray.toString()).apply()

                runOnUiThread {
                    progressDialog.dismiss()
                    MusicPlayer.scanMusic(this)
                    Toast.makeText(this, "Successfully imported '$title' by $artist!", Toast.LENGTH_LONG).show()
                    val song = MusicPlayer.songList.find { it.path == path }
                    if (song != null) {
                        MusicPlayer.playSong(song, this)
                        val intent = Intent(this, SongPlaying::class.java)
                        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                        startActivity(intent)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                runOnUiThread {
                    progressDialog.dismiss()
                    Toast.makeText(this, "Import Error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            val x = event.values[0]
            val y = event.values[1]
            val z = event.values[2]
            
            val acceleration = Math.sqrt((x * x + y * y + z * z).toDouble()) - SensorManager.GRAVITY_EARTH
            if (acceleration > 10) { // Lowered threshold for easier activation
                val currentTime = System.currentTimeMillis()
                if (currentTime - lastShakeTime > 5000) { // 5 second cooldown
                    lastShakeTime = currentTime
                    if (MusicPlayer.songList.isNotEmpty()) {
                        showDiceAnimation()
                    }
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        ThemeManager.handleActivityResult(this, requestCode, resultCode, data)
    }
}