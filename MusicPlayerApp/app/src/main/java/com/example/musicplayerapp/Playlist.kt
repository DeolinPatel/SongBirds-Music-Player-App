package com.example.musicplayerapp

import android.content.Intent
import android.os.Bundle
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import android.widget.ImageButton

class Playlist : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_playlist)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        ThemeManager.applyTheme(this)

        findViewById<ImageView>(R.id.btnBack).setOnClickListener {
            finish()
        }

        val rvPlaylist = findViewById<RecyclerView>(R.id.rvPlaylist)
        rvPlaylist.layoutManager = LinearLayoutManager(this)
        
        val adapter = PlaylistAdapter(
            PlaylistManager.playlists,
            onItemClick = { playlist ->
                val intent = Intent(this, myplaylist::class.java)
                intent.putExtra("PLAYLIST_ID", playlist.id)
                startActivity(intent)
            }
        )
        rvPlaylist.adapter = adapter

        findViewById<ImageButton>(R.id.btnAddPlaylist).setOnClickListener {
            val intent = Intent(this, MakePlaylist::class.java)
            startActivity(intent)
        }
    }

    override fun onResume() {
        super.onResume()
        ThemeManager.applyTheme(this)
        
        // Refresh playlists in case one was deleted or added
        val rvPlaylist = findViewById<RecyclerView>(R.id.rvPlaylist)
        rvPlaylist.adapter?.notifyDataSetChanged()
    }
}