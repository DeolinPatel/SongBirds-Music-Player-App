package com.example.musicplayerapp

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.view.LayoutInflater
import android.view.ViewGroup
import android.text.Editable
import android.text.TextWatcher
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import java.io.File
import java.io.FileOutputStream
import android.util.Base64
import org.json.JSONObject
import kotlin.concurrent.thread

class SongDetails : AppCompatActivity() {

    private lateinit var ivAlbumArt: ImageView
    private lateinit var etTitle: EditText
    private lateinit var etArtist: EditText
    private lateinit var etYoutubeUrl: EditText
    private lateinit var spinnerGenre: Spinner
    private lateinit var spinnerMood: Spinner
    private lateinit var tvSelectedMainArtist: TextView
    private lateinit var llFeaturedArtistsContainer: LinearLayout
    private var currentSong: Song? = null
    private var tempImageUri: Uri? = null
    private var selectedSongColor: Int = Color.parseColor("#0F172A")
    private var selectedSongCenterColor: Int = Color.parseColor("#6A11CB")

    private val genreList = listOf(
        "Select Genre...", "Hip-Pop", "Pop", "Indie rock", "Rock",
        "Jazz", "Classical", "R&B", "Country", "Trap", "Ambient"
    )

    private val moodList = listOf(
        "Select Mood...", "Happy", "Sad", "Hopeful", "Worship",
        "Lonely", "Dark", "Energetic", "Calm"
    )

    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            val imageUri = result.data?.data
            if (imageUri != null) {
                // Grant persistable permission for the picked URI
                try {
                    val takeFlags: Int = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    contentResolver.takePersistableUriPermission(imageUri, takeFlags)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
                startCrop(imageUri)
            }
        }
    }

    private val cropImageLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            val croppedUri = result.data?.data
            if (croppedUri != null) {
                tempImageUri = croppedUri
                Glide.with(this).load(tempImageUri).into(ivAlbumArt)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_song_details)
        
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, maxOf(systemBars.bottom, ime.bottom))
            insets
        }

        val songPath = intent.getStringExtra("SONG_PATH")
        currentSong = if (songPath != null) {
            MusicPlayer.songList.find { it.path == songPath }
        } else {
            MusicPlayer.currentSong
        }

        if (currentSong == null) {
            finish()
            return
        }

        ivAlbumArt = findViewById(R.id.ivEditAlbumArt)
        etTitle = findViewById(R.id.etEditTitle)
        etArtist = findViewById(R.id.etEditArtist)
        etYoutubeUrl = findViewById<EditText>(R.id.etYoutubeUrl)
        spinnerGenre = findViewById(R.id.spinnerGenre)
        spinnerMood = findViewById(R.id.spinnerMood)
        tvSelectedMainArtist = findViewById(R.id.tvSelectedMainArtist)
        llFeaturedArtistsContainer = findViewById(R.id.llFeaturedArtistsContainer)

        ThemeManager.applyTheme(this)

        // Setup Genre & Mood spinners
        val genreAdapter = ArrayAdapter(this, R.layout.item_spinner_selected, genreList)
        genreAdapter.setDropDownViewResource(R.layout.item_spinner)
        spinnerGenre.adapter = genreAdapter

        val moodAdapter = ArrayAdapter(this, R.layout.item_spinner_selected, moodList)
        moodAdapter.setDropDownViewResource(R.layout.item_spinner)
        spinnerMood.adapter = moodAdapter

        val currentGenreIdx = genreList.indexOf(currentSong?.genre).let { if (it >= 0) it else 0 }
        spinnerGenre.setSelection(currentGenreIdx)

        val currentMoodIdx = moodList.indexOf(currentSong?.mood).let { if (it >= 0) it else 0 }
        spinnerMood.setSelection(currentMoodIdx)

        val viewSongColorPreview = findViewById<View>(R.id.viewSongColorPreview)
        val tvSongColorText = findViewById<TextView>(R.id.tvSongColorText)
        val viewSongCenterColorPreview = findViewById<View>(R.id.viewSongCenterColorPreview)
        val tvSongCenterColorText = findViewById<TextView>(R.id.tvSongCenterColorText)
        
        if (currentSong?.songColor != null) {
            selectedSongColor = currentSong!!.songColor!!
            viewSongColorPreview.backgroundTintList = android.content.res.ColorStateList.valueOf(selectedSongColor)
            tvSongColorText.text = String.format("#%06X", (0xFFFFFF and selectedSongColor))
        }

        if (currentSong?.songCenterColor != null) {
            selectedSongCenterColor = currentSong!!.songCenterColor!!
            viewSongCenterColorPreview.backgroundTintList = android.content.res.ColorStateList.valueOf(selectedSongCenterColor)
            tvSongCenterColorText.text = String.format("#%06X", (0xFFFFFF and selectedSongCenterColor))
        }

        findViewById<View>(R.id.layoutSelectSongColor).setOnClickListener {
            showSwatchesColorPicker(selectedSongColor) { color ->
                selectedSongColor = color
                viewSongColorPreview.backgroundTintList = android.content.res.ColorStateList.valueOf(color)
                tvSongColorText.text = String.format("#%06X", (0xFFFFFF and color))
            }
        }

        findViewById<View>(R.id.layoutSelectSongCenterColor).setOnClickListener {
            showSwatchesColorPicker(selectedSongCenterColor) { color ->
                selectedSongCenterColor = color
                viewSongCenterColorPreview.backgroundTintList = android.content.res.ColorStateList.valueOf(color)
                tvSongCenterColorText.text = String.format("#%06X", (0xFFFFFF and color))
            }
        }

        // Populate UI
        etTitle.setText(currentSong?.title)
        
        // Check for pending shared video URL from share intent
        val prefs = getSharedPreferences("MusicPlayerPrefs", MODE_PRIVATE)
        val pendingSharedUrl = prefs.getString("pending_shared_video_url", null)

        if (!pendingSharedUrl.isNullOrBlank()) {
            etYoutubeUrl.setText(pendingSharedUrl)
            prefs.edit().remove("pending_shared_video_url").apply()

            if (pendingSharedUrl.contains("instagram.com", ignoreCase = true)) {
                Toast.makeText(this, "Instagram Link Pasted! Converting Reel... 🚀", Toast.LENGTH_SHORT).show()
                etYoutubeUrl.postDelayed({
                    showInstagramConverterDialog()
                }, 500)
            } else {
                Toast.makeText(this, "Shared Video Link Auto-Pasted! 🎉", Toast.LENGTH_SHORT).show()
            }
        } else {
            etYoutubeUrl.setText(currentSong?.youtubeVideoUrl ?: "")
        }
        
        findViewById<View>(R.id.btnConvertInstagram)?.setOnClickListener {
            showInstagramConverterDialog()
        }
        
        // Split artist name
        val fullArtist = currentSong?.artist ?: ""
        val separators = arrayOf(" feat. ", " ft. ", " & ", ", ")
        var mainPart = fullArtist
        val featuredParts = mutableListOf<String>()
        
        // Find the first occurrence of a separator to get the main artist
        var firstSepIndex = -1
        var usedSep = ""
        for (sep in separators) {
            val idx = fullArtist.indexOf(sep, ignoreCase = true)
            if (idx != -1 && (firstSepIndex == -1 || idx < firstSepIndex)) {
                firstSepIndex = idx
                usedSep = sep
            }
        }
        
        if (firstSepIndex != -1) {
            mainPart = fullArtist.substring(0, firstSepIndex).trim()
            val remaining = fullArtist.substring(firstSepIndex + usedSep.length)
            // Split the rest by any separator
            var splitRemaining = listOf(remaining)
            for (sep in separators) {
                val newList = mutableListOf<String>()
                splitRemaining.forEach { item ->
                    if (item.contains(sep, ignoreCase = true)) {
                        newList.addAll(item.split(Regex(sep, RegexOption.IGNORE_CASE)))
                    } else {
                        newList.add(item)
                    }
                }
                splitRemaining = newList
            }
            featuredParts.addAll(splitRemaining.map { it.trim() }.filter { it.isNotBlank() })
        }
        
        etArtist.setText(mainPart)
        tvSelectedMainArtist.text = if (mainPart.isNotBlank()) mainPart else "Choose..."
        
        featuredParts.forEach { addFeaturedArtistView(it) }
        
        MusicPlayer.loadAlbumArt(currentSong, ivAlbumArt)

        findViewById<View>(R.id.layoutSelectMainArtist).setOnClickListener {
            showSearchableArtistDialog(null) // null means main artist
        }
        
        findViewById<View>(R.id.btnAddFeaturedArtist).setOnClickListener {
            addFeaturedArtistView("")
        }

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }

        findViewById<View>(R.id.btnDone).setOnClickListener {
            saveDetails()
        }

        findViewById<View>(R.id.btnDeleteSong).setOnClickListener {
            confirmDeletion()
        }

        findViewById<View>(R.id.btnShareSong).setOnClickListener {
            shareSongPackage()
        }

        findViewById<View>(R.id.cvAlbumArt).setOnClickListener {
            showImageSourceDialog()
        }
    }

    private fun addFeaturedArtistView(initialName: String) {
        val view = LayoutInflater.from(this).inflate(R.layout.item_featured_artist_edit, llFeaturedArtistsContainer, false)
        val etFeat = view.findViewById<EditText>(R.id.etFeaturedArtist)
        val tvSelected = view.findViewById<TextView>(R.id.tvSelectedArtist)
        val btnRemove = view.findViewById<ImageView>(R.id.btnRemoveArtist)
        val layoutSelect = view.findViewById<View>(R.id.layoutSelectArtist)
        
        etFeat.setText(initialName)
        tvSelected.text = if (initialName.isNotBlank()) initialName else "Choose..."
        
        btnRemove.setOnClickListener {
            llFeaturedArtistsContainer.removeView(view)
        }
        
        layoutSelect.setOnClickListener {
            showSearchableArtistDialog(view)
        }
        
        llFeaturedArtistsContainer.addView(view)
    }

    private fun showSearchableArtistDialog(featView: View?) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.layout_searchable_artist_dialog, null)
        val etSearch = dialogView.findViewById<EditText>(R.id.etSearchArtist)
        val rvArtists = dialogView.findViewById<RecyclerView>(R.id.rvArtistList)
        
        // Extract all unique artists from the library
        val allLibraryArtists = mutableSetOf<String>()
        MusicPlayer.songList.forEach { song ->
            val separators = arrayOf(" feat. ", " ft. ", " & ", ", ")
            var artistString = song.artist
            
            var found = false
            for (sep in separators) {
                if (artistString.contains(sep, ignoreCase = true)) {
                    artistString.split(Regex(sep, RegexOption.IGNORE_CASE)).forEach {
                        if (it.trim().isNotBlank()) allLibraryArtists.add(it.trim())
                    }
                    found = true
                }
            }
            if (!found && artistString.trim().isNotBlank()) {
                allLibraryArtists.add(artistString.trim())
            }
        }
        
        val sortedArtists = allLibraryArtists.toList().sortedBy { it.uppercase() }
        val adapter = ArtistSelectAdapter(sortedArtists)
        
        rvArtists.layoutManager = LinearLayoutManager(this)
        rvArtists.adapter = adapter
        
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (featView != null) "Select Featured Artist" else "Select Main Artist")
            .setView(dialogView)
            .setNegativeButton("Cancel", null)
            .create()
            
        adapter.onArtistClicked = { artist ->
            if (featView != null) {
                featView.findViewById<EditText>(R.id.etFeaturedArtist).setText(artist)
                featView.findViewById<TextView>(R.id.tvSelectedArtist).text = artist
            } else {
                etArtist.setText(artist)
                tvSelectedMainArtist.text = artist
            }
            dialog.dismiss()
        }
        
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                adapter.filter(s.toString())
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        
        dialog.show()
    }

    private class ArtistSelectAdapter(
        private val allArtists: List<String>,
        var onArtistClicked: ((String) -> Unit)? = null
    ) : RecyclerView.Adapter<ArtistSelectAdapter.ViewHolder>() {
        
        private var filteredArtists = allArtists.toList()
        
        class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val tvName: TextView = view.findViewById(R.id.tvArtistName)
        }
        
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_artist_select, parent, false)
            return ViewHolder(view)
        }
        
        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val artist = filteredArtists[position]
            holder.tvName.text = artist
            holder.itemView.setOnClickListener { onArtistClicked?.invoke(artist) }
        }
        
        override fun getItemCount() = filteredArtists.size
        
        fun filter(query: String) {
            filteredArtists = if (query.isEmpty()) {
                allArtists
            } else {
                allArtists.filter { it.contains(query, ignoreCase = true) }
            }
            notifyDataSetChanged()
        }
    }

    private fun showImageSourceDialog() {
        val options = arrayOf("Phone Media", "Google Images")
        AlertDialog.Builder(this)
            .setTitle("Select Album Art Source")
            .setItems(options) { _, which ->
                if (which == 0) {
                    val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
                    pickImageLauncher.launch(intent)
                } else {
                    openGoogleImagesSearch()
                }
            }
            .show()
    }

    private fun openGoogleImagesSearch() {
        val songName = etTitle.text.toString()
        val artistName = etArtist.text.toString()
        val query = Uri.encode("$songName $artistName album cover")
        val url = "https://www.google.com/search?q=$query&tbm=isch"

        val webView = WebView(this)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
        }
        
        // Custom interface to catch image clicks
        webView.addJavascriptInterface(object {
            @android.webkit.JavascriptInterface
            fun onImageClick(src: String) {
                runOnUiThread {
                    confirmImageSelection(src)
                }
            }
        }, "AndroidInterface")

        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                // Inject script to handle image clicks
                view?.loadUrl("javascript:(function() { " +
                        "var imgs = document.getElementsByTagName('img');" +
                        "for (var i = 0; i < imgs.length; i++) {" +
                        "  imgs[i].onclick = function() {" +
                        "    AndroidInterface.onImageClick(this.src);" +
                        "    return false;" +
                        "  };" +
                        "}" +
                        "})()")
            }
        }
        
        webView.loadUrl(url)

        AlertDialog.Builder(this)
            .setTitle("Tap an image to select it")
            .setView(webView)
            .setNegativeButton("Close", null)
            .show()
    }

    private fun confirmImageSelection(imageUrl: String) {
        AlertDialog.Builder(this)
            .setTitle("Use this image?")
            .setMessage("Do you want to use this image as album art?")
            .setPositiveButton("Yes") { _, _ ->
                downloadImage(imageUrl)
            }
            .setNegativeButton("No", null)
            .show()
    }

    private fun downloadImage(imageUrl: String) {
        val progressDialog = AlertDialog.Builder(this)
            .setMessage("Downloading image...")
            .setCancelable(false)
            .create()
        progressDialog.show()
        
        Thread {
            try {
                val url = java.net.URL(imageUrl)
                val connection = url.openConnection()
                connection.connect()
                val inputStream = connection.getInputStream()
                
                // Use internal files directory for permanent storage
                val fileName = "art_${System.currentTimeMillis()}.jpg"
                val file = File(filesDir, fileName)
                val outputStream = FileOutputStream(file)
                inputStream.use { input ->
                    outputStream.use { output ->
                        input.copyTo(output)
                    }
                }
                
                runOnUiThread {
                    progressDialog.dismiss()
                    tempImageUri = FileProvider.getUriForFile(
                        this@SongDetails,
                        "${packageName}.fileprovider",
                        file
                    )
                    Glide.with(this@SongDetails).load(tempImageUri).into(ivAlbumArt)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    progressDialog.dismiss()
                    AlertDialog.Builder(this@SongDetails)
                        .setTitle("Download Failed")
                        .setMessage("There was an error downloading the image. Please try again or choose another one.")
                        .setPositiveButton("Try Again") { _, _ ->
                            downloadImage(imageUrl)
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
            }
        }.start()
    }

    private fun startCrop(uri: Uri) {
        val intent = Intent("com.android.camera.action.CROP")
        intent.setDataAndType(uri, "image/*")
        intent.putExtra("crop", "true")
        intent.putExtra("aspectX", 1)
        intent.putExtra("aspectY", 1)
        intent.putExtra("outputX", 512)
        intent.putExtra("outputY", 512)
        intent.putExtra("return-data", false)
        
        // Grant permissions to the crop activity
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        
        // Use a unique filename for each song's custom art to prevent overwriting others
        val fileName = "art_${System.currentTimeMillis()}.jpg"
        val tempFile = File(filesDir, fileName)
        // For output URI, some crop apps still prefer file:// or a Uri from FileProvider
        tempImageUri = FileProvider.getUriForFile(
            this,
            "${packageName}.fileprovider",
            tempFile
        )
        intent.putExtra(MediaStore.EXTRA_OUTPUT, tempImageUri)
        
        try {
            cropImageLauncher.launch(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Crop not supported on this device.", Toast.LENGTH_SHORT).show()
            tempImageUri = uri
            Glide.with(this).load(tempImageUri).into(ivAlbumArt)
        }
    }

    private val deleteLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            onSongDeleted()
        }
    }

    private fun confirmDeletion() {
        val song = currentSong ?: return
        AlertDialog.Builder(this)
            .setTitle("Delete Song")
            .setMessage("Are you sure you want to delete '${song.title}' from your device? This action cannot be undone.")
            .setPositiveButton("Delete") { _, _ ->
                performDeletion(song)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun performDeletion(song: Song) {
        val uri = getSongUri(song.path)
        if (uri == null) {
            Toast.makeText(this, "Could not find song file", Toast.LENGTH_SHORT).show()
            return
        }

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            val pendingIntent = MediaStore.createDeleteRequest(contentResolver, listOf(uri))
            val request = androidx.activity.result.IntentSenderRequest.Builder(pendingIntent.intentSender).build()
            deleteLauncher.launch(request)
        } else {
            // Older versions or manual deletion
            try {
                val deleted = contentResolver.delete(uri, null, null)
                if (deleted > 0) {
                    onSongDeleted()
                } else {
                    Toast.makeText(this, "Failed to delete file", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun getSongUri(path: String): Uri? {
        val projection = arrayOf(MediaStore.Audio.Media._ID)
        val selection = MediaStore.Audio.Media.DATA + " = ?"
        val selectionArgs = arrayOf(path)
        val queryUri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        contentResolver.query(queryUri, projection, selection, selectionArgs, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID))
                return Uri.withAppendedPath(queryUri, id.toString())
            }
        }
        return null
    }

    private fun onSongDeleted() {
        val song = currentSong ?: return
        
        // 1. Handle playback: if it's the playing song, skip to next
        if (MusicPlayer.currentSong?.path == song.path) {
            if (MusicPlayer.currentQueue.size > 1) {
                MusicPlayer.playNext()
            } else {
                MusicPlayer.togglePlayPause() // Stop if it was the last song
                MusicPlayer.currentSong = null
            }
        }
        
        // 2. Remove from global song list
        val updatedList = MusicPlayer.songList.toMutableList()
        updatedList.removeAll { it.path == song.path }
        MusicPlayer.songList = updatedList
        
        // 3. Remove from recently played (Recycle Bin)
        MusicPlayer.recentlyPlayed.removeAll { it.path == song.path }
        
        // 4. Remove from current queue
        MusicPlayer.currentQueue.removeAll { it.path == song.path }

        // 5. Remove from all playlists
        PlaylistManager.playlists.forEach { playlist ->
            playlist.songs.removeAll { it.path == song.path }
        }
        
        // 6. Persist all changes
        MusicPlayer.saveOverrides(this)
        MusicPlayer.saveRecentlyPlayed(this)
        PlaylistManager.savePlaylists(this)
        
        Toast.makeText(this, "Song deleted and library updated", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun showSwatchesColorPicker(initialColor: Int = selectedSongColor, onColorPicked: (Int) -> Unit) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_song_color_picker, null)
        val tabSwatches = dialogView.findViewById<TextView>(R.id.tabSwatches)
        val tabAlbumArtPalette = dialogView.findViewById<TextView>(R.id.tabAlbumArtPalette)
        val svSwatches = dialogView.findViewById<View>(R.id.svSwatches)
        val svAlbumArtPalette = dialogView.findViewById<View>(R.id.svAlbumArtPalette)
        val gridSwatches = dialogView.findViewById<android.widget.GridLayout>(R.id.gridSwatches)
        val gridAlbumArt = dialogView.findViewById<android.widget.GridLayout>(R.id.gridAlbumArt)
        
        val viewColorPreview = dialogView.findViewById<View>(R.id.viewColorPreview)
        val tvHexValue = dialogView.findViewById<TextView>(R.id.tvHexValue)
        val tvRedValue = dialogView.findViewById<TextView>(R.id.tvRedValue)
        val tvGreenValue = dialogView.findViewById<TextView>(R.id.tvGreenValue)
        val tvBlueValue = dialogView.findViewById<TextView>(R.id.tvBlueValue)
        val layoutRecentColors = dialogView.findViewById<LinearLayout>(R.id.layoutRecentColors)
        val btnCancel = dialogView.findViewById<TextView>(R.id.btnCancelColor)
        val btnDone = dialogView.findViewById<TextView>(R.id.btnDoneColor)

        var currentColor = initialColor

        fun updateUI(color: Int) {
            currentColor = color
            viewColorPreview.backgroundTintList = android.content.res.ColorStateList.valueOf(color)
            tvHexValue.text = String.format("#%06X", (0xFFFFFF and color))
            tvRedValue.text = Color.red(color).toString()
            tvGreenValue.text = Color.green(color).toString()
            tvBlueValue.text = Color.blue(color).toString()
        }

        updateUI(currentColor)

        // Tab Switching
        tabSwatches.setOnClickListener {
            tabSwatches.setBackgroundColor(Color.parseColor("#3A3A3C"))
            tabSwatches.setTextColor(Color.WHITE)
            tabAlbumArtPalette.background = null
            tabAlbumArtPalette.setTextColor(Color.parseColor("#8E8E93"))
            svSwatches.visibility = View.VISIBLE
            svAlbumArtPalette.visibility = View.GONE
        }

        tabAlbumArtPalette.setOnClickListener {
            tabAlbumArtPalette.setBackgroundColor(Color.parseColor("#3A3A3C"))
            tabAlbumArtPalette.setTextColor(Color.WHITE)
            tabSwatches.background = null
            tabSwatches.setTextColor(Color.parseColor("#8E8E93"))
            svSwatches.visibility = View.GONE
            svAlbumArtPalette.visibility = View.VISIBLE
        }

        // Swatches palette colors matching screenshot grid
        val swatchColors = intArrayOf(
            Color.WHITE, Color.parseColor("#E0E0E0"), Color.parseColor("#9E9E9E"), Color.parseColor("#616161"), Color.parseColor("#424242"), Color.parseColor("#212121"), Color.BLACK,
            Color.parseColor("#FFEBEE"), Color.parseColor("#FF8A80"), Color.parseColor("#FF5252"), Color.parseColor("#F44336"), Color.parseColor("#E53935"), Color.parseColor("#D32F2F"), Color.parseColor("#B71C1C"),
            Color.parseColor("#FFF3E0"), Color.parseColor("#FFD180"), Color.parseColor("#FF9100"), Color.parseColor("#FF9800"), Color.parseColor("#FB8C00"), Color.parseColor("#E65100"), Color.parseColor("#BF360C"),
            Color.parseColor("#FFFDE7"), Color.parseColor("#FFFF8D"), Color.parseColor("#FFEA00"), Color.parseColor("#FBC02D"), Color.parseColor("#F57F17"), Color.parseColor("#E65100"), Color.parseColor("#AFB42B"),
            Color.parseColor("#E8F5E9"), Color.parseColor("#B9F6CA"), Color.parseColor("#69F0AE"), Color.parseColor("#55C772"), Color.parseColor("#4CAF50"), Color.parseColor("#2E7D32"), Color.parseColor("#1B5E20"),
            Color.parseColor("#E0F7FA"), Color.parseColor("#84FFFF"), Color.parseColor("#18FFFF"), Color.parseColor("#00E5FF"), Color.parseColor("#00ACC1"), Color.parseColor("#00838F"), Color.parseColor("#004D40"),
            Color.parseColor("#E8EAF6"), Color.parseColor("#8C9EFF"), Color.parseColor("#536DFE"), Color.parseColor("#3D51B5"), Color.parseColor("#303F9F"), Color.parseColor("#1A237E"), Color.parseColor("#0D47A1"),
            Color.parseColor("#F3E5F5"), Color.parseColor("#EA80FC"), Color.parseColor("#E040FB"), Color.parseColor("#AB47BC"), Color.parseColor("#8E24AA"), Color.parseColor("#6A1B9A"), Color.parseColor("#4A148C")
        )

        gridSwatches.removeAllViews()
        swatchColors.forEach { color ->
            val swatch = View(this).apply {
                val params = android.widget.GridLayout.LayoutParams().apply {
                    width = (38 * resources.displayMetrics.density).toInt()
                    height = (38 * resources.displayMetrics.density).toInt()
                    setMargins(4, 4, 4, 4)
                }
                layoutParams = params
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(color)
                    cornerRadius = 8f * resources.displayMetrics.density
                }
                setOnClickListener { updateUI(color) }
            }
            gridSwatches.addView(swatch)
        }

        // Album Art Palette Extraction
        val albumArtBitmap = MusicPlayer.getAlbumArtBitmap(this, currentSong)
        val albumColors = extractAlbumArtColors(albumArtBitmap)
        gridAlbumArt.removeAllViews()
        albumColors.forEach { color ->
            val chip = View(this).apply {
                val params = android.widget.GridLayout.LayoutParams().apply {
                    width = (52 * resources.displayMetrics.density).toInt()
                    height = (52 * resources.displayMetrics.density).toInt()
                    setMargins(6, 6, 6, 6)
                }
                layoutParams = params
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(color)
                    cornerRadius = 12f * resources.displayMetrics.density
                }
                setOnClickListener { updateUI(color) }
            }
            gridAlbumArt.addView(chip)
        }

        // Recently Used Colors
        val prefs = getSharedPreferences("MusicPlayerPrefs", MODE_PRIVATE)
        val recentString = prefs.getString("recently_used_colors", "") ?: ""
        val recentList = recentString.split(",").mapNotNull { it.toIntOrNull() }.toMutableList()

        fun refreshRecentUI() {
            layoutRecentColors.removeAllViews()
            recentList.take(6).forEach { color ->
                val circle = View(this).apply {
                    val params = LinearLayout.LayoutParams(
                        (36 * resources.displayMetrics.density).toInt(),
                        (36 * resources.displayMetrics.density).toInt()
                    ).apply {
                        setMargins(0, 0, 16, 0)
                    }
                    layoutParams = params
                    background = android.graphics.drawable.GradientDrawable().apply {
                        setColor(color)
                        shape = android.graphics.drawable.GradientDrawable.OVAL
                    }
                    setOnClickListener { updateUI(color) }
                }
                layoutRecentColors.addView(circle)
            }
        }
        refreshRecentUI()

        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .create()

        btnCancel.setOnClickListener { dialog.dismiss() }

        btnDone.setOnClickListener {
            recentList.remove(currentColor)
            recentList.add(0, currentColor)
            prefs.edit().putString("recently_used_colors", recentList.take(10).joinToString(",")).apply()
            
            onColorPicked(currentColor)
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun extractAlbumArtColors(bitmap: Bitmap?): List<Int> {
        if (bitmap == null) return listOf(
            Color.parseColor("#6A11CB"), Color.parseColor("#2575FC"),
            Color.parseColor("#FF5722"), Color.parseColor("#E91E63")
        )
        val colors = mutableSetOf<Int>()
        val width = bitmap.width
        val height = bitmap.height
        val stepX = (width / 6).coerceAtLeast(1)
        val stepY = (height / 6).coerceAtLeast(1)
        for (x in 0 until width step stepX) {
            for (y in 0 until height step stepY) {
                val pixel = bitmap.getPixel(x, y)
                if (Color.alpha(pixel) > 128) {
                    colors.add(pixel)
                }
            }
        }
        return colors.toList().take(15)
    }

    private fun saveDetails() {
        val newTitle = etTitle.text.toString()
        val mainArtist = etArtist.text.toString().trim()
        
        val featuredArtists = mutableListOf<String>()
        for (i in 0 until llFeaturedArtistsContainer.childCount) {
            val child = llFeaturedArtistsContainer.getChildAt(i)
            val name = child.findViewById<EditText>(R.id.etFeaturedArtist).text.toString().trim()
            if (name.isNotBlank()) {
                featuredArtists.add(name)
            }
        }

        if (newTitle.isBlank() || mainArtist.isBlank()) {
            Toast.makeText(this, "Title and Main Artist cannot be empty", Toast.LENGTH_SHORT).show()
            return
        }

        // Combine artist and featured artists
        var finalArtist = mainArtist
        if (featuredArtists.isNotEmpty()) {
            finalArtist += " ft. " + featuredArtists.joinToString(" & ")
        }

        val selectedGenre = spinnerGenre.selectedItem?.toString()?.takeIf { it != "Select Genre..." }
        val selectedMood = spinnerMood.selectedItem?.toString()?.takeIf { it != "Select Mood..." }

        currentSong?.let { song ->
            song.title = newTitle
            song.artist = finalArtist
            song.youtubeVideoUrl = etYoutubeUrl.text.toString().trim().takeIf { it.isNotEmpty() }
            song.genre = selectedGenre
            song.mood = selectedMood
            song.songColor = selectedSongColor
            song.songCenterColor = selectedSongCenterColor
            if (tempImageUri != null) {
                song.customAlbumArtUri = tempImageUri.toString()
            }
            
            // Update in global list
            val index = MusicPlayer.songList.indexOfFirst { it.path == song.path }
            if (index != -1) {
                // The reference is already updated because it's a data class and we are using var
            }
            
            // Persist the changes
            MusicPlayer.saveOverrides(this@SongDetails)
            
            // If this is the playing song, refresh the notification
            if (MusicPlayer.currentSong?.path == song.path) {
                MusicPlayer.refreshNotification()
            }
            
            Toast.makeText(this, "Details Saved Successfully!", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun shareSongPackage() {
        val song = currentSong ?: return
        val progressDialog = AlertDialog.Builder(this)
            .setMessage("Preparing song package for sharing...")
            .setCancelable(false)
            .create()
        progressDialog.show()

        thread {
            try {
                val rootObj = JSONObject()
                
                val audioFile = File(song.path)
                if (audioFile.exists() && audioFile.length() < 40 * 1024 * 1024) {
                    rootObj.put("audio_base64", Base64.encodeToString(audioFile.readBytes(), Base64.DEFAULT))
                    rootObj.put("file_name", audioFile.name)
                } else {
                    runOnUiThread {
                        progressDialog.dismiss()
                        Toast.makeText(this, "Audio file not found or too large to share.", Toast.LENGTH_SHORT).show()
                    }
                    return@thread
                }
                
                rootObj.put("title", song.title)
                rootObj.put("artist", song.artist)
                rootObj.put("lyrics", song.lyrics ?: "")
                rootObj.put("youtube_url", song.youtubeVideoUrl ?: "")
                rootObj.put("genre", song.genre ?: "")
                rootObj.put("mood", song.mood ?: "")
                rootObj.put("song_color", song.songColor ?: -1)
                rootObj.put("song_center_color", song.songCenterColor ?: -1)
                
                if (!song.customAlbumArtUri.isNullOrBlank()) {
                    try {
                        val artUri = Uri.parse(song.customAlbumArtUri)
                        contentResolver.openInputStream(artUri)?.use { input ->
                            val bytes = input.readBytes()
                            rootObj.put("custom_art_base64", Base64.encodeToString(bytes, Base64.DEFAULT))
                            rootObj.put("custom_art_name", "art_${System.currentTimeMillis()}.jpg")
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
                
                val shareFile = File(cacheDir, "${song.title.replace(Regex("[^a-zA-Z0-9]"), "_")}.songbird")
                shareFile.writeText(rootObj.toString())
                
                val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", shareFile)
                
                runOnUiThread {
                    progressDialog.dismiss()
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/octet-stream"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(intent, "Share Song via"))
                }
            } catch (e: Exception) {
                e.printStackTrace()
                runOnUiThread {
                    progressDialog.dismiss()
                    Toast.makeText(this, "Sharing failed: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun showInstagramConverterDialog() {
        val webView = android.webkit.WebView(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.userAgentString = "Mozilla/5.0 (Linux; Android 10; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
        }

        var captured = false
        val converterDomains = listOf("https://fastdl.app/", "https://saveinsta.app/", "https://snapinsta.app/")
        var currentDomainIndex = 0

        val dialog = AlertDialog.Builder(this)
            .setTitle("Convert Instagram Link 🚀")
            .setView(webView)
            .setNegativeButton("Cancel", null)
            .create()

        val checkVideoUrl: (String) -> Unit = { url ->
            if (!captured && (url.contains(".mp4") || url.contains("cdninstagram") || url.contains("fbcdn.net") || url.contains("download"))) {
                captured = true
                etYoutubeUrl.setText(url)
                Toast.makeText(this@SongDetails, "Direct Video Link Captured! 🎉", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
        }

        val currentInput = etYoutubeUrl.text.toString().trim()
        val loadConverterDomain: () -> Unit = {
            if (currentDomainIndex < converterDomains.size) {
                val domain = converterDomains[currentDomainIndex]
                val initialUrl = if (currentInput.contains("instagram.com", ignoreCase = true)) {
                    "$domain?url=${Uri.encode(currentInput)}"
                } else {
                    domain
                }
                webView.loadUrl(initialUrl)
            }
        }

        webView.setDownloadListener { url, _, _, _, _ ->
            checkVideoUrl(url)
        }

        webView.webViewClient = object : android.webkit.WebViewClient() {
            override fun shouldOverrideUrlLoading(view: android.webkit.WebView?, request: android.webkit.WebResourceRequest?): Boolean {
                val reqUrl = request?.url?.toString().orEmpty()
                checkVideoUrl(reqUrl)
                return false
            }

            override fun onReceivedError(view: android.webkit.WebView?, request: android.webkit.WebResourceRequest?, error: android.webkit.WebResourceError?) {
                if (request?.isForMainFrame == true && !captured) {
                    if (currentDomainIndex < converterDomains.size - 1) {
                        currentDomainIndex++
                        loadConverterDomain()
                    }
                }
            }
        }

        dialog.show()
        loadConverterDomain()
    }
}