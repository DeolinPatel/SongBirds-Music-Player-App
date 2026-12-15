package com.example.musicplayerapp

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.concurrent.thread

class Lyrics : AppCompatActivity() {

    private lateinit var progressBar: ProgressBar
    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: LyricAdapter
    private lateinit var fabSyncPlayPause: com.google.android.material.floatingactionbutton.FloatingActionButton
    private var lyricLines = listOf<LyricLine>()
    private var isSynced = false
    private var isSyncMode = false
    private val syncMap = mutableMapOf<Int, Long>()
    
    private val handler = Handler(Looper.getMainLooper())
    private var currentActiveLine = -1
    private lateinit var scaleGestureDetector: ScaleGestureDetector
    private var currentTextSize = 24f
    private var isUserTouching: Boolean = false
    private val userScrollHandler = Handler(Looper.getMainLooper())
    private val resetUserScrollRunnable = Runnable { isUserTouching = false }

    private val syncRunnable = object : Runnable {
        override fun run() {
            if (isSynced && lyricLines.isNotEmpty()) {
                // Added a 400ms offset to make the lyrics feel more responsive
                val currentPos = MusicPlayer.getCurrentPosition().toLong() + 400
                
                val activeIndex = lyricLines.indexOfLast { it.timeMs <= currentPos }
                
                if (activeIndex != -1 && activeIndex != currentActiveLine) {
                    currentActiveLine = activeIndex
                    adapter.setActiveLine(activeIndex)
                    centerActiveLine(activeIndex)
                }
            }
            if (isSyncMode) {
                updateSyncFabIcon()
            }
            handler.postDelayed(this, 100)
        }
    }

    private fun centerActiveLine(position: Int) {
        val prefs = getSharedPreferences("MusicPlayerPrefs", Context.MODE_PRIVATE)
        val lockMode = prefs.getString("lyrics_lock_mode", "center") ?: "center"

        if (lockMode == "free") {
            if (isUserTouching) return
            val lm = recyclerView.layoutManager as? LinearLayoutManager ?: return
            val first = lm.findFirstVisibleItemPosition()
            val last = lm.findLastVisibleItemPosition()
            if (position !in first..last) return
        }

        val scroller = object : androidx.recyclerview.widget.LinearSmoothScroller(this) {
            override fun getVerticalSnapPreference(): Int {
                return when (lockMode) {
                    "top" -> SNAP_TO_START
                    "bottom" -> SNAP_TO_END
                    else -> SNAP_TO_ANY
                }
            }
            override fun calculateDtToFit(viewStart: Int, viewEnd: Int, boxStart: Int, boxEnd: Int, snapPreference: Int): Int {
                val density = resources.displayMetrics.density
                return when (lockMode) {
                    "top" -> (boxStart - viewStart) + (16 * density).toInt()
                    "bottom" -> (boxEnd - viewEnd) - (60 * density).toInt()
                    else -> (boxStart + (boxEnd - boxStart) / 2) - (viewStart + (viewEnd - viewStart) / 2)
                }
            }
            override fun calculateSpeedPerPixel(dm: android.util.DisplayMetrics): Float {
                return 35f / dm.densityDpi
            }
        }
        scroller.targetPosition = position
        recyclerView.layoutManager?.startSmoothScroll(scroller)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_lyrics)
        
        val mainView = findViewById<View>(R.id.main)
        ViewCompat.setOnApplyWindowInsetsListener(mainView) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        // Removed ThemeManager.applyTheme to keep only blurry background

        setupScaleDetector()

        progressBar = findViewById(R.id.lyricsLoading)
        val tvTitle = findViewById<TextView>(R.id.tvLyricsTitle)
        val tvArtist = findViewById<TextView>(R.id.tvLyricsArtist)
        val btnBack = findViewById<ImageView>(R.id.btnBackLyrics)
        val btnEdit = findViewById<ImageView>(R.id.btnEditLyrics)
        val blurredBgView = findViewById<ImageView>(R.id.ivLyricsBlurredBackground)

        recyclerView = findViewById(R.id.rvLyrics)
        adapter = LyricAdapter(emptyList()) { position ->
            if (isSyncMode) {
                val currentTime = MusicPlayer.getCurrentPosition().toLong()
                syncMap[position] = currentTime
                
                // If last line is synced, maybe show a hint to save
                if (syncMap.size == lyricLines.size) {
                    android.widget.Toast.makeText(this, "All lines synced! Tap 'Edit' and select 'Save Sync'", android.widget.Toast.LENGTH_SHORT).show()
                }
            } else {
                val prefs = getSharedPreferences("MusicPlayerPrefs", Context.MODE_PRIVATE)
                val tapableEnabled = prefs.getBoolean("tapable_lyrics_enabled", true)
                if (tapableEnabled && isSynced && position in lyricLines.indices) {
                    val line = lyricLines[position]
                    if (line.timeMs >= 0) {
                        MusicPlayer.seekTo(line.timeMs.toInt())
                        if (!MusicPlayer.isPlaying) {
                            MusicPlayer.resume()
                        }
                    }
                }
            }
        }
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter
        
        recyclerView.addOnItemTouchListener(object : RecyclerView.OnItemTouchListener {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                if (e.action == MotionEvent.ACTION_DOWN || e.action == MotionEvent.ACTION_MOVE) {
                    isUserTouching = true
                    userScrollHandler.removeCallbacks(resetUserScrollRunnable)
                } else if (e.action == MotionEvent.ACTION_UP || e.action == MotionEvent.ACTION_CANCEL) {
                    userScrollHandler.postDelayed(resetUserScrollRunnable, 3000)
                }
                return false
            }
            override fun onTouchEvent(rv: RecyclerView, e: MotionEvent) {}
            override fun onRequestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {}
        })
        
        // Dynamically set padding so the first and last lines can be perfectly centered
        recyclerView.post {
            val padding = recyclerView.height / 2
            recyclerView.setPadding(0, padding, 0, padding)
        }

        btnBack.setOnClickListener { finish() }

        fabSyncPlayPause = findViewById(R.id.fabSyncPlayPause)
        fabSyncPlayPause.setOnClickListener {
            MusicPlayer.togglePlayPause()
            updateSyncFabIcon()
        }

        btnEdit.setOnClickListener {
            val currentSong = MusicPlayer.currentSong ?: return@setOnClickListener
            
            val options = if (isSyncMode) {
                arrayOf("Save Syncing", "Cancel Syncing")
            } else {
                arrayOf("Search Online", "Google Search", "Edit Manually", "Tap to Sync (Real-time)", "Reset Lyrics")
            }

            android.app.AlertDialog.Builder(this)
                .setTitle(if (isSyncMode) "Syncing Options" else "Lyric Options")
                .setItems(options) { _, which ->
                    if (isSyncMode) {
                        if (which == 0) saveSyncedLyrics()
                        else exitSyncMode()
                    } else {
                        when (which) {
                            0 -> searchLyrics(currentSong.title, getMainArtist(currentSong.artist))
                            1 -> {
                                val mainArtist = getMainArtist(currentSong.artist)
                                val query = android.net.Uri.encode("${currentSong.title} $mainArtist lyrics")
                                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/search?q=$query"))
                                startActivity(intent)
                            }
                            2 -> showManualLyricsDialog()
                            3 -> startSyncMode()
                            4 -> resetLyrics()
                        }
                    }
                }
                .show()
        }

        val currentSong = MusicPlayer.currentSong
        if (currentSong != null) {
            tvTitle.text = currentSong.title
            tvArtist.text = currentSong.artist
            
            MusicPlayer.loadAlbumArt(currentSong, blurredBgView)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                blurredBgView.setRenderEffect(
                    android.graphics.RenderEffect.createBlurEffect(50f, 50f, android.graphics.Shader.TileMode.CLAMP)
                )
            }
            
            // Check if lyrics already exist in song data
            if (!currentSong.lyrics.isNullOrBlank()) {
                lyricLines = parseLyrics(currentSong.lyrics!!)
                isSynced = lyricLines.any { it.timeMs > 0 }
                adapter.updateLyrics(lyricLines, isSynced)
                if (!isSynced) {
                    recyclerView.post {
                        recyclerView.setPadding(0, 48, 0, 48)
                    }
                }
            } else {
                fetchLyrics(currentSong.title, getMainArtist(currentSong.artist))
            }
        }
        
        handler.post(syncRunnable)
    }

    private fun setupScaleDetector() {
        scaleGestureDetector = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                currentTextSize *= detector.scaleFactor
                currentTextSize = currentTextSize.coerceIn(12f, 80f)
                if (::adapter.isInitialized) {
                    adapter.setLyricTextSize(currentTextSize)
                }
                return true
            }
        })
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        scaleGestureDetector.onTouchEvent(ev!!)
        return super.dispatchTouchEvent(ev)
    }

    private fun getMainArtist(artist: String): String {
        val separators = arrayOf(" feat. ", " ft. ", " & ", ", ")
        var mainArtist = artist
        for (sep in separators) {
            val idx = mainArtist.indexOf(sep, ignoreCase = true)
            if (idx != -1) {
                mainArtist = mainArtist.substring(0, idx)
            }
        }
        return mainArtist.trim()
    }

    private fun resetLyrics() {
        val currentSong = MusicPlayer.currentSong ?: return
        currentSong.lyrics = null
        MusicPlayer.saveOverrides(this)
        lyricLines = emptyList()
        currentActiveLine = -1
        adapter.setActiveLine(-1)
        adapter.updateLyrics(lyricLines, false)
        showNoLyrics()
    }

    private fun fetchLyrics(title: String, artist: String) {
        progressBar.visibility = View.VISIBLE

        thread {
            try {
                val query = "track_name=${URLEncoder.encode(title, "UTF-8")}&artist_name=${URLEncoder.encode(artist, "UTF-8")}"
                val url = URL("https://lrclib.net/api/get?$query")
                val connection = url.openConnection() as HttpURLConnection
                connection.requestMethod = "GET"

                if (connection.responseCode == 200) {
                    val response = connection.inputStream.bufferedReader().readText()
                    val json = JSONObject(response)
                    
                    val syncedLyrics = if (json.has("syncedLyrics") && !json.isNull("syncedLyrics")) {
                        json.getString("syncedLyrics")
                    } else if (json.has("plainLyrics") && !json.isNull("plainLyrics")) {
                        json.getString("plainLyrics")
                    } else null

                    if (syncedLyrics != null) {
                        lyricLines = parseLyrics(syncedLyrics)
                        isSynced = lyricLines.any { it.timeMs > 0 }
                        
                        // Save to song data
                        MusicPlayer.currentSong?.lyrics = syncedLyrics
                        runOnUiThread {
                            MusicPlayer.saveOverrides(this@Lyrics)
                            adapter.updateLyrics(lyricLines, isSynced)
                            progressBar.visibility = View.GONE
                            
                            if (!isSynced) {
                                recyclerView.setPadding(0, 48, 0, 48)
                            }
                        }
                    } else {
                        showNoLyrics()
                    }
                } else {
                    showNoLyrics()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                showNoLyrics()
            }
        }
    }

    private fun startSyncMode() {
        if (lyricLines.isEmpty() || lyricLines.all { it.text.contains("not found", true) }) {
            android.widget.Toast.makeText(this, "Please add lyrics manually first", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        
        isSyncMode = true
        syncMap.clear()
        adapter.setSyncMode(true)
        fabSyncPlayPause.visibility = View.VISIBLE
        updateSyncFabIcon()
        
        // When syncing, we don't want the auto-center behavior to interfere too much
        isSynced = false 
        
        android.widget.Toast.makeText(this, "Sync Mode On: Use the Play button to start and tap lines!", android.widget.Toast.LENGTH_LONG).show()
        
        // Reset scroll position to top to start syncing
        recyclerView.scrollToPosition(0)
        recyclerView.setPadding(0, 48, 0, 48) // More compact view for syncing
    }

    private fun updateSyncFabIcon() {
        if (MusicPlayer.isPlaying) {
            fabSyncPlayPause.setImageResource(android.R.drawable.ic_media_pause)
        } else {
            fabSyncPlayPause.setImageResource(android.R.drawable.ic_media_play)
        }
    }

    private fun exitSyncMode() {
        isSyncMode = false
        adapter.setSyncMode(false)
        isSynced = lyricLines.any { it.timeMs > 0 }
        fabSyncPlayPause.visibility = View.GONE
        
        val padding = recyclerView.height / 2
        recyclerView.setPadding(0, padding, 0, padding)
    }

    private fun saveSyncedLyrics() {
        // Build new LRC string
        val updatedLines = lyricLines.mapIndexed { index, line ->
            val newTime = syncMap[index] ?: line.timeMs
            LyricLine(newTime, line.text)
        }.sortedBy { it.timeMs }

        val lrcBuilder = StringBuilder()
        updatedLines.forEach { line ->
            val min = line.timeMs / 1000 / 60
            val sec = (line.timeMs / 1000) % 60
            val ms = (line.timeMs % 1000) / 10
            lrcBuilder.append(String.format(java.util.Locale.US, "[%02d:%02d.%02d]%s\n", min, sec, ms, line.text))
        }

        val lrcString = lrcBuilder.toString().trim()
        MusicPlayer.currentSong?.lyrics = lrcString
        MusicPlayer.saveOverrides(this)
        
        lyricLines = updatedLines
        exitSyncMode()
        adapter.updateLyrics(lyricLines, isSynced)
        
        android.widget.Toast.makeText(this, "Lyrics Synced and Saved!", android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun showNoLyrics() {
        runOnUiThread {
            progressBar.visibility = View.GONE
            val currentSong = MusicPlayer.currentSong ?: return@runOnUiThread
            
            android.app.AlertDialog.Builder(this)
                .setTitle("Lyrics Not Found")
                .setMessage("We couldn't find an exact match. What would you like to do?")
                .setPositiveButton("Search Online") { _, _ ->
                    searchLyrics(currentSong.title, getMainArtist(currentSong.artist))
                }
                .setNeutralButton("Manual") { _, _ ->
                    showManualLyricsDialog()
                }
                .setNegativeButton("Google") { _, _ ->
                    val mainArtist = getMainArtist(currentSong.artist)
                    val query = android.net.Uri.encode("${currentSong.title} $mainArtist lyrics")
                    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/search?q=$query"))
                    startActivity(intent)
                }
                .show()
        }
    }

    private fun searchLyrics(title: String, artist: String) {
        progressBar.visibility = View.VISIBLE
        thread {
            try {
                val query = "track_name=${URLEncoder.encode(title, "UTF-8")}&artist_name=${URLEncoder.encode(artist, "UTF-8")}"
                val url = URL("https://lrclib.net/api/search?$query")
                val connection = url.openConnection() as HttpURLConnection
                
                if (connection.responseCode == 200) {
                    val response = connection.inputStream.bufferedReader().readText()
                    val jsonArray = org.json.JSONArray(response)
                    val results = mutableListOf<JSONObject>()
                    val displayNames = mutableListOf<String>()

                    for (i in 0 until jsonArray.length()) {
                        val obj = jsonArray.getJSONObject(i)
                        val rTitle = obj.optString("trackName")
                        val rArtist = obj.optString("artistName")
                        val hasSynced = !obj.isNull("syncedLyrics")
                        
                        results.add(obj)
                        displayNames.add("$rTitle - $rArtist ${if (hasSynced) "(Synced ✨)" else ""}")
                        if (results.size >= 10) break // Limit to top 10
                    }

                    runOnUiThread {
                        progressBar.visibility = View.GONE
                        if (results.isEmpty()) {
                            android.widget.Toast.makeText(this@Lyrics, "No results found online.", android.widget.Toast.LENGTH_SHORT).show()
                        } else {
                            android.app.AlertDialog.Builder(this@Lyrics)
                                .setTitle("Select Best Match")
                                .setItems(displayNames.toTypedArray()) { _, which ->
                                    val selected = results[which]
                                    val lyrics = if (!selected.isNull("syncedLyrics")) selected.getString("syncedLyrics") 
                                                 else selected.optString("plainLyrics")
                                    
                                    if (!lyrics.isNullOrBlank()) {
                                        MusicPlayer.currentSong?.lyrics = lyrics
                                        MusicPlayer.saveOverrides(this@Lyrics)
                                        lyricLines = parseLyrics(lyrics)
                                        isSynced = lyricLines.any { it.timeMs > 0 }
                                        adapter.updateLyrics(lyricLines, isSynced)
                                    }
                                }
                                .show()
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                runOnUiThread { progressBar.visibility = View.GONE }
            }
        }
    }

    private fun showManualLyricsDialog() {
        val currentSong = MusicPlayer.currentSong ?: return
        val container = android.widget.LinearLayout(this)
        container.orientation = android.widget.LinearLayout.VERTICAL
        container.setPadding(48, 24, 48, 24)

        val editText = android.widget.EditText(this)
        editText.hint = "Paste lyrics here..."
        editText.gravity = android.view.Gravity.TOP
        editText.setLines(8)
        if (!currentSong.lyrics.isNullOrBlank()) editText.setText(currentSong.lyrics)

        val btnPaste = android.widget.Button(this)
        btnPaste.text = "📋 Paste from Clipboard"
        btnPaste.setOnClickListener {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            val clip = clipboard.primaryClip
            if (clip != null && clip.itemCount > 0) {
                editText.append(clip.getItemAt(0).text)
            }
        }

        container.addView(btnPaste)
        container.addView(editText)

        android.app.AlertDialog.Builder(this)
            .setTitle("Enter Lyrics")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val lyrics = editText.text.toString()
                if (lyrics.isNotBlank()) {
                    currentSong.lyrics = lyrics
                    MusicPlayer.saveOverrides(this)
                    lyricLines = parseLyrics(lyrics)
                    isSynced = lyricLines.any { it.timeMs > 0 }
                    adapter.updateLyrics(lyricLines, isSynced)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun parseLyrics(lyrics: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        // Regex for [mm:ss.xx] or [mm:ss.xxx]
        val regex = Regex("\\[(\\d{2}):(\\d{2})\\.(\\d{2,3})\\](.*)")
        
        lyrics.lineSequence().forEach { line ->
            val match = regex.find(line)
            if (match != null) {
                val min = match.groupValues[1].toLong()
                val sec = match.groupValues[2].toLong()
                val msPart = match.groupValues[3]
                val ms = if (msPart.length == 2) msPart.toLong() * 10 else msPart.toLong()
                val totalMs = (min * 60 * 1000) + (sec * 1000) + ms
                val text = match.groupValues[4].trim()
                if (text.isNotEmpty()) {
                    lines.add(LyricLine(totalMs, text))
                }
            } else if (!line.startsWith("[") && line.trim().isNotEmpty()) {
                // Handle plain lyrics as one big line or split by newline if no timestamps
                lines.add(LyricLine(0, line.trim()))
            }
        }
        return lines.sortedBy { it.timeMs }
    }

    private fun applyLyricsFont() {
        val prefs = getSharedPreferences("MusicPlayerPrefs", Context.MODE_PRIVATE)
        val fontKey = prefs.getString("lyrics_font", "sans-serif") ?: "sans-serif"
        val tf = when (fontKey) {
            "serif" -> android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD)
            "monospace" -> android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD)
            "casual" -> android.graphics.Typeface.create("casual", android.graphics.Typeface.BOLD)
            "sans-serif-medium" -> android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
            "sans-serif-condensed" -> android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD)
            "sans-serif-black" -> android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.BOLD)
            else -> android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
        }
        if (::adapter.isInitialized) {
            adapter.setTypeface(tf)
        }
    }

    override fun onResume() {
        super.onResume()
        applyLyricsFont()
        
        val prefs = getSharedPreferences("MusicPlayerPrefs", Context.MODE_PRIVATE)
        val lyricsBgColorEnabled = prefs.getBoolean("lyrics_bg_color_enabled", false)
        
        if (lyricsBgColorEnabled) {
            findViewById<View>(R.id.vLyricsDarkOverlay)?.visibility = View.GONE
            findViewById<View>(R.id.webViewBg)?.visibility = View.GONE
            findViewById<View>(R.id.dimViewBg)?.visibility = View.GONE
            findViewById<ImageView>(R.id.ivLyricsBlurredBackground)?.visibility = View.GONE
            
            val currentSong = MusicPlayer.currentSong
            val outerColor = currentSong?.songColor ?: Color.parseColor("#0F172A")
            val centerColor = currentSong?.songCenterColor ?: Color.parseColor("#6A11CB")
            
            val gradient = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(outerColor, centerColor, outerColor)
            )
            findViewById<View>(R.id.main)?.background = gradient
        } else {
            findViewById<View>(R.id.vLyricsDarkOverlay)?.visibility = View.VISIBLE
            MusicPlayer.setupYoutubeBackground(findViewById(R.id.webViewBg), findViewById(R.id.dimViewBg), MusicPlayer.currentSong, this)
        }
        
        handler.post(syncRunnable)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(syncRunnable)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(syncRunnable)
    }
}
