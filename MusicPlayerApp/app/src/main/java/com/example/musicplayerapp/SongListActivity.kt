package com.example.musicplayerapp

import android.content.Intent
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class SongListActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: SongAdapter
    private lateinit var tvSongCount: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_song_list)
        
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        tvSongCount = findViewById(R.id.tvSongCount)
        recyclerView = findViewById(R.id.rvSongs)
        recyclerView.layoutManager = LinearLayoutManager(this)
        
        // Scan music if list is empty
        if (MusicPlayer.songList.isEmpty()) {
            MusicPlayer.scanMusic(this)
        }
        
        tvSongCount.text = "${MusicPlayer.songList.size} Songs"
        
        ThemeManager.applyTheme(this)

        findViewById<View>(R.id.btnMoodButton).setOnClickListener {
            ThemeManager.showMoodDialog(this) {
                // Background and Nav are updated inside applyTheme
            }
        }

        findViewById<View>(R.id.btnSettings).setOnClickListener {
            val intent = Intent(this, settings::class.java)
            startActivity(intent)
        }

        setupSidebar()
        
        adapter = SongAdapter(
            songs = MusicPlayer.songList,
            onItemClick = { song ->
                MusicPlayer.currentQueue = MusicPlayer.songList.toMutableList()
                MusicPlayer.playSong(song, this)
                val intent = Intent(this, SongPlaying::class.java)
                intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                startActivity(intent)
            },
            onIconClick = { song ->
                val intent = Intent(this, SongDetails::class.java)
                intent.putExtra("SONG_PATH", song.path)
                startActivity(intent)
            },
            onMenuClick = { song ->
                val intent = Intent(this, SongDetails::class.java)
                intent.putExtra("SONG_PATH", song.path)
                startActivity(intent)
            }
        )
        recyclerView.adapter = adapter

        // Bottom Nav Logic
        findViewById<LinearLayout>(R.id.navHome).setOnClickListener {
            val intent = Intent(this, HomeActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            startActivity(intent)
        }

        findViewById<LinearLayout>(R.id.navSongPlaying).setOnClickListener {
            if (MusicPlayer.currentSong != null) {
                val intent = Intent(this, SongPlaying::class.java)
                intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                startActivity(intent)
            } else {
                android.widget.Toast.makeText(this, "Please select a song from the list first", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ThemeManager.applyTheme(this)
        if (::adapter.isInitialized) {
            tvSongCount.text = "${MusicPlayer.songList.size} Songs"
            adapter.updateSongs(MusicPlayer.songList)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        ThemeManager.handleActivityResult(this, requestCode, resultCode, data)
    }

    private fun setupSidebar() {
        val sidebar = findViewById<TextView>(R.id.sidebar)
        sidebar.setOnTouchListener { v, event ->
            if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
                val y = event.y
                val height = v.height
                val index = (y / height * 26).toInt().coerceIn(0, 25)
                val targetLetter = ('A' + index).toString()
                scrollToLetter(targetLetter)
                true
            } else {
                false
            }
        }
    }

    private fun scrollToLetter(letter: String) {
        val position = MusicPlayer.songList.indexOfFirst { it.title.trim().startsWith(letter, ignoreCase = true) }
        if (position != -1) {
            (recyclerView.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(position, 0)
        }
    }
}