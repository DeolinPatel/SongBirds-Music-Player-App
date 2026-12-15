package com.example.musicplayerapp

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class LyricAdapter(
    private var lyrics: List<LyricLine>,
    private val onLyricClick: ((Int) -> Unit)? = null
) : RecyclerView.Adapter<LyricAdapter.LyricViewHolder>() {

    private var activeLineIndex: Int = -1
    private var isSynced: Boolean = false
    private var isSyncMode: Boolean = false
    private val syncedIndices = mutableSetOf<Int>()
    private var lyricTextSize: Float = 24f
    private var customTypeface: android.graphics.Typeface? = null

    class LyricViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvLyric: TextView = view.findViewById(R.id.tvLyricLine)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LyricViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_lyric, parent, false)
        return LyricViewHolder(view)
    }

    override fun onBindViewHolder(holder: LyricViewHolder, position: Int) {
        val lyricLine = lyrics[position]
        holder.tvLyric.text = lyricLine.text
        holder.tvLyric.textSize = lyricTextSize
        val tf = customTypeface ?: android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
        holder.tvLyric.setTypeface(tf, android.graphics.Typeface.BOLD)

        holder.itemView.setOnClickListener {
            if (isSyncMode) {
                syncedIndices.add(position)
                notifyItemChanged(position)
            }
            onLyricClick?.invoke(position)
        }

        if (isSyncMode) {
            if (syncedIndices.contains(position)) {
                holder.tvLyric.setTextColor(Color.GREEN)
                holder.tvLyric.alpha = 1.0f
            } else {
                holder.tvLyric.setTextColor(Color.WHITE)
                holder.tvLyric.alpha = 0.5f
            }
        } else if (!isSynced) {
            holder.tvLyric.setTextColor(Color.WHITE)
            holder.tvLyric.alpha = 0.9f
        } else {
            if (position == activeLineIndex) {
                holder.tvLyric.setTextColor(Color.WHITE)
                holder.tvLyric.alpha = 1.0f
                holder.tvLyric.scaleX = 1.02f
                holder.tvLyric.scaleY = 1.02f
            } else {
                holder.tvLyric.setTextColor(Color.WHITE)
                holder.tvLyric.alpha = 0.35f
                holder.tvLyric.scaleX = 1.0f
                holder.tvLyric.scaleY = 1.0f
            }
        }
    }

    override fun getItemCount(): Int = lyrics.size

    fun setTypeface(tf: android.graphics.Typeface) {
        this.customTypeface = tf
        notifyDataSetChanged()
    }

    fun updateLyrics(newLyrics: List<LyricLine>, synced: Boolean) {
        this.lyrics = newLyrics
        this.isSynced = synced
        this.syncedIndices.clear()
        notifyDataSetChanged()
    }

    fun setSyncMode(enabled: Boolean) {
        this.isSyncMode = enabled
        if (!enabled) syncedIndices.clear()
        notifyDataSetChanged()
    }

    fun setActiveLine(index: Int) {
        if (activeLineIndex != index) {
            val oldIndex = activeLineIndex
            activeLineIndex = index
            notifyItemChanged(oldIndex)
            notifyItemChanged(activeLineIndex)
        }
    }

    fun setLyricTextSize(size: Float) {
        lyricTextSize = size
        notifyDataSetChanged()
    }
}