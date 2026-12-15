package com.example.musicplayerapp

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.TextView
import com.bumptech.glide.Glide

object ThemeManager {

    const val REQUEST_CODE_PICK_IMAGE = 1001

    enum class Mood(val displayName: String, val startColor: String, val endColor: String) {
        SKY("Sky Bird", "#6A11CB", "#2575FC"),
        SUMMER("Summer Bird", "#cb301b", "#fa9600"),
        WINTER("Winter Bird", "#000f3d", "#ffecd0"),
        FORREST("Forrest Bird", "#107200", "#b3ff38"),
        LOLLI("Lolli Bird", "#ff0d2b", "#5ed8ff"),
        CANDY("Candy Bird", "#ff0da5", "#ffeafd"),
        CHOC("Choc Bird", "#490000", "#b4462f"),
        CUSTOM_GRADIENT("Custom Gradient", "#000000", "#000000"),
        CUSTOM_IMAGE("Custom Image", "#000000", "#000000")
    }

    private var currentMood: Mood = Mood.SKY
    private var customStartColor: Int? = null
    private var customCenterColor: Int? = null
    private var customEndColor: Int? = null
    
    private var imageUri: String? = null
    private var blurRadius: Float = 0f
    private var imageOpacity: Float = 1.0f

    fun init(context: Context) {
        val prefs = context.getSharedPreferences("ThemePrefs", Context.MODE_PRIVATE)
        val savedMood = prefs.getString("current_mood", Mood.SKY.name)
        currentMood = try { Mood.valueOf(savedMood!!) } catch (e: Exception) { Mood.SKY }
        
        customStartColor = prefs.getInt("custom_start", Color.BLACK)
        val center = prefs.getInt("custom_center", -1)
        customCenterColor = if (center != -1) center else null
        customEndColor = prefs.getInt("custom_end", Color.BLACK)
        
        imageUri = prefs.getString("image_uri", null)
        blurRadius = prefs.getFloat("blur_radius", 0f)
        imageOpacity = prefs.getFloat("image_opacity", 1.0f)
    }

    fun setMood(context: Context, mood: Mood) {
        currentMood = mood
        val prefs = context.getSharedPreferences("ThemePrefs", Context.MODE_PRIVATE)
        prefs.edit().putString("current_mood", mood.name).apply()
    }

    fun setCustomGradientTheme(context: Context, startColor: Int, endColor: Int, centerColor: Int? = null) {
        currentMood = Mood.CUSTOM_GRADIENT
        customStartColor = startColor
        customCenterColor = centerColor
        customEndColor = endColor
        
        val prefs = context.getSharedPreferences("ThemePrefs", Context.MODE_PRIVATE)
        prefs.edit().apply {
            putString("current_mood", Mood.CUSTOM_GRADIENT.name)
            putInt("custom_start", startColor)
            if (centerColor != null) putInt("custom_center", centerColor) else remove("custom_center")
            putInt("custom_end", endColor)
            apply()
        }
    }

    fun setCustomImageTheme(context: Context, uri: String?, blur: Float, opacity: Float) {
        currentMood = Mood.CUSTOM_IMAGE
        imageUri = uri
        blurRadius = blur
        imageOpacity = opacity
        
        val prefs = context.getSharedPreferences("ThemePrefs", Context.MODE_PRIVATE)
        prefs.edit().apply {
            putString("current_mood", Mood.CUSTOM_IMAGE.name)
            putString("image_uri", uri)
            putFloat("blur_radius", blur)
            putFloat("image_opacity", opacity)
            apply()
        }
    }

    fun applyTheme(activity: Activity) {
        val root = activity.findViewById<ViewGroup>(R.id.main) ?: return
        
        // Ensure background ImageView exists for image themes
        var ivBg = activity.findViewById<ImageView>(R.id.ivThemedBackground)
        if (ivBg == null) {
            ivBg = ImageView(activity).apply {
                id = R.id.ivThemedBackground
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            root.addView(ivBg, 0)
        }

        if (currentMood == Mood.CUSTOM_IMAGE && imageUri != null) {
            ivBg.visibility = View.VISIBLE
            root.background = null
            
            try {
                val uri = Uri.parse(imageUri)
                // Attempt to persist permissions if needed
                try {
                    activity.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (e: Exception) {}

                Glide.with(activity)
                    .load(uri)
                    .centerCrop()
                    .into(ivBg)
                
                ivBg.alpha = imageOpacity
                
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    if (blurRadius > 0) {
                        ivBg.setRenderEffect(
                            android.graphics.RenderEffect.createBlurEffect(blurRadius, blurRadius, android.graphics.Shader.TileMode.CLAMP)
                        )
                    } else {
                        ivBg.setRenderEffect(null)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                applyGradient(activity, ivBg, root)
            }
        } else {
            applyGradient(activity, ivBg, root)
        }
    }

    private fun applyGradient(activity: Activity, ivBg: ImageView, root: View) {
        ivBg.visibility = View.GONE
        ivBg.setImageDrawable(null)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            ivBg.setRenderEffect(null)
        }

        val colors = getThemeColors()
        val bgDrawable = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            colors
        )
        root.background = bgDrawable

        // Apply Bottom Nav Theme if exists
        val navInner = activity.findViewById<LinearLayout>(R.id.bottomNavContainer)?.getChildAt(0) as? LinearLayout
        if (navInner != null) {
            val navDrawable = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                colors
            )
            navDrawable.cornerRadius = 24f * activity.resources.displayMetrics.density
            navInner.background = navDrawable
        }
    }

    private fun getThemeColors(): IntArray {
        val start = if ((currentMood == Mood.CUSTOM_GRADIENT || currentMood == Mood.CUSTOM_IMAGE) && customStartColor != null) customStartColor!! else Color.parseColor(currentMood.startColor)
        val end = if ((currentMood == Mood.CUSTOM_GRADIENT || currentMood == Mood.CUSTOM_IMAGE) && customEndColor != null) customEndColor!! else Color.parseColor(currentMood.endColor)
        
        return if (customCenterColor != null && (currentMood == Mood.CUSTOM_GRADIENT || currentMood == Mood.CUSTOM_IMAGE)) {
            intArrayOf(start, customCenterColor!!, end)
        } else {
            intArrayOf(start, end)
        }
    }
    
    fun getCurrentMood() = currentMood

    fun showMoodDialog(activity: Activity, onThemeChanged: () -> Unit) {
        val moods = Mood.values().filter { it != Mood.CUSTOM_GRADIENT && it != Mood.CUSTOM_IMAGE }
        val options = moods.map { it.displayName }.toMutableList()
        options.add("Custom Theme...")

        android.app.AlertDialog.Builder(activity)
            .setTitle("Choose your Mood")
            .setItems(options.toTypedArray()) { _, which ->
                if (which == options.size - 1) {
                    showCustomColorPicker(activity, onThemeChanged)
                } else {
                    setMood(activity, moods[which])
                    applyTheme(activity)
                    onThemeChanged()
                }
            }
            .show()
    }

    private fun showCustomColorPicker(activity: Activity, onThemeChanged: () -> Unit) {
        val dialogView = LayoutInflater.from(activity).inflate(R.layout.layout_custom_theme_picker, null)
        val rgType = dialogView.findViewById<RadioGroup>(R.id.rgBackgroundType)
        val layoutGradient = dialogView.findViewById<View>(R.id.layoutGradientOptions)
        val layoutImage = dialogView.findViewById<View>(R.id.layoutImageOptions)
        
        val btnColor1 = dialogView.findViewById<Button>(R.id.btnColor1)
        val btnColor2 = dialogView.findViewById<Button>(R.id.btnColor2)
        val btnColor3 = dialogView.findViewById<Button>(R.id.btnColor3)
        
        val btnPickImage = dialogView.findViewById<Button>(R.id.btnPickImage)
        val sbBlur = dialogView.findViewById<SeekBar>(R.id.sbBlur)
        val sbOpacity = dialogView.findViewById<SeekBar>(R.id.sbOpacity)
        
        val btnApply = dialogView.findViewById<Button>(R.id.btnApplyCustom)
        
        var color1 = customStartColor ?: Color.BLACK
        var color2 = customEndColor ?: Color.BLACK
        var color3 = customCenterColor
        
        // Initial setup
        btnColor1.setBackgroundColor(color1)
        btnColor2.setBackgroundColor(color2)
        color3?.let { btnColor3.setBackgroundColor(it) }
        
        sbBlur.progress = blurRadius.toInt()
        sbOpacity.progress = (imageOpacity * 100).toInt()

        if (currentMood == Mood.CUSTOM_IMAGE) {
            rgType.check(R.id.rbImage)
            layoutGradient.visibility = View.GONE
            layoutImage.visibility = View.VISIBLE
        }

        rgType.setOnCheckedChangeListener { _, checkedId ->
            if (checkedId == R.id.rbGradient) {
                layoutGradient.visibility = View.VISIBLE
                layoutImage.visibility = View.GONE
            } else {
                layoutGradient.visibility = View.GONE
                layoutImage.visibility = View.VISIBLE
            }
        }

        val dialog = android.app.AlertDialog.Builder(activity)
            .setTitle("Create Custom Theme")
            .setView(dialogView)
            .create()

        btnColor1.setOnClickListener { showSimpleColorPicker(activity) { color1 = it; btnColor1.setBackgroundColor(it) } }
        btnColor2.setOnClickListener { showSimpleColorPicker(activity) { color2 = it; btnColor2.setBackgroundColor(it) } }
        btnColor3.setOnClickListener { showSimpleColorPicker(activity) { color3 = it; btnColor3.setBackgroundColor(it) } }
        
        btnPickImage.setOnClickListener {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            }
            activity.startActivityForResult(intent, REQUEST_CODE_PICK_IMAGE)
            // Note: In a real app, we'd handle the result. 
            // For this implementation, the user picks the image and it's saved in handleActivityResult.
            dialog.dismiss() 
        }

        btnApply.setOnClickListener {
            if (rgType.checkedRadioButtonId == R.id.rbGradient) {
                setCustomGradientTheme(activity, color1, color2, color3)
            } else {
                // If it was already image, keep the URI but update blur/opacity
                setCustomImageTheme(activity, imageUri, sbBlur.progress.toFloat(), sbOpacity.progress.toFloat() / 100f)
            }
            applyTheme(activity)
            onThemeChanged()
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun showSimpleColorPicker(context: Context, onColorPicked: (Int) -> Unit) {
        val colors = intArrayOf(
            Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW, Color.CYAN, 
            Color.MAGENTA, Color.BLACK, Color.WHITE, Color.GRAY, 
            Color.parseColor("#6A11CB"), Color.parseColor("#2575FC"),
            Color.parseColor("#FF5722"), Color.parseColor("#E91E63"),
            Color.parseColor("#9C27B0"), Color.parseColor("#3F51B5")
        )
        
        val colorNames = arrayOf(
            "Red", "Green", "Blue", "Yellow", "Cyan", 
            "Magenta", "Black", "White", "Gray", 
            "Purple", "Sky Blue", "Orange", "Pink", "Deep Purple", "Indigo"
        )

        android.app.AlertDialog.Builder(context)
            .setTitle("Pick a color")
            .setItems(colorNames) { _, which ->
                onColorPicked(colors[which])
            }
            .show()
    }

    fun handleActivityResult(activity: Activity, requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQUEST_CODE_PICK_IMAGE && resultCode == Activity.RESULT_OK) {
            val uri = data?.data ?: return
            // Grant persistable permission
            try {
                activity.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: Exception) {}
            
            setCustomImageTheme(activity, uri.toString(), blurRadius, imageOpacity)
            applyTheme(activity)
        }
    }
}
