package com.example.musicplayerapp

import android.net.Uri

data class PlaylistData(
    val id: String,
    var title: String,
    var coverUri: String? = null,
    var gradientStart: Int? = null,
    var gradientEnd: Int? = null,
    val songs: MutableList<Song> = mutableListOf()
)