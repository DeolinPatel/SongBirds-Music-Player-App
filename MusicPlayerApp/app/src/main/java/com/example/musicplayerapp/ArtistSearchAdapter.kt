package com.example.musicplayerapp

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide

data class ArtistSearchInfo(val name: String, val songCount: Int, val imageUri: String?)

class ArtistSearchAdapter(
    private var artists: List<ArtistSearchInfo>,
    private val onItemClick: (ArtistSearchInfo) -> Unit
) : RecyclerView.Adapter<ArtistSearchAdapter.ArtistViewHolder>() {

    fun updateArtists(newArtists: List<ArtistSearchInfo>) {
        artists = newArtists
        notifyDataSetChanged()
    }

    class ArtistViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val name: TextView = view.findViewById(R.id.tvSongTitle)
        val songCount: TextView = view.findViewById(R.id.tvArtist)
        val artistImage: ImageView = view.findViewById(R.id.ivAlbumArt)
        val btnMenu: ImageView = view.findViewById(R.id.btnMenu)
        val root: View = view
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ArtistViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_song, parent, false)
        return ArtistViewHolder(view)
    }

    override fun onBindViewHolder(holder: ArtistViewHolder, position: Int) {
        val artist = artists[position]
        holder.name.text = artist.name
        holder.songCount.text = "${artist.songCount} Songs"
        
        // Hide menu button for artists if not needed
        holder.btnMenu.visibility = View.GONE
        
        if (artist.imageUri != null) {
            Glide.with(holder.itemView.context)
                .load(artist.imageUri)
                .placeholder(R.drawable.iv_big_album_art)
                .error(R.drawable.iv_big_album_art)
                .centerCrop()
                .into(holder.artistImage)
        } else {
            holder.artistImage.setImageResource(R.drawable.iv_big_album_art)
        }
        
        holder.root.setOnClickListener { onItemClick(artist) }
    }

    override fun getItemCount() = artists.size
}