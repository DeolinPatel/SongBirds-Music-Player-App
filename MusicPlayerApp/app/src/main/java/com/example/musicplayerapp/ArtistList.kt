package com.example.musicplayerapp

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ImageView
import android.widget.LinearLayout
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

class ArtistList : AppCompatActivity() {

    private lateinit var ivArtistImage: ImageView
    private lateinit var ivBlurredBg: ImageView
    private lateinit var tvArtistName: TextView
    private lateinit var rvSongs: RecyclerView
    private lateinit var adapter: SongAdapter
    private lateinit var btnPlayAll: View
    
    private var artistName: String = ""
    private var artistImageUri: Uri? = null
    private var combinedList = listOf<Song>()

    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            val imageUri = result.data?.data
            if (imageUri != null) {
                savePickedArtistImage(imageUri)
            }
        }
    }

    private fun savePickedArtistImage(uri: Uri) {
        try {
            val inputStream = contentResolver.openInputStream(uri)
            val fileName = "artist_picked_${System.currentTimeMillis()}.jpg"
            val file = File(filesDir, fileName)
            val outputStream = FileOutputStream(file)
            
            inputStream?.use { input ->
                outputStream.use { output ->
                    input.copyTo(output)
                }
            }
            
            val internalUri = FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                file
            )
            saveArtistImage(internalUri.toString())
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Failed to save image", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_artist_list)
        
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        artistName = intent.getStringExtra("ARTIST_NAME") ?: ""
        if (artistName.isEmpty()) {
            finish()
            return
        }

        ivArtistImage = findViewById(R.id.ivArtistImage)
        ivBlurredBg = findViewById(R.id.ivArtistBlurredBg)
        tvArtistName = findViewById(R.id.tvArtistName)
        rvSongs = findViewById(R.id.rvArtistSongs)
        btnPlayAll = findViewById(R.id.btnPlayAll)

        tvArtistName.text = artistName
        ThemeManager.applyTheme(this)

        // Load Artist Image
        val savedUri = ArtistManager.getArtistImage(this, artistName)
        if (savedUri != null) {
            artistImageUri = Uri.parse(savedUri)
            loadImages(artistImageUri!!)
        }

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }

        findViewById<View>(R.id.cvArtistImage).setOnClickListener {
            showImageSourceDialog()
        }

        btnPlayAll.setOnClickListener {
            if (combinedList.isNotEmpty()) {
                MusicPlayer.currentQueue = combinedList.toMutableList()
                MusicPlayer.playSong(combinedList[0], this)
                val intent = Intent(this, SongPlaying::class.java)
                intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                startActivity(intent)
            } else {
                Toast.makeText(this, "No songs found for this artist", Toast.LENGTH_SHORT).show()
            }
        }

        setupSongList()

        // Bottom Nav Logic
        findViewById<LinearLayout>(R.id.navHome).setOnClickListener {
            val intent = Intent(this, HomeActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            startActivity(intent)
        }

        findViewById<LinearLayout>(R.id.navSongPlaying).setOnClickListener {
            if (MusicPlayer.currentSong != null) {
                val intent = Intent(this, SongPlaying::class.java)
                intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                startActivity(intent)
            } else {
                Toast.makeText(this, "Please select a song first", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<LinearLayout>(R.id.navSongList).setOnClickListener {
            val intent = Intent(this, SongListActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            startActivity(intent)
        }
    }

    private fun loadImages(uri: Uri) {
        Glide.with(this).load(uri).into(ivArtistImage)
        Glide.with(this).load(uri).into(ivBlurredBg)
        
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            ivBlurredBg.setRenderEffect(
                android.graphics.RenderEffect.createBlurEffect(50f, 50f, android.graphics.Shader.TileMode.CLAMP)
            )
        }
    }

    private fun setupSongList() {
        val allSongs = MusicPlayer.songList
        
        // Own songs: Artist name is the only artist or the primary one
        val ownSongs = allSongs.filter { song ->
            val artists = splitArtists(song.artist)
            artists.isNotEmpty() && artists[0].equals(artistName, ignoreCase = true)
        }
        
        // Featured songs: Artist name appears in the list but NOT at the first position
        val featSongs = allSongs.filter { song ->
            val artists = splitArtists(song.artist)
            val index = artists.indexOfFirst { it.equals(artistName, ignoreCase = true) }
            index > 0 // Found, but not as the first one
        }

        combinedList = ownSongs + featSongs
        
        findViewById<TextView>(R.id.tvArtistSongCount).text = "${combinedList.size} Songs"
        
        adapter = SongAdapter(
            combinedList,
            onItemClick = { song ->
                MusicPlayer.currentQueue = combinedList.toMutableList()
                MusicPlayer.playSong(song, this)
                val intent = Intent(this, SongPlaying::class.java)
                intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                startActivity(intent)
            },
            onIconClick = { song ->
                val intent = Intent(this, SongDetails::class.java)
                intent.putExtra("SONG_PATH", song.path)
                startActivity(intent)
            },
            onMenuClick = { song ->
                val intent = Intent(this, SongDetails::class.java)
                intent.putExtra("SONG_PATH", song.path)
                startActivity(intent)
            }
        )
        rvSongs.layoutManager = LinearLayoutManager(this)
        rvSongs.adapter = adapter
        
        btnPlayAll.visibility = if (combinedList.isNotEmpty()) View.VISIBLE else View.GONE
    }

    private fun splitArtists(artistString: String): List<String> {
        // Splitting by various separators, handling optional whitespace and dots robustly
        // Removed "and" from separators as requested
        val regex = Regex("(?i)\\s*(?:feat\\.?|ft\\.|&|,)\\s*")
        return artistString.split(regex).map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun showImageSourceDialog() {
        val options = arrayOf("Phone Media", "Google Images")
        AlertDialog.Builder(this)
            .setTitle("Select Artist Image Source")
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
        val query = Uri.encode("$artistName artist")
        val url = "https://www.google.com/search?q=$query&tbm=isch"

        val webView = WebView(this)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
        }
        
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
            .setMessage("Do you want to use this image as artist picture?")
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
                
                val fileName = "artist_${System.currentTimeMillis()}.jpg"
                val file = File(filesDir, fileName)
                val outputStream = FileOutputStream(file)
                inputStream.use { input ->
                    outputStream.use { output ->
                        input.copyTo(output)
                    }
                }
                
                runOnUiThread {
                    progressDialog.dismiss()
                    val uri = FileProvider.getUriForFile(
                        this@ArtistList,
                        "${packageName}.fileprovider",
                        file
                    )
                    saveArtistImage(uri.toString())
                }
            } catch (e: Exception) {
                runOnUiThread {
                    progressDialog.dismiss()
                    AlertDialog.Builder(this@ArtistList)
                        .setTitle("Download Failed")
                        .setMessage("There was an error downloading the image. Please try again.")
                        .setPositiveButton("Try Again") { _, _ ->
                            downloadImage(imageUrl)
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
            }
        }.start()
    }

    private fun saveArtistImage(uriString: String) {
        ArtistManager.setArtistImage(this, artistName, uriString)
        artistImageUri = Uri.parse(uriString)
        loadImages(artistImageUri!!)
    }

    override fun onResume() {
        super.onResume()
        ThemeManager.applyTheme(this)
        if (::adapter.isInitialized) {
            setupSongList() // Re-filter songs in case of deletion
        }
    }
}