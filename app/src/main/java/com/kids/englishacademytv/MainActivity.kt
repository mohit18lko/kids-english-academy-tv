package com.kids.englishacademytv

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private data class ChannelDef(val name: String, val handle: String)
    private data class Video(
        val id: String,
        val title: String,
        val channel: String,
        val publishedAt: String,
        val thumbnail: String
    )

    // Only these six channels are ever fetched or shown.
    private val channels = listOf(
        ChannelDef("Super Simple Songs", "@SuperSimpleSongs"),
        ChannelDef("CoComelon", "@CoComelon"),
        ChannelDef("Pinkfong Baby Shark", "@Pinkfong"),
        ChannelDef("ChuChu TV", "@ChuChuTV"),
        ChannelDef("Little Baby Bum", "@littlebabybum"),
        ChannelDef("Bounce Patrol", "@BouncePatrol")
    )

    private var videos: List<Video> = emptyList()
    private var selectedChannel = -1 // -1 = All
    private var query = ""
    private var status = "Loading videos…"
    private var playerWebView: WebView? = null
    private var showingPlayer = false
    private val imageCache = mutableMapOf<String, Bitmap>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showHome()
        fetchVideos()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (showingPlayer) {
            playerWebView?.destroy()
            playerWebView = null
            showingPlayer = false
            showHome()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        playerWebView?.destroy()
        super.onDestroy()
    }

    // ---------- YouTube Data API v3 ----------

    private fun fetchVideos() {
        val apiKey = BuildConfig.YOUTUBE_API_KEY
        if (apiKey.isBlank()) {
            status = "YouTube API key is missing. Add the YOUTUBE_API_KEY secret in GitHub, then rebuild the app."
            showHome()
            return
        }
        status = "Loading videos…"
        thread {
            try {
                val all = mutableListOf<Video>()
                for (channel in channels) {
                    val uploads = resolveUploadsPlaylist(channel.handle, apiKey) ?: continue
                    all += fetchPlaylistVideos(uploads, apiKey)
                }
                val sorted = all.distinctBy { it.id }.sortedByDescending { it.publishedAt }
                runOnUiThread {
                    videos = sorted
                    status = if (sorted.isEmpty()) "No videos found from the 6 channels." else ""
                    if (!showingPlayer) showHome()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    status = "Could not load videos: ${e.message ?: "network error"}"
                    if (!showingPlayer) showHome()
                }
            }
        }
    }

    private fun resolveUploadsPlaylist(handle: String, apiKey: String): String? {
        val url = "https://www.googleapis.com/youtube/v3/channels" +
            "?part=contentDetails&forHandle=${enc(handle)}&key=${enc(apiKey)}"
        val items = JSONObject(httpGet(url)).optJSONArray("items") ?: return null
        if (items.length() == 0) return null
        return items.getJSONObject(0)
            .getJSONObject("contentDetails")
            .getJSONObject("relatedPlaylists")
            .optString("uploads")
            .ifBlank { null }
    }

    private fun fetchPlaylistVideos(playlistId: String, apiKey: String): List<Video> {
        val url = "https://www.googleapis.com/youtube/v3/playlistItems" +
            "?part=snippet&maxResults=24&playlistId=${enc(playlistId)}&key=${enc(apiKey)}"
        val items = JSONObject(httpGet(url)).optJSONArray("items") ?: return emptyList()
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
                thumbnail = thumb
            )
        }
        return result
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

    private fun focusable(view: View, normal: String, focused: String, radius: Int = 12) {
        view.isFocusable = true
        view.isFocusableInTouchMode = true
        view.background = rounded(normal, radius)
        view.setOnFocusChangeListener { v, hasFocus ->
            v.background = rounded(if (hasFocus) focused else normal, radius, if (hasFocus) "#FFFFFF" else null)
            v.scaleX = if (hasFocus) 1.04f else 1f
            v.scaleY = if (hasFocus) 1.04f else 1f
            if (hasFocus) v.bringToFront()
        }
    }

    private fun railButton(text: String, selected: Boolean = false, action: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            textSize = 18f
            isAllCaps = false
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setTextColor(Color.WHITE)
            setPadding(dp(18), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56)
            ).apply { setMargins(dp(8), dp(4), dp(8), dp(4)) }
            focusable(this, if (selected) "#272727" else "#0F0F0F", "#3D3D3D", 10)
            setOnClickListener { action() }
        }

    private fun chip(text: String, selected: Boolean, action: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            textSize = 16f
            isAllCaps = false
            setTextColor(Color.parseColor(if (selected) "#0F0F0F" else "#FFFFFF"))
            setPadding(dp(20), dp(6), dp(20), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(44)
            ).apply { setMargins(dp(6), dp(6), dp(6), dp(6)) }
            focusable(this, if (selected) "#FFFFFF" else "#272727", "#3D3D3D", 10)
            setOnClickListener { action() }
        }

    private fun loadImage(imageView: ImageView, url: String) {
        imageView.tag = url
        imageCache[url]?.let {
            imageView.setImageBitmap(it)
            return
        }
        thread {
            try {
                val bitmap = URL(url).openStream().use { BitmapFactory.decodeStream(it) }
                if (bitmap != null) {
                    synchronized(imageCache) { imageCache[url] = bitmap }
                    runOnUiThread { if (imageView.tag == url) imageView.setImageBitmap(bitmap) }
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
        var list = videos
        if (selectedChannel in channels.indices) {
            val name = channels[selectedChannel].name
            list = list.filter { it.channel.contains(name.substringBefore(" "), ignoreCase = true) || it.channel == name }
            // Fall back to exact channel-title matching from the API response.
            if (list.isEmpty()) list = videos.filter { it.channel.equals(name, ignoreCase = true) }
        }
        if (query.isNotBlank()) {
            list = list.filter {
                it.title.contains(query, ignoreCase = true) || it.channel.contains(query, ignoreCase = true)
            }
        }
        return list
    }

    // ---------- Screens ----------

    private fun showHome() {
        showingPlayer = false
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#0F0F0F"))
        }

        // Left rail, like YouTube on TV.
        val rail = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(8), dp(16))
            layoutParams = LinearLayout.LayoutParams(dp(250), ViewGroup.LayoutParams.MATCH_PARENT)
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
        logoRow.addView(label(" Kids English", 20f, "#FFFFFF", true))
        rail.addView(logoRow)
        rail.addView(railButton("⌂   Home", selectedChannel == -1) {
            selectedChannel = -1
            query = ""
            showHome()
        })
        rail.addView(railButton("▦   Channels") {
            selectedChannel = 0
            showHome()
        })
        rail.addView(railButton("↻   Refresh") { fetchVideos() })
        rail.addView(label("Subscriptions", 16f, "#AAAAAA", true).apply {
            setPadding(dp(18), dp(22), 0, dp(8))
        })
        channels.forEachIndexed { index, channel ->
            rail.addView(railButton("${channel.name.first()}   ${channel.name}", selectedChannel == index) {
                selectedChannel = index
                showHome()
            })
        }
        root.addView(rail)

        // Main column.
        val main = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            setPadding(dp(12), dp(20), dp(28), dp(16))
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
            isFocusable = true
            isFocusableInTouchMode = true
        }
        searchRow.addView(searchField)
        searchRow.addView(Button(this).apply {
            text = "⌕"
            textSize = 22f
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(dp(76), dp(52)).apply {
                setMargins(dp(8), 0, dp(16), 0)
            }
            focusable(this, "#222222", "#3D3D3D", 26)
            setOnClickListener {
                query = searchField.text.toString().trim()
                showHome()
            }
        })
        searchRow.addView(label("K", 20f, "#FFFFFF", true).apply {
            gravity = Gravity.CENTER
            background = rounded("#7B1FA2", 26)
            layoutParams = LinearLayout.LayoutParams(dp(52), dp(52))
        })
        main.addView(searchRow)

        // Filter chips.
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        chips.addView(chip("All", selectedChannel == -1) {
            selectedChannel = -1
            showHome()
        })
        channels.forEachIndexed { index, channel ->
            chips.addView(chip(channel.name, selectedChannel == index) {
                selectedChannel = index
                showHome()
            })
        }
        main.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(chips)
        })

        if (status.isNotBlank()) {
            main.addView(label(status, 20f, "#AAAAAA").apply {
                gravity = Gravity.CENTER
                setPadding(dp(24), dp(40), dp(24), dp(24))
            })
        }

        // Video grid, 3 across.
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val visible = visibleVideos()
        if (visible.isEmpty() && status.isBlank()) {
            grid.addView(label("No videos match your search.", 20f, "#AAAAAA").apply {
                gravity = Gravity.CENTER
                setPadding(dp(24), dp(40), dp(24), dp(24))
            })
        }
        visible.chunked(3).forEach { rowVideos ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowVideos.forEach { video -> row.addView(videoCard(video)) }
            repeat(3 - rowVideos.size) {
                row.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                })
            }
            grid.addView(row)
        }
        main.addView(ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(grid)
        })
        root.addView(main)
        setContentView(root)

        root.post {
            val firstCard = findFirstFocusable(grid)
            (firstCard ?: searchField).requestFocus()
        }
    }

    private fun findFirstFocusable(parent: ViewGroup): View? {
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            if (child.isFocusable && child.isClickable) return child
            if (child is ViewGroup) findFirstFocusable(child)?.let { return it }
        }
        return null
    }

    private fun videoCard(video: Video): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(12))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(dp(8), dp(10), dp(8), dp(10))
            }
            isClickable = true
            focusable(this, "#0F0F0F", "#272727", 14)
            setOnClickListener { showPlayer(video) }
        }
        val thumb = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(Color.parseColor("#272727"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(170)
            )
        }
        loadImage(thumb, video.thumbnail)
        card.addView(thumb)
        card.addView(label(video.title, 17f, "#FFFFFF", true).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(10), 0, dp(4))
        })
        card.addView(label(video.channel, 14f, "#AAAAAA"))
        card.addView(label(prettyDate(video.publishedAt), 14f, "#AAAAAA"))
        return card
    }

    private fun showPlayer(video: Video) {
        showingPlayer = true
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#0F0F0F"))
            setPadding(dp(28), dp(24), dp(28), dp(24))
        }

        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 2.2f)
        }
        val webView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(520)
            )
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            webChromeClient = WebChromeClient()
            webViewClient = WebViewClient()
            val html = """
                <!doctype html><html><head>
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <style>html,body{margin:0;background:#000;height:100%}iframe{border:0;width:100%;height:100%}</style>
                </head><body>
                <iframe src="https://www.youtube-nocookie.com/embed/${video.id}?autoplay=1&rel=0&playsinline=1"
                  allow="accelerometer; autoplay; encrypted-media; picture-in-picture" allowfullscreen></iframe>
                </body></html>
            """.trimIndent()
            loadDataWithBaseURL("https://www.youtube-nocookie.com", html, "text/html", "UTF-8", null)
            isFocusable = true
            isFocusableInTouchMode = true
        }
        playerWebView = webView
        left.addView(webView)
        left.addView(label(video.title, 24f, "#FFFFFF", true).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(16), 0, dp(6))
        })
        left.addView(label("${video.channel}  •  ${prettyDate(video.publishedAt)}", 16f, "#AAAAAA"))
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
        root.addView(left)

        // Up next, only from the same six channels.
        val right = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                setMargins(dp(28), 0, 0, 0)
            }
        }
        right.addView(label("Up next", 20f, "#FFFFFF", true).apply {
            setPadding(0, 0, 0, dp(12))
        })
        val related = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        videos.filter { it.id != video.id }.take(20).forEach { next ->
            related.addView(relatedRow(next))
        }
        right.addView(ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(related)
        })
        root.addView(right)
        setContentView(root)
        webView.requestFocus()
    }

    private fun relatedRow(video: Video): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(4), 0, dp(4)) }
            isClickable = true
            focusable(this, "#0F0F0F", "#272727", 12)
            setOnClickListener {
                playerWebView?.destroy()
                showPlayer(video)
            }
        }
        val thumb = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(Color.parseColor("#272727"))
            layoutParams = LinearLayout.LayoutParams(dp(168), dp(94))
        }
        loadImage(thumb, video.thumbnail)
        row.addView(thumb)
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        texts.addView(label(video.title, 15f, "#FFFFFF", true).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        })
        texts.addView(label(video.channel, 13f, "#AAAAAA"))
        row.addView(texts)
        return row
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
}
