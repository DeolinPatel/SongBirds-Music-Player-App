package com.example.musicplayerapp

import android.content.Context
import org.json.JSONObject

object ArtistManager {
    private val artistImages = mutableMapOf<String, String>()
    private var hasLoaded = false

    fun getArtistImage(context: Context, artistName: String): String? {
        if (!hasLoaded) load(context)
        return artistImages[artistName]
    }

    fun setArtistImage(context: Context, artistName: String, uri: String) {
        if (!hasLoaded) load(context)
        artistImages[artistName] = uri
        save(context)
    }

    private fun save(context: Context) {
        val prefs = context.getSharedPreferences("ArtistPrefs", Context.MODE_PRIVATE)
        val json = JSONObject()
        artistImages.forEach { (name, uri) ->
            json.put(name, uri)
        }
        prefs.edit().putString("artist_images", json.toString()).apply()
    }

    private fun load(context: Context) {
        val prefs = context.getSharedPreferences("ArtistPrefs", Context.MODE_PRIVATE)
        val jsonString = prefs.getString("artist_images", null)
        hasLoaded = true
        if (jsonString == null) return
        
        try {
            val json = JSONObject(jsonString)
            json.keys().forEach { name ->
                artistImages[name] = json.getString(name)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
