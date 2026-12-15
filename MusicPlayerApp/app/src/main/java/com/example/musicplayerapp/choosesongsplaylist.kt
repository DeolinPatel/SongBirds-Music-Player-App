package com.example.musicplayerapp

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.text.Editable
import android.text.TextWatcher
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.UUID

class choosesongsplaylist : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_choosesongsplaylist)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        ThemeManager.applyTheme(this)

        val title = intent.getStringExtra("TITLE") ?: "My Playlist"
        val coverUri = intent.getStringExtra("COVER_URI")
        val gStart = if (intent.hasExtra("GRADIENT_START")) intent.getIntExtra("GRADIENT_START", 0) else null
        val gEnd = if (intent.hasExtra("GRADIENT_END")) intent.getIntExtra("GRADIENT_END", 0) else null
        val isEditMode = intent.getBooleanExtra("EDIT_MODE", false)
        val existingPlaylistId = intent.getStringExtra("PLAYLIST_ID")

        val rv = findViewById<RecyclerView>(R.id.rvChooseSongs)
        rv.layoutManager = LinearLayoutManager(this)
        
        val adapter = SelectSongAdapter(MusicPlayer.songList) { _, _ -> }
        rv.adapter = adapter

        findViewById<EditText>(R.id.etSearchSongs).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                adapter.filter(s.toString())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        if (isEditMode && existingPlaylistId != null) {
            val playlist = PlaylistManager.playlists.find { it.id == existingPlaylistId }
            playlist?.let {
                adapter.setSelectedSongs(it.songs)
            }
        }

        findViewById<Button>(R.id.btnCancel).setOnClickListener {
            val intent = Intent(this, Playlist::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP
            startActivity(intent)
        }

        findViewById<Button>(R.id.btnDone).setOnClickListener {
            val selected = adapter.getSelectedSongs()
            
            if (isEditMode && existingPlaylistId != null) {
                val updatedPlaylist = PlaylistData(
                    id = existingPlaylistId,
                    title = title,
                    coverUri = coverUri,
                    gradientStart = gStart,
                    gradientEnd = gEnd
                )
                updatedPlaylist.songs.addAll(selected)
                PlaylistManager.updatePlaylist(this, updatedPlaylist)
            } else {
                val newPlaylist = PlaylistData(
                    id = UUID.randomUUID().toString(),
                    title = title,
                    coverUri = coverUri,
                    gradientStart = gStart,
                    gradientEnd = gEnd
                )
                newPlaylist.songs.addAll(selected)
                PlaylistManager.addPlaylist(this, newPlaylist)
            }
            
            val intent = Intent(this, Playlist::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP
            startActivity(intent)
        }
    }

    override fun onResume() {
        super.onResume()
        ThemeManager.applyTheme(this)
    }
}