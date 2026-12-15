package com.example.musicplayerapp

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.AdapterView
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class SearchSong : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var songAdapter: SongAdapter
    private lateinit var artistAdapter: ArtistSearchAdapter
    private lateinit var etSearch: EditText
    private lateinit var spinnerFilter: Spinner
    private var filteredSongs = mutableListOf<Song>()
    private var filteredArtists = mutableListOf<ArtistSearchInfo>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_search_song)
        
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        ThemeManager.applyTheme(this)

        etSearch = findViewById(R.id.etSearch)
        spinnerFilter = findViewById(R.id.spinnerFilter)
        recyclerView = findViewById(R.id.rvSearchResults)
        recyclerView.layoutManager = LinearLayoutManager(this)

        // Ensure music is scanned
        if (MusicPlayer.songList.isEmpty()) {
            MusicPlayer.scanMusic(this)
        }

        setupAdapters()
        
        // Initialize with all songs (default view)
        filteredSongs.addAll(MusicPlayer.songList)
        recyclerView.adapter = songAdapter

        // Back button
        findViewById<View>(R.id.btnBack).setOnClickListener {
            finish()
        }

        // Search text change listener
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                performFiltering(s.toString())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        // Spinner item selected listener
        spinnerFilter.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                performFiltering(etSearch.text.toString())
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        // Bottom Nav Logic
        findViewById<LinearLayout>(R.id.navHome).setOnClickListener {
            val intent = Intent(this, HomeActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            startActivity(intent)
        }

        findViewById<LinearLayout>(R.id.navSongList).setOnClickListener {
            val intent = Intent(this, SongListActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            startActivity(intent)
        }

        findViewById<LinearLayout>(R.id.navSongPlaying).setOnClickListener {
            if (MusicPlayer.currentSong != null) {
                val intent = Intent(this, SongPlaying::class.java)
                intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                startActivity(intent)
            } else {
                android.widget.Toast.makeText(this, "Please select a song first", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setupAdapters() {
        songAdapter = SongAdapter(
            songs = filteredSongs,
            onItemClick = { song ->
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

        artistAdapter = ArtistSearchAdapter(
            artists = filteredArtists,
            onItemClick = { artistInfo ->
                val intent = Intent(this, ArtistList::class.java)
                intent.putExtra("ARTIST_NAME", artistInfo.name)
                startActivity(intent)
            }
        )
    }

    override fun onResume() {
        super.onResume()
        ThemeManager.applyTheme(this)
        performFiltering(etSearch.text.toString())
    }

    private fun performFiltering(query: String) {
        val filterMode = spinnerFilter.selectedItem.toString()
        
        if (filterMode == "Artist Name") {
            filterArtists(query)
            if (recyclerView.adapter != artistAdapter) {
                recyclerView.adapter = artistAdapter
            }
        } else {
            filterSongs(query, filterMode)
            if (recyclerView.adapter != songAdapter) {
                recyclerView.adapter = songAdapter
            }
        }
    }

    private fun filterSongs(query: String, filterMode: String) {
        val tempFilteredList = MusicPlayer.songList.filter { song ->
            when (filterMode) {
                "Song Title" -> song.title.contains(query, ignoreCase = true)
                "Genre" -> if (query.isBlank()) !song.genre.isNullOrBlank() else song.genre?.contains(query, ignoreCase = true) == true
                "Mood" -> if (query.isBlank()) !song.mood.isNullOrBlank() else song.mood?.contains(query, ignoreCase = true) == true
                else -> {
                    song.title.contains(query, ignoreCase = true) ||
                    song.artist.contains(query, ignoreCase = true) ||
                    (song.genre?.contains(query, ignoreCase = true) == true) ||
                    (song.mood?.contains(query, ignoreCase = true) == true)
                }
            }
        }
        
        filteredSongs.clear()
        filteredSongs.addAll(tempFilteredList)
        songAdapter.updateSongs(filteredSongs)
    }

    private fun filterArtists(query: String) {
        val allSongs = MusicPlayer.songList
        val artistMap = mutableMapOf<String, Int>()
        
        allSongs.forEach { song ->
            val artists = splitArtists(song.artist)
            artists.forEach { name ->
                artistMap[name] = artistMap.getOrDefault(name, 0) + 1
            }
        }
        
        val tempFilteredArtists = artistMap.keys
            .filter { it.contains(query, ignoreCase = true) }
            .map { name ->
                ArtistSearchInfo(
                    name = name,
                    songCount = artistMap[name] ?: 0,
                    imageUri = ArtistManager.getArtistImage(this, name)
                )
            }
            .sortedBy { it.name.lowercase() }
            
        filteredArtists.clear()
        filteredArtists.addAll(tempFilteredArtists)
        artistAdapter.updateArtists(filteredArtists)
    }

    private fun splitArtists(artistString: String): List<String> {
        val regex = Regex("(?i)\\s*(?:feat\\.?|ft\\.|&|,)\\s*")
        return artistString.split(regex).map { it.trim() }.filter { it.isNotEmpty() }
    }
}