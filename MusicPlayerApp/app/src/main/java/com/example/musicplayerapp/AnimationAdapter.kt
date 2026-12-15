package com.example.musicplayerapp

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView

class AnimationAdapter(private val songs: List<Song>) : RecyclerView.Adapter<AnimationAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivArt: ImageView = view.findViewById(R.id.ivAnimArt)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_anim_art, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        // Simple loop by using modulo if we wanted, but we'll just provide a long list
        val song = songs[position % songs.size]
        MusicPlayer.loadAlbumArt(song, holder.ivArt)
    }

    override fun getItemCount() = Int.MAX_VALUE // infinite scroll
}