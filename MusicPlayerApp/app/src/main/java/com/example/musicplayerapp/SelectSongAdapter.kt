package com.example.musicplayerapp

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class SelectSongAdapter(
    private val allSongs: List<Song>,
    private val onSelectionChanged: (Song, Boolean) -> Unit
) : RecyclerView.Adapter<SelectSongAdapter.ViewHolder>() {

    private var filteredSongs = allSongs.toList()
    private val selectedSongs = mutableSetOf<Song>()

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.tvSongTitle)
        val artist: TextView = view.findViewById(R.id.tvArtist)
        val albumArt: ImageView = view.findViewById(R.id.ivAlbumArt)
        val checkbox: ImageView = view.findViewById(R.id.ivCheckbox)
        val root: View = view
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_select_song, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val song = filteredSongs[position]
        holder.title.text = song.title
        holder.artist.text = song.artist
        MusicPlayer.loadAlbumArt(song, holder.albumArt)

        updateCheckbox(holder.checkbox, selectedSongs.contains(song))

        holder.root.setOnClickListener {
            val isSelected = selectedSongs.contains(song)
            if (isSelected) {
                selectedSongs.remove(song)
            } else {
                selectedSongs.add(song)
            }
            updateCheckbox(holder.checkbox, !isSelected)
            onSelectionChanged(song, !isSelected)
        }
    }

    private fun updateCheckbox(imageView: ImageView, isSelected: Boolean) {
        if (isSelected) {
            imageView.setImageResource(android.R.drawable.checkbox_on_background)
            imageView.setColorFilter(android.graphics.Color.GREEN)
        } else {
            imageView.setImageResource(android.R.drawable.checkbox_off_background)
            imageView.setColorFilter(android.graphics.Color.WHITE)
        }
    }

    override fun getItemCount() = filteredSongs.size
    
    fun getSelectedSongs() = selectedSongs.toList()

    fun setSelectedSongs(initialSongs: List<Song>) {
        selectedSongs.clear()
        selectedSongs.addAll(initialSongs)
        notifyDataSetChanged()
    }

    fun filter(query: String) {
        filteredSongs = if (query.isEmpty()) {
            allSongs
        } else {
            allSongs.filter { 
                it.title.contains(query, ignoreCase = true) || 
                it.artist.contains(query, ignoreCase = true) 
            }
        }
        notifyDataSetChanged()
    }
}
