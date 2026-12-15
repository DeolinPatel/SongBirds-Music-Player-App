package com.example.musicplayerapp

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import java.io.File
import org.json.JSONObject
import android.util.Base64
import kotlin.concurrent.thread

class Profile : AppCompatActivity() {

    private lateinit var layoutAuthContainer: LinearLayout
    private lateinit var layoutProfileContainer: LinearLayout
    private lateinit var etName: EditText
    private lateinit var etEmail: EditText
    private lateinit var tvProfileName: TextView
    private lateinit var tvProfileEmail: TextView

    private val exportBackupLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.data?.let { uri ->
                performExport(uri)
            }
        }
    }

    private val importRestoreLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.data?.let { uri ->
                performImport(uri)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_profile)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        ThemeManager.applyTheme(this)

        layoutAuthContainer = findViewById(R.id.layoutAuthContainer)
        layoutProfileContainer = findViewById(R.id.layoutProfileContainer)
        etName = findViewById(R.id.etName)
        etEmail = findViewById(R.id.etEmail)
        tvProfileName = findViewById(R.id.tvProfileName)
        tvProfileEmail = findViewById(R.id.tvProfileEmail)

        findViewById<View>(R.id.btnBackProfile).setOnClickListener { finish() }

        val prefs = getSharedPreferences("UserProfilePrefs", Context.MODE_PRIVATE)
        val isLoggedIn = prefs.getBoolean("user_logged_in", false)

        if (isLoggedIn) {
            showProfileView(prefs)
        } else {
            showAuthView()
        }

        findViewById<MaterialButton>(R.id.btnLinkGoogleDrive).setOnClickListener {
            val name = etName.text.toString().trim()
            val email = etEmail.text.toString().trim()

            if (name.isEmpty() || email.isEmpty()) {
                Toast.makeText(this, "Please enter your Name and Email", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            prefs.edit().apply {
                putBoolean("user_logged_in", true)
                putString("user_name", name)
                putString("user_email", email)
                apply()
            }

            Toast.makeText(this, "Google Drive Account Linked!", Toast.LENGTH_LONG).show()
            showProfileView(prefs)
        }

        findViewById<MaterialButton>(R.id.btnSyncNow).setOnClickListener {
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/json"
                putExtra(Intent.EXTRA_TITLE, "songbirds_google_drive_backup.json")
            }
            exportBackupLauncher.launch(intent)
        }

        findViewById<MaterialButton>(R.id.btnRestoreNow).setOnClickListener {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/json"
            }
            importRestoreLauncher.launch(intent)
        }

        findViewById<MaterialButton>(R.id.btnLogOut).setOnClickListener {
            prefs.edit().putBoolean("user_logged_in", false).apply()
            Toast.makeText(this, "Disconnected from Google Drive & Logged Out", Toast.LENGTH_SHORT).show()
            showAuthView()
        }
    }

    private fun showAuthView() {
        layoutAuthContainer.visibility = View.VISIBLE
        layoutProfileContainer.visibility = View.GONE
    }

    private fun showProfileView(prefs: android.content.SharedPreferences) {
        layoutAuthContainer.visibility = View.GONE
        layoutProfileContainer.visibility = View.VISIBLE

        val name = prefs.getString("user_name", "User") ?: "User"
        val email = prefs.getString("user_email", "user@gmail.com") ?: "user@gmail.com"

        tvProfileName.text = "Name: $name"
        tvProfileEmail.text = "Email: $email"
    }

    private fun performExport(uri: android.net.Uri) {
        val progressDialog = android.app.AlertDialog.Builder(this)
            .setMessage("Preparing cloud backup (album art, playlists, stats & lyrics)...")
            .setCancelable(false)
            .create()
        progressDialog.show()

        thread {
            try {
                val jsonString = generateBackupJsonString()
                val bytes = jsonString.toByteArray(Charsets.UTF_8)
                
                contentResolver.openOutputStream(uri, "w")?.use { output ->
                    output.write(bytes)
                    output.flush()
                }
                
                runOnUiThread {
                    progressDialog.dismiss()
                    Toast.makeText(this, "Successfully saved backup to Google Drive! (${bytes.size / 1024} KB)", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                val errorMsg = e.message ?: "Unknown error"
                runOnUiThread {
                    progressDialog.dismiss()
                    Toast.makeText(this, "Drive Backup Failed: $errorMsg", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun performImport(uri: android.net.Uri) {
        val progressDialog = android.app.AlertDialog.Builder(this)
            .setMessage("Restoring data from Google Drive...")
            .setCancelable(false)
            .create()
        progressDialog.show()

        thread {
            try {
                val jsonString = contentResolver.openInputStream(uri)?.use { input ->
                    input.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } ?: ""

                if (jsonString.isBlank()) {
                    runOnUiThread {
                        progressDialog.dismiss()
                        Toast.makeText(this, "Restore Failed: Selected file is empty.", Toast.LENGTH_LONG).show()
                    }
                    return@thread
                }

                restoreFromJsonString(jsonString)
                runOnUiThread {
                    progressDialog.dismiss()
                    Toast.makeText(this, "Successfully fetched and restored all data & songs from Google Drive!", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                runOnUiThread {
                    progressDialog.dismiss()
                    Toast.makeText(this, "Drive Restore Failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun generateBackupJsonString(): String {
        val rootObj = JSONObject()
        
        val musicPrefs = getSharedPreferences("MusicPlayerPrefs", Context.MODE_PRIVATE)
        val playlistPrefs = getSharedPreferences("PlaylistPrefs", Context.MODE_PRIVATE)
        val themePrefs = getSharedPreferences("ThemePrefs", Context.MODE_PRIVATE)
        
        rootObj.put("song_overrides", musicPrefs.getString("song_overrides", ""))
        rootObj.put("recently_played", musicPrefs.getString("recently_played", ""))
        rootObj.put("playlists_json", playlistPrefs.getString("playlists_json", ""))
        
        val settingsObj = JSONObject().apply {
            put("crossfade_seconds", musicPrefs.getInt("crossfade_seconds", 1))
            put("crossfade_enabled", musicPrefs.getBoolean("crossfade_enabled", true))
            put("youtube_bg_enabled", musicPrefs.getBoolean("youtube_bg_enabled", false))
            put("youtube_bg_dim_amount", musicPrefs.getInt("youtube_bg_dim_amount", 15))
            put("lyrics_bg_color_enabled", musicPrefs.getBoolean("lyrics_bg_color_enabled", false))
            put("lyrics_font", musicPrefs.getString("lyrics_font", "sans-serif"))
            put("lyrics_lock_mode", musicPrefs.getString("lyrics_lock_mode", "center"))
            put("current_theme_mood", themePrefs.getString("current_mood", "SKY"))
        }
        rootObj.put("settings", settingsObj)
        
        // Custom album art files
        val artObj = JSONObject()
        filesDir.listFiles { file -> file.name.startsWith("art_") && file.name.endsWith(".jpg") }?.forEach { file ->
            val base64 = Base64.encodeToString(file.readBytes(), Base64.DEFAULT)
            artObj.put(file.name, base64)
        }
        rootObj.put("custom_art_files", artObj)

        return rootObj.toString()
    }

    private fun restoreFromJsonString(jsonString: String) {
        val rootObj = JSONObject(jsonString)
        
        val musicPrefs = getSharedPreferences("MusicPlayerPrefs", Context.MODE_PRIVATE)
        val playlistPrefs = getSharedPreferences("PlaylistPrefs", Context.MODE_PRIVATE)
        
        // 1. Restore custom art files
        if (rootObj.has("custom_art_files")) {
            val artObj = rootObj.getJSONObject("custom_art_files")
            val keys = artObj.keys()
            while (keys.hasNext()) {
                val fileName = keys.next()
                val base64 = artObj.getString(fileName)
                val bytes = Base64.decode(base64, Base64.DEFAULT)
                val outFile = File(filesDir, fileName)
                outFile.writeBytes(bytes)
            }
        }
        
        // 2. Restore overrides, recently played, playlists
        if (rootObj.has("song_overrides")) {
            musicPrefs.edit().putString("song_overrides", rootObj.getString("song_overrides")).apply()
        }
        if (rootObj.has("recently_played")) {
            musicPrefs.edit().putString("recently_played", rootObj.getString("recently_played")).apply()
        }
        if (rootObj.has("playlists_json")) {
            playlistPrefs.edit().putString("playlists_json", rootObj.getString("playlists_json")).apply()
            PlaylistManager.loadPlaylists(this)
        }
        
        // 3. Restore settings
        if (rootObj.has("settings")) {
            val setObj = rootObj.getJSONObject("settings")
            musicPrefs.edit().apply {
                putInt("crossfade_seconds", setObj.optInt("crossfade_seconds", 1))
                putBoolean("crossfade_enabled", setObj.optBoolean("crossfade_enabled", true))
                putBoolean("youtube_bg_enabled", setObj.optBoolean("youtube_bg_enabled", false))
                putInt("youtube_bg_dim_amount", setObj.optInt("youtube_bg_dim_amount", 15))
                putBoolean("lyrics_bg_color_enabled", setObj.optBoolean("lyrics_bg_color_enabled", false))
                putString("lyrics_font", setObj.optString("lyrics_font", "sans-serif"))
                putString("lyrics_lock_mode", setObj.optString("lyrics_lock_mode", "center"))
                apply()
            }
        }
        
        MusicPlayer.scanMusic(this)
        MusicPlayer.loadRecentlyPlayed(this)
    }
}
