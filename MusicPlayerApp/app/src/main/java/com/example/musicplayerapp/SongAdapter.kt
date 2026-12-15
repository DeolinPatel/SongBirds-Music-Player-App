package com.example.musicplayerapp

import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.RecyclerView

class SongAdapter(
    private var songs: List<Song>,
    private val onItemClick: (Song) -> Unit,
    private val onIconClick: (Song) -> Unit,
    private val onMenuClick: (Song) -> Unit = {}
) : RecyclerView.Adapter<SongAdapter.SongViewHolder>() {

    fun updateSongs(newSongs: List<Song>) {
        songs = newSongs
        notifyDataSetChanged()
    }

    class SongViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.tvSongTitle)
        val artist: TextView = view.findViewById(R.id.tvArtist)
        val albumArt: ImageView = view.findViewById(R.id.ivAlbumArt)
        val btnMenu: ImageView = view.findViewById(R.id.btnMenu)
        val root: View = view
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SongViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_song, parent, false)
        return SongViewHolder(view)
    }

    override fun onBindViewHolder(holder: SongViewHolder, position: Int) {
        val song = songs[position]
        holder.title.text = song.title
        
        val artistAndTags = buildString {
            append(song.artist)
            val tags = listOfNotNull(song.genre, song.mood).filter { it.isNotBlank() }
            if (tags.isNotEmpty()) {
                append(" • ").append(tags.joinToString(", "))
            }
        }
        holder.artist.text = artistAndTags
        
        MusicPlayer.loadAlbumArt(song, holder.albumArt)
        
        // Item click - takes to SongPlaying
        holder.root.setOnClickListener { onItemClick(song) }
        
        // Icon click - takes to SongDetails
        holder.albumArt.setOnClickListener { onIconClick(song) }
        
        // Menu click - show options dialog
        holder.btnMenu.setOnClickListener {
            showSongOptions(it.context, song)
        }

        holder.root.setOnLongClickListener {
            showSongOptions(it.context, song)
            true
        }
    }

    private fun showSongOptions(context: Context, song: Song) {
        val options = arrayOf("Add to queue", "View Details")
        AlertDialog.Builder(context)
            .setTitle(song.title)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        MusicPlayer.addToQueuePlayNext(song)
                        Toast.makeText(context, "Added to queue (Playing next)", Toast.LENGTH_SHORT).show()
                    }
                    1 -> {
                        val intent = Intent(context, SongDetails::class.java)
                        intent.putExtra("SONG_PATH", song.path)
                        context.startActivity(intent)
                    }
                }
            }
            .show()
    }

    override fun getItemCount() = songs.size
}
