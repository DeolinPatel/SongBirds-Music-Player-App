package com.example.musicplayerapp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.MediaPlayer
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.IBinder
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat as MediaNotificationCompat

class MusicService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private val binder = MusicBinder()
    private var mediaSession: MediaSessionCompat? = null
    private var isCrossfadingTriggered = false
    private val crossfadeHandler = Handler(Looper.getMainLooper())
    private var pendingCrossfade: Runnable? = null

    companion object {
        const val ACTION_PLAY = "action_play"
        const val ACTION_PAUSE = "action_pause"
        const val ACTION_NEXT = "action_next"
        const val ACTION_PREVIOUS = "action_previous"
    }

    inner class MusicBinder : Binder() {
        fun getService(): MusicService = this@MusicService
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        mediaSession = MediaSessionCompat(this, "MusicService").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() { resume() }
                override fun onPause() { pause() }
                override fun onSkipToNext() { MusicPlayer.playNext() }
                override fun onSkipToPrevious() { MusicPlayer.playPrevious() }
                override fun onSeekTo(pos: Long) { seekTo(pos.toInt()) }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        when (action) {
            ACTION_PLAY -> resume()
            ACTION_PAUSE -> pause()
            ACTION_NEXT -> MusicPlayer.playNext()
            ACTION_PREVIOUS -> MusicPlayer.playPrevious()
        }
        return START_STICKY
    }

    fun playSong(path: String) {
        try {
            // Cancel any pending crossfade from previous song
            pendingCrossfade?.let { crossfadeHandler.removeCallbacks(it) }
            pendingCrossfade = null
            isCrossfadingTriggered = false

            val prefs = getSharedPreferences("MusicPlayerPrefs", MODE_PRIVATE)
            val crossfadeEnabled = prefs.getBoolean("crossfade_enabled", true)
            val crossfadeSeconds = prefs.getInt("crossfade_seconds", 1)

            val oldPlayer = mediaPlayer

            // Disarm old player callbacks to prevent duplicate song triggers
            oldPlayer?.setOnCompletionListener(null)
            oldPlayer?.setOnPreparedListener(null)

            mediaPlayer = MediaPlayer().apply {
                setDataSource(path)
                if (crossfadeEnabled && crossfadeSeconds > 0 && oldPlayer != null && oldPlayer.isPlaying) {
                    setVolume(0f, 0f)
                } else {
                    setVolume(1f, 1f)
                }

                setOnPreparedListener { newMp ->
                    newMp.start()
                    MusicPlayer.isPlaying = true
                    updateNotification()

                    // Schedule pre-emptive crossfade before song ends
                    if (crossfadeEnabled && crossfadeSeconds > 0 && MusicPlayer.repeatMode != MusicPlayer.RepeatMode.ONE) {
                        val duration = newMp.duration
                        val triggerDelay = duration - (crossfadeSeconds * 1000L)
                        if (triggerDelay > 0) {
                            pendingCrossfade = Runnable {
                                if (!isCrossfadingTriggered && isPlaying()) {
                                    isCrossfadingTriggered = true
                                    MusicPlayer.playNext()
                                }
                            }
                            crossfadeHandler.postDelayed(pendingCrossfade!!, triggerDelay)
                        }
                    }

                    if (crossfadeEnabled && crossfadeSeconds > 0 && oldPlayer != null && oldPlayer.isPlaying) {
                        // Perform crossfade: fade in new player while fading out old player together
                        val durationMs = crossfadeSeconds * 1000L
                        val steps = 20
                        val interval = durationMs / steps
                        var currentStep = 0

                        val handler = Handler(Looper.getMainLooper())
                        val runnable = object : Runnable {
                            override fun run() {
                                currentStep++
                                val fraction = currentStep.toFloat() / steps
                                try {
                                    newMp.setVolume(fraction, fraction)
                                    oldPlayer.setVolume(1f - fraction, 1f - fraction)
                                } catch (e: Exception) {
                                    e.printStackTrace()
                                }

                                if (currentStep < steps) {
                                    handler.postDelayed(this, interval)
                                } else {
                                    try {
                                        oldPlayer.stop()
                                        oldPlayer.release()
                                    } catch (e: Exception) {
                                        e.printStackTrace()
                                    }
                                }
                            }
                        }
                        handler.post(runnable)
                    } else {
                        try {
                            oldPlayer?.stop()
                            oldPlayer?.release()
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                }

                setOnCompletionListener { activeMp ->
                    if (activeMp == mediaPlayer) {
                        if (MusicPlayer.repeatMode == MusicPlayer.RepeatMode.ONE) {
                            activeMp.start()
                        } else {
                            if (!isCrossfadingTriggered) {
                                isCrossfadingTriggered = true
                                MusicPlayer.playNext()
                            }
                        }
                    }
                }
                prepareAsync()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun pause() {
        mediaPlayer?.pause()
        MusicPlayer.isPlaying = false
        updateNotification()
    }

    fun resume() {
        mediaPlayer?.start()
        MusicPlayer.isPlaying = true
        updateNotification()
    }

    fun updateNotification() {
        val song = MusicPlayer.currentSong ?: return
        
        // Update MediaSession Metadata for Lock Screen
        val metadataBuilder = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, song.title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, song.artist)
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, getDuration().toLong())
        
        val albumArt = MusicPlayer.getAlbumArtBitmap(this, song)
        if (albumArt != null) {
            metadataBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, albumArt)
        }
        mediaSession?.setMetadata(metadataBuilder.build())

        // Update MediaSession Playback State
        val state = if (isPlaying()) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED
        val stateBuilder = PlaybackStateCompat.Builder()
            .setActions(
                PlaybackStateCompat.ACTION_PLAY or
                PlaybackStateCompat.ACTION_PAUSE or
                PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                PlaybackStateCompat.ACTION_PLAY_PAUSE
            )
            .setState(state, getCurrentPosition().toLong(), 1.0f)
        mediaSession?.setPlaybackState(stateBuilder.build())
        mediaSession?.isActive = true

        val notification = createNotification(song)
        startForeground(1, notification)
    }

    fun isPlaying(): Boolean = mediaPlayer?.isPlaying ?: false
    fun getDuration(): Int = mediaPlayer?.duration ?: 0
    fun getCurrentPosition(): Int = mediaPlayer?.currentPosition ?: 0
    fun getAudioSessionId(): Int = mediaPlayer?.audioSessionId ?: 0
    fun seekTo(pos: Int) { mediaPlayer?.seekTo(pos) }

    private fun createNotification(song: Song): Notification {
        val intent = Intent(this, SongPlaying::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        }
        val pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)

        val playPauseAction = if (isPlaying()) {
            val pauseIntent = Intent(this, MusicService::class.java).setAction(ACTION_PAUSE)
            val pausePendingIntent = PendingIntent.getService(this, 1, pauseIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            NotificationCompat.Action(android.R.drawable.ic_media_pause, "Pause", pausePendingIntent)
        } else {
            val playIntent = Intent(this, MusicService::class.java).setAction(ACTION_PLAY)
            val playPendingIntent = PendingIntent.getService(this, 2, playIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            NotificationCompat.Action(android.R.drawable.ic_media_play, "Play", playPendingIntent)
        }

        val nextIntent = Intent(this, MusicService::class.java).setAction(ACTION_NEXT)
        val nextPendingIntent = PendingIntent.getService(this, 3, nextIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val prevIntent = Intent(this, MusicService::class.java).setAction(ACTION_PREVIOUS)
        val prevPendingIntent = PendingIntent.getService(this, 4, prevIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val albumArt = MusicPlayer.getAlbumArtBitmap(this, song)

        return NotificationCompat.Builder(this, "music_channel")
            .setContentTitle(song.title)
            .setContentText(song.artist)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setLargeIcon(albumArt)
            .setContentIntent(pendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(android.R.drawable.ic_media_previous, "Previous", prevPendingIntent)
            .addAction(playPauseAction)
            .addAction(android.R.drawable.ic_media_next, "Next", nextPendingIntent)
            .setStyle(MediaNotificationCompat.MediaStyle()
                .setMediaSession(mediaSession?.sessionToken)
                .setShowActionsInCompactView(0, 1, 2))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "music_channel",
                "Music Playback",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        pendingCrossfade?.let { crossfadeHandler.removeCallbacks(it) }
        mediaPlayer?.release()
        mediaSession?.release()
        super.onDestroy()
    }
}
