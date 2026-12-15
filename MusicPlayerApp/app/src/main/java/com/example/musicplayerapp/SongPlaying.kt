package com.example.musicplayerapp

import android.content.Intent
import android.graphics.Color
import android.media.audiofx.Visualizer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.GestureDetector
import android.view.MotionEvent
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.bumptech.glide.Glide
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.random.Random

class SongPlaying : AppCompatActivity() {

    private lateinit var seekBar: SeekBar
    private lateinit var tvCurrentTime: TextView
    private lateinit var tvTotalTime: TextView
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var updateSeekBar: Runnable
    private var isFading = false
    private var visualizer: Visualizer? = null
    private lateinit var visualizerView: VisualizerView
    private lateinit var gestureDetector: GestureDetector
    
    private lateinit var vpGlassScroll: ViewPager2
    private lateinit var glassAdapter: GlassScrollAdapter
    private var isSyncingPage = false

    private var vinylRotation = 0f
    private var isUserDraggingVinyl = false
    private lateinit var vinylQueueAdapter: VinylQueueAdapter
    private lateinit var circularProgressView: CircularProgressView
    private val vinylSpinRunnable = object : Runnable {
        override fun run() {
            val prefs = getSharedPreferences("MusicPlayerPrefs", MODE_PRIVATE)
            val layoutMode = prefs.getString("player_layout", "glass_scroll") ?: "glass_scroll"
            if (layoutMode == "cassette" && MusicPlayer.isPlaying && !isUserDraggingVinyl) {
                vinylRotation = (vinylRotation + 0.6f) % 360f
                val flVinylRecord = findViewById<View>(R.id.flVinylRecord)
                flVinylRecord?.rotation = vinylRotation
            }
            handler.postDelayed(this, 16)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_song_playing)

        setupGestureDetector()
        
        val mainView = findViewById<View>(R.id.main)
        if (mainView != null) {
            ViewCompat.setOnApplyWindowInsetsListener(mainView) { v, insets ->
                val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
                insets
            }
        }

        val currentSong = MusicPlayer.currentSong
        if (currentSong == null) {
            Toast.makeText(this, "No song selected. Go to Song List.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        // Initial UI Update
        findViewById<TextView>(R.id.tvPlayingSongTitle).text = currentSong.title
        updateArtistButtons(currentSong.artist)
        MusicPlayer.loadAlbumArt(currentSong, findViewById(R.id.ivBigAlbumArt))

        visualizerView = findViewById(R.id.visualizer)
        setupVisualizer()

        seekBar = findViewById(R.id.seekBar)
        tvCurrentTime = findViewById(R.id.tvCurrentTime)
        tvTotalTime = findViewById(R.id.tvTotalTime)

        val btnPlayPause = findViewById<FloatingActionButton>(R.id.btnPlayPause)
        updatePlayPauseButton(btnPlayPause)

        btnPlayPause.setOnClickListener {
            MusicPlayer.togglePlayPause()
            updatePlayPauseButton(btnPlayPause)
        }

        findViewById<ImageView>(R.id.btnNext).setOnClickListener {
            MusicPlayer.playNext()
            updateSongUI()
            updatePlayPauseButton(btnPlayPause)
        }

        findViewById<ImageView>(R.id.btnPrevious).setOnClickListener {
            MusicPlayer.playPrevious()
            updateSongUI()
            updatePlayPauseButton(btnPlayPause)
        }

        // SeekBar setup
        seekBar.max = MusicPlayer.getDuration()
        tvTotalTime.text = formatTime(MusicPlayer.getDuration())

        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    MusicPlayer.seekTo(progress)
                    tvCurrentTime.text = formatTime(progress)
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        // Update Seekbar and time text
        updateSeekBar = object : Runnable {
            override fun run() {
                val currentSong = MusicPlayer.currentSong
                
                // Only update if not currently animating a skip
                if (!isFading) {
                    if (findViewById<TextView>(R.id.tvPlayingSongTitle).text != currentSong?.title) {
                        updateSongUI(forceRefresh = true)
                        updatePlayPauseButton(btnPlayPause)
                    }

                    if (MusicPlayer.isPlaying) {
                        val currentPos = MusicPlayer.getCurrentPosition()
                        seekBar.progress = currentPos
                        tvCurrentTime.text = formatTime(currentPos)
                        
                        val duration = MusicPlayer.getDuration()
                        if (seekBar.max != duration && duration > 0) {
                            seekBar.max = duration
                            tvTotalTime.text = formatTime(duration)
                        }

                        if (::circularProgressView.isInitialized) {
                            circularProgressView.setProgress(currentPos, duration)
                        }
                    }
                }
                handler.postDelayed(this, 1000)
            }
        }
        handler.post(updateSeekBar)

        // Top Bar Buttons
        findViewById<ImageView>(R.id.btnBack).setOnClickListener {
            finish()
        }

        findViewById<ImageView>(R.id.btnDetails).setOnClickListener {
            val intent = Intent(this, SongDetails::class.java)
            startActivity(intent)
        }

        findViewById<com.google.android.material.button.MaterialButton>(R.id.btnLyrics).setOnClickListener {
            val intent = Intent(this, Lyrics::class.java)
            startActivity(intent)
        }

        findViewById<com.google.android.material.button.MaterialButton>(R.id.btnUpNext).setOnClickListener {
            val intent = Intent(this, UpNext::class.java)
            startActivity(intent)
        }

        val btnLoop = findViewById<com.google.android.material.button.MaterialButton>(R.id.btnLoop)
        val btnShuffle = findViewById<com.google.android.material.button.MaterialButton>(R.id.btnShuffle)

        updateLoopButtonUI(btnLoop)
        updateShuffleButtonUI(btnShuffle)

        btnLoop.setOnClickListener {
            MusicPlayer.toggleRepeat()
            updateLoopButtonUI(btnLoop)
        }

        btnShuffle.setOnClickListener {
            MusicPlayer.toggleShuffle()
            updateShuffleButtonUI(btnShuffle)
        }

        findViewById<ImageView>(R.id.btnFavourite).setOnClickListener {
            toggleFavourite()
        }
        
        refreshFavouriteIcon()

        // Glass Scroll view carousel setup
        vpGlassScroll = findViewById(R.id.vpGlassScroll)
        setupGlassScroll()

        setupVinylMode()
        handler.post(vinylSpinRunnable)

        findViewById<com.google.android.material.button.MaterialButton>(R.id.btnSongPlaying).setOnClickListener {
            val prefs = getSharedPreferences("MusicPlayerPrefs", MODE_PRIVATE)
            prefs.edit().putString("player_layout", "glass_scroll").apply()

            updateLayoutVisibility("glass_scroll")

            syncGlassScrollToCurrentSong(smooth = true)
            Toast.makeText(this, "Glass Scroll View Active", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupGlassScroll() {
        val songQueue = if (MusicPlayer.currentQueue.isNotEmpty()) MusicPlayer.currentQueue else MusicPlayer.songList
        if (songQueue.isEmpty()) return

        glassAdapter = GlassScrollAdapter(songQueue) { song, position ->
            if (::vpGlassScroll.isInitialized && vpGlassScroll.currentItem != position) {
                isSyncingPage = true
                vpGlassScroll.setCurrentItem(position, true)
                isSyncingPage = false
            }
            MusicPlayer.playSong(song, this)
            updateSongUI(forceRefresh = true, syncCarousel = false)
            updatePlayPauseButton(findViewById(R.id.btnPlayPause))
        }

        vpGlassScroll.adapter = glassAdapter
        vpGlassScroll.offscreenPageLimit = 3
        vpGlassScroll.setPageTransformer(GlassCoverFlowTransformer())

        (vpGlassScroll.getChildAt(0) as? RecyclerView)?.apply {
            clipChildren = false
            clipToPadding = false
        }

        vpGlassScroll.post {
            syncGlassScrollToCurrentSong(smooth = false)
        }

        vpGlassScroll.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                super.onPageSelected(position)
                // Browsing cards freely without auto-playing. Tap card to play.
            }
        })
    }

    private fun setupVinylMode() {
        circularProgressView = findViewById(R.id.circularProgressView)
        val flVinylRecord = findViewById<View>(R.id.flVinylRecord)
        val ivVinylRecord = findViewById<ImageView>(R.id.ivVinylRecord)
        val ivVinylAlbumArt = findViewById<ImageView>(R.id.ivVinylAlbumArt)
        val rvVinylQueue = findViewById<RecyclerView>(R.id.rvVinylQueue)

        ivVinylRecord?.setImageResource(R.drawable.record)

        val queue = if (MusicPlayer.currentQueue.isNotEmpty()) MusicPlayer.currentQueue else MusicPlayer.songList
        vinylQueueAdapter = VinylQueueAdapter(queue) { song ->
            MusicPlayer.playSong(song, this)
            updateSongUI(forceRefresh = true)
            updatePlayPauseButton(findViewById(R.id.btnPlayPause))
        }
        rvVinylQueue.adapter = vinylQueueAdapter

        findViewById<com.google.android.material.button.MaterialButton>(R.id.btnVinylSongPlaying)?.setOnClickListener {
            val prefs = getSharedPreferences("MusicPlayerPrefs", MODE_PRIVATE)
            prefs.edit().putString("player_layout", "glass_scroll").apply()
            updateLayoutVisibility("glass_scroll")
            syncGlassScrollToCurrentSong(smooth = true)
            Toast.makeText(this, "Glass Scroll View Active", Toast.LENGTH_SHORT).show()
        }

        findViewById<com.google.android.material.button.MaterialButton>(R.id.btnVinylLyrics)?.setOnClickListener {
            val intent = Intent(this, Lyrics::class.java)
            startActivity(intent)
        }

        findViewById<com.google.android.material.button.MaterialButton>(R.id.btnVinylUpNext)?.setOnClickListener {
            val intent = Intent(this, UpNext::class.java)
            startActivity(intent)
        }

        findViewById<com.google.android.material.button.MaterialButton>(R.id.btnVinylLoop)?.setOnClickListener {
            MusicPlayer.toggleRepeat()
            val btnLoop = findViewById<com.google.android.material.button.MaterialButton>(R.id.btnLoop)
            updateLoopButtonUI(btnLoop)
        }

        findViewById<com.google.android.material.button.MaterialButton>(R.id.btnVinylShuffle)?.setOnClickListener {
            MusicPlayer.toggleShuffle()
            val btnShuffle = findViewById<com.google.android.material.button.MaterialButton>(R.id.btnShuffle)
            updateShuffleButtonUI(btnShuffle)
        }

        findViewById<ImageView>(R.id.btnVinylFavourite)?.setOnClickListener {
            toggleFavourite()
        }

        circularProgressView.setOnSeekListener { progressFraction ->
            val duration = MusicPlayer.getDuration()
            val targetMs = (progressFraction * duration).toInt()
            MusicPlayer.seekTo(targetMs)
            tvCurrentTime.text = formatTime(targetMs)
        }

        // ONLY pressing the center album art pauses/plays
        ivVinylAlbumArt?.setOnClickListener {
            MusicPlayer.togglePlayPause()
            updatePlayPauseButton(findViewById(R.id.btnPlayPause))
        }

        var lastTouchAngle = 0f
        flVinylRecord.setOnTouchListener { view, event ->
            val centerX = view.width / 2f
            val centerY = view.height / 2f
            val touchX = event.x
            val touchY = event.y

            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    isUserDraggingVinyl = true
                    lastTouchAngle = Math.toDegrees(atan2((touchY - centerY).toDouble(), (touchX - centerX).toDouble())).toFloat()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val currentAngle = Math.toDegrees(atan2((touchY - centerY).toDouble(), (touchX - centerX).toDouble())).toFloat()
                    var deltaAngle = currentAngle - lastTouchAngle
                    if (deltaAngle > 180) deltaAngle -= 360
                    if (deltaAngle < -180) deltaAngle += 360

                    vinylRotation = (vinylRotation + deltaAngle) % 360f
                    view.rotation = vinylRotation

                    val duration = MusicPlayer.getDuration()
                    if (duration > 0 && abs(deltaAngle) > 0.5f) {
                        val timeDeltaMs = ((deltaAngle / 360.0) * 15000.0).toInt()
                        val newPos = (MusicPlayer.getCurrentPosition() + timeDeltaMs).coerceIn(0, duration)
                        MusicPlayer.seekTo(newPos)
                        circularProgressView.setProgress(newPos, duration)
                    }

                    lastTouchAngle = currentAngle
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    isUserDraggingVinyl = false
                    true
                }
                else -> false
            }
        }
    }

    private fun syncGlassScrollToCurrentSong(smooth: Boolean = true) {
        if (isSyncingPage || !::vpGlassScroll.isInitialized) return
        val currentSong = MusicPlayer.currentSong ?: return
        val queue = if (MusicPlayer.currentQueue.isNotEmpty()) MusicPlayer.currentQueue else MusicPlayer.songList
        if (queue.isEmpty()) return
        val index = queue.indexOfFirst { it.path == currentSong.path }
        if (index != -1) {
            vpGlassScroll.post {
                isSyncingPage = true
                vpGlassScroll.setCurrentItem(index, smooth)
                isSyncingPage = false
            }
        }
    }

    private fun refreshFavouriteIcon() {
        val btnFav = findViewById<ImageView>(R.id.btnFavourite)
        val currentSong = MusicPlayer.currentSong ?: return
        val favPlaylist = PlaylistManager.playlists.find { it.title == "Favourites" }
        val isFavourite = favPlaylist?.songs?.any { it.path == currentSong.path } ?: false
        if (btnFav != null) updateFavouriteIcon(btnFav, isFavourite)
    }

    private fun toggleFavourite() {
        val currentSong = MusicPlayer.currentSong ?: return
        val favs = PlaylistManager.playlists.find { it.title == "Favourites" }
        if (favs != null) {
            val isAlreadyFav = favs.songs.any { it.path == currentSong.path }
            if (isAlreadyFav) {
                favs.songs.removeAll { it.path == currentSong.path }
                Toast.makeText(this, "Removed from Favourites", Toast.LENGTH_SHORT).show()
            } else {
                favs.songs.add(currentSong)
                playGoldAnimation(findViewById(R.id.btnFavourite))
                Toast.makeText(this, "Added to Favourites", Toast.LENGTH_SHORT).show()
            }
            PlaylistManager.savePlaylists(this)
            refreshFavouriteIcon()
        }
    }

    private fun updateFavouriteIcon(btn: ImageView, isFav: Boolean) {
        if (isFav) {
            btn.setImageResource(android.R.drawable.btn_star_big_on)
        } else {
            btn.setImageResource(android.R.drawable.btn_star_big_off)
        }
    }

    private fun playGoldAnimation(view: View) {
        view.animate()
            .scaleX(1.5f)
            .scaleY(1.5f)
            .setDuration(200)
            .withEndAction {
                view.animate()
                    .scaleX(1.0f)
                    .scaleY(1.0f)
                    .setDuration(200)
                    .start()
            }
            .start()

        // Simple flash animation with gold tint
        val overlay = View(this)
        overlay.setBackgroundColor(Color.parseColor("#FFD700"))
        overlay.alpha = 0f
        val root = findViewById<androidx.constraintlayout.widget.ConstraintLayout>(R.id.main)
        root.addView(overlay, android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
        
        overlay.animate()
            .alpha(0.3f)
            .setDuration(300)
            .withEndAction {
                overlay.animate()
                    .alpha(0f)
                    .setDuration(300)
                    .withEndAction { root.removeView(overlay) }
                    .start()
            }
            .start()
    }

    private fun setupGestureDetector() {
        val swipeThreshold = 100
        val swipeVelocityThreshold = 100

        gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                if (e1 == null) return false
                val prefs = getSharedPreferences("MusicPlayerPrefs", MODE_PRIVATE)
                val layoutMode = prefs.getString("player_layout", "glass_scroll") ?: "glass_scroll"
                
                // Do NOT process swipe-to-skip flings in glass_scroll or cassette mode
                if (layoutMode != "normal") return false

                val diffY = e2.y - e1.y
                val diffX = e2.x - e1.x
                if (abs(diffX) > abs(diffY)) {
                    if (abs(diffX) > swipeThreshold && abs(velocityX) > swipeVelocityThreshold) {
                        if (diffX > 0) {
                            // Swipe Right -> Previous Song
                            MusicPlayer.playPrevious()
                            updateSongUI()
                            updatePlayPauseButton(findViewById(R.id.btnPlayPause))
                        } else {
                            // Swipe Left -> Next Song
                            MusicPlayer.playNext()
                            updateSongUI()
                            updatePlayPauseButton(findViewById(R.id.btnPlayPause))
                        }
                        return true
                    }
                }
                return false
            }
        })
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        val prefs = getSharedPreferences("MusicPlayerPrefs", MODE_PRIVATE)
        val layoutMode = prefs.getString("player_layout", "glass_scroll") ?: "glass_scroll"
        if (layoutMode == "normal" && ev != null) {
            gestureDetector.onTouchEvent(ev)
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun updateLoopButtonUI(btn: com.google.android.material.button.MaterialButton?) {
        if (btn == null) return
        when (MusicPlayer.repeatMode) {
            MusicPlayer.RepeatMode.OFF -> {
                btn.text = "Loop Off"
                btn.setIconResource(android.R.drawable.ic_menu_close_clear_cancel)
                btn.alpha = 0.5f
            }
            MusicPlayer.RepeatMode.ONE -> {
                btn.text = "Loop 1"
                btn.setIconResource(android.R.drawable.ic_menu_rotate)
                btn.alpha = 1.0f
            }
            MusicPlayer.RepeatMode.ALL -> {
                btn.text = "Loop All"
                btn.setIconResource(android.R.drawable.ic_menu_rotate)
                btn.alpha = 1.0f
            }
        }
    }

    private fun updateShuffleButtonUI(btn: com.google.android.material.button.MaterialButton?) {
        if (btn == null) return
        if (MusicPlayer.isShuffle) {
            btn.alpha = 1.0f
            btn.setTextColor(Color.WHITE)
        } else {
            btn.alpha = 0.5f
        }
    }

    override fun onResume() {
        super.onResume()
        findViewById<android.webkit.WebView>(R.id.webViewBg)?.onResume()
        // Removed ThemeManager.applyTheme to keep only blurry background
        
        val prefs = getSharedPreferences("MusicPlayerPrefs", MODE_PRIVATE)
        if (prefs.contains("vis_color_start")) {
            val startColor = prefs.getInt("vis_color_start", Color.parseColor("#B388FF"))
            val endColor = prefs.getInt("vis_color_end", Color.parseColor("#448AFF"))
            visualizerView.setVisualizerColors(startColor, endColor)
        } else {
            val mood = ThemeManager.getCurrentMood()
            visualizerView.setVisualizerColors(
                Color.parseColor(mood.startColor),
                Color.parseColor(mood.endColor)
            )
        }

        val layoutMode = prefs.getString("player_layout", "glass_scroll") ?: "glass_scroll"
        updateLayoutVisibility(layoutMode)

        val queue = if (MusicPlayer.currentQueue.isNotEmpty()) MusicPlayer.currentQueue else MusicPlayer.songList
        if (::glassAdapter.isInitialized) {
            glassAdapter.updateSongs(queue)
        }
        if (::vinylQueueAdapter.isInitialized) {
            vinylQueueAdapter.updateSongs(queue)
        }
        syncGlassScrollToCurrentSong(smooth = false)
        
        updateSongUI(forceRefresh = true)
        MusicPlayer.setupYoutubeBackground(findViewById(R.id.webViewBg), findViewById(R.id.dimViewBg), MusicPlayer.currentSong, this)
        visualizer?.enabled = true
    }

    private fun updateLayoutVisibility(layoutMode: String) {
        val flCoverContainer = findViewById<View>(R.id.flCoverContainer)
        val cvAlbumArt = findViewById<View>(R.id.cvAlbumArt)
        val btnPrevious = findViewById<View>(R.id.btnPrevious)
        val btnNext = findViewById<View>(R.id.btnNext)
        val visualizer = findViewById<View>(R.id.visualizer)
        val llVinylContainer = findViewById<View>(R.id.llVinylContainer)
        val tvPlayingSongTitle = findViewById<View>(R.id.tvPlayingSongTitle)
        val llArtistContainer = findViewById<View>(R.id.llArtistContainer)
        val seekBar = findViewById<View>(R.id.seekBar)
        val tvCurrentTime = findViewById<View>(R.id.tvCurrentTime)
        val tvTotalTime = findViewById<View>(R.id.tvTotalTime)
        val controls = findViewById<View>(R.id.controls)
        val navButtons = findViewById<View>(R.id.navButtons)
        val playbackModeButtons = findViewById<View>(R.id.playbackModeButtons)

        when (layoutMode) {
            "cassette" -> {
                llVinylContainer?.visibility = View.VISIBLE
                flCoverContainer?.visibility = View.GONE
                tvPlayingSongTitle?.visibility = View.GONE
                llArtistContainer?.visibility = View.GONE
                seekBar?.visibility = View.GONE
                tvCurrentTime?.visibility = View.GONE
                tvTotalTime?.visibility = View.GONE
                controls?.visibility = View.GONE
                navButtons?.visibility = View.GONE
                playbackModeButtons?.visibility = View.GONE
                visualizer?.visibility = View.GONE
                btnPrevious?.visibility = View.GONE
                btnNext?.visibility = View.GONE
            }
            "video_view" -> {
                llVinylContainer?.visibility = View.GONE
                flCoverContainer?.visibility = View.INVISIBLE // Keeps empty 390dp space between topBar and song title
                vpGlassScroll.visibility = View.GONE
                cvAlbumArt.visibility = View.GONE
                tvPlayingSongTitle?.visibility = View.VISIBLE
                llArtistContainer?.visibility = View.VISIBLE
                seekBar?.visibility = View.VISIBLE
                tvCurrentTime?.visibility = View.VISIBLE
                tvTotalTime?.visibility = View.VISIBLE
                controls?.visibility = View.VISIBLE
                navButtons?.visibility = View.VISIBLE
                playbackModeButtons?.visibility = View.VISIBLE
                visualizer?.visibility = View.GONE
                btnPrevious?.visibility = View.VISIBLE
                btnNext?.visibility = View.VISIBLE
            }
            "normal" -> {
                llVinylContainer?.visibility = View.GONE
                flCoverContainer?.visibility = View.VISIBLE
                vpGlassScroll.visibility = View.GONE
                cvAlbumArt.visibility = View.VISIBLE
                tvPlayingSongTitle?.visibility = View.VISIBLE
                llArtistContainer?.visibility = View.VISIBLE
                seekBar?.visibility = View.VISIBLE
                tvCurrentTime?.visibility = View.VISIBLE
                tvTotalTime?.visibility = View.VISIBLE
                controls?.visibility = View.VISIBLE
                navButtons?.visibility = View.VISIBLE
                playbackModeButtons?.visibility = View.VISIBLE
                visualizer?.visibility = View.VISIBLE
                btnPrevious?.visibility = View.VISIBLE
                btnNext?.visibility = View.VISIBLE
            }
            else -> { // "glass_scroll"
                llVinylContainer?.visibility = View.GONE
                flCoverContainer?.visibility = View.VISIBLE
                vpGlassScroll.visibility = View.VISIBLE
                cvAlbumArt.visibility = View.GONE
                tvPlayingSongTitle?.visibility = View.VISIBLE
                llArtistContainer?.visibility = View.VISIBLE
                seekBar?.visibility = View.VISIBLE
                tvCurrentTime?.visibility = View.VISIBLE
                tvTotalTime?.visibility = View.VISIBLE
                controls?.visibility = View.VISIBLE
                navButtons?.visibility = View.VISIBLE
                playbackModeButtons?.visibility = View.VISIBLE
                visualizer?.visibility = View.GONE
                btnPrevious?.visibility = View.GONE
                btnNext?.visibility = View.GONE
            }
        }
    }

    override fun onPause() {
        super.onPause()
        findViewById<android.webkit.WebView>(R.id.webViewBg)?.onPause()
        visualizer?.enabled = false
    }

    private fun setupVisualizer() {
        val audioSessionId = MusicPlayer.getAudioSessionId()
        if (audioSessionId != -1) {
            try {
                visualizer?.release()
                visualizer = Visualizer(audioSessionId).apply {
                    captureSize = Visualizer.getCaptureSizeRange()[1]
                    setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, samplingRate: Int) {
                            waveform?.let { visualizerView.updateVisualizer(it) }
                        }
                        override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, samplingRate: Int) {}
                    }, Visualizer.getMaxCaptureRate() / 2, true, false)
                    enabled = true
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun updateSongUI(forceRefresh: Boolean = false, syncCarousel: Boolean = true) {
        val currentSong = MusicPlayer.currentSong ?: return
        val titleView = findViewById<TextView>(R.id.tvPlayingSongTitle)
        val artistContainer = findViewById<LinearLayout>(R.id.llArtistContainer)
        val albumArtContainer = findViewById<View>(R.id.cvAlbumArt)
        val albumArtView = findViewById<ImageView>(R.id.ivBigAlbumArt)
        val blurredBgView = findViewById<ImageView>(R.id.ivBlurredBackground)

        // If it's already showing the correct title and we aren't forcing a refresh, skip
        if (!forceRefresh && titleView.text == currentSong.title) return
        
        isFading = true
        val views = listOf(titleView, artistContainer, albumArtContainer, blurredBgView)
        
        views.forEach { view ->
            view.animate()
                .alpha(if (view == blurredBgView) 0f else 0f)
                .setDuration(300)
                .withEndAction {
                    if (view == titleView) {
                        titleView.text = currentSong.title
                        updateArtistButtons(currentSong.artist)
                        refreshFavouriteIcon()
                        
                        MusicPlayer.loadAlbumArt(currentSong, albumArtView)
                        MusicPlayer.loadAlbumArt(currentSong, blurredBgView)

                        val tvVinylSongTitle = findViewById<TextView>(R.id.tvVinylSongTitle)
                        val ivVinylAlbumArt = findViewById<ImageView>(R.id.ivVinylAlbumArt)

                        tvVinylSongTitle?.text = currentSong.title
                        if (ivVinylAlbumArt != null) {
                            MusicPlayer.loadAlbumArt(currentSong, ivVinylAlbumArt)
                        }
                        if (::vinylQueueAdapter.isInitialized) {
                            val queue = if (MusicPlayer.currentQueue.isNotEmpty()) MusicPlayer.currentQueue else MusicPlayer.songList
                            vinylQueueAdapter.updateSongs(queue)
                        }
                        if (::circularProgressView.isInitialized) {
                            circularProgressView.setProgress(MusicPlayer.getCurrentPosition(), MusicPlayer.getDuration())
                        }

                        if (syncCarousel) {
                            syncGlassScrollToCurrentSong(smooth = true)
                        }
                        
                        MusicPlayer.setupYoutubeBackground(findViewById(R.id.webViewBg), findViewById(R.id.dimViewBg), currentSong, this)

                        // Apply blur to background (Android 12+)
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                            blurredBgView.setRenderEffect(
                                android.graphics.RenderEffect.createBlurEffect(50f, 50f, android.graphics.Shader.TileMode.CLAMP)
                            )
                        }
                    }
                    
                    view.animate()
                        .alpha(if (view == blurredBgView) 0.6f else 1f)
                        .setDuration(300)
                        .withEndAction {
                            if (view == titleView) {
                                isFading = false
                                setupVisualizer()
                            }
                        }
                        .start()
                }
                .start()
        }
    }

    private fun updatePlayPauseButton(btn: FloatingActionButton) {
        if (MusicPlayer.isPlaying) {
            btn.setImageResource(R.drawable.ic_pause)
        } else {
            btn.setImageResource(R.drawable.ic_play)
        }
    }

    private fun updateArtistButtons(artistString: String) {
        val container = findViewById<LinearLayout>(R.id.llArtistContainer)
        val vinylContainer = findViewById<LinearLayout>(R.id.llVinylArtistContainer)

        container?.removeAllViews()
        vinylContainer?.removeAllViews()

        val regex = Regex("(?i)\\s*(?:feat\\.?|ft\\.|&|,)\\s*")
        val artists = artistString.split(regex).map { it.trim() }.filter { it.isNotBlank() }

        artists.forEach { artist ->
            val cleanName = artist

            if (container != null) {
                val btn = com.google.android.material.button.MaterialButton(this, null, androidx.appcompat.R.attr.borderlessButtonStyle)
                btn.text = cleanName
                btn.setTextColor(Color.parseColor("#E0E0E0"))
                btn.textSize = 14f
                btn.isAllCaps = false
                btn.setPadding(16, 0, 16, 0)
                btn.setOnClickListener {
                    val intent = Intent(this, ArtistList::class.java)
                    intent.putExtra("ARTIST_NAME", cleanName)
                    startActivity(intent)
                }
                container.addView(btn)
            }

            if (vinylContainer != null) {
                val btn = com.google.android.material.button.MaterialButton(this, null, androidx.appcompat.R.attr.borderlessButtonStyle)
                btn.text = cleanName
                btn.setTextColor(Color.parseColor("#DDFFFFFF"))
                btn.textSize = 15f
                btn.isAllCaps = false
                btn.setPadding(12, 0, 12, 0)
                btn.setOnClickListener {
                    val intent = Intent(this, ArtistList::class.java)
                    intent.putExtra("ARTIST_NAME", cleanName)
                    startActivity(intent)
                }
                vinylContainer.addView(btn)
            }
        }
    }

    private fun formatTime(millis: Int): String {
        val secondsTotal = millis / 1000
        val minutes = secondsTotal / 60
        val seconds = secondsTotal % 60
        return String.format("%d:%02d", minutes, seconds)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(updateSeekBar)
        handler.removeCallbacks(vinylSpinRunnable)
        visualizer?.release()
    }
}