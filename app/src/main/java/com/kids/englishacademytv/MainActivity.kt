package com.kids.englishacademytv

import android.app.UiModeManager
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.ViewOutlineProvider
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.WebChromeClient
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private data class ChannelDef(
        var name: String,
        var handle: String,
        var id: String = "",
        var uploadsPlaylist: String = "",
        var nextPageToken: String? = null,
        var hasMore: Boolean = true
    )
    private data class Video(
        val id: String,
        val title: String,
        val channel: String,
        val publishedAt: String,
        val thumbnail: String,
        val channelId: String = "",
        val durationSeconds: Int = 0
    )

    // Default selected channels; user can add/remove in Settings (gear).
    private fun defaultChannels() = mutableListOf(
        ChannelDef("Alphablocks", "@officialalphablocks"),
        ChannelDef("Letters and Sounds for Home and School", "", "UCP_FbjYUP_UtldV2K_-niWw"),
        ChannelDef("Nessy", "@Nessy"),
        ChannelDef("Ruth Miskin Training", "@RuthMiskinTrainingEdu", "UCo7fbLgY2oA_cFCIg9GdxtQ"),
        ChannelDef("Jack Hartmann", "@JackHartmann"),
        ChannelDef("Mr Thorne Does Phonics", "breakthruchris", "UC7sW4j8p7k9D_qRRMUsGqyw"),
        ChannelDef("Storyline Online", "@StorylineOnline")
    )
    private var channels: MutableList<ChannelDef> = defaultChannels()

    private var videos: List<Video> = emptyList()
    private var searchResults: List<Video>? = null
    private var currentVideo: Video? = null
    private var showingChannels = false
    private var showingSettings = false
    private var settingsMessage = ""
    private var loadingMore = false
    private var homeRecycler: RecyclerView? = null
    private var videoAdapter: VideoAdapter? = null
    private var loadMoreButton: Button? = null
    private var homeRailButtons: List<Button> = emptyList()
    private var homeChipButtons: List<Button> = emptyList()
    private var homeZone = "grid" // grid | rail | chips | search | more
    private var homeGridIndex = 0
    private var homeRailIndex = 1
    private var homeChipIndex = 0
    private var homeNavTouched = false
    private var channelRowViews: List<View> = emptyList()
    private var channelRowIndex = 0
    private var settingsControlViews: List<View> = emptyList()
    private var settingsControlIndex = 1
    private var playerProgressFocus = true
    private var playerProgressBar: View? = null
    private var playerProgressFill: View? = null
    private var playerProgressKnob: View? = null
    private var playerTimeLabel: TextView? = null
    private var playerCurrentSeconds = 0
    private var playerDurationSeconds = 0
    private var homeSearchField: EditText? = null
    private var selectedChannel = -1 // -1 = All
    private var sortMode = "newest"
    private var maxDurationMinutes = 0
    private var parentConfigVersion = 0
    private var query = ""
    private var status = "Loading videos…"
    private var playerWebView: WebView? = null
    private var playerFeedback: TextView? = null
    private var playerPlaying = true
    private var playerControls: LinearLayout? = null
    private var playerControlButtons: List<Button> = emptyList()
    private var playerMoreButtons: List<View> = emptyList()
    private var playerControlIndex = 2
    private var playerMoreIndex = 0
    private var playerMorePanel: ScrollView? = null
    private var playerRoot: FrameLayout? = null
    private var playerPlayButton: Button? = null
    private var showingPlayer = false
    private val imageCache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val imageExecutor = Executors.newFixedThreadPool(4)
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Smart TVs stay landscape; phones/tablets may rotate both ways.
        requestedOrientation = if (isTelevision()) {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        loadChannels()
        showHome()
        fetchVideos()
        startParentSync()
    }

    private fun loadChannels() {
        val prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        if (prefs.getInt("defaultsVersion", 1) < 2) {
            channels = defaultChannels()
            saveChannels()
            return
        }
        val saved = prefs.getString("channels", null) ?: return
        try {
            val array = JSONArray(saved)
            val loaded = mutableListOf<ChannelDef>()
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                loaded += ChannelDef(
                    name = o.optString("name"),
                    handle = o.optString("handle"),
                    id = o.optString("id"),
                    uploadsPlaylist = o.optString("uploads")
                )
            }
            channels = loaded
        } catch (e: Exception) {
            channels = defaultChannels()
        }
    }

    private fun saveChannels() {
        val array = JSONArray()
        channels.forEach { channel ->
            array.put(JSONObject().apply {
                put("name", channel.name)
                put("handle", channel.handle)
                put("id", channel.id)
                put("uploads", channel.uploadsPlaylist)
            })
        }
        getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
            .putString("channels", array.toString())
            .putInt("defaultsVersion", 2).apply()
    }

    private fun startVoiceSearch() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Search selected channels")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, 42)
        } catch (e: Exception) {
            Toast.makeText(this, "Voice search is not available on this TV. Type to search selected channels.", Toast.LENGTH_LONG).show()
            homeZone = "search"
            homeSearchField?.requestFocusFromTouch()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            startVoiceSearch()
        } else if (requestCode == 41) {
            Toast.makeText(this, "Microphone permission is needed for voice search.", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 42 && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                homeSearchField?.setText(spoken)
                searchVideos(spoken)
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val video = currentVideo
        if (showingPlayer) {
            playerWebView?.destroy()
            playerWebView = null
        }
        when {
            showingPlayer && video != null -> showPlayer(video)
            showingSettings -> showSettings()
            else -> showHome()
        }
    }

    private fun isTelevision(): Boolean {
        val uiMode = getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        return uiMode?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            packageManager.hasSystemFeature("android.software.leanback")
    }

    private fun isPortrait(): Boolean =
        !isTelevision() && resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (showingSettings) {
            showingSettings = false
            showHome()
        } else if (showingChannels) {
            showingChannels = false
            showHome()
        } else if (showingPlayer && playerMorePanel?.visibility == View.VISIBLE) {
            playerMorePanel?.visibility = View.GONE
            showPlayerControls()
        } else if (showingPlayer && playerControls?.visibility == View.VISIBLE) {
            hidePlayerControls()
        } else if (showingPlayer) {
            playerWebView?.destroy()
            playerWebView = null
            showingPlayer = false
            showHome()
        } else {
            super.onBackPressed()
        }
    }


    private fun focusView(view: View?) {
        if (view == null) return
        view.post {
            currentFocus?.clearFocus()
            view.requestFocus()
            view.requestFocusFromTouch()
        }
        view.postDelayed({
            if (!view.isFocused) {
                currentFocus?.clearFocus()
                view.requestFocus()
            }
        }, 350)
    }

    private fun focusGrid(index: Int) {
        val count = videoAdapter?.itemCount ?: 0
        if (count == 0) return
        homeGridIndex = index.coerceIn(0, count - 1)
        homeZone = "grid"
        val recycler = homeRecycler ?: return
        recycler.scrollToPosition(homeGridIndex)
        recycler.postDelayed({
            recycler.findViewHolderForAdapterPosition(homeGridIndex)?.itemView?.requestFocusFromTouch()
        }, 120)
        if (homeGridIndex >= count - 8) loadMoreVideos()
    }

    private fun focusRail(index: Int) {
        if (homeRailButtons.isEmpty()) return
        homeRailIndex = index.coerceIn(0, homeRailButtons.lastIndex)
        homeZone = "rail"
        focusView(homeRailButtons[homeRailIndex])
    }

    private fun focusChip(index: Int) {
        if (homeChipButtons.isEmpty()) return
        homeChipIndex = index.coerceIn(0, homeChipButtons.lastIndex)
        homeZone = "chips"
        focusView(homeChipButtons[homeChipIndex])
    }

    private fun homeColumns(): Int = when {
        isPortrait() -> 1
        isTelevision() -> 4
        else -> 2
    }

    private fun handleHomeKey(keyCode: Int): Boolean {
        if (!homeNavTouched) {
            // First remote key always starts from the video grid, wherever
            // Android initially placed focus.
            homeZone = "grid"
            homeGridIndex = 0
        }
        homeNavTouched = true
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP && visibleVideos().isEmpty()) {
            focusChip(0); return true
        }
        val cols = homeColumns()
        when (homeZone) {
            "rail" -> when (keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> { focusRail(homeRailIndex - 1); return true }
                KeyEvent.KEYCODE_DPAD_DOWN -> { focusRail(homeRailIndex + 1); return true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { focusGrid(homeGridIndex); return true }
                KeyEvent.KEYCODE_DPAD_LEFT -> return true
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                    homeRailButtons.getOrNull(homeRailIndex)?.performClick(); return true
                }
            }
            "chips" -> when (keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    if (homeChipIndex == 0) focusRail(1) else focusChip(homeChipIndex - 1); return true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { focusChip(homeChipIndex + 1); return true }
                KeyEvent.KEYCODE_DPAD_DOWN -> { focusGrid(0); return true }
                KeyEvent.KEYCODE_DPAD_UP -> { focusRail(0); return true }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                    homeChipButtons.getOrNull(homeChipIndex)?.performClick(); return true
                }
            }
            "more" -> when (keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> { focusGrid(homeGridIndex); return true }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                    loadMoreButton?.performClick(); return true
                }
                KeyEvent.KEYCODE_DPAD_LEFT -> { focusRail(1); return true }
            }
            "search" -> when (keyCode) {
                KeyEvent.KEYCODE_DPAD_DOWN -> { focusChip(selectedChannel + 1); return true }
                KeyEvent.KEYCODE_DPAD_LEFT -> { focusRail(0); return true }
            }
            else -> when (keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    if (homeGridIndex % cols == 0) focusRail(1) else focusGrid(homeGridIndex - 1); return true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { focusGrid(homeGridIndex + 1); return true }
                KeyEvent.KEYCODE_DPAD_UP -> {
                    if (homeGridIndex < cols) focusChip(selectedChannel + 1)
                    else focusGrid(homeGridIndex - cols); return true
                }
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    val count = videoAdapter?.itemCount ?: 0
                    if (homeGridIndex + cols < count) focusGrid(homeGridIndex + cols)
                    else if (loadMoreButton?.visibility == View.VISIBLE) {
                        homeZone = "more"; focusView(loadMoreButton)
                    } else loadMoreVideos()
                    return true
                }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                    val item = visibleVideos().getOrNull(homeGridIndex)
                    if (item != null) showPlayer(item); return true
                }
            }
        }
        return false
    }

    private fun handleListKey(keyCode: Int, views: List<View>, index: Int, setIndex: (Int) -> Unit): Boolean {
        if (views.isEmpty()) return false
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                val next = (index - 1).coerceIn(0, views.lastIndex); setIndex(next); focusView(views[next]); return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                val next = (index + 1).coerceIn(0, views.lastIndex); setIndex(next); focusView(views[next]); return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> return true
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                views.getOrNull(index)?.performClick(); return true
            }
        }
        return false
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && playerRoot != null &&
            !showingSettings && !showingChannels) {
            showingPlayer = true
        }
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_BACK &&
            (showingSettings || showingChannels || showingPlayer)) {
            onBackPressed()
            return true
        }
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode != KeyEvent.KEYCODE_BACK) {
            if (showingChannels) {
                if (handleListKey(event.keyCode, channelRowViews, channelRowIndex) { channelRowIndex = it }) return true
            } else if (showingSettings) {
                // Let typing work in the Add-channel field.
                if (currentFocus !is EditText &&
                    handleListKey(event.keyCode, settingsControlViews, settingsControlIndex) { settingsControlIndex = it }) return true
            } else if (!showingPlayer) {
                if (handleHomeKey(event.keyCode)) return true
            }
        }
        if (showingPlayer && event.action == KeyEvent.ACTION_DOWN) {
            val moreOpen = playerMorePanel?.visibility == View.VISIBLE
            val controlsOpen = playerControls?.visibility == View.VISIBLE
            if (moreOpen && (event.keyCode == KeyEvent.KEYCODE_DPAD_UP || event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN)) {
                val idx = playerMoreIndex
                val next = if (event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) idx + 1 else idx - 1
                playerMoreIndex = next.coerceIn(0, playerMoreButtons.lastIndex)
                refreshPlayerSelection()
                playerWebView?.clearFocus()
                playerMoreButtons.getOrNull(playerMoreIndex)?.post { playerMoreButtons.getOrNull(playerMoreIndex)?.requestFocusFromTouch() }
                return true
            }
            if (!moreOpen && controlsOpen && playerProgressFocus &&
                (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                val delta = if (event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) 10 else -10
                val duration = if (playerDurationSeconds > 0) playerDurationSeconds else currentVideo?.durationSeconds ?: 0
                playerCurrentSeconds = (playerCurrentSeconds + delta).coerceIn(0, maxOf(duration, 0))
                playerWebView?.evaluateJavascript("nativeSeekTo($playerCurrentSeconds)", null)
                updatePlayerProgress()
                showPlayerFeedback("${durationLabel(playerCurrentSeconds)} / ${durationLabel(duration)}")
                return true
            }
            if (!moreOpen && controlsOpen && event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN && playerProgressFocus) {
                playerProgressFocus = false
                playerControlIndex = 2
                refreshPlayerSelection(); updatePlayerProgress()
                playerControlButtons.getOrNull(2)?.post {
                    playerControlButtons.getOrNull(2)?.requestFocusFromTouch()
                }
                return true
            }
            if (!moreOpen && controlsOpen && event.keyCode == KeyEvent.KEYCODE_DPAD_UP && !playerProgressFocus) {
                playerProgressFocus = true
                refreshPlayerSelection(); updatePlayerProgress()
                playerProgressBar?.post { playerProgressBar?.requestFocusFromTouch() }
                return true
            }
            if (!moreOpen && controlsOpen && !playerProgressFocus &&
                (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                val idx = playerControlIndex
                val next = if (event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) idx + 1 else idx - 1
                playerControlIndex = next.coerceIn(0, playerControlButtons.lastIndex)
                refreshPlayerSelection()
                playerWebView?.clearFocus()
                playerControlButtons.getOrNull(playerControlIndex)?.post { playerControlButtons.getOrNull(playerControlIndex)?.requestFocusFromTouch() }
                return true
            }
            if (moreOpen && (event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER)) {
                playerMoreButtons.getOrNull(playerMoreIndex)?.performClick(); return true
            }
            if (!moreOpen && controlsOpen && (event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER)) {
                if (playerProgressFocus) {
                    togglePlayer()
                    playerPlayButton?.text = if (playerPlaying) "⏸ Pause" else "▶ Play"
                } else {
                    playerControlButtons.getOrNull(playerControlIndex)?.performClick()
                }
                return true
            }
            if (!moreOpen && !controlsOpen) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> {
                        seekPlayer(-10); return true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        seekPlayer(10); return true
                    }
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                        showPlayerControls(); return true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        showPlayerControls(); togglePlayer(); return true
                    }
                    KeyEvent.KEYCODE_MEDIA_PLAY -> {
                        playerPlaying = true
                        playerWebView?.evaluateJavascript("nativePlay()", null)
                        showPlayerFeedback("▶ Play"); return true
                    }
                    KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        playerPlaying = false
                        playerWebView?.evaluateJavascript("nativePause()", null)
                        showPlayerFeedback("⏸ Pause"); return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun refreshPlayerSelection() {
        playerControlButtons.forEachIndexed { i, b ->
            b.isSelected = playerControls?.visibility == View.VISIBLE && !playerProgressFocus && i == playerControlIndex
            b.background = rounded(if (b.isSelected) "#FF0000" else "#272727", 28)
            b.scaleX = if (b.isSelected) 1.08f else 1f; b.scaleY = b.scaleX
        }
        playerMoreButtons.forEachIndexed { i, b ->
            b.isSelected = playerMorePanel?.visibility == View.VISIBLE && i == playerMoreIndex
            b.background = rounded(if (b.isSelected) "#3D3D3D" else "#0F0F0F", 12, if (b.isSelected) "#FFFFFF" else null)
            b.scaleX = if (b.isSelected) 1.03f else 1f; b.scaleY = b.scaleX
            b.contentDescription = (if (b.isSelected) "SELECTED " else "") + (b.tag as? String ?: "")
        }
    }
    private fun updatePlayerProgress() {
        val duration = if (playerDurationSeconds > 0) playerDurationSeconds else currentVideo?.durationSeconds ?: 0
        val fraction = if (duration > 0) {
            (playerCurrentSeconds.toFloat() / duration).coerceIn(0f, 1f)
        } else 0f
        playerProgressBar?.post {
            val width = playerProgressBar?.width ?: 0
            playerProgressFill?.layoutParams = FrameLayout.LayoutParams(
                (width * fraction).toInt().coerceAtLeast(dp(4)), dp(4), Gravity.CENTER_VERTICAL
            )
            playerProgressKnob?.layoutParams = FrameLayout.LayoutParams(
                dp(16), dp(16), Gravity.CENTER_VERTICAL
            ).apply { leftMargin = ((width - dp(16)) * fraction).toInt().coerceAtLeast(0) }
        }
        playerTimeLabel?.text = "${durationLabel(playerCurrentSeconds)} / ${durationLabel(duration)}"
        playerProgressBar?.background = rounded(
            "#00000000", 8, if (playerProgressFocus && playerControls?.visibility == View.VISIBLE) "#FFFFFF" else null
        )
        playerProgressBar?.contentDescription =
            "Playback bar ${durationLabel(playerCurrentSeconds)} of ${durationLabel(duration)}"
        playerProgressBar?.isSelected = playerProgressFocus
    }

    private fun showPlayerControls() {
        playerControlIndex = 2
        playerProgressFocus = true
        playerControls?.visibility = View.VISIBLE
        playerControls?.alpha = 1f
        playerControls?.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        playerControls?.bringToFront()
        playerRoot?.contentDescription = "Player controls open"
        refreshPlayerSelection()
        updatePlayerProgress()
        playerPlayButton?.text = if (playerPlaying) "⏸ Pause" else "▶ Play"
        playerWebView?.clearFocus()
        playerControls?.postDelayed({ playerProgressBar?.requestFocusFromTouch() }, 200)
    }

    private fun hidePlayerControls() {
        playerControls?.visibility = View.GONE
        playerRoot?.requestFocus()
    }

    private fun seekPlayer(seconds: Int) {
        playerWebView?.evaluateJavascript("nativeSeek($seconds)", null)
        showPlayerFeedback(if (seconds > 0) "⏩ +${seconds}s" else "⏪ ${seconds}s")
    }

    private fun togglePlayer() {
        playerPlaying = !playerPlaying
        playerWebView?.evaluateJavascript("nativeToggle()", null)
        showPlayerFeedback(if (playerPlaying) "▶ Play" else "⏸ Pause")
    }

    private fun showPlayerFeedback(text: String) {
        val feedback = playerFeedback ?: return
        feedback.text = text
        feedback.visibility = View.VISIBLE
        feedback.animate().cancel()
        feedback.alpha = 1f
        feedback.animate().alpha(0f).setStartDelay(900).setDuration(500)
            .withEndAction { feedback.visibility = View.INVISIBLE }.start()
    }

    inner class PlayerBridge {
        @JavascriptInterface
        fun onEnded() {
            runOnUiThread {
                if (showingPlayer) {
                    showPlayerControls()
                }
            }
        }

        @JavascriptInterface
        fun onTime(current: Double, duration: Double) {
            runOnUiThread {
                playerCurrentSeconds = current.toInt()
                playerDurationSeconds = duration.toInt()
                updatePlayerProgress()
            }
        }

        @JavascriptInterface
        fun onState(state: Int) {
            runOnUiThread { playerPlaying = state == 1 }
        }
    }

    private fun playerHtml(video: Video): String = """
        <!doctype html><html><head>
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <style>html,body{margin:0;background:#000;height:100%;overflow:hidden}#player{width:100%;height:100%}</style>
        </head><body><div id="player"></div>
        <script src="https://www.youtube.com/iframe_api"></script>
        <script>
        var player;
        function onYouTubeIframeAPIReady(){
          player=new YT.Player('player',{
            videoId:'${video.id}',
            playerVars:{autoplay:1,controls:0,disablekb:1,rel:0,fs:0,playsinline:1,
              iv_load_policy:3,cc_load_policy:0,modestbranding:1},
            events:{
              onReady:function(e){e.target.playVideo();setInterval(function(){if(window.AndroidPlayer&&player.getDuration){AndroidPlayer.onTime(player.getCurrentTime()||0,player.getDuration()||0);}},500);},
              onStateChange:function(e){
                if(window.AndroidPlayer){AndroidPlayer.onState(e.data);}
                if(e.data===YT.PlayerState.ENDED && window.AndroidPlayer){AndroidPlayer.onEnded();}
              }
            }
          });
        }
        function nativeToggle(){if(!player)return;
          if(player.getPlayerState()===YT.PlayerState.PLAYING){player.pauseVideo();}
          else{player.playVideo();}}
        function nativePlay(){if(player)player.playVideo();}
        function nativePause(){if(player)player.pauseVideo();}
        function nativeSeekTo(sec){if(!player)return;player.seekTo(sec,true);player.playVideo();}
        function nativeSeek(sec){if(!player)return;
          var t=Math.max(0,player.getCurrentTime()+sec);
          player.seekTo(t,true);player.playVideo();}
        </script></body></html>
    """.trimIndent()

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (playerRoot != null && (keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
                keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER)) {
            showingPlayer = true
            if (playerControls?.visibility != View.VISIBLE) {
                showPlayerControls()
                return true
            }
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN && !showingPlayer && !showingSettings &&
            !showingChannels && searchResults == null
        ) {
            val recycler = homeRecycler
            val layout = recycler?.layoutManager as? GridLayoutManager
            val lastVisible = layout?.findLastVisibleItemPosition() ?: -1
            val total = videoAdapter?.itemCount ?: 0
            if (total > 0 && lastVisible >= total - 6) loadMoreVideos()
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        imageExecutor.shutdownNow()
        playerWebView?.destroy()
        super.onDestroy()
    }

    // ---------- YouTube Data API v3 ----------

    private fun sortVideos(list: List<Video>): List<Video> {
        var out = list.distinctBy { it.id }
        if (maxDurationMinutes > 0) out = out.filter { it.durationSeconds <= maxDurationMinutes * 60 }
        return when (sortMode) {
            "oldest" -> out.sortedBy { it.publishedAt }
            "az" -> out.sortedBy { it.title.lowercase() }
            "shortest" -> out.sortedBy { it.durationSeconds }
            "longest" -> out.sortedByDescending { it.durationSeconds }
            "channel" -> out.sortedWith(compareBy<Video> { v -> channels.indexOfFirst { it.id == v.channelId }.let { if (it < 0) 999 else it } }.thenByDescending { it.publishedAt })
            "roundrobin" -> {
                val byChannel = out.groupBy { it.channelId }.values.map { it.sortedByDescending { v -> v.publishedAt } }
                val result = mutableListOf<Video>(); var i = 0
                while (result.size < out.size) { for (group in byChannel) if (i < group.size) result += group[i]; i++ }
                result
            }
            "learning" -> out.sortedBy { v ->
                val t = v.title.lowercase()
                when { "phonic" in t || "sound" in t -> 0; "letter" in t || "alphabet" in t -> 1; "number" in t || "count" in t -> 2; "story" in t || "read" in t -> 3; else -> 4 }
            }
            "reversechannel" -> out.sortedWith(compareByDescending<Video> { v -> channels.indexOfFirst { it.id == v.channelId } }.thenByDescending { it.publishedAt })
            "phonics" -> out.sortedWith(compareBy<Video> { if ("phonic" in it.title.lowercase() || "sound" in it.title.lowercase()) 0 else 1 }.thenByDescending { it.publishedAt })
            "stories" -> out.sortedWith(compareBy<Video> { if ("story" in it.title.lowercase() || "read" in it.title.lowercase()) 0 else 1 }.thenByDescending { it.publishedAt })
            "songs" -> out.sortedWith(compareBy<Video> { if ("song" in it.title.lowercase() || "music" in it.title.lowercase() || "sing" in it.title.lowercase()) 0 else 1 }.thenByDescending { it.publishedAt })
            "numbers" -> out.sortedWith(compareBy<Video> { if ("number" in it.title.lowercase() || "count" in it.title.lowercase()) 0 else 1 }.thenByDescending { it.publishedAt })
            "balanced" -> {
                val newest = out.sortedByDescending { it.publishedAt }; val oldest = out.sortedBy { it.publishedAt }
                val result = mutableListOf<Video>(); var i = 0
                while (result.size < out.size) { if (i < newest.size && newest[i] !in result) result += newest[i]; if (i < oldest.size && oldest[i] !in result) result += oldest[i]; i++ }
                result
            }
            "shortburst" -> out.sortedWith(compareBy<Video> { if (it.durationSeconds in 1..600) 0 else 1 }.thenBy { it.durationSeconds })
            "storytime" -> out.sortedWith(compareBy<Video> { if (it.durationSeconds >= 900) 0 else 1 }.thenByDescending { it.durationSeconds })
            "shuffle15" -> out.shuffled(java.util.Random(System.currentTimeMillis() / 900000))
            "shuffle60" -> out.shuffled(java.util.Random(System.currentTimeMillis() / 3600000))
            "shuffle" -> out.shuffled(java.util.Random(java.time.LocalDate.now().toEpochDay()))
            else -> out.sortedByDescending { it.publishedAt }
        }
    }

    private fun startParentSync() {
        thread {
            while (true) {
                try {
                    val url = "https://api.github.com/repos/mohit18lko/kids-english-academy-tv/contents/parent-config.json?t=" + System.currentTimeMillis()
                    val root = JSONObject(httpGet(url))
                    val decoded = String(android.util.Base64.decode(root.optString("content"), android.util.Base64.DEFAULT))
                    val cfg = JSONObject(decoded)
                    val version = cfg.optInt("version", 0)
                    if (version != parentConfigVersion) {
                        parentConfigVersion = version
                        sortMode = cfg.optString("sortMode", "newest")
                        maxDurationMinutes = cfg.optInt("maxDurationMinutes", 0)
                        val arr = cfg.optJSONArray("channels")
                        if (arr != null) {
                            val newChannels = mutableListOf<ChannelDef>()
                            for (i in 0 until arr.length()) {
                                val c = arr.optJSONObject(i) ?: continue
                                newChannels += ChannelDef(c.optString("name"), c.optString("handle"), c.optString("id"))
                            }
                            if (newChannels.isNotEmpty()) {
                                runOnUiThread { channels = newChannels; selectedChannel = -1; saveChannels(); fetchVideos() }
                            }
                        }
                    }
                } catch (e: Exception) { }
                Thread.sleep(15000)
            }
        }
    }

    private fun fetchVideos() {
        val apiKey = BuildConfig.YOUTUBE_API_KEY
        if (apiKey.isBlank()) {
            status = "YouTube API key is missing. Add the YOUTUBE_API_KEY secret in GitHub, then rebuild the app."
            showHome()
            return
        }
        if (channels.isEmpty()) {
            videos = emptyList()
            status = "No channels selected. Tap the gear ⚙ to add a YouTube channel."
            if (!showingSettings) showHome()
            return
        }
        status = "Loading videos…"
        channels.forEach { it.nextPageToken = null; it.hasMore = true }
        thread {
            try {
                val candidates = mutableListOf<Video>()
                for (channel in channels) {
                    if (!resolveChannel(channel, apiKey)) continue
                    candidates += fetchPlaylistVideos(channel, apiKey)
                }
                // Shorts are removed completely: only videos longer than 3 minutes remain.
                val sorted = sortVideos(enrichAndFilter(candidates, apiKey))
                runOnUiThread {
                    videos = sorted
                    status = if (sorted.isEmpty()) "No long videos found from the selected channels." else ""
                    if (!showingPlayer && !showingSettings && !showingChannels) showHome()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    status = "Could not load videos: ${e.message ?: "network error"}"
                    if (!showingPlayer && !showingSettings && !showingChannels) showHome()
                }
            }
        }
    }

    private fun resolveChannel(channel: ChannelDef, apiKey: String): Boolean {
        if (channel.id.isNotBlank() && channel.uploadsPlaylist.isNotBlank()) return true
        val lookup = if (channel.id.isNotBlank()) "id=${enc(channel.id)}"
            else "forHandle=${enc(channel.handle)}"
        val url = "https://www.googleapis.com/youtube/v3/channels" +
            "?part=snippet,contentDetails&$lookup&key=${enc(apiKey)}"
        val items = JSONObject(httpGet(url)).optJSONArray("items") ?: return false
        if (items.length() == 0) return false
        val item = items.getJSONObject(0)
        channel.id = item.optString("id")
        item.optJSONObject("snippet")?.let { snippet ->
            snippet.optString("title").ifBlank { null }?.let { channel.name = it }
            snippet.optString("customUrl").ifBlank { null }?.let { channel.handle = it }
        }
        channel.uploadsPlaylist = item
            .getJSONObject("contentDetails")
            .getJSONObject("relatedPlaylists")
            .optString("uploads")
        return channel.id.isNotBlank() && channel.uploadsPlaylist.isNotBlank()
    }

    private fun fetchPlaylistVideos(channel: ChannelDef, apiKey: String): List<Video> {
        val page = channel.nextPageToken?.let { "&pageToken=${enc(it)}" } ?: ""
        val url = "https://www.googleapis.com/youtube/v3/playlistItems" +
            "?part=snippet&maxResults=24&playlistId=${enc(channel.uploadsPlaylist)}$page&key=${enc(apiKey)}"
        val json = JSONObject(httpGet(url))
        channel.nextPageToken = json.optString("nextPageToken").ifBlank { null }
        channel.hasMore = channel.nextPageToken != null
        val items = json.optJSONArray("items") ?: return emptyList()
        val result = mutableListOf<Video>()
        for (i in 0 until items.length()) {
            val snippet = items.getJSONObject(i).optJSONObject("snippet") ?: continue
            val videoId = snippet.optJSONObject("resourceId")?.optString("videoId").orEmpty()
            val title = snippet.optString("title")
            if (videoId.isBlank() || title.isBlank() || title == "Private video" || title == "Deleted video") continue
            val thumbs = snippet.optJSONObject("thumbnails")
            val thumb = listOf("maxres", "standard", "high", "medium", "default")
                .firstNotNullOfOrNull { thumbs?.optJSONObject(it)?.optString("url")?.ifBlank { null } }
                ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            result += Video(
                id = videoId,
                title = title,
                channel = snippet.optString("channelTitle"),
                publishedAt = snippet.optString("publishedAt"),
                thumbnail = thumb,
                channelId = channel.id
            )
        }
        return result
    }

    private fun loadMoreVideos() {
        if (loadingMore || searchResults != null || channels.isEmpty()) return
        val targets = if (selectedChannel in channels.indices) {
            listOf(channels[selectedChannel])
        } else channels.toList()
        if (targets.none { it.hasMore }) return
        val apiKey = BuildConfig.YOUTUBE_API_KEY
        if (apiKey.isBlank()) return
        loadingMore = true
        loadMoreButton?.text = "Loading more…"
        thread {
            try {
                val candidates = mutableListOf<Video>()
                for (channel in targets) {
                    if (!channel.hasMore) continue
                    if (!resolveChannel(channel, apiKey)) continue
                    candidates += fetchPlaylistVideos(channel, apiKey)
                }
                val more = enrichAndFilter(candidates, apiKey)
                    .sortedByDescending { it.publishedAt }
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    val existingIds = videos.map { it.id }.toSet()
                    val added = more.filter { it.id !in existingIds }
                    videos = videos + added
                    loadingMore = false
                    loadMoreButton?.text = "Load more videos"
                    loadMoreButton?.visibility =
                        if (channels.any { it.hasMore }) View.VISIBLE else View.GONE
                    // Append only; do not rebuild the whole screen.
                    if (!showingPlayer && !showingSettings && selectedChannel == -1) {
                        videoAdapter?.append(added)
                    } else if (!showingPlayer && !showingSettings) {
                        videoAdapter?.submit(visibleVideos())
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    loadingMore = false
                    loadMoreButton?.text = "Load more videos"
                    Toast.makeText(this, "Could not load more videos", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun addChannelFromInput(raw: String) {
        val input = raw.trim()
        if (input.isBlank()) return
        val apiKey = BuildConfig.YOUTUBE_API_KEY
        if (apiKey.isBlank()) {
            settingsMessage = "YouTube API key is missing."
            showSettings()
            return
        }
        settingsMessage = "Adding channel…"
        showSettings()
        thread {
            try {
                val channelId = extractChannelId(input)
                val handle = extractHandle(input)
                val resolvedId = when {
                    channelId != null -> channelId
                    handle != null -> null
                    else -> {
                        val searchUrl = "https://www.googleapis.com/youtube/v3/search" +
                            "?part=snippet&type=channel&maxResults=1&q=${enc(input)}&key=${enc(apiKey)}"
                        val items = JSONObject(httpGet(searchUrl)).optJSONArray("items")
                        if (items == null || items.length() == 0) throw Exception("Channel not found")
                        items.getJSONObject(0).optJSONObject("id")?.optString("channelId")
                            ?.ifBlank { null } ?: throw Exception("Channel not found")
                    }
                }
                val lookup = if (resolvedId != null) "id=${enc(resolvedId)}"
                    else "forHandle=${enc(handle!!)}"
                val url = "https://www.googleapis.com/youtube/v3/channels" +
                    "?part=snippet,contentDetails&$lookup&key=${enc(apiKey)}"
                val items = JSONObject(httpGet(url)).optJSONArray("items")
                if (items == null || items.length() == 0) throw Exception("Channel not found")
                val item = items.getJSONObject(0)
                val snippet = item.optJSONObject("snippet")
                val newChannel = ChannelDef(
                    name = snippet?.optString("title")?.ifBlank { null } ?: input,
                    handle = snippet?.optString("customUrl")?.ifBlank { null } ?: (handle ?: ""),
                    id = item.optString("id"),
                    uploadsPlaylist = item.getJSONObject("contentDetails")
                        .getJSONObject("relatedPlaylists").optString("uploads")
                )
                runOnUiThread {
                    if (channels.any { it.id == newChannel.id && it.id.isNotBlank() }) {
                        settingsMessage = "${newChannel.name} is already selected."
                    } else {
                        channels.add(newChannel)
                        saveChannels()
                        selectedChannel = -1
                        searchResults = null
                        settingsMessage = "Added ${newChannel.name}. Videos will now come from selected channels only."
                        fetchVideos()
                    }
                    showSettings()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    settingsMessage = "Could not add channel: ${e.message ?: "check the handle/link"}"
                    showSettings()
                }
            }
        }
    }

    private fun enrichAndFilter(candidates: List<Video>, apiKey: String): List<Video> {
        if (candidates.isEmpty()) return emptyList()
        val details = mutableMapOf<String, Pair<Int, Boolean>>()
        candidates.map { it.id }.distinct().chunked(50).forEach { ids ->
            val url = "https://www.googleapis.com/youtube/v3/videos" +
                "?part=contentDetails,status&maxResults=50&id=${enc(ids.joinToString(","))}&key=${enc(apiKey)}"
            val items = JSONObject(httpGet(url)).optJSONArray("items") ?: return@forEach
            for (i in 0 until items.length()) {
                val item = items.getJSONObject(i)
                val duration = parseDurationSeconds(
                    item.optJSONObject("contentDetails")?.optString("duration").orEmpty()
                )
                val embeddable = item.optJSONObject("status")?.optBoolean("embeddable", true) ?: true
                details[item.optString("id")] = duration to embeddable
            }
        }
        return candidates.mapNotNull { video ->
            val (duration, embeddable) = details[video.id] ?: return@mapNotNull null
            if (!embeddable || !isNonShort(duration, video.title)) null
            else video.copy(durationSeconds = duration)
        }
    }

    private fun searchVideos(rawQuery: String) {
        val q = rawQuery.trim()
        query = q
        if (q.isBlank()) {
            searchResults = null
            status = ""
            showHome()
            return
        }
        val apiKey = BuildConfig.YOUTUBE_API_KEY
        if (apiKey.isBlank()) {
            status = "YouTube API key is missing."
            showHome()
            return
        }
        status = "Searching selected channels for “$q”…"
        showHome()
        thread {
            try {
                val perChannel = mutableListOf<List<Video>>()
                for (channel in channels) {
                    if (!resolveChannel(channel, apiKey)) continue
                    // channelId restricts every search request to one of the given 6 channels.
                    val url = "https://www.googleapis.com/youtube/v3/search" +
                        "?part=snippet&type=video&maxResults=15&order=relevance&safeSearch=strict" +
                        "&channelId=${enc(channel.id)}&q=${enc(q)}&key=${enc(apiKey)}"
                    val items = JSONObject(httpGet(url)).optJSONArray("items") ?: continue
                    val found = mutableListOf<Video>()
                    for (i in 0 until items.length()) {
                        val item = items.getJSONObject(i)
                        val videoId = item.optJSONObject("id")?.optString("videoId").orEmpty()
                        val snippet = item.optJSONObject("snippet") ?: continue
                        val title = snippet.optString("title")
                        if (videoId.isBlank() || title.isBlank()) continue
                        val thumbs = snippet.optJSONObject("thumbnails")
                        val thumb = listOf("maxres", "standard", "high", "medium", "default")
                            .firstNotNullOfOrNull { thumbs?.optJSONObject(it)?.optString("url")?.ifBlank { null } }
                            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                        found += Video(
                            id = videoId,
                            title = title,
                            channel = snippet.optString("channelTitle"),
                            publishedAt = snippet.optString("publishedAt"),
                            thumbnail = thumb,
                            channelId = channel.id
                        )
                    }
                    perChannel += enrichAndFilter(found, apiKey)
                }
                // Interleave channels so one channel does not fill the whole first screen.
                val merged = mutableListOf<Video>()
                var index = 0
                while (perChannel.any { index < it.size }) {
                    perChannel.forEach { if (index < it.size) merged += it[index] }
                    index++
                }
                runOnUiThread {
                    searchResults = merged.distinctBy { it.id }
                    status = if (searchResults.isNullOrEmpty()) {
                        "No long videos found for “$q” in the selected channels."
                    } else ""
                    if (!showingPlayer && !showingSettings && !showingChannels) showHome()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    status = "Search failed: ${e.message ?: "network error"}"
                    if (!showingPlayer && !showingSettings && !showingChannels) showHome()
                }
            }
        }
    }

    private fun httpGet(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 15000
        conn.setRequestProperty("Accept", "application/json")
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        val body = BufferedReader(InputStreamReader(stream)).use { it.readText() }
        if (conn.responseCode !in 200..299) {
            val message = try {
                JSONObject(body).getJSONObject("error").optString("message")
            } catch (e: Exception) {
                "HTTP ${conn.responseCode}"
            }
            throw IllegalStateException(message.ifBlank { "HTTP ${conn.responseCode}" })
        }
        return body
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    // ---------- UI helpers (YouTube TV style) ----------

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun rounded(color: String, radius: Int, stroke: String? = null): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radius).toFloat()
            setColor(Color.parseColor(color))
            if (stroke != null) setStroke(dp(3), Color.parseColor(stroke))
        }

    private fun label(text: String, size: Float, color: String = "#FFFFFF", bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(Color.parseColor(color))
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun avatar(name: String, sizeDp: Int = 40): TextView {
        val colors = listOf("#FF0000", "#065FD4", "#0F9D58", "#F9AB00", "#A142F4", "#E8710A", "#00838F")
        val color = colors[(name.hashCode() and 0x7fffffff) % colors.size]
        return label(name.trim().firstOrNull()?.uppercase() ?: "?", (sizeDp * 0.45f), "#FFFFFF", true).apply {
            gravity = Gravity.CENTER
            background = rounded(color, sizeDp / 2)
            layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        }
    }

    private fun durationLabel(seconds: Int): String {
        if (seconds <= 0) return ""
        val h = seconds / 3600; val m = (seconds % 3600) / 60; val sec = seconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
    }

    private fun focusable(view: View, normal: String, focused: String, radius: Int = 12) {
        view.isFocusable = true
        view.isFocusableInTouchMode = true
        view.background = rounded(normal, radius)
        view.setOnFocusChangeListener { v, hasFocus ->
            v.background = rounded(if (hasFocus) focused else normal, radius, if (hasFocus) "#FFFFFF" else null)
            v.scaleX = if (hasFocus) 1.04f else 1f
            v.scaleY = if (hasFocus) 1.04f else 1f
        }
    }

    private fun railButton(text: String, selected: Boolean = false, desc: String = text, action: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            contentDescription = desc
            textSize = 18f
            isAllCaps = false
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setTextColor(Color.WHITE)
            setPadding(dp(18), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56)
            ).apply { setMargins(dp(8), dp(4), dp(8), dp(4)) }
            focusable(this, if (selected) "#272727" else "#0F0F0F", "#3D3D3D", 10)
            setOnClickListener { action() }
        }

    private fun loadImage(imageView: ImageView, url: String) {
        imageView.tag = url
        imageView.setImageBitmap(null)
        imageCache.get(url)?.let {
            imageView.setImageBitmap(it)
            return
        }
        imageExecutor.execute {
            try {
                val bytes = URL(url).openStream().use { it.readBytes() }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (bounds.outWidth / sample > 640 || bounds.outHeight / sample > 360) sample *= 2
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                if (bitmap != null) {
                    imageCache.put(url, bitmap)
                    mainHandler.post {
                        if (!isDestroyed && imageView.tag == url) imageView.setImageBitmap(bitmap)
                    }
                }
            } catch (e: Exception) {
                // Leave the dark placeholder if a thumbnail cannot load.
            }
        }
    }

    private fun prettyDate(iso: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            parser.timeZone = TimeZone.getTimeZone("UTC")
            val date = parser.parse(iso) ?: return ""
            SimpleDateFormat("MMM d, yyyy", Locale.US).format(date)
        } catch (e: Exception) {
            ""
        }
    }

    private fun visibleVideos(): List<Video> {
        var list = searchResults ?: videos
        if (selectedChannel in channels.indices) {
            val channel = channels[selectedChannel]
            list = if (channel.id.isNotBlank()) {
                list.filter { it.channelId == channel.id }
            } else {
                list.filter { it.channel.equals(channel.name, ignoreCase = true) }
            }
        }
        return list
    }

    // ---------- Screens ----------

    private fun showHome() {
        showingPlayer = false
        playerRoot = null
        showingChannels = false
        showingSettings = false
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
        currentVideo = null
        val portrait = isPortrait()
        val root = LinearLayout(this).apply {
            orientation = if (portrait) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#0F0F0F"))
        }

        // Left rail, like YouTube on TV. Compact on phone landscape.
        val compactRail = !isTelevision() && !portrait
        val rail = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(if (compactRail) 6 else 16), dp(16), dp(6), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                dp(if (compactRail) 82 else 250), ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val logoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, 0, dp(20))
        }
        logoRow.addView(label("▶", 20f, "#FFFFFF", true).apply {
            gravity = Gravity.CENTER
            background = rounded("#FF0000", 8)
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(32))
        })
        if (!compactRail) logoRow.addView(label(" Kids English", 19f, "#FFFFFF", true))
        rail.addView(logoRow)
        val railButtons = mutableListOf<Button>()
        fun addRail(button: Button) { railButtons += button; rail.addView(button) }
        addRail(railButton(if (compactRail) "⌕" else "⌕   Search", desc = "Search") {
            homeZone = "search"
            homeSearchField?.isFocusable = true
            homeSearchField?.isFocusableInTouchMode = true
            homeSearchField?.requestFocusFromTouch()
        })
        addRail(railButton(if (compactRail) "⌂" else "⌂   Home", selectedChannel == -1, "Home") {
            selectedChannel = -1
            query = ""
            searchResults = null
            status = ""
            showHome()
        })
        addRail(railButton(if (compactRail) "▦" else "▦   Subscriptions", desc = "Channels") {
            showChannels()
        })
        addRail(railButton(if (compactRail) "⚙" else "⚙   Settings", desc = "Settings") { showSettings() })
        if (!compactRail && channels.isNotEmpty()) {
            rail.addView(label("Subscriptions", 15f, "#AAAAAA", true).apply {
                setPadding(dp(18), dp(22), 0, dp(8))
            })
            channels.forEachIndexed { index, channel ->
                val button = railButton(
                    "${channel.name.firstOrNull() ?: '?'}   ${channel.name}",
                    selectedChannel == index, channel.name
                ) {
                    selectedChannel = index
                    showHome()
                }
                button.textSize = 15f
                button.layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(48)
                ).apply { setMargins(dp(8), dp(2), dp(8), dp(2)) }
                addRail(button)
            }
        }
        homeRailButtons = railButtons
        railButtons.forEachIndexed { index, button ->
            val existing = button.onFocusChangeListener
            button.setOnFocusChangeListener { v, hasFocus ->
                existing?.onFocusChange(v, hasFocus)
                if (hasFocus) { homeZone = "rail"; homeRailIndex = index }
            }
        }
        if (!portrait) root.addView(rail)

        // Main column.
        val main = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            // In portrait the root is vertical, so main must be full-width (not width 0).
            layoutParams = if (portrait) {
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            } else {
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            }
            setPadding(dp(12), dp(16), dp(16), dp(16))
        }

        if (portrait) {
            val topBar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(4), 0, 0, dp(12))
            }
            topBar.addView(label("▶", 18f, "#FFFFFF", true).apply {
                gravity = Gravity.CENTER
                background = rounded("#FF0000", 8)
                layoutParams = LinearLayout.LayoutParams(dp(42), dp(30))
            })
            topBar.addView(label(" Kids English", 19f, "#FFFFFF", true).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            topBar.addView(Button(this).apply {
                text = "Channels"
                textSize = 16f
                isAllCaps = false
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(dp(118), dp(46))
                focusable(this, "#272727", "#3D3D3D", 23)
                setOnClickListener { showChannels() }
            })
            topBar.addView(Button(this).apply {
                text = "⚙"
                textSize = 22f
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(dp(52), dp(46)).apply {
                    setMargins(dp(8), 0, 0, 0)
                }
                focusable(this, "#272727", "#3D3D3D", 23)
                setOnClickListener { showSettings() }
            })
            main.addView(topBar)
        }

        // Search bar, like YouTube.
        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val searchField = EditText(this).apply {
            hint = "Search"
            setText(query)
            textSize = 18f
            isSingleLine = true
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#AAAAAA"))
            setPadding(dp(22), dp(10), dp(22), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, dp(52), 1f)
            background = rounded("#121212", 26, "#303030")
            isFocusable = false
            isFocusableInTouchMode = false
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                    searchVideos(text.toString())
                    true
                } else false
            }
        }
        homeSearchField = searchField
        searchField.setOnFocusChangeListener { _, hasFocus -> if (hasFocus) homeZone = "search" }
        searchRow.addView(searchField)
        searchRow.addView(Button(this).apply {
            text = "⌕"
            textSize = 22f
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(dp(76), dp(52)).apply {
                setMargins(dp(8), 0, dp(16), 0)
            }
            focusable(this, "#222222", "#3D3D3D", 26)
            setOnClickListener { searchVideos(searchField.text.toString()) }
        })
        searchRow.addView(Button(this).apply {
            text = "🎤"
            textSize = 20f
            contentDescription = "Voice search"
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(dp(52), dp(52))
            focusable(this, "#181818", "#3D3D3D", 26)
            setOnClickListener { startVoiceSearch() }
        })
        searchRow.addView(avatar("Kids English", 44).apply {
            (layoutParams as LinearLayout.LayoutParams).setMargins(dp(14), 0, dp(4), 0)
        })
        main.addView(searchRow)

        // YouTube filter chips: All + only the selected channels.
        val chipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(0, dp(14), 0, dp(6))
        }
        val chips = mutableListOf<Button>()
        fun chip(text: String, selected: Boolean, action: () -> Unit): Button = Button(this).apply {
            this.text = text
            contentDescription = text
            textSize = 13f
            isAllCaps = false
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(if (selected) Color.BLACK else Color.WHITE)
            setPadding(dp(12), 0, dp(12), 0)
            minWidth = dp(72)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)
            ).apply { setMargins(0, 0, dp(10), 0) }
            focusable(this, if (selected) "#FFFFFF" else "#272727", if (selected) "#FFFFFF" else "#3D3D3D", 10)
            setOnClickListener { action() }
            chips += this
            chipRow.addView(this)
        }
        chip("All videos", selectedChannel == -1) { selectedChannel = -1; showHome() }
        channels.forEachIndexed { index, channel ->
            chip(channel.name, selectedChannel == index) { selectedChannel = index; showHome() }
        }
        chips.forEach { it.id = View.generateViewId() }
        chips.forEachIndexed { index, button ->
            button.nextFocusLeftId = chips.getOrNull(index - 1)?.id ?: button.id
            button.nextFocusRightId = chips.getOrNull(index + 1)?.id ?: button.id
            button.nextFocusUpId = searchField.id
        }
        homeChipButtons = chips
        chips.forEachIndexed { index, button ->
            val existing = button.onFocusChangeListener
            button.setOnFocusChangeListener { v, hasFocus ->
                existing?.onFocusChange(v, hasFocus)
                if (hasFocus) { homeZone = "chips"; homeChipIndex = index }
            }
        }
        main.addView(chipRow)

        if (status.isNotBlank()) {
            main.addView(label(status, 20f, "#AAAAAA").apply {
                gravity = Gravity.CENTER
                setPadding(dp(24), dp(16), dp(24), dp(8))
            })
        }

        // Lightweight recycled grid, like YouTube. Only visible cards exist.
        val columns = when {
            portrait -> 1
            isTelevision() -> 4
            else -> 2
        }
        val adapter = VideoAdapter(visibleVideos().toMutableList())
        videoAdapter = adapter
        val recycler = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@MainActivity, columns)
            this.adapter = adapter
            setHasFixedSize(false)
            itemAnimator = null
            setPadding(0, dp(8), 0, dp(8))
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                    if (dy <= 0) return
                    val layout = rv.layoutManager as? GridLayoutManager ?: return
                    if (layout.findLastVisibleItemPosition() >= adapter.itemCount - 6) {
                        loadMoreVideos()
                    }
                }
            })
        }
        homeRecycler = recycler
        main.addView(recycler)
        val moreButton = Button(this).apply {
            text = if (loadingMore) "Loading more…" else "Load more videos"
            textSize = 16f
            isAllCaps = false
            setTextColor(Color.WHITE)
            visibility = if (searchResults == null && channels.any { it.hasMore }) {
                View.VISIBLE
            } else View.GONE
            layoutParams = LinearLayout.LayoutParams(dp(300), dp(50)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                setMargins(0, dp(4), 0, dp(4))
            }
            focusable(this, "#272727", "#3D3D3D", 25)
            setOnClickListener { loadMoreVideos() }
        }
        loadMoreButton = moreButton
        main.addView(moreButton)
        root.addView(main)
        // Explicit D-pad chain so focus never gets trapped in Subscriptions.
        homeRailButtons.forEach { it.id = View.generateViewId() }
        searchField.id = View.generateViewId()
        recycler.id = View.generateViewId()
        homeRailButtons.forEachIndexed { index, button ->
            button.nextFocusUpId = homeRailButtons.getOrNull(index - 1)?.id ?: button.id
            button.nextFocusDownId = homeRailButtons.getOrNull(index + 1)?.id ?: button.id
            button.nextFocusRightId = recycler.id
            button.nextFocusLeftId = button.id
        }
        searchField.nextFocusLeftId = homeRailButtons.getOrNull(1)?.id ?: searchField.id
        searchField.nextFocusDownId = recycler.id
        setContentView(root)
        if (true) {
            homeZone = "grid"
            homeGridIndex = 0
            homeRailIndex = 1
            homeChipIndex = selectedChannel + 1
            homeNavTouched = false
            recycler.postDelayed({ if (!homeNavTouched) focusGrid(0) }, 800)
            recycler.postDelayed({ if (!homeNavTouched) focusGrid(0) }, 2200)
            recycler.postDelayed({ if (!homeNavTouched) focusGrid(0) }, 4000)
        }
    }

    private inner class VideoAdapter(
        private val items: MutableList<Video>
    ) : RecyclerView.Adapter<VideoAdapter.Holder>() {
        inner class Holder(
            val card: LinearLayout,
            val thumb: ImageView,
            val title: TextView,
            val meta: TextView,
            val badge: TextView,
            val avatarView: TextView
        ) : RecyclerView.ViewHolder(card)

        fun submit(newItems: List<Video>) {
            items.clear()
            items.addAll(newItems)
            notifyDataSetChanged()
        }

        fun append(newItems: List<Video>) {
            if (newItems.isEmpty()) return
            val start = items.size
            items.addAll(newItems)
            notifyItemRangeInserted(start, newItems.size)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val thumb = ImageView(this@MainActivity).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(Color.parseColor("#272727"))
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: android.graphics.Outline) {
                        outline.setRoundRect(0, 0, view.width, view.height, dp(12).toFloat())
                    }
                }
                clipToOutline = true
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(if (isPortrait()) 210 else 132)
                )
            }
            val badge = label("", 12f, "#FFFFFF", true).apply {
                setPadding(dp(6), dp(2), dp(6), dp(2))
                background = rounded("#CC000000", 6)
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM or Gravity.END
                ).apply { setMargins(0, 0, dp(8), dp(8)) }
            }
            val thumbWrap = FrameLayout(this@MainActivity).apply {
                addView(thumb)
                addView(badge)
            }
            val title = label("", 15f, "#FFFFFF", true).apply {
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }
            val meta = label("", 13f, "#AAAAAA").apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val avatarView = avatar("?", 36)
            val textCol = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(title)
                addView(meta)
            }
            val below = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(10), 0, 0)
                addView(avatarView)
                addView(textCol)
            }
            val card = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(6), dp(6), dp(6), dp(10))
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(dp(6), dp(6), dp(6), dp(10)) }
                isClickable = true
                focusable(this, "#0F0F0F", "#272727", 14)
                addView(thumbWrap)
                addView(below)
            }
            return Holder(card, thumb, title, meta, badge, avatarView)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val video = items[position]
            holder.card.tag = video.id
            holder.card.contentDescription = video.title
            holder.title.text = video.title
            holder.meta.text = "${video.channel}  •  ${prettyDate(video.publishedAt)}"
            holder.badge.text = durationLabel(video.durationSeconds)
            holder.badge.visibility = if (video.durationSeconds > 0) View.VISIBLE else View.GONE
            val fresh = avatar(video.channel, 36)
            holder.avatarView.text = fresh.text
            holder.avatarView.background = fresh.background
            holder.card.setOnClickListener { showPlayer(video) }
            val cardExisting = holder.card.onFocusChangeListener
            holder.card.setOnFocusChangeListener { v, hasFocus ->
                cardExisting?.onFocusChange(v, hasFocus)
                if (hasFocus) { homeZone = "grid"; homeGridIndex = position }
            }
            val cols = if (isTelevision()) 4 else if (isPortrait()) 1 else 2
            if (position % cols == 0) {
                homeRailButtons.getOrNull(1)?.let { holder.card.nextFocusLeftId = it.id }
            }
            if (position < cols) {
                homeSearchField?.let { holder.card.nextFocusUpId = it.id }
            }
            loadImage(holder.thumb, video.thumbnail)
        }

        override fun getItemCount(): Int = items.size
    }

    private fun findFirstFocusable(parent: ViewGroup): View? {
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            if (child.isFocusable && child.isClickable) return child
            if (child is ViewGroup) findFirstFocusable(child)?.let { return it }
        }
        return null
    }

    private fun showSettings() {
        showingSettings = true
        showingChannels = false
        showingPlayer = false
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F0F0F"))
            setPadding(dp(28), dp(24), dp(28), dp(24))
        }
        column.addView(label("Settings", 32f, "#FFFFFF", true))
        column.addView(label(
            "Videos and search come only from selected channels below. Add a channel by @handle, YouTube channel link, channel ID, or channel name.",
            16f, "#AAAAAA"
        ).apply { setPadding(0, dp(10), 0, dp(18)) })
        if (settingsMessage.isNotBlank()) {
            column.addView(label(settingsMessage, 16f, "#FFFFFF").apply {
                setPadding(0, 0, 0, dp(14))
            })
        }
        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val input = EditText(this).apply {
            hint = "@handle, channel link, or name"
            textSize = 18f
            isSingleLine = true
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#AAAAAA"))
            setPadding(dp(20), dp(10), dp(20), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, dp(56), 1f)
            background = rounded("#121212", 28, "#303030")
            isFocusable = true
                isFocusableInTouchMode = true
            isFocusableInTouchMode = true
            imeOptions = EditorInfo.IME_ACTION_DONE
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    addChannelFromInput(text.toString())
                    true
                } else false
            }
        }
        inputRow.addView(input)
        inputRow.addView(Button(this).apply {
            text = "Add channel"
            textSize = 17f
            isAllCaps = false
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(dp(170), dp(56)).apply {
                setMargins(dp(10), 0, 0, 0)
            }
            focusable(this, "#272727", "#3D3D3D", 28)
            setOnClickListener { addChannelFromInput(input.text.toString()) }
        })
        column.addView(inputRow)
        column.addView(label("Selected channels (${channels.size}) — videos only from these", 22f, "#FFFFFF", true).apply {
            setPadding(0, dp(26), 0, dp(10))
        })
        if (channels.isEmpty()) {
            column.addView(label("No channels selected.", 17f, "#AAAAAA"))
        }
        channels.toList().forEach { channel ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(8), dp(8), dp(8))
                background = rounded("#1A1A1A", 14)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, dp(5), 0, dp(5)) }
            }
            row.addView(avatar(channel.name, 52))
            row.addView(label(
                "  ${channel.name}\n  ${channel.handle}  •  Selected", 17f, "#FFFFFF", true
            ).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(Button(this).apply {
                text = "Remove"
                textSize = 16f
                isAllCaps = false
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(dp(130), dp(50))
                focusable(this, "#3D1F1F", "#5A2A2A", 25)
                setOnClickListener {
                    channels.remove(channel)
                    saveChannels()
                    selectedChannel = -1
                    searchResults = null
                    videos = videos.filter { it.channelId != channel.id }
                    settingsMessage = "Removed ${channel.name}."
                    fetchVideos()
                    showSettings()
                }
            })
            column.addView(row)
        }
        column.addView(Button(this).apply {
            text = "Remove all channels"
            textSize = 17f
            isAllCaps = false
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(dp(360), dp(56)).apply {
                setMargins(0, dp(22), 0, dp(10))
            }
            focusable(this, "#3D1F1F", "#5A2A2A", 28)
            setOnClickListener {
                channels.clear()
                saveChannels()
                selectedChannel = -1
                searchResults = null
                videos = emptyList()
                settingsMessage = "All channels removed."
                showSettings()
            }
        })
        column.addView(Button(this).apply {
            text = "Reset to default channels"
            textSize = 17f
            isAllCaps = false
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(dp(360), dp(56)).apply {
                setMargins(0, dp(22), 0, dp(10))
            }
            focusable(this, "#272727", "#3D3D3D", 28)
            setOnClickListener {
                channels = defaultChannels()
                saveChannels()
                selectedChannel = -1
                searchResults = null
                settingsMessage = "Default channels restored."
                fetchVideos()
                showSettings()
            }
        })
        column.addView(Button(this).apply {
            text = "Done"
            textSize = 17f
            isAllCaps = false
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(dp(180), dp(56))
            focusable(this, "#272727", "#3D3D3D", 28)
            setOnClickListener { showHome() }
        })
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0F0F0F"))
            isFocusable = false
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            addView(column)
        })
        // Explicit Up/Down chain through every Settings control.
        val settingsControls = mutableListOf<View>()
        fun collect(view: View) {
            if (view.isFocusable && view is Button) settingsControls += view
            if (view is ViewGroup) for (i in 0 until view.childCount) collect(view.getChildAt(i))
        }
        collect(column)
        settingsControls.forEach { it.id = View.generateViewId() }
        settingsControls.forEachIndexed { index, control ->
            control.nextFocusUpId = settingsControls.getOrNull(index - 1)?.id ?: control.id
            control.nextFocusDownId = settingsControls.getOrNull(index + 1)?.id ?: control.id
            control.nextFocusLeftId = control.id
            control.nextFocusRightId = control.id
        }
        settingsControlViews = settingsControls
        settingsControlIndex = settingsControls.indexOfFirst {
            (it as? Button)?.text == "Remove"
        }.takeIf { it >= 0 } ?: settingsControls.lastIndex
        column.post {
            settingsControls.getOrNull(settingsControlIndex)?.requestFocusFromTouch()
        }
    }

    private fun showChannels() {
        showingChannels = true
        showingPlayer = false
        showingSettings = false
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F0F0F"))
            setPadding(dp(48), dp(32), dp(48), dp(32))
        }
        column.addView(label("Subscriptions", 32f, "#FFFFFF", true))
        column.addView(label(
            "Only videos from these selected channels appear in Home and Search. Manage them in Settings.",
            16f, "#AAAAAA"
        ).apply { setPadding(0, dp(8), 0, dp(20)) })
        val rows = mutableListOf<View>()
        fun channelRow(name: String, sub: String, selected: Boolean, action: () -> Unit): View {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                contentDescription = name
                setPadding(dp(18), dp(10), dp(18), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(76)
                ).apply { setMargins(0, dp(4), 0, dp(4)) }
                focusable(this, if (selected) "#272727" else "#0F0F0F", "#3D3D3D", 14)
                setOnClickListener { action() }
            }
            row.addView(avatar(name, 56))
            val texts = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                addView(label(name, 19f, "#FFFFFF", true).apply {
                    maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                })
                addView(label(sub, 14f, "#AAAAAA").apply {
                    maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                })
            }
            row.addView(texts)
            row.addView(label(if (selected) "✓ Selected" else "›", 16f, "#FFFFFF", true).apply {
                setPadding(dp(16), dp(8), dp(16), dp(8))
                background = rounded(if (selected) "#272727" else "#0F0F0F", 20)
            })
            rows += row
            column.addView(row)
            return row
        }
        channelRow("All channels", "Videos from every selected channel", selectedChannel == -1) {
            selectedChannel = -1
            showHome()
        }
        channels.forEachIndexed { index, channel ->
            channelRow(channel.name, channel.handle.ifBlank { "Selected channel" }, selectedChannel == index) {
                selectedChannel = index
                showHome()
            }
        }
        if (channels.isEmpty()) {
            column.addView(label("No channels selected. Add channels in Settings.", 17f, "#AAAAAA"))
        }
        rows.forEach { it.id = View.generateViewId() }
        rows.forEachIndexed { index, row ->
            row.nextFocusUpId = rows.getOrNull(index - 1)?.id ?: row.id
            row.nextFocusDownId = rows.getOrNull(index + 1)?.id ?: row.id
            row.nextFocusLeftId = row.id
            row.nextFocusRightId = row.id
        }
        channelRowViews = rows
        channelRowIndex = 0
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0F0F0F"))
            isFocusable = false
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            addView(column)
        })
        window.decorView.postDelayed({ rows.firstOrNull()?.requestFocusFromTouch() }, 400)
    }

    private fun showPlayer(video: Video) {
        showingPlayer = true
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        (getSystemService(INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager)
            ?.hideSoftInputFromWindow(window.decorView.windowToken, 0)
        showingChannels = false
        showingSettings = false
        currentVideo = video
        if (isTelevision() || !isPortrait()) {
            // Landscape playback is always fullscreen, with no Up next section.
            window.decorView.systemUiVisibility =
View.SYSTEM_UI_FLAG_FULLSCREEN
            val webView = WebView(this).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(Color.BLACK)
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                settings.userAgentString =
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"
                webChromeClient = WebChromeClient()
                webViewClient = WebViewClient()
                addJavascriptInterface(PlayerBridge(), "AndroidPlayer")
                loadDataWithBaseURL("https://www.youtube-nocookie.com", playerHtml(video), "text/html", "UTF-8", null)
                isFocusable = false
                isFocusableInTouchMode = false
            }
            playerWebView = webView
            playerPlaying = true
            val feedback = label("", 34f, "#FFFFFF", true).apply {
                gravity = android.view.Gravity.CENTER
                setBackgroundColor(Color.parseColor("#AA000000"))
                setPadding(dp(28), dp(14), dp(28), dp(14))
                visibility = View.INVISIBLE
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    android.view.Gravity.CENTER
                )
            }
            playerFeedback = feedback
            fun controlButton(text: String, action: () -> Unit) = Button(this).apply {
                this.text = text
                contentDescription = text
                textSize = 14f
                isAllCaps = false
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(dp(118), dp(56)).apply {
                    setMargins(dp(6), dp(6), dp(6), dp(6))
                }
                focusable(this, "#272727", "#FF0000", 28)
                setOnClickListener { action() }
            }
            val morePanel = ScrollView(this).apply {
                isFocusable = false
                descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
                visibility = View.GONE
                setBackgroundColor(Color.parseColor("#E60F0F0F"))
                layoutParams = FrameLayout.LayoutParams(dp(460), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END)
            }
            val moreColumn = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(20), dp(20), dp(20))
            }
            moreColumn.addView(label("More videos", 26f, "#FFFFFF", true).apply {
                setPadding(dp(8), 0, 0, dp(14))
            })
            val moreButtons = mutableListOf<View>()
            visibleVideos().filter { it.id != video.id }.take(30).forEach { item ->
                val thumb = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setBackgroundColor(Color.parseColor("#272727"))
                    outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(view: View, outline: android.graphics.Outline) {
                            outline.setRoundRect(0, 0, view.width, view.height, dp(10).toFloat())
                        }
                    }
                    clipToOutline = true
                    layoutParams = LinearLayout.LayoutParams(dp(168), dp(94))
                }
                loadImage(thumb, item.thumbnail)
                val texts = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(4), 0, 0)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    addView(label(item.title, 16f, "#FFFFFF", true).apply {
                        maxLines = 2; ellipsize = TextUtils.TruncateAt.END
                    })
                    addView(label("${item.channel}  •  ${prettyDate(item.publishedAt)}", 13f, "#AAAAAA").apply {
                        maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                        setPadding(0, dp(6), 0, 0)
                    })
                }
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    isClickable = true
                    tag = item.title
                    contentDescription = item.title
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { setMargins(0, dp(4), 0, dp(4)) }
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                    focusable(this, "#0F0F0F", "#272727", 12)
                    setOnClickListener { showPlayer(item) }
                    addView(thumb)
                    addView(texts)
                }
                moreButtons += row
                moreColumn.addView(row)
            }
            moreButtons.forEach { it.id = View.generateViewId() }
            moreButtons.forEachIndexed { index, button ->
                button.nextFocusUpId = moreButtons.getOrNull(index - 1)?.id ?: button.id
                button.nextFocusDownId = moreButtons.getOrNull(index + 1)?.id ?: button.id
                button.nextFocusLeftId = button.id
                button.nextFocusRightId = button.id
            }
            morePanel.addView(moreColumn)
            playerMorePanel = morePanel
            playerMoreButtons = moreButtons

            val controls = LinearLayout(this).apply {
                visibility = View.GONE
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.parseColor("#B3000000"))
                setPadding(dp(48), dp(22), dp(48), dp(26))
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                )
            }
            controls.addView(label(video.title, 24f, "#FFFFFF", true).apply {
                maxLines = 2; ellipsize = TextUtils.TruncateAt.END
            })
            val channelRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(12), 0, dp(16))
                addView(avatar(video.channel, 44))
                addView(label("  ${video.channel}", 17f, "#FFFFFF", true))
                addView(label("   ✓ Selected channel", 14f, "#AAAAAA"))
            }
            controls.addView(channelRow)
            val progressFill = View(this).apply {
                setBackgroundColor(Color.parseColor("#FF0000"))
                layoutParams = FrameLayout.LayoutParams(dp(4), dp(4), Gravity.CENTER_VERTICAL)
            }
            val progressKnob = View(this).apply {
                background = rounded("#FF0000", 8)
                layoutParams = FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER_VERTICAL)
            }
            val progress = FrameLayout(this).apply {
                isFocusable = true
                isFocusableInTouchMode = true
contentDescription = "Playback bar"
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(28)
                ).apply { setMargins(0, 0, 0, dp(6)) }
                addView(View(this@MainActivity).apply {
                    setBackgroundColor(Color.parseColor("#666666"))
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(4), Gravity.CENTER_VERTICAL
                    )
                })
                addView(progressFill)
                addView(progressKnob)
            }
            playerProgressBar = progress
            playerProgressFill = progressFill
            playerProgressKnob = progressKnob
            playerCurrentSeconds = 0
            playerDurationSeconds = video.durationSeconds
            controls.addView(progress)
            val timeLabel = label("0:00 / ${durationLabel(video.durationSeconds)}", 15f, "#FFFFFF")
            playerTimeLabel = timeLabel
            controls.addView(timeLabel)
            val controlsRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            controls.addView(controlsRow)
            lateinit var playButton: Button
            playButton = controlButton("⏸ Pause") {
                togglePlayer()
                playButton.text = if (playerPlaying) "⏸ Pause" else "▶ Play"
                playButton.contentDescription = playButton.text
            }
            playerPlayButton = playButton
            val controlButtons = listOf(
                controlButton("⌂ Home") {
                    playerWebView?.destroy(); playerWebView = null
                    showingPlayer = false; showHome()
                },
                controlButton("⏪ -10s") { seekPlayer(-10) },
                playButton,
                controlButton("+10s ⏩") { seekPlayer(10) },
                controlButton("More videos") {
                    controls.visibility = View.GONE
                    morePanel.visibility = View.VISIBLE
                    playerMoreIndex = 0
                    refreshPlayerSelection()
                    refreshPlayerSelection()
                    morePanel.postDelayed({
                        moreButtons.firstOrNull()?.requestFocusFromTouch()
                        morePanel.smoothScrollTo(0, 0)
                    }, 300)
                }
            )
            controlButtons.forEach { it.id = View.generateViewId(); controlsRow.addView(it) }
            controlButtons.forEachIndexed { index, button ->
                button.nextFocusLeftId = controlButtons.getOrNull(index - 1)?.id ?: button.id
                button.nextFocusRightId = controlButtons.getOrNull(index + 1)?.id ?: button.id
                button.nextFocusUpId = button.id
                button.nextFocusDownId = button.id
            }
            playerControls = controls
            playerControlButtons = controlButtons
            val rootFrame = FrameLayout(this).apply {
                setBackgroundColor(Color.BLACK)
                isFocusable = true
                isFocusableInTouchMode = true
                isFocusableInTouchMode = true
                webView.isFocusable = false
                webView.isFocusableInTouchMode = false
                webView.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                webView.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                addView(webView)
                addView(feedback)
                addView(controls)
                addView(morePanel)
            }
            playerRoot = rootFrame
            setContentView(rootFrame)
rootFrame.requestFocus()
            return
        }
        val portrait = isPortrait()
        val root = LinearLayout(this).apply {
            orientation = if (portrait) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#0F0F0F"))
            setPadding(dp(16), dp(14), dp(16), dp(24))
        }

        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = if (portrait) {
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            } else {
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            }
        }
        val webView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(240)
            )
            setBackgroundColor(Color.BLACK)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.userAgentString =
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"
            webChromeClient = WebChromeClient()
            webViewClient = WebViewClient()
            addJavascriptInterface(PlayerBridge(), "AndroidPlayer")
            loadDataWithBaseURL("https://www.youtube-nocookie.com", playerHtml(video), "text/html", "UTF-8", null)
            isFocusable = false
            isFocusableInTouchMode = false
        }
        playerWebView = webView
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(12))
            addView(label("▶", 16f, "#FFFFFF", true).apply {
                gravity = Gravity.CENTER
                background = rounded("#FF0000", 7)
                layoutParams = LinearLayout.LayoutParams(dp(40), dp(28))
            })
            addView(label(" Kids English", 19f, "#FFFFFF", true).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(label("⌕", 24f, "#FFFFFF"))
            addView(avatar("Kids English", 36).apply {
                (layoutParams as LinearLayout.LayoutParams).setMargins(dp(16), 0, 0, 0)
            })
        }
        left.addView(topBar)
        left.addView(webView)
        left.addView(label(video.title, 20f, "#FFFFFF", true).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(14), 0, dp(6))
        })
        left.addView(label("${prettyDate(video.publishedAt)}  •  Selected channels only", 14f, "#AAAAAA"))
        val channelRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(14), 0, dp(4))
            addView(avatar(video.channel, 42))
            addView(label("  ${video.channel}", 16f, "#FFFFFF", true).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            })
            addView(label("✓ Selected", 14f, "#000000", true).apply {
                setPadding(dp(16), dp(9), dp(16), dp(9))
                background = rounded("#FFFFFF", 20)
            })
        }
        left.addView(channelRow)
        left.addView(Button(this).apply {
            text = "Open in YouTube app"
            textSize = 17f
            isAllCaps = false
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(dp(300), dp(54)).apply {
                setMargins(0, dp(16), 0, 0)
            }
            focusable(this, "#272727", "#3D3D3D", 26)
            setOnClickListener { openInYouTube(video) }
        })
        left.addView(label("More videos", 18f, "#FFFFFF", true).apply {
            setPadding(0, dp(24), 0, dp(8))
        })
        visibleVideos().filter { it.id != video.id }.take(15).forEach { item ->
            val thumb = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(Color.parseColor("#272727"))
                layoutParams = LinearLayout.LayoutParams(dp(150), dp(84))
            }
            loadImage(thumb, item.thumbnail)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                isClickable = true
                setPadding(dp(6), dp(6), dp(6), dp(6))
                focusable(this, "#0F0F0F", "#272727", 12)
                setOnClickListener { showPlayer(item) }
                addView(thumb)
                val texts = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), 0, 0, 0)
                    addView(label(item.title, 15f, "#FFFFFF", true).apply {
                        maxLines = 2; ellipsize = TextUtils.TruncateAt.END
                    })
                    addView(label("${item.channel}  •  ${prettyDate(item.publishedAt)}", 13f, "#AAAAAA"))
                }
                addView(texts)
            }
            left.addView(row)
        }
        root.addView(ScrollView(this).apply {
            isFocusable = false
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            addView(left)
        })

        setContentView(root)
        root.requestFocus()
    }

    private fun openInYouTube(video: Video) {
        val uri = Uri.parse("https://www.youtube.com/watch?v=${video.id}")
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, uri)
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "YouTube app not found on this TV", Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        /** ISO-8601 duration from YouTube, e.g. PT3M5S -> 185. */
        fun parseDurationSeconds(duration: String): Int {
            val match = Regex("""PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?""").matchEntire(duration)
                ?: return 0
            val hours = match.groupValues[1].toIntOrNull() ?: 0
            val minutes = match.groupValues[2].toIntOrNull() ?: 0
            val seconds = match.groupValues[3].toIntOrNull() ?: 0
            return hours * 3600 + minutes * 60 + seconds
        }

        fun extractHandle(input: String): String? =
            Regex("""@[A-Za-z0-9._-]+""").find(input)?.value

        fun extractChannelId(input: String): String? =
            Regex("""UC[A-Za-z0-9_-]{20,}""").find(input)?.value

        /** Shorts can be up to 3 minutes, so only longer videos are allowed. */
        fun isNonShort(durationSeconds: Int, title: String): Boolean =
            durationSeconds > 180 && !title.contains("#shorts", ignoreCase = true)
    }
}
