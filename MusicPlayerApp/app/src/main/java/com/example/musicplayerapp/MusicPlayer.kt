package com.example.musicplayerapp

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.IBinder
import android.provider.MediaStore
import android.widget.ImageView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import android.view.View
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object MusicPlayer {
    data class SongOverride(val title: String, val artist: String, val customArt: String?, val lyrics: String?, val playCount: Int, val youtubeVideoUrl: String?, val genre: String?, val mood: String?, val songColor: Int?, val songCenterColor: Int?)
    
    var currentSong: Song? = null
    var isPlaying: Boolean = false
    var songList: List<Song> = listOf()
    var currentQueue: MutableList<Song> = mutableListOf()
    var recentlyPlayed: MutableList<Song> = mutableListOf()
    private var musicService: MusicService? = null

    enum class RepeatMode { OFF, ONE, ALL }
    var repeatMode: RepeatMode = RepeatMode.OFF
    var isShuffle: Boolean = false

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as MusicService.MusicBinder
            musicService = binder.getService()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            musicService = null
        }
    }

    fun initService(context: Context) {
        val intent = Intent(context, MusicService::class.java)
        context.startService(intent)
        context.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
    }

    fun scanMusic(context: Context) {
        val tempSongList = mutableListOf<Song>()
        val whatsappAudioList = mutableListOf<Song>()
        
        val selection = MediaStore.Audio.Media.IS_MUSIC + " != 0"
        val projection = arrayOf(
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED
        )

        val cursor = context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            null,
            null
        )

        // Load overrides first
        val overrides = loadOverrides(context)

        cursor?.use {
            val titleColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val dataColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val durationColumn = it.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val dateAddedColumn = it.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)

            while (it.moveToNext()) {
                val path = it.getString(dataColumn)
                val duration = it.getLong(durationColumn)
                val dateAdded = if (dateAddedColumn != -1) it.getLong(dateAddedColumn) else 0L
                
                // Apply overrides if they exist for this path or matching filename
                val fileName = File(path).name
                val override = overrides[path] ?: overrides.entries.firstOrNull { File(it.key).name.equals(fileName, ignoreCase = true) }?.value
                val title = override?.title ?: it.getString(titleColumn)
                val artist = override?.artist ?: it.getString(artistColumn)
                val customArt = override?.customArt
                val lyrics = override?.lyrics
                val playCount = override?.playCount ?: 0
                val youtubeVideoUrl = override?.youtubeVideoUrl
                val genre = override?.genre
                val mood = override?.mood
                val songColor = override?.songColor
                val songCenterColor = override?.songCenterColor

                val song = Song(title, artist, path, duration, customArt, lyrics, playCount, youtubeVideoUrl, dateAdded, genre, mood, songColor, songCenterColor)
                
                if (title.startsWith("AUD", ignoreCase = true)) {
                    whatsappAudioList.add(song)
                } else {
                    tempSongList.add(song)
                }
            }
            tempSongList.sortBy { it.title.uppercase() }
        }

        // Also scan app private files directory for restored song audio files (.mp3, .m4a, .wav, .flac, .aac)
        try {
            val privateDir = context.filesDir
            privateDir.listFiles { file -> 
                val name = file.name.lowercase()
                name.endsWith(".mp3") || name.endsWith(".m4a") || name.endsWith(".wav") || name.endsWith(".flac") || name.endsWith(".aac")
            }?.forEach { file ->
                val path = file.absolutePath
                if (!tempSongList.any { it.path == path }) {
                    val title = file.nameWithoutExtension
                    val artist = "Unknown Artist"
                    val duration = 0L
                    val dateAdded = file.lastModified()
                    
                    val fileName = file.name
                    val override = overrides[path] ?: overrides.entries.firstOrNull { File(it.key).name.equals(fileName, ignoreCase = true) }?.value
                    val songTitle = override?.title ?: title
                    val songArtist = override?.artist ?: artist
                    val customArt = override?.customArt
                    val lyrics = override?.lyrics
                    val playCount = override?.playCount ?: 0
                    val youtubeVideoUrl = override?.youtubeVideoUrl
                    val genre = override?.genre
                    val mood = override?.mood
                    val songColor = override?.songColor
                    val songCenterColor = override?.songCenterColor
                    
                    val song = Song(songTitle, songArtist, path, duration, customArt, lyrics, playCount, youtubeVideoUrl, dateAdded, genre, mood, songColor, songCenterColor)
                    tempSongList.add(song)
                }
            }
            tempSongList.sortBy { it.title.uppercase() }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        songList = tempSongList

        // Handle Whatsapp Audio Playlist
        if (whatsappAudioList.isNotEmpty()) {
            val playlistTitle = "Whatsapp audio files"
            val existing = PlaylistManager.playlists.find { it.title == playlistTitle }
            
            if (existing != null) {
                // Update existing
                existing.songs.clear()
                existing.songs.addAll(whatsappAudioList)
            } else {
                // Create new
                val newPlaylist = PlaylistData(
                    id = "whatsapp_audio_special_id",
                    title = playlistTitle,
                    gradientStart = android.graphics.Color.parseColor("#25D366"), // Whatsapp Green
                    gradientEnd = android.graphics.Color.parseColor("#075E54")
                )
                newPlaylist.songs.addAll(whatsappAudioList)
                PlaylistManager.playlists.add(newPlaylist)
            }
            PlaylistManager.savePlaylists(context)
        }
    }

    fun saveOverrides(context: Context) {
        val prefs = context.getSharedPreferences("MusicPlayerPrefs", Context.MODE_PRIVATE)
        val jsonArray = JSONArray()
        
        songList.forEach { song ->
            val jsonObj = JSONObject()
            jsonObj.put("path", song.path)
            jsonObj.put("title", song.title)
            jsonObj.put("artist", song.artist)
            jsonObj.put("customArt", song.customAlbumArtUri ?: "")
            jsonObj.put("lyrics", song.lyrics ?: "")
            jsonObj.put("playCount", song.playCount)
            jsonObj.put("youtubeVideoUrl", song.youtubeVideoUrl ?: "")
            jsonObj.put("genre", song.genre ?: "")
            jsonObj.put("mood", song.mood ?: "")
            jsonObj.put("songColor", song.songColor ?: -1)
            jsonObj.put("songCenterColor", song.songCenterColor ?: -1)
            jsonArray.put(jsonObj)
        }
        
        prefs.edit().putString("song_overrides", jsonArray.toString()).apply()
    }

    private fun loadOverrides(context: Context): Map<String, SongOverride> {
        val prefs = context.getSharedPreferences("MusicPlayerPrefs", Context.MODE_PRIVATE)
        val jsonString = prefs.getString("song_overrides", null) ?: return emptyMap()
        
        val map = mutableMapOf<String, SongOverride>()
        try {
            val jsonArray = JSONArray(jsonString)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val path = obj.getString("path")
                val title = obj.getString("title")
                val artist = obj.getString("artist")
                val customArt = obj.optString("customArt").takeIf { it.isNotEmpty() }
                val lyrics = obj.optString("lyrics").takeIf { it.isNotEmpty() }
                val playCount = obj.optInt("playCount", 0)
                val youtubeVideoUrl = obj.optString("youtubeVideoUrl").takeIf { it.isNotEmpty() }
                val genre = obj.optString("genre").takeIf { it.isNotEmpty() }
                val mood = obj.optString("mood").takeIf { it.isNotEmpty() }
                val songColorInt = obj.optInt("songColor", -1)
                val songColor = if (songColorInt != -1) songColorInt else null
                val centerColorInt = obj.optInt("songCenterColor", -1)
                val songCenterColor = if (centerColorInt != -1) centerColorInt else null
                map[path] = SongOverride(title, artist, customArt, lyrics, playCount, youtubeVideoUrl, genre, mood, songColor, songCenterColor)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return map
    }

    fun extractYouTubeVideoId(urlOrId: String): String {
        val trimmed = urlOrId.trim()
        if (trimmed.length == 11 && !trimmed.contains("/") && !trimmed.contains("?")) {
            return trimmed
        }
        
        val regexes = listOf(
            Regex("(?:youtu\\.be/|v/|u/\\w/|embed/|shorts/|watch\\?v=|&v=)([a-zA-Z0-9_-]{11})"),
            Regex("(?<=v=|^|/)([a-zA-Z0-9_-]{11})(?=$|\\?|&|/)")
        )
        
        for (regex in regexes) {
            val match = regex.find(trimmed)
            if (match != null && match.groupValues.size > 1) {
                return match.groupValues[1]
            }
        }
        
        val fallbackRegex = Regex("[a-zA-Z0-9_-]{11}")
        val fallbackMatch = fallbackRegex.find(trimmed)
        if (fallbackMatch != null) {
            return fallbackMatch.value
        }
        
        return trimmed
    }

    fun extractInstagramEmbedUrl(urlOrPath: String): String? {
        val trimmed = urlOrPath.trim()
        if (!trimmed.contains("instagram.com", ignoreCase = true)) return null

        val regex = Regex("instagram\\.com/(?:p|reel|reels|tv)/([a-zA-Z0-9_-]+)")
        val match = regex.find(trimmed)
        return if (match != null && match.groupValues.size > 1) {
            val shortcode = match.groupValues[1]
            "https://www.instagram.com/p/$shortcode/embed/"
        } else {
            val cleanUrl = trimmed.split("?").getOrNull(0) ?: trimmed
            val base = if (cleanUrl.endsWith("/")) cleanUrl else "$cleanUrl/"
            if (base.contains("/embed")) base else "${base}embed/"
        }
    }

    fun setupYoutubeBackground(webView: android.webkit.WebView, dimView: View, song: Song?, context: Context) {
        val prefs = context.getSharedPreferences("MusicPlayerPrefs", Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean("youtube_bg_enabled", false)
        val dimAmountProgress = prefs.getInt("youtube_bg_dim_amount", 15)
        val targetDimAlpha = (dimAmountProgress / 100f).coerceIn(0.0f, 0.95f)
        val targetVideoAlpha = 1.0f
        val urlOrId = song?.youtubeVideoUrl

        dimView.isClickable = false
        dimView.isFocusable = false

        if (enabled && !urlOrId.isNullOrBlank()) {
            val isYoutube = urlOrId.contains("youtube.com", ignoreCase = true) || 
                            urlOrId.contains("youtu.be", ignoreCase = true) || 
                            (urlOrId.length == 11 && !urlOrId.contains("/") && !urlOrId.contains("?"))

            val isInstagramWebPage = (urlOrId.contains("instagram.com/p/", ignoreCase = true) || 
                                      urlOrId.contains("instagram.com/reel/", ignoreCase = true) || 
                                      urlOrId.contains("instagram.com/reels/", ignoreCase = true) || 
                                      urlOrId.contains("instagram.com/tv/", ignoreCase = true)) && 
                                     !urlOrId.contains(".mp4", ignoreCase = true)

            val isDirectVideo = !isYoutube && !isInstagramWebPage

            if (isDirectVideo) {
                val htmlContent = """
                    <!DOCTYPE html>
                    <html>
                    <head>
                        <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
                        <style>
                            * { margin: 0; padding: 0; box-sizing: border-box; }
                            html, body {
                                width: 100%;
                                height: 100%;
                                overflow: hidden;
                                background-color: #000000;
                            }
                            .video-container {
                                position: absolute;
                                top: 0;
                                left: 0;
                                width: 100vw;
                                height: 100vh;
                                overflow: hidden;
                            }
                            video {
                                position: absolute;
                                top: 50%;
                                left: 50%;
                                width: 100vw;
                                height: 100vh;
                                transform: translate(-50%, -50%);
                                object-fit: cover;
                            }
                        </style>
                    </head>
                    <body>
                        <div class="video-container">
                            <video autoplay muted loop playsinline src="$urlOrId"></video>
                        </div>
                    </body>
                    </html>
                """.trimIndent()

                webView.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                }
                webView.setBackgroundColor(android.graphics.Color.BLACK)
                webView.webViewClient = object : android.webkit.WebViewClient() {}

                val currentTag = webView.tag as? String
                val newTag = "${urlOrId}_$enabled"

                if (currentTag != newTag || webView.visibility != View.VISIBLE) {
                    webView.tag = newTag
                    webView.loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
                } else {
                    webView.onResume()
                }

                if (webView.visibility != View.VISIBLE) {
                    webView.alpha = 0f
                    dimView.alpha = 0f
                    webView.visibility = View.VISIBLE
                    dimView.visibility = View.VISIBLE
                    webView.animate().alpha(targetVideoAlpha).setDuration(400).start()
                    dimView.animate().alpha(targetDimAlpha).setDuration(400).start()
                } else {
                    webView.alpha = targetVideoAlpha
                    dimView.alpha = targetDimAlpha
                }
                return
            }

            val isInstagram = urlOrId.contains("instagram.com", ignoreCase = true)
            if (isInstagram) {
                val embedUrl = extractInstagramEmbedUrl(urlOrId)
                if (embedUrl == null) {
                    hideYoutubeBackground(webView, dimView)
                    return
                }

                webView.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                    userAgentString = "Mozilla/5.0 (Linux; Android 10; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
                }
                webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)
                webView.setBackgroundColor(android.graphics.Color.BLACK)
                webView.webViewClient = object : android.webkit.WebViewClient() {}

                val currentTag = webView.tag as? String
                val newTag = "${embedUrl}_$enabled"

                if (currentTag != newTag || webView.visibility != View.VISIBLE) {
                    webView.tag = newTag
                    webView.loadUrl(embedUrl)
                } else {
                    webView.onResume()
                }

                if (webView.visibility != View.VISIBLE) {
                    webView.alpha = 0f
                    dimView.alpha = 0f
                    webView.visibility = View.VISIBLE
                    dimView.visibility = View.VISIBLE
                    webView.animate().alpha(targetVideoAlpha).setDuration(400).start()
                    dimView.animate().alpha(targetDimAlpha).setDuration(400).start()
                } else {
                    webView.alpha = targetVideoAlpha
                    dimView.alpha = targetDimAlpha
                }
                return
            }

            val videoId = extractYouTubeVideoId(urlOrId)
            if (videoId.length != 11) {
                hideYoutubeBackground(webView, dimView)
                return
            }
            
            val startSeconds = (getCurrentPosition() / 1000).coerceAtLeast(0)
            val embedUrl = "https://www.youtube-nocookie.com/embed/$videoId?start=$startSeconds&autoplay=1&mute=1&loop=1&playlist=$videoId&controls=0&disablekb=1&modestbranding=1&iv_load_policy=3&cc_load_policy=0&playsinline=1&rel=0"

            val htmlContent = """
                <!DOCTYPE html>
                <html>
                <head>
                    <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
                    <link rel="preconnect" href="https://www.youtube-nocookie.com">
                    <link rel="dns-prefetch" href="https://www.youtube-nocookie.com">
                    <style>
                        * { margin: 0; padding: 0; box-sizing: border-box; }
                        html, body {
                            width: 100%;
                            height: 100%;
                            overflow: hidden;
                            background-color: #000000;
                        }
                        .video-container {
                            position: absolute;
                            top: 0;
                            left: 0;
                            width: 100vw;
                            height: 100vh;
                            overflow: hidden;
                        }
                        iframe {
                            position: absolute;
                            top: 50%;
                            left: 50%;
                            width: 100vw;
                            height: 56.25vw;
                            min-height: 115vh;
                            min-width: 204vh;
                            transform: translate(-50%, -50%) scale(1.22);
                            object-fit: cover;
                            pointer-events: none;
                            border: none;
                        }
                    </style>
                </head>
                <body>
                    <div class="video-container">
                        <iframe src="$embedUrl" 
                                allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture" 
                                allowfullscreen>
                        </iframe>
                    </div>
                </body>
                </html>
            """.trimIndent()

            webView.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            }
            webView.setBackgroundColor(android.graphics.Color.BLACK)
            webView.webViewClient = object : android.webkit.WebViewClient() {}

            val currentTag = webView.tag as? String
            val newTag = "${videoId}_$enabled"

            if (currentTag != newTag || webView.visibility != View.VISIBLE) {
                webView.tag = newTag
                webView.loadDataWithBaseURL("https://www.youtube-nocookie.com", htmlContent, "text/html", "UTF-8", null)
            } else {
                webView.onResume()
            }

            if (webView.visibility != View.VISIBLE) {
                webView.alpha = 0f
                dimView.alpha = 0f
                webView.visibility = View.VISIBLE
                dimView.visibility = View.VISIBLE
                webView.animate().alpha(targetVideoAlpha).setDuration(400).start()
                dimView.animate().alpha(targetDimAlpha).setDuration(400).start()
            } else {
                webView.alpha = targetVideoAlpha
                dimView.alpha = targetDimAlpha
            }
        } else {
            hideYoutubeBackground(webView, dimView)
        }
    }

    private fun hideYoutubeBackground(webView: android.webkit.WebView, dimView: View) {
        if (webView.visibility == View.VISIBLE) {
            webView.tag = null
            webView.animate().alpha(0f).setDuration(400).withEndAction {
                webView.stopLoading()
                webView.loadUrl("about:blank")
                webView.visibility = View.GONE
            }.start()
            dimView.animate().alpha(0f).setDuration(400).withEndAction {
                dimView.visibility = View.GONE
            }.start()
        } else {
            webView.tag = null
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.visibility = View.GONE
            dimView.visibility = View.GONE
        }
    }

    /**
     * Helper to load album art for a song into an ImageView.
     * Uses Glide for smooth, high-quality loading and caching.
     */
    fun loadAlbumArt(song: Song?, imageView: ImageView) {
        if (song == null) {
            imageView.setImageResource(R.drawable.iv_big_album_art)
            return
        }

        val requestManager = Glide.with(imageView.context)
        
        // 1. Check for custom art
        if (song.customAlbumArtUri != null) {
            requestManager.load(Uri.parse(song.customAlbumArtUri))
                .placeholder(R.drawable.iv_big_album_art)
                .error(R.drawable.iv_big_album_art)
                .diskCacheStrategy(DiskCacheStrategy.ALL)
                .into(imageView)
            return
        }

        // 2. Try to extract embedded art from the file
        try {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(song.path)
            val art = retriever.embeddedPicture
            retriever.release()
            
            if (art != null) {
                requestManager.load(art)
                    .placeholder(R.drawable.iv_big_album_art)
                    .error(R.drawable.iv_big_album_art)
                    .centerCrop()
                    .into(imageView)
                return
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // 3. Fallback to default
        imageView.setImageResource(R.drawable.iv_big_album_art)
    }

    fun getAlbumArtBitmap(context: Context, song: Song?): android.graphics.Bitmap? {
        if (song == null) return null

        // 1. Custom art
        if (song.customAlbumArtUri != null) {
            try {
                val inputStream = context.contentResolver.openInputStream(Uri.parse(song.customAlbumArtUri))
                val bitmap = BitmapFactory.decodeStream(inputStream)
                if (bitmap != null) return bitmap
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // 2. Embedded art
        try {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(song.path)
            val art = retriever.embeddedPicture
            retriever.release()
            if (art != null) {
                return BitmapFactory.decodeByteArray(art, 0, art.size)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return null
    }

    fun setQueue(songs: List<Song>, startSong: Song? = null) {
        currentQueue = songs.toMutableList()
        if (isShuffle) {
            currentQueue.shuffle()
            startSong?.let { song ->
                currentQueue.remove(song)
                currentQueue.add(0, song)
            }
        }
    }

    fun addToQueuePlayNext(song: Song) {
        currentQueue.removeAll { it.path == song.path }
        val currentIndex = if (currentSong != null) currentQueue.indexOfFirst { it.path == currentSong?.path } else -1
        if (currentIndex != -1 && currentIndex < currentQueue.size) {
            currentQueue.add(currentIndex + 1, song)
        } else {
            currentQueue.add(0, song)
        }
    }

    fun playSong(song: Song, context: Context? = null) {
        if (song.path.isBlank()) return

        // Ensure currentQueue is populated if empty or song is missing
        if (currentQueue.isEmpty() || !currentQueue.any { it.path == song.path }) {
            currentQueue = songList.toMutableList()
        }

        currentSong = song
        musicService?.playSong(song.path)
        isPlaying = true
        
        song.playCount++

        // Add to recently played (Find by path to avoid data class comparison issues with playCount)
        val existingIndex = recentlyPlayed.indexOfFirst { it.path == song.path }
        if (existingIndex != -1) {
            recentlyPlayed.removeAt(existingIndex)
        }
        recentlyPlayed.add(0, song)
        
        if (recentlyPlayed.size > 20) {
            recentlyPlayed.removeAt(recentlyPlayed.size - 1)
        }
        
        // Try to get a context for saving if not provided
        val saveContext = context ?: musicService
        saveContext?.let {
            saveRecentlyPlayed(it)
            saveOverrides(it)
        }
    }

    fun saveRecentlyPlayed(context: Context) {
        val prefs = context.getSharedPreferences("MusicPlayerPrefs", Context.MODE_PRIVATE)
        val jsonArray = JSONArray()
        recentlyPlayed.forEach { song ->
            val obj = JSONObject()
            obj.put("path", song.path)
            jsonArray.put(obj)
        }
        prefs.edit().putString("recently_played", jsonArray.toString()).apply()
    }

    fun loadRecentlyPlayed(context: Context) {
        val prefs = context.getSharedPreferences("MusicPlayerPrefs", Context.MODE_PRIVATE)
        val jsonString = prefs.getString("recently_played", null) ?: return
        try {
            val jsonArray = JSONArray(jsonString)
            val tempRecent = mutableListOf<Song>()
            for (i in 0 until jsonArray.length()) {
                val path = jsonArray.getJSONObject(i).getString("path")
                val song = songList.find { it.path == path }
                if (song != null) tempRecent.add(song)
            }
            recentlyPlayed = tempRecent.toMutableList()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun toggleShuffle() {
        isShuffle = !isShuffle
        if (isShuffle) {
            currentQueue.shuffle()
        } else {
            // Re-sort current queue by title or restore original playlist order?
            // Let's re-sort by title as a default if it's the main list, 
            // or just leave it as is if it's a playlist.
            currentQueue.sortBy { it.title.uppercase() }
        }
    }

    fun toggleRepeat() {
        repeatMode = when (repeatMode) {
            RepeatMode.OFF -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.OFF
        }
    }

    fun playNext() {
        if (currentQueue.isEmpty()) return
        
        val currentIndex = currentQueue.indexOf(currentSong)
        val nextIndex = (currentIndex + 1) % currentQueue.size
        playSong(currentQueue[nextIndex])
    }

    fun playPrevious() {
        if (currentQueue.isEmpty()) return
        
        if (getCurrentPosition() > 3000) {
            seekTo(0)
            return
        }

        val currentIndex = currentQueue.indexOf(currentSong)
        var prevIndex = currentIndex - 1
        if (prevIndex < 0) {
            prevIndex = currentQueue.size - 1
        }
        playSong(currentQueue[prevIndex])
    }

    fun togglePlayPause() {
        if (isPlaying) {
            pause()
        } else {
            resume()
        }
    }

    fun pause() {
        musicService?.pause()
        isPlaying = false
    }

    fun resume() {
        musicService?.resume()
        isPlaying = true
    }

    fun getDuration(): Int = musicService?.getDuration() ?: 0
    fun getCurrentPosition(): Int = musicService?.getCurrentPosition() ?: 0
    fun getAudioSessionId(): Int = musicService?.getAudioSessionId() ?: 0
    fun seekTo(pos: Int) {
        musicService?.seekTo(pos)
    }

    fun refreshNotification() {
        musicService?.updateNotification()
    }

    fun getTopTenSongs(): List<Song> {
        return songList.filter { it.playCount > 0 }
            .sortedByDescending { it.playCount }
            .take(10)
    }

    fun getTopFourArtists(context: android.content.Context): List<ArtistSearchInfo> {
        val artistMap = mutableMapOf<String, Int>()
        songList.forEach { song ->
            val artists = splitArtists(song.artist)
            artists.forEach { name ->
                artistMap[name] = artistMap.getOrDefault(name, 0) + song.playCount
            }
        }

        return artistMap.entries
            .filter { it.value > 0 }
            .sortedByDescending { it.value }
            .take(4)
            .map {
                ArtistSearchInfo(
                    name = it.key,
                    songCount = it.value, // In this context, it's play count sum
                    imageUri = ArtistManager.getArtistImage(context, it.key)
                )
            }
    }

    private fun splitArtists(artistString: String): List<String> {
        val regex = Regex("(?i)\\s*(?:feat\\.?|ft\\.|&|,)\\s*")
        return artistString.split(regex).map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun getRecentlyAddedSongs(): List<Song> {
        return songList.sortedByDescending { 
            if (it.dateAdded > 0) it.dateAdded else try { java.io.File(it.path).lastModified() } catch (e: Exception) { 0L }
        }.take(20)
    }
}