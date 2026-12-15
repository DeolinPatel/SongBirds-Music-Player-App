package com.example.musicplayerapp

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object PlaylistManager {
    val playlists = mutableListOf<PlaylistData>()
    
    fun addPlaylist(context: Context, playlist: PlaylistData) {
        playlists.add(playlist)
        savePlaylists(context)
    }

    fun deletePlaylist(context: Context, id: String) {
        playlists.removeAll { it.id == id }
        savePlaylists(context)
    }

    fun updatePlaylist(context: Context, updated: PlaylistData) {
        val index = playlists.indexOfFirst { it.id == updated.id }
        if (index != -1) {
            playlists[index] = updated
            savePlaylists(context)
        }
    }

    fun savePlaylists(context: Context) {
        val prefs = context.getSharedPreferences("PlaylistPrefs", Context.MODE_PRIVATE)
        val jsonArray = JSONArray()
        
        playlists.forEach { playlist ->
            val pObj = JSONObject()
            pObj.put("id", playlist.id)
            pObj.put("title", playlist.title)
            pObj.put("coverUri", playlist.coverUri ?: "")
            pObj.put("gradientStart", playlist.gradientStart ?: -1)
            pObj.put("gradientEnd", playlist.gradientEnd ?: -1)
            
            val songsArray = JSONArray()
            playlist.songs.forEach { song ->
                val sObj = JSONObject()
                sObj.put("title", song.title)
                sObj.put("artist", song.artist)
                sObj.put("path", song.path)
                sObj.put("duration", song.duration)
                sObj.put("customArt", song.customAlbumArtUri ?: "")
                sObj.put("lyrics", song.lyrics ?: "")
                sObj.put("playCount", song.playCount)
                songsArray.put(sObj)
            }
            pObj.put("songs", songsArray)
            jsonArray.put(pObj)
        }
        
        prefs.edit().putString("playlists_data", jsonArray.toString()).apply()
    }

    fun loadPlaylists(context: Context) {
        val prefs = context.getSharedPreferences("PlaylistPrefs", Context.MODE_PRIVATE)
        val jsonString = prefs.getString("playlists_data", null) ?: return
        
        playlists.clear()
        try {
            val jsonArray = JSONArray(jsonString)
            for (i in 0 until jsonArray.length()) {
                val pObj = jsonArray.getJSONObject(i)
                val songs = mutableListOf<Song>()
                val sArray = pObj.getJSONArray("songs")
                for (j in 0 until sArray.length()) {
                    val sObj = sArray.getJSONObject(j)
                    songs.add(Song(
                        sObj.getString("title"),
                        sObj.getString("artist"),
                        sObj.getString("path"),
                        sObj.getLong("duration"),
                        sObj.optString("customArt").takeIf { it.isNotEmpty() },
                        sObj.optString("lyrics").takeIf { it.isNotEmpty() },
                        sObj.optInt("playCount", 0)
                    ))
                }
                
                val pData = PlaylistData(
                    pObj.getString("id"),
                    pObj.getString("title"),
                    pObj.optString("coverUri").takeIf { it.isNotEmpty() },
                    pObj.optInt("gradientStart").takeIf { it != -1 },
                    pObj.optInt("gradientEnd").takeIf { it != -1 }
                )
                pData.songs.addAll(songs)
                playlists.add(pData)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Ensure "Favourites" playlist exists
        if (playlists.none { it.title == "Favourites" }) {
            val favPlaylist = PlaylistData(
                id = "favourites_playlist_id",
                title = "Favourites",
                gradientStart = android.graphics.Color.parseColor("#FFD700"), // Gold
                gradientEnd = android.graphics.Color.parseColor("#FFA500")    // Orange
            )
            playlists.add(0, favPlaylist)
            savePlaylists(context)
        }
    }
}