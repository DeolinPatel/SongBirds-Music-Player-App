package com.example.musicplayerapp

import android.os.Bundle
import android.widget.ImageView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class UpNext : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: QueueAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_up_next)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        findViewById<ImageView>(R.id.btnBackUpNext).setOnClickListener {
            finish()
        }

        // Removed ThemeManager.applyTheme to keep only blurry background
        val blurredBg = findViewById<ImageView>(R.id.ivUpNextBlurredBackground)
        MusicPlayer.loadAlbumArt(MusicPlayer.currentSong, blurredBg)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            blurredBg.setRenderEffect(
                android.graphics.RenderEffect.createBlurEffect(50f, 50f, android.graphics.Shader.TileMode.CLAMP)
            )
        }

        recyclerView = findViewById(R.id.rvUpNext)
        recyclerView.layoutManager = LinearLayoutManager(this)

        val queue = MusicPlayer.currentQueue

        adapter = QueueAdapter(queue) { song ->
            MusicPlayer.playSong(song, this)
            adapter.notifyDataSetChanged()
        }
        recyclerView.adapter = adapter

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
                adapter.onItemMove(fromPos, toPos)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                // Save the new order to MusicPlayer
                MusicPlayer.currentQueue = adapter.getSongs().toMutableList()
            }
        })

        itemTouchHelper.attachToRecyclerView(recyclerView)
        
        // Scroll to current song
        val currentIndex = queue.indexOf(MusicPlayer.currentSong)
        if (currentIndex != -1) {
            recyclerView.scrollToPosition(currentIndex)
        }
    }
}