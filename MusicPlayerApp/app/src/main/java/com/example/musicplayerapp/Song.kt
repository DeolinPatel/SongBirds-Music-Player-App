package com.example.musicplayerapp

data class Song(
    var title: String,
    var artist: String,
    val path: String,
    val duration: Long,
    var customAlbumArtUri: String? = null,
    var lyrics: String? = null,
    var playCount: Int = 0,
    var youtubeVideoUrl: String? = null,
    val dateAdded: Long = 0L,
    var genre: String? = null,
    var mood: String? = null,
    var songColor: Int? = null,
    var songCenterColor: Int? = null
)
