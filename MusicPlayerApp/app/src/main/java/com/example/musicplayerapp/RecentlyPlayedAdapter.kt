package com.example.musicplayerapp

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class RecentlyPlayedAdapter(
    private val songs: List<Song>,
    private val onItemClick: (Song) -> Unit
) : RecyclerView.Adapter<RecentlyPlayedAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivArt: ImageView = view.findViewById(R.id.ivRecentArt)
        val tvTitle: TextView = view.findViewById(R.id.tvRecentTitle)
        val tvArtist: TextView = view.findViewById(R.id.tvRecentArtist)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_recently_played, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val song = songs[position]
        holder.tvTitle.text = song.title
        
        // Extract main artist
        val mainArtist = getMainArtist(song.artist)
        holder.tvArtist.text = mainArtist

        MusicPlayer.loadAlbumArt(song, holder.ivArt)

        holder.itemView.setOnClickListener { onItemClick(song) }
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

    override fun getItemCount() = songs.size
}