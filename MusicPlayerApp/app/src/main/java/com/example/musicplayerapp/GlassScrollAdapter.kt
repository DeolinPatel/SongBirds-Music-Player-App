package com.example.musicplayerapp

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class GlassScrollAdapter(
    private var songs: List<Song>,
    private val onSongClick: (Song, Int) -> Unit
) : RecyclerView.Adapter<GlassScrollAdapter.GlassViewHolder>() {

    fun updateSongs(newSongs: List<Song>) {
        songs = newSongs
        notifyDataSetChanged()
    }

    class GlassViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivAlbumArt: ImageView = view.findViewById(R.id.ivGlassAlbumArt)
        val tvArtist: TextView = view.findViewById(R.id.tvGlassArtist)
        val tvTitle: TextView = view.findViewById(R.id.tvGlassTitle)
        val cardGlassRoot: View = view.findViewById(R.id.cardGlassRoot)
        val root: View = view
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GlassViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_glass_card, parent, false)
        return GlassViewHolder(view)
    }

    override fun onBindViewHolder(holder: GlassViewHolder, position: Int) {
        if (position !in songs.indices) return
        val song = songs[position]
        holder.tvArtist.text = song.artist
        holder.tvTitle.text = song.title

        MusicPlayer.loadAlbumArt(song, holder.ivAlbumArt)

        val clickListener = View.OnClickListener {
            onSongClick(song, position)
        }
        holder.root.setOnClickListener(clickListener)
        holder.cardGlassRoot.setOnClickListener(clickListener)
    }

    override fun getItemCount(): Int = songs.size
}
