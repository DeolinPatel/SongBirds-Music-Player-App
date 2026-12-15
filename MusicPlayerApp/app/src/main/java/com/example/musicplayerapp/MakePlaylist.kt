package com.example.musicplayerapp

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import android.graphics.drawable.GradientDrawable
import android.view.View
import androidx.core.content.FileProvider
import com.bumptech.glide.Glide
import java.io.File
import java.io.FileOutputStream

class MakePlaylist : AppCompatActivity() {
    private var selectedUri: Uri? = null
    private var gradientStart: Int? = null
    private var gradientEnd: Int? = null
    private var isEditMode = false
    private var existingPlaylistId: String? = null
    
    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            savePlaylistImage(it)
            gradientStart = null
            gradientEnd = null
            findViewById<View>(R.id.vGradientPreview).visibility = View.GONE
            findViewById<ImageView>(R.id.ivCoverPreview).apply {
                visibility = View.VISIBLE
                Glide.with(this@MakePlaylist).load(selectedUri).into(this)
            }
        }
    }

    private fun savePlaylistImage(uri: Uri) {
        try {
            val inputStream = contentResolver.openInputStream(uri)
            val fileName = "playlist_cover_${System.currentTimeMillis()}.jpg"
            val file = File(filesDir, fileName)
            val outputStream = FileOutputStream(file)
            
            inputStream?.use { input ->
                outputStream.use { output ->
                    input.copyTo(output)
                }
            }
            
            selectedUri = FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                file
            )
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Failed to save image", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_make_playlist)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        ThemeManager.applyTheme(this)

        isEditMode = intent.getBooleanExtra("EDIT_MODE", false)
        existingPlaylistId = intent.getStringExtra("PLAYLIST_ID")

        if (isEditMode && existingPlaylistId != null) {
            val playlist = PlaylistManager.playlists.find { it.id == existingPlaylistId }
            playlist?.let {
                findViewById<EditText>(R.id.etPlaylistTitle).setText(it.title)
                if (it.coverUri != null) {
                    try {
                        selectedUri = Uri.parse(it.coverUri)
                        findViewById<ImageView>(R.id.ivCoverPreview).apply {
                            visibility = View.VISIBLE
                            Glide.with(this@MakePlaylist).load(selectedUri).into(this)
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                } else if (it.gradientStart != null && it.gradientEnd != null) {
                    gradientStart = it.gradientStart
                    gradientEnd = it.gradientEnd
                    findViewById<ImageView>(R.id.ivCoverPreview).visibility = View.GONE
                    findViewById<View>(R.id.vGradientPreview).apply {
                        visibility = View.VISIBLE
                        val gd = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(gradientStart!!, gradientEnd!!))
                        gd.cornerRadius = 30f
                        background = gd
                    }
                }
            }
        }

        findViewById<ImageView>(R.id.btnBack).setOnClickListener { finish() }

        findViewById<Button>(R.id.btnPickImage).setOnClickListener {
            pickImage.launch("image/*")
        }

        findViewById<Button>(R.id.btnPickGradient).setOnClickListener {
            gradientStart = Color.rgb((0..255).random(), (0..255).random(), (0..255).random())
            gradientEnd = Color.rgb((0..255).random(), (0..255).random(), (0..255).random())
            selectedUri = null
            
            findViewById<ImageView>(R.id.ivCoverPreview).visibility = View.GONE
            findViewById<View>(R.id.vGradientPreview).apply {
                visibility = View.VISIBLE
                val gd = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(gradientStart!!, gradientEnd!!))
                gd.cornerRadius = 30f
                background = gd
            }
        }

        findViewById<Button>(R.id.btnChooseSongs).setOnClickListener {
            val title = findViewById<EditText>(R.id.etPlaylistTitle).text.toString()
            if (title.isBlank()) {
                Toast.makeText(this, "Please enter a title", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val intent = Intent(this, choosesongsplaylist::class.java).apply {
                putExtra("TITLE", title)
                putExtra("COVER_URI", selectedUri?.toString())
                gradientStart?.let { putExtra("GRADIENT_START", it) }
                gradientEnd?.let { putExtra("GRADIENT_END", it) }
                putExtra("EDIT_MODE", isEditMode)
                putExtra("PLAYLIST_ID", existingPlaylistId)
            }
            startActivity(intent)
        }
    }

    override fun onResume() {
        super.onResume()
        ThemeManager.applyTheme(this)
    }
}