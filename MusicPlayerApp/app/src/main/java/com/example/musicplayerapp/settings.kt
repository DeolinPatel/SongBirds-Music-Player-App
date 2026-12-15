package com.example.musicplayerapp

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial

class settings : AppCompatActivity() {

    private data class ColorTheme(val name: String, val start: String, val end: String)

    private val colorThemes = listOf(
        ColorTheme("Default (Purple & Blue)", "#B388FF", "#448AFF"),
        ColorTheme("Neon Green", "#00E676", "#10B981"),
        ColorTheme("Fire Red", "#FF5252", "#FF1744"),
        ColorTheme("Cyber Cyan", "#00E5FF", "#2979FF"),
        ColorTheme("Sunset Orange", "#FF9100", "#FF3D00"),
        ColorTheme("Hot Pink", "#FF80AB", "#F50057"),
        ColorTheme("Golden Yellow", "#FFD700", "#FFA000"),
        ColorTheme("Pure White", "#FFFFFF", "#E0E0E0"),
        ColorTheme("Midnight Black", "#212121", "#000000"),
        ColorTheme("Monochrome (Black & White)", "#000000", "#FFFFFF")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_settings)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        findViewById<ImageView>(R.id.btnBack).setOnClickListener {
            finish()
        }

        findViewById<TextView>(R.id.tvTabProfile).setOnClickListener {
            val intent = Intent(this, Profile::class.java)
            startActivity(intent)
        }

        val prefs = getSharedPreferences("MusicPlayerPrefs", Context.MODE_PRIVATE)

        val switchNormal = findViewById<SwitchMaterial>(R.id.switchNormal)
        val switchGlassScroll = findViewById<SwitchMaterial>(R.id.switchGlassScroll)
        val switchCassette = findViewById<SwitchMaterial>(R.id.switchCassette)
        val switchVideoView = findViewById<SwitchMaterial>(R.id.switchVideoView)

        val switchCrossfader = findViewById<SwitchMaterial>(R.id.switchCrossfader)
        val tvSecondsValue = findViewById<TextView>(R.id.tvSecondsValue)
        val switchTapableLyrics = findViewById<SwitchMaterial>(R.id.switchTapableLyrics)
        val tvVisualizerColorValue = findViewById<TextView>(R.id.tvVisualizerColorValue)
        val switchYoutubeBg = findViewById<SwitchMaterial>(R.id.switchYoutubeBg)

        // Load saved settings
        val currentLayout = prefs.getString("player_layout", "glass_scroll")
        switchNormal.isChecked = currentLayout == "normal"
        switchGlassScroll.isChecked = currentLayout == "glass_scroll"
        switchCassette.isChecked = currentLayout == "cassette"
        switchVideoView.isChecked = currentLayout == "video_view"

        val crossfadeEnabled = prefs.getBoolean("crossfade_enabled", true)
        val crossfadeSeconds = prefs.getInt("crossfade_seconds", 1)
        switchCrossfader.isChecked = crossfadeEnabled
        tvSecondsValue.text = "$crossfadeSeconds S"

        val tapableLyricsEnabled = prefs.getBoolean("tapable_lyrics_enabled", true)
        switchTapableLyrics.isChecked = tapableLyricsEnabled

        val youtubeBgEnabled = prefs.getBoolean("youtube_bg_enabled", false)
        switchYoutubeBg.isChecked = youtubeBgEnabled

        val sbYoutubeDim = findViewById<SeekBar>(R.id.sbYoutubeDim)
        val tvYoutubeDimValue = findViewById<TextView>(R.id.tvYoutubeDimValue)
        val savedDim = prefs.getInt("youtube_bg_dim_amount", 15)
        sbYoutubeDim.progress = savedDim
        tvYoutubeDimValue.text = "$savedDim% Dim"

        sbYoutubeDim.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val clamped = progress.coerceIn(0, 90)
                tvYoutubeDimValue.text = "$clamped% Dim"
                prefs.edit().putInt("youtube_bg_dim_amount", clamped).apply()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        val switchLyricsBgColor = findViewById<SwitchMaterial>(R.id.switchLyricsBgColor)
        val lyricsBgColorEnabled = prefs.getBoolean("lyrics_bg_color_enabled", false)
        switchLyricsBgColor.isChecked = lyricsBgColorEnabled

        val visualizerColorName = prefs.getString("vis_color_name", "Default (Purple & Blue)")
        tvVisualizerColorValue.text = visualizerColorName

        // Ensure single selection for Music Player Layout (Radio Button behavior)
        var isUpdating = false

        switchNormal.setOnCheckedChangeListener { _, isChecked ->
            if (isUpdating) return@setOnCheckedChangeListener
            isUpdating = true
            if (isChecked) {
                switchGlassScroll.isChecked = false
                switchCassette.isChecked = false
                switchVideoView.isChecked = false
                prefs.edit().putString("player_layout", "normal").apply()
            } else if (!switchGlassScroll.isChecked && !switchCassette.isChecked && !switchVideoView.isChecked) {
                switchNormal.isChecked = true
            }
            isUpdating = false
        }

        switchGlassScroll.setOnCheckedChangeListener { _, isChecked ->
            if (isUpdating) return@setOnCheckedChangeListener
            isUpdating = true
            if (isChecked) {
                switchNormal.isChecked = false
                switchCassette.isChecked = false
                switchVideoView.isChecked = false
                prefs.edit().putString("player_layout", "glass_scroll").apply()
            } else if (!switchNormal.isChecked && !switchCassette.isChecked && !switchVideoView.isChecked) {
                switchGlassScroll.isChecked = true
            }
            isUpdating = false
        }

        switchCassette.setOnCheckedChangeListener { _, isChecked ->
            if (isUpdating) return@setOnCheckedChangeListener
            isUpdating = true
            if (isChecked) {
                switchNormal.isChecked = false
                switchGlassScroll.isChecked = false
                switchVideoView.isChecked = false
                prefs.edit().putString("player_layout", "cassette").apply()
            } else if (!switchNormal.isChecked && !switchGlassScroll.isChecked && !switchVideoView.isChecked) {
                switchCassette.isChecked = true
            }
            isUpdating = false
        }

        switchVideoView.setOnCheckedChangeListener { _, isChecked ->
            if (isUpdating) return@setOnCheckedChangeListener
            isUpdating = true
            if (isChecked) {
                switchNormal.isChecked = false
                switchGlassScroll.isChecked = false
                switchCassette.isChecked = false
                prefs.edit().putString("player_layout", "video_view").apply()
            } else if (!switchNormal.isChecked && !switchGlassScroll.isChecked && !switchCassette.isChecked) {
                switchVideoView.isChecked = true
            }
            isUpdating = false
        }

        switchCrossfader.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("crossfade_enabled", isChecked).apply()
        }

        switchTapableLyrics.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("tapable_lyrics_enabled", isChecked).apply()
        }

        switchYoutubeBg.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("youtube_bg_enabled", isChecked).apply()
        }

        switchLyricsBgColor.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("lyrics_bg_color_enabled", isChecked).apply()
        }

        val tvLyricsFontValue = findViewById<TextView>(R.id.tvLyricsFontValue)
        val fontNames = arrayOf("Bold (Sans-Serif)", "Heavy Black", "Serif Bold", "Monospace Bold", "Casual Bold", "Sans-Serif Medium", "Sans-Serif Condensed")
        val fontKeys = arrayOf("sans-serif", "sans-serif-black", "serif", "monospace", "casual", "sans-serif-medium", "sans-serif-condensed")
        val currentFontKey = prefs.getString("lyrics_font", "sans-serif") ?: "sans-serif"
        val fontIndex = fontKeys.indexOf(currentFontKey).coerceAtLeast(0)
        tvLyricsFontValue.text = fontNames[fontIndex]

        findViewById<LinearLayout>(R.id.layoutLyricsFont).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Select Lyrics Font")
                .setSingleChoiceItems(fontNames, fontKeys.indexOf(prefs.getString("lyrics_font", "sans-serif"))) { dialog, which ->
                    val chosenKey = fontKeys[which]
                    prefs.edit().putString("lyrics_font", chosenKey).apply()
                    tvLyricsFontValue.text = fontNames[which]
                    dialog.dismiss()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        // Lyrics Lock Mode Radio Behavior
        val switchLockCenter = findViewById<SwitchMaterial>(R.id.switchLockCenter)
        val switchLockTop = findViewById<SwitchMaterial>(R.id.switchLockTop)
        val switchLockBottom = findViewById<SwitchMaterial>(R.id.switchLockBottom)
        val switchLockFree = findViewById<SwitchMaterial>(R.id.switchLockFree)

        val currentLockMode = prefs.getString("lyrics_lock_mode", "center") ?: "center"
        switchLockCenter.isChecked = currentLockMode == "center"
        switchLockTop.isChecked = currentLockMode == "top"
        switchLockBottom.isChecked = currentLockMode == "bottom"
        switchLockFree.isChecked = currentLockMode == "free"

        var isUpdatingLock = false

        switchLockCenter.setOnCheckedChangeListener { _, isChecked ->
            if (isUpdatingLock) return@setOnCheckedChangeListener
            isUpdatingLock = true
            if (isChecked) {
                switchLockTop.isChecked = false
                switchLockBottom.isChecked = false
                switchLockFree.isChecked = false
                prefs.edit().putString("lyrics_lock_mode", "center").apply()
            } else if (!switchLockTop.isChecked && !switchLockBottom.isChecked && !switchLockFree.isChecked) {
                switchLockCenter.isChecked = true
            }
            isUpdatingLock = false
        }

        switchLockTop.setOnCheckedChangeListener { _, isChecked ->
            if (isUpdatingLock) return@setOnCheckedChangeListener
            isUpdatingLock = true
            if (isChecked) {
                switchLockCenter.isChecked = false
                switchLockBottom.isChecked = false
                switchLockFree.isChecked = false
                prefs.edit().putString("lyrics_lock_mode", "top").apply()
            } else if (!switchLockCenter.isChecked && !switchLockBottom.isChecked && !switchLockFree.isChecked) {
                switchLockTop.isChecked = true
            }
            isUpdatingLock = false
        }

        switchLockBottom.setOnCheckedChangeListener { _, isChecked ->
            if (isUpdatingLock) return@setOnCheckedChangeListener
            isUpdatingLock = true
            if (isChecked) {
                switchLockCenter.isChecked = false
                switchLockTop.isChecked = false
                switchLockFree.isChecked = false
                prefs.edit().putString("lyrics_lock_mode", "bottom").apply()
            } else if (!switchLockCenter.isChecked && !switchLockTop.isChecked && !switchLockFree.isChecked) {
                switchLockBottom.isChecked = true
            }
            isUpdatingLock = false
        }

        switchLockFree.setOnCheckedChangeListener { _, isChecked ->
            if (isUpdatingLock) return@setOnCheckedChangeListener
            isUpdatingLock = true
            if (isChecked) {
                switchLockCenter.isChecked = false
                switchLockTop.isChecked = false
                switchLockBottom.isChecked = false
                prefs.edit().putString("lyrics_lock_mode", "free").apply()
            } else if (!switchLockCenter.isChecked && !switchLockTop.isChecked && !switchLockBottom.isChecked) {
                switchLockFree.isChecked = true
            }
            isUpdatingLock = false
        }

        // Click on Seconds to change duration
        findViewById<LinearLayout>(R.id.layoutCrossfadeSeconds).setOnClickListener {
            showSecondsDialog(prefs, tvSecondsValue)
        }
        tvSecondsValue.setOnClickListener {
            showSecondsDialog(prefs, tvSecondsValue)
        }

        // Click on Visualizer Color card
        findViewById<LinearLayout>(R.id.layoutVisualizerColor).setOnClickListener {
            showVisualizerColorDialog(prefs, tvVisualizerColorValue)
        }

        findViewById<MaterialButton>(R.id.btnResetApp).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("App Reset Permission")
                .setMessage("Do you give permission to reset all app data, preferences, and settings? This action cannot be undone.")
                .setPositiveButton("Grant & Reset") { _, _ ->
                    prefs.edit().clear().apply()
                    Toast.makeText(this, "App reset successfully", Toast.LENGTH_SHORT).show()
                    finish()
                }
                .setNegativeButton("Deny", null)
                .show()
        }
    }

    private fun showSecondsDialog(prefs: android.content.SharedPreferences, tvSecondsValue: TextView) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(prefs.getInt("crossfade_seconds", 1).toString())
            setSelection(text.length)
        }
        AlertDialog.Builder(this)
            .setTitle("Crossfade Duration (Seconds)")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val seconds = input.text.toString().toIntOrNull() ?: 1
                val clamped = seconds.coerceIn(1, 15)
                prefs.edit().putInt("crossfade_seconds", clamped).apply()
                tvSecondsValue.text = "$clamped S"
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showVisualizerColorDialog(prefs: android.content.SharedPreferences, tvValue: TextView) {
        val names = colorThemes.map { it.name }.toTypedArray()
        val currentIndex = prefs.getInt("vis_color_index", 0)

        AlertDialog.Builder(this)
            .setTitle("Select Visualizer Color")
            .setSingleChoiceItems(names, currentIndex) { dialog, which ->
                val theme = colorThemes[which]
                prefs.edit()
                    .putInt("vis_color_index", which)
                    .putInt("vis_color_start", android.graphics.Color.parseColor(theme.start))
                    .putInt("vis_color_end", android.graphics.Color.parseColor(theme.end))
                    .putString("vis_color_name", theme.name)
                    .apply()
                tvValue.text = theme.name
                Toast.makeText(this, "Visualizer color set to ${theme.name}", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
