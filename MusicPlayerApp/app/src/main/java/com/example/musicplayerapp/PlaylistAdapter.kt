package com.example.musicplayerapp

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide

class PlaylistAdapter(
    private val playlists: List<PlaylistData>,
    private val onItemClick: (PlaylistData) -> Unit
) : RecyclerView.Adapter<PlaylistAdapter.PlaylistViewHolder>() {

    class PlaylistViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.tvPlaylistTitle)
        val songCount: TextView = view.findViewById(R.id.tvSongCount)
        val albumArt: ImageView = view.findViewById(R.id.ivPlaylistArt)
        val gradientView: View = view.findViewById(R.id.vPlaylistGradient)
        val root: View = view
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PlaylistViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_playlist, parent, false)
        return PlaylistViewHolder(view)
    }

    override fun onBindViewHolder(holder: PlaylistViewHolder, position: Int) {
        val playlist = playlists[position]
        holder.title.text = playlist.title
        holder.songCount.text = "${playlist.songs.size} songs"
        
        if (playlist.coverUri != null) {
            holder.gradientView.visibility = View.GONE
            holder.albumArt.visibility = View.VISIBLE
            Glide.with(holder.itemView.context).load(playlist.coverUri).into(holder.albumArt)
        } else if (playlist.gradientStart != null && playlist.gradientEnd != null) {
            holder.albumArt.visibility = View.GONE
            holder.gradientView.visibility = View.VISIBLE
            val gd = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(playlist.gradientStart!!, playlist.gradientEnd!!)
            )
            gd.cornerRadius = 30f // matching RoundedImageView
            holder.gradientView.background = gd
        } else {
            holder.gradientView.visibility = View.GONE
            holder.albumArt.visibility = View.VISIBLE
            holder.albumArt.setImageResource(R.drawable.iv_big_album_art)
        }
        
        holder.root.setOnClickListener { onItemClick(playlist) }
    }

    override fun getItemCount() = playlists.size
}