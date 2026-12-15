package com.example.musicplayerapp

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.RecyclerView
import java.util.Collections

class QueueAdapter(
    private var songs: MutableList<Song>,
    private val onSongClick: (Song) -> Unit
) : RecyclerView.Adapter<QueueAdapter.QueueViewHolder>() {

    class QueueViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvTitle: TextView = view.findViewById(R.id.tvSongTitle)
        val tvArtist: TextView = view.findViewById(R.id.tvArtist)
        val ivAlbumArt: ImageView = view.findViewById(R.id.ivAlbumArt)
        val btnMenu: ImageView = view.findViewById(R.id.btnMenu)
        val ivIsPlaying: ImageView = view.findViewById(R.id.ivIsPlaying)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): QueueViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_song, parent, false)
        return QueueViewHolder(view)
    }

    override fun onBindViewHolder(holder: QueueViewHolder, position: Int) {
        val song = songs[position]
        holder.tvTitle.text = song.title
        holder.tvArtist.text = song.artist
        MusicPlayer.loadAlbumArt(song, holder.ivAlbumArt)

        if (song == MusicPlayer.currentSong) {
            holder.ivIsPlaying.visibility = View.VISIBLE
            holder.ivIsPlaying.setImageResource(android.R.drawable.ic_media_play)
        } else {
            holder.ivIsPlaying.visibility = View.GONE
        }
        
        holder.tvTitle.setTextColor(Color.WHITE)

        holder.itemView.setOnClickListener { onSongClick(song) }
        
        // Change menu icon to a drag handle icon for clarity
        holder.btnMenu.setImageResource(android.R.drawable.ic_menu_sort_by_size)

        holder.btnMenu.setOnClickListener {
            showQueueSongOptions(it.context, song)
        }

        holder.itemView.setOnLongClickListener {
            showQueueSongOptions(it.context, song)
            true
        }
    }

    private fun showQueueSongOptions(context: Context, song: Song) {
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

    override fun getItemCount(): Int = songs.size

    fun onItemMove(fromPosition: Int, toPosition: Int) {
        if (fromPosition < toPosition) {
            for (i in fromPosition until toPosition) {
                Collections.swap(songs, i, i + 1)
            }
        } else {
            for (i in fromPosition downTo toPosition + 1) {
                Collections.swap(songs, i, i - 1)
            }
        }
        notifyItemMoved(fromPosition, toPosition)
    }

    fun getSongs(): List<Song> = songs
}
