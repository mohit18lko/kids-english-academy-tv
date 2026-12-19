package com.kids.englishacademytv

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    data class Video(
        val id: String,
        val title: String,
        val channel: String,
        val duration: String
    )

    data class ChannelSection(
        val name: String,
        val icon: String,
        val videos: List<Video>
    )

    private val channels = listOf(
        ChannelSection(
            name = "Alphablocks",
            icon = "🔤",
            videos = listOf(
                Video("cR-Ar4I2Q2c", "Learn to Read with Phonics | Alphablocks Series 1", "Alphablocks", "15:20"),
                Video("A9n5Y8FpWnQ", "A to Z Letter Sounds & Fun Words", "Alphablocks", "21:10"),
                Video("W2Z4Y9pMvI4", "Word Magic & Blending Sounds", "Alphablocks", "12:45"),
                Video("VfJzL5q1sEw", "Phonics Stories: Cat, Dog & Sun", "Alphablocks", "18:30"),
                Video("y23jpYAt4_s", "Blending 3 Letter Words Together", "Alphablocks", "14:15"),
                Video("fL2M8T0zL_g", "Alphablocks Phonics Workout", "Alphablocks", "25:00")
            )
        ),
        ChannelSection(
            name = "Jolly Phonics",
            icon = "🎵",
            videos = listOf(
                Video("eCjJYB07aSU", "Jolly Phonics 42 Letter Sounds with Actions", "Jolly Phonics", "11:25"),
                Video("ixT3_H1Y8Y0", "Phase 2 Letter Sounds & Actions", "Jolly Phonics", "14:40"),
                Video("2GDEiVim2qY", "Inky Mouse & Friends Sound Songs", "Jolly Phonics", "16:15"),
                Video("T4FullmI_84", "Phonics Group 1: s, a, t, i, p, n", "Jolly Phonics", "08:50"),
                Video("yTy_f9pZ51g", "Phonics Group 2: c, k, e, h, r, m, d", "Jolly Phonics", "09:30"),
                Video("3v5I3fP0m2c", "Digraph Sounds: sh, ch, th, qu", "Jolly Phonics", "13:20")
            )
        ),
        ChannelSection(
            name = "Jack Hartmann Kids Music",
            icon = "🕺",
            videos = listOf(
                Video("WP1blVh1ZQM", "See It, Say It, Sign It | Alphabet Song", "Jack Hartmann", "04:12"),
                Video("36IBDpTRVNE", "Workout to the Letter Sounds | Phonics", "Jack Hartmann", "05:15"),
                Video("BELlZKpi1Zs", "Act Out the Alphabet | Phonics Dance", "Jack Hartmann", "04:45"),
                Video("gIOnEPnlT38", "Sight Words Level 1 Song for Beginners", "Jack Hartmann", "06:10"),
                Video("T4_4mOqT9k4", "CVC Word Song | Blending Letters", "Jack Hartmann", "05:35"),
                Video("kmyT_qI6v38", "Digraphs Dance: sh, ch, th, ph", "Jack Hartmann", "04:50")
            )
        ),
        ChannelSection(
            name = "Nessy",
            icon = "🦖",
            videos = listOf(
                Video("q2kY3Ede33c", "Hairy Letters Phonics: A to Z", "Nessy", "12:05"),
                Video("y2pI5z3kL8E", "Learn English Reading Rules with Nessy", "Nessy", "08:40"),
                Video("d2H_I2pYq4c", "What is a Syllable? Syllable Division", "Nessy", "04:22"),
                Video("kL3mP4wQ8jE", "Magic E / Silent E Rule Explained", "Nessy", "05:12"),
                Video("v3mI2kP8Y1w", "Bossy R | R-Controlled Vowels", "Nessy", "06:30"),
                Video("p3Y2kL8mP1E", "Consonant Blends Explained for Kids", "Nessy", "05:45")
            )
        ),
        ChannelSection(
            name = "Scratch Garden",
            icon = "🌳",
            videos = listOf(
                Video("TfIe9s2j2z0", "The Vowels Song: A E I O U", "Scratch Garden", "03:35"),
                Video("dIn2m8tY3vE", "The Sentence Song | What Makes a Sentence?", "Scratch Garden", "04:15"),
                Video("uD6c0q2pI8k", "Punctuation Marks Song for Kids", "Scratch Garden", "03:50"),
                Video("c3v2mI8kP4w", "Nouns, Verbs & Adjectives for Class 1", "Scratch Garden", "06:20"),
                Video("kL8mP2v3Y1w", "Compound Words Song for Children", "Scratch Garden", "04:05"),
                Video("p3Y1wL8mP2k", "Rhyming Words Song for Early Readers", "Scratch Garden", "03:40")
            )
        ),
        ChannelSection(
            name = "English Singsing",
            icon = "💬",
            videos = listOf(
                Video("YvI3mP2kL8w", "Basic English Dialogue for Children", "English Singsing", "15:10"),
                Video("c2mP8Y3kL1w", "Daily English Conversation for Beginners", "English Singsing", "18:25"),
                Video("p3Y2kL8mP4w", "Kids Vocabulary - Action Verbs", "English Singsing", "10:45"),
                Video("kL8mP1wY3v2", "Opposite Words for Early Learners", "English Singsing", "08:15"),
                Video("v3Y1wL8mP2k", "Easy Story Reading for Beginners", "English Singsing", "12:30"),
                Video("c3mP2Y1wL8k", "Feelings and Emotions English Words", "English Singsing", "09:20")
            )
        )
    )

    private lateinit var rootContainer: FrameLayout
    private lateinit var catalogScrollView: ScrollView
    private lateinit var playerContainer: FrameLayout
    private lateinit var playerWebView: WebView
    private var isPlaying = false
    private var lastFocusedView: View? = null

    // In-memory thumbnail cache
    private val memoryCache = LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 1024 / 8).toInt())
    private val imageExecutor = Executors.newFixedThreadPool(4)
    private val mainHandler = Handler(Looper.getMainLooper())

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        rootContainer = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#0F0F0F"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        buildCatalogUI()
        buildPlayerUI()

        setContentView(rootContainer)
    }

    private fun buildCatalogUI() {
        val mainColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(32), dp(20), dp(32), dp(40))
        }

        // YouTube style Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(16))

            val logoBadge = TextView(this@MainActivity).apply {
                text = "▶ KIDS TV"
                textSize = 22f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor("#CC0000"))
                setPadding(dp(12), dp(6), dp(12), dp(6))
            }

            val subtitle = TextView(this@MainActivity).apply {
                text = "  6 Safe Learning Channels"
                textSize = 18f
                setTextColor(Color.parseColor("#AAAAAA"))
            }

            addView(logoBadge)
            addView(subtitle)
        }
        mainColumn.addView(header)

        // Filter / Navigation Chips
        val chipsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 0, 0, dp(24))
        }
        val chipsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        channels.forEach { channel ->
            val chip = TextView(this).apply {
                text = "${channel.icon} ${channel.name}"
                textSize = 15f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                isFocusable = true
                isFocusableInTouchMode = true
                setPadding(dp(16), dp(8), dp(16), dp(8))
                background = createCardDrawable("#212121", 16)

                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, dp(12), 0) }
                layoutParams = lp

                setOnFocusChangeListener { v, hasFocus ->
                    v.background = createCardDrawable(if (hasFocus) "#FFFFFF" else "#212121", 16)
                    setTextColor(if (hasFocus) Color.BLACK else Color.WHITE)
                    v.scaleX = if (hasFocus) 1.08f else 1.0f
                    v.scaleY = if (hasFocus) 1.08f else 1.0f
                }
            }
            chipsRow.addView(chip)
        }
        chipsScroll.addView(chipsRow)
        mainColumn.addView(chipsScroll)

        // Channel Rows
        channels.forEach { section ->
            // Section Title
            val titleView = TextView(this).apply {
                text = "${section.icon}  ${section.name}"
                textSize = 20f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                setPadding(0, dp(12), 0, dp(12))
            }
            mainColumn.addView(titleView)

            // Horizontal row for videos
            val rowScroll = HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                clipToPadding = false
                setPadding(0, 0, 0, dp(20))
            }
            val videoRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }

            section.videos.forEach { video ->
                val card = buildVideoCard(video)
                videoRow.addView(card)
            }

            rowScroll.addView(videoRow)
            mainColumn.addView(rowScroll)
        }

        catalogScrollView = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.parseColor("#0F0F0F"))
            addView(mainColumn)
        }

        rootContainer.addView(catalogScrollView)

        // Initial focus on first card
        mainColumn.post {
            chipsRow.getChildAt(0)?.requestFocus()
        }
    }

    private fun buildVideoCard(video: Video): View {
        val cardWidth = dp(240)

        val cardLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = true
            isFocusableInTouchMode = true
            background = createCardDrawable("#181818", 12)
            setPadding(dp(8), dp(8), dp(8), dp(10))

            val lp = LinearLayout.LayoutParams(cardWidth, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, 0, dp(16), 0)
            }
            layoutParams = lp

            // Thumbnail container with Duration badge
            val thumbContainer = FrameLayout(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(135)
                )
            }

            val imageView = ImageView(this@MainActivity).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
            loadThumbnail("https://img.youtube.com/vi/${video.id}/mqdefault.jpg", imageView)
            thumbContainer.addView(imageView)

            // Duration badge in bottom-right corner
            val durationBadge = TextView(this@MainActivity).apply {
                text = " ${video.duration} "
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor("#CC000000"))
                val dLp = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    gravity = Gravity.BOTTOM or Gravity.END
                    setMargins(0, 0, dp(6), dp(6))
                }
                layoutParams = dLp
            }
            thumbContainer.addView(durationBadge)
            addView(thumbContainer)

            // Video Title
            val titleView = TextView(this@MainActivity).apply {
                text = video.title
                textSize = 14f
                maxLines = 2
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                setPadding(0, dp(8), 0, dp(4))
            }
            addView(titleView)

            // Channel Name
            val channelView = TextView(this@MainActivity).apply {
                text = video.channel
                textSize = 12f
                setTextColor(Color.parseColor("#AAAAAA"))
            }
            addView(channelView)

            // TV Remote Focus effects (White border & zoom)
            setOnFocusChangeListener { v, hasFocus ->
                if (hasFocus) {
                    v.background = createFocusedCardDrawable("#212121", 12)
                    v.scaleX = 1.05f
                    v.scaleY = 1.05f
                    v.elevation = dp(8).toFloat()
                } else {
                    v.background = createCardDrawable("#181818", 12)
                    v.scaleX = 1.0f
                    v.scaleY = 1.0f
                    v.elevation = 0f
                }
            }

            setOnClickListener {
                lastFocusedView = this
                playVideo(video.id)
            }
        }

        return cardLayout
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun buildPlayerUI() {
        playerContainer = FrameLayout(this).apply {
            visibility = View.GONE
            setBackgroundColor(Color.BLACK)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        playerWebView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            isFocusable = true
            isFocusableInTouchMode = true

            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {}

            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        playerContainer.addView(playerWebView)
        rootContainer.addView(playerContainer)
    }

    private fun playVideo(videoId: String) {
        isPlaying = true
        catalogScrollView.visibility = View.GONE
        playerContainer.visibility = View.VISIBLE

        val embedHtml = """
            <!DOCTYPE html>
            <html>
            <head>
                <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
                <style>
                    * { margin: 0; padding: 0; box-sizing: border-box; background-color: #000000; }
                    html, body { width: 100%; height: 100%; overflow: hidden; }
                    iframe { width: 100vw; height: 100vh; border: none; }
                </style>
            </head>
            <body>
                <iframe src="https://www.youtube-nocookie.com/embed/$videoId?autoplay=1&controls=1&rel=0&modestbranding=1&fs=1"
                        allow="autoplay; encrypted-media; fullscreen"
                        allowfullscreen>
                </iframe>
            </body>
            </html>
        """.trimIndent()

        playerWebView.loadDataWithBaseURL("https://www.youtube.com", embedHtml, "text/html", "UTF-8", null)
        playerWebView.requestFocus()
    }

    private fun closePlayer() {
        if (!isPlaying) return
        isPlaying = false
        playerWebView.loadUrl("about:blank")
        playerContainer.visibility = View.GONE
        catalogScrollView.visibility = View.VISIBLE
        lastFocusedView?.requestFocus()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (isPlaying) {
            closePlayer()
        } else {
            super.onBackPressed()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && isPlaying) {
            closePlayer()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun loadThumbnail(url: String, imageView: ImageView) {
        imageView.tag = url
        val cached = memoryCache.get(url)
        if (cached != null) {
            imageView.setImageBitmap(cached)
            return
        }

        imageView.setBackgroundColor(Color.parseColor("#282828"))

        imageExecutor.execute {
            try {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 6000
                conn.readTimeout = 6000
                conn.doInput = true
                conn.connect()
                val bitmap = BitmapFactory.decodeStream(conn.inputStream)
                if (bitmap != null) {
                    memoryCache.put(url, bitmap)
                    mainHandler.post {
                        if (imageView.tag == url) {
                            imageView.setImageBitmap(bitmap)
                        }
                    }
                }
            } catch (_: Exception) {
                // Keep dark placeholder if offline
            }
        }
    }

    private fun createCardDrawable(color: String, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(Color.parseColor(color))
        }
    }

    private fun createFocusedCardDrawable(color: String, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(Color.parseColor(color))
            setStroke(dp(3), Color.WHITE)
        }
    }
}
