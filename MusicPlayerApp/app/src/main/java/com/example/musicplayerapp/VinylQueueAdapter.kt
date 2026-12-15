package com.example.musicplayerapp

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView

class VinylQueueAdapter(
    private var songs: List<Song>,
    private val onSongClick: (Song) -> Unit
) : RecyclerView.Adapter<VinylQueueAdapter.ViewHolder>() {

    fun updateSongs(newSongs: List<Song>) {
        songs = newSongs
        notifyDataSetChanged()
    }

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val cardView: MaterialCardView = view.findViewById(R.id.cardVinylSong)
        val ivAlbumArt: ImageView = view.findViewById(R.id.ivVinylSongArt)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_vinyl_song, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        if (position !in songs.indices) return
        val song = songs[position]

        MusicPlayer.loadAlbumArt(song, holder.ivAlbumArt)

        val isCurrent = song.path == MusicPlayer.currentSong?.path
        if (isCurrent) {
            holder.cardView.strokeWidth = 6
            holder.cardView.strokeColor = Color.WHITE
            holder.cardView.cardElevation = 12f
        } else {
            holder.cardView.strokeWidth = 0
            holder.cardView.cardElevation = 4f
        }

        holder.itemView.setOnClickListener {
            onSongClick(song)
        }
    }

    override fun getItemCount(): Int = songs.size
}
