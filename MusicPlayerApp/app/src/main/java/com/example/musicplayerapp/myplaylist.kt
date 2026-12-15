package com.example.musicplayerapp

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.ItemTouchHelper

import android.widget.LinearLayout
import android.widget.Toast

class myplaylist : AppCompatActivity() {
    private lateinit var adapter: SongAdapter
    private var playlist: PlaylistData? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_myplaylist)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        ThemeManager.applyTheme(this)

        findViewById<ImageView>(R.id.btnBack).setOnClickListener { finish() }

        val playlistId = intent.getStringExtra("PLAYLIST_ID")
        playlist = PlaylistManager.playlists.find { it.id == playlistId }

        if (playlist == null) {
            Toast.makeText(this, "Playlist not found", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        findViewById<TextView>(R.id.tvPlaylistTitle).text = playlist!!.title
        updatePlaylistUI()

        // Set current queue to playlist songs
        MusicPlayer.currentQueue = playlist!!.songs.toMutableList()

        // 2. Delete Playlist
        findViewById<ImageView>(R.id.btnDeletePlaylist).setOnClickListener {
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Delete Playlist")
                .setMessage("Are you sure you want to delete this playlist?")
                .setPositiveButton("Yes") { _, _ ->
                    PlaylistManager.deletePlaylist(this, playlistId!!)
                    finish()
                }
                .setNegativeButton("No", null)
                .show()
        }

        // 3. Edit Playlist
        findViewById<ImageView>(R.id.btnEditPlaylist).setOnClickListener {
            val intent = Intent(this, MakePlaylist::class.java)
            intent.putExtra("EDIT_MODE", true)
            intent.putExtra("PLAYLIST_ID", playlistId)
            startActivity(intent)
            // Removed finish() to prevent white screen flicker during transition
        }

        val rv = findViewById<RecyclerView>(R.id.rvPlaylistSongs)
        rv.layoutManager = LinearLayoutManager(this)
        
        adapter = SongAdapter(
            playlist!!.songs,
            onItemClick = { song ->
                MusicPlayer.playSong(song, this)
                val intent = Intent(this, SongPlaying::class.java)
                startActivity(intent)
            },
            onIconClick = { song ->
                MusicPlayer.currentSong = song
                val intent = Intent(this, SongDetails::class.java)
                startActivity(intent)
            },
            onMenuClick = { song ->
                MusicPlayer.currentSong = song
                val intent = Intent(this, SongDetails::class.java)
                startActivity(intent)
            }
        )
        rv.adapter = adapter

        // Add Drag and Drop reordering
        val itemTouchHelper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0
        ) {
            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val fromPos = viewHolder.bindingAdapterPosition
                val toPos = target.bindingAdapterPosition
                
                // Update the list and adapter
                val item = playlist!!.songs.removeAt(fromPos)
                playlist!!.songs.add(toPos, item)
                adapter.notifyItemMoved(fromPos, toPos)
                
                // Update current playback queue to match
                MusicPlayer.currentQueue = playlist!!.songs.toMutableList()
                // Save the new order
                PlaylistManager.savePlaylists(this@myplaylist)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}
        })
        itemTouchHelper.attachToRecyclerView(rv)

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
                Toast.makeText(this, "Please select a song from the list first", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<LinearLayout>(R.id.navSongList).setOnClickListener {
            val intent = Intent(this, SongListActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            startActivity(intent)
        }
    }

    private fun updatePlaylistUI() {
        val currentPlaylist = playlist ?: return
        val ivArt = findViewById<ImageView>(R.id.ivPlaylistArt)
        val vGradient = findViewById<View>(R.id.vPlaylistGradient)
        val ivBlurredBg = findViewById<ImageView>(R.id.ivPlaylistBlurredBg)

        if (currentPlaylist.coverUri != null) {
            vGradient.visibility = View.GONE
            ivArt.visibility = View.VISIBLE
            val uri = android.net.Uri.parse(currentPlaylist.coverUri)
            com.bumptech.glide.Glide.with(this).load(uri).into(ivArt)
            com.bumptech.glide.Glide.with(this).load(uri).into(ivBlurredBg)
            
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                ivBlurredBg.setRenderEffect(
                    android.graphics.RenderEffect.createBlurEffect(50f, 50f, android.graphics.Shader.TileMode.CLAMP)
                )
            }
        } else if (currentPlaylist.gradientStart != null && currentPlaylist.gradientEnd != null) {
            ivArt.visibility = View.GONE
            vGradient.visibility = View.VISIBLE
            ivBlurredBg.setImageDrawable(null)
            
            val gd = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(currentPlaylist.gradientStart!!, currentPlaylist.gradientEnd!!)
            )
            vGradient.background = gd
            findViewById<View>(R.id.main).background = gd
        } else {
            vGradient.visibility = View.GONE
            ivArt.visibility = View.VISIBLE
            ivArt.setImageResource(R.drawable.iv_big_album_art)
            ivBlurredBg.setImageDrawable(null)
        }
    }

    override fun onResume() {
        super.onResume()
        ThemeManager.applyTheme(this)
        
        // Refresh playlist data in case it was edited
        val playlistId = intent.getStringExtra("PLAYLIST_ID")
        playlist = PlaylistManager.playlists.find { it.id == playlistId }
        if (playlist != null) {
            findViewById<TextView>(R.id.tvPlaylistTitle).text = playlist!!.title
            updatePlaylistUI()
            if (::adapter.isInitialized) {
                adapter.updateSongs(playlist!!.songs)
            }
        } else {
            // If playlist was deleted while we were away
            finish()
        }
    }
}