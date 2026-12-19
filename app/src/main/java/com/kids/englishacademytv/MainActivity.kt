package com.kids.englishacademytv

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private val prefs by lazy { getSharedPreferences("kids_academy", Context.MODE_PRIVATE) }
    private var profile = 0
    private var screen = "home"
    private var quizIndex = 0
    private var quizScore = 0

    private data class Lesson(val topic: String, val words: List<String>, val sentence: String)
    private data class Channel(val title: String, val emoji: String, val words: List<String>, val sentence: String)
    private data class Question(val prompt: String, val options: List<String>, val answer: Int)

    private val lessons = listOf(
        Lesson("Greetings", listOf("hello", "goodbye", "please", "thank you"), "Hello! How are you today?"),
        Lesson("Colours", listOf("red", "blue", "green", "yellow"), "The sun is yellow."),
        Lesson("Numbers", listOf("one", "two", "three", "four"), "I have three apples."),
        Lesson("Animals", listOf("cat", "dog", "lion", "elephant"), "The lion is strong."),
        Lesson("Family", listOf("mother", "father", "sister", "brother"), "I love my family."),
        Lesson("Food", listOf("apple", "banana", "bread", "milk"), "I eat an apple."),
        Lesson("School", listOf("book", "pencil", "bag", "teacher"), "My book is in my bag."),
        Lesson("Body", listOf("head", "hand", "eye", "nose"), "I can clap my hands."),
        Lesson("Weather", listOf("sunny", "rainy", "windy", "cloudy"), "Today is sunny."),
        Lesson("Actions", listOf("run", "jump", "read", "sing"), "We read and sing together.")
    )

    private val channels = listOf(
        Channel("Alphabet Channel", "ABC", listOf("A apple", "B ball", "C cat", "D dog"), "Say each letter out loud."),
        Channel("Phonics Channel", "♪", listOf("cat", "hat", "sun", "run"), "Listen to the sounds in each word."),
        Channel("Numbers Channel", "123", listOf("one", "two", "three", "ten"), "Count the stars on the screen."),
        Channel("Animals Channel", "★", listOf("lion", "tiger", "zebra", "monkey"), "Which animal is your favourite?"),
        Channel("Stories Channel", "▣", listOf("once", "upon", "a time", "the end"), "Read the story words together."),
        Channel("Songs Channel", "♫", listOf("clap", "dance", "sing", "smile"), "Sing, clap and smile together.")
    )

    private val questions = listOf(
        Question("Choose the missing word: The ___ is yellow.", listOf("sun", "cat", "book"), 0),
        Question("Which word means a colour?", listOf("run", "blue", "happy"), 1),
        Question("Choose the missing word: I have three ___.", listOf("milk", "apples", "sing"), 1),
        Question("Which one is an animal?", listOf("pencil", "lion", "rainy"), 1),
        Question("Choose the polite words.", listOf("thank you", "goodbye now", "run fast"), 0)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        profile = prefs.getInt("selected_profile", 0).coerceIn(0, 1)
        showHome()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (screen == "home") super.onBackPressed() else showHome()
    }

    private fun profileName(index: Int = profile): String =
        prefs.getString("profile_${index}_name", if (index == 0) "Kid 1" else "Kid 2") ?: "Kid ${index + 1}"

    private fun stars(): Int = prefs.getInt("profile_${profile}_stars", 0)
    private fun completedDay(): Int = prefs.getInt("profile_${profile}_day", 0)
    private fun addStars(amount: Int) {
        prefs.edit().putInt("profile_${profile}_stars", stars() + amount).apply()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun rounded(color: String, radius: Int = 18): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radius).toFloat()
            setColor(Color.parseColor(color))
            setStroke(dp(3), Color.parseColor("#FFFFFF"))
        }

    private fun text(value: String, size: Float, bold: Boolean = false, color: String = "#FFFFFF"): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(Color.parseColor(color))
            gravity = Gravity.CENTER
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(16), dp(8), dp(16), dp(8))
        }

    private fun button(label: String, color: String = "#283593", action: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 24f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = rounded(color)
            isFocusable = true
            isFocusableInTouchMode = true
            minHeight = dp(76)
            setPadding(dp(24), dp(14), dp(24), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(12), dp(8), dp(12), dp(8)) }
            setOnFocusChangeListener { view, focused ->
                view.background = rounded(if (focused) "#FF8F00" else color)
                view.scaleX = if (focused) 1.03f else 1f
                view.scaleY = if (focused) 1.03f else 1f
            }
            setOnClickListener { action() }
        }

    private fun page(title: String, subtitle: String, content: LinearLayout.() -> Unit) {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(48), dp(28), dp(48), dp(40))
            setBackgroundColor(Color.parseColor("#1A237E"))
            addView(text(title, 42f, true, "#FFEB3B"))
            if (subtitle.isNotBlank()) addView(text(subtitle, 24f))
            content()
        }
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.parseColor("#1A237E"))
            addView(column)
        })
        column.post {
            for (i in 0 until column.childCount) {
                val child = column.getChildAt(i)
                if (child is Button) {
                    child.requestFocus()
                    break
                }
            }
        }
    }

    private fun showHome() {
        screen = "home"
        val day = (completedDay() + 1).coerceAtMost(90)
        page("Kids English Academy TV", "Use the TV remote arrows and OK button") {
            addView(text("Who is learning today?", 28f, true))
            addView(button("${if (profile == 0) "✓ " else ""}${profileName(0)}", "#1565C0") {
                profile = 0
                prefs.edit().putInt("selected_profile", 0).apply()
                showHome()
            })
            addView(button("${if (profile == 1) "✓ " else ""}${profileName(1)}", "#6A1B9A") {
                profile = 1
                prefs.edit().putInt("selected_profile", 1).apply()
                showHome()
            })
            addView(text("${profileName()}  •  ⭐ ${stars()} stars  •  Day $day of 90", 28f, true, "#FFEB3B"))
            addView(button("📚  Today's Lesson — Day $day", "#2E7D32") { showLesson() })
            addView(button("🌟  Let's Read Together Quiz", "#AD1457") {
                quizIndex = 0
                quizScore = 0
                showQuiz()
            })
            addView(button("📺  6 Approved Channels", "#00838F") { showChannels() })
            addView(button("🔒  Parent Zone", "#455A64") { showParentPin() })
        }
    }

    private fun showLesson() {
        screen = "lesson"
        val day = (completedDay() + 1).coerceAtMost(90)
        val lesson = lessons[(day - 1) % lessons.size]
        page("Day $day: ${lesson.topic}", "Read each word out loud together") {
            lesson.words.forEach { word -> addView(text(word, 38f, true)) }
            addView(text(lesson.sentence, 30f, false, "#FFEB3B"))
            if (completedDay() >= 90) {
                addView(text("🏆 All 90 days complete. Amazing work!", 30f, true))
            } else {
                addView(button("✓  We finished today's lesson  (+5 stars)", "#2E7D32") {
                    prefs.edit().putInt("profile_${profile}_day", day).apply()
                    addStars(5)
                    Toast.makeText(this@MainActivity, "Great job! +5 stars", Toast.LENGTH_LONG).show()
                    showHome()
                })
            }
            addView(button("←  Back Home") { showHome() })
        }
    }

    private fun showQuiz() {
        screen = "quiz"
        if (quizIndex >= questions.size) {
            page("Quiz Complete!", "${profileName()} scored $quizScore of ${questions.size}") {
                addView(text("⭐".repeat(quizScore.coerceAtLeast(1)), 44f))
                addView(button("Collect ${quizScore} stars and go home", "#2E7D32") {
                    addStars(quizScore)
                    showHome()
                })
            }
            return
        }
        val question = questions[quizIndex]
        page("Let's Read Together", "Question ${quizIndex + 1} of ${questions.size}") {
            addView(text(question.prompt, 34f, true))
            question.options.forEachIndexed { index, option ->
                addView(button(option, "#283593") {
                    if (index == question.answer) {
                        quizScore++
                        Toast.makeText(this@MainActivity, "Correct! ⭐", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(
                            this@MainActivity,
                            "Good try. Correct answer: ${question.options[question.answer]}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    quizIndex++
                    showQuiz()
                })
            }
            addView(button("←  Back Home") { showHome() })
        }
    }

    private fun showChannels() {
        screen = "channels"
        page("Approved Channels", "Only these 6 safe learning channels") {
            channels.forEach { channel ->
                addView(button("${channel.emoji}  ${channel.title}", "#00838F") { showChannel(channel) })
            }
            addView(button("←  Back Home") { showHome() })
        }
    }

    private fun showChannel(channel: Channel) {
        screen = "channel"
        page(channel.title, channel.sentence) {
            channel.words.forEach { word -> addView(text(word, 38f, true)) }
            addView(button("✓  Practised together  (+1 star)", "#2E7D32") {
                addStars(1)
                Toast.makeText(this@MainActivity, "+1 star", Toast.LENGTH_SHORT).show()
                showChannels()
            })
            addView(button("←  All Channels") { showChannels() })
        }
    }

    private fun showParentPin() {
        screen = "parent"
        lateinit var pin: EditText
        page("Parent Zone", "Enter the 4-digit parent PIN") {
            pin = EditText(this@MainActivity).apply {
                hint = "PIN"
                inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
                textSize = 30f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setHintTextColor(Color.LTGRAY)
                background = rounded("#283593")
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(dp(320), dp(80)).apply {
                    setMargins(dp(12), dp(12), dp(12), dp(12))
                }
            }
            addView(pin)
            addView(button("Unlock Parent Zone", "#455A64") {
                if (pin.text.toString() == "1234") showParentSettings()
                else Toast.makeText(this@MainActivity, "Incorrect PIN", Toast.LENGTH_SHORT).show()
            })
            addView(button("←  Back Home") { showHome() })
        }
    }

    private fun nameField(index: Int): EditText = EditText(this).apply {
        setText(profileName(index))
        hint = "Kid ${index + 1} name"
        textSize = 26f
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setHintTextColor(Color.LTGRAY)
        background = rounded("#283593")
        isFocusable = true
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(76)
        ).apply { setMargins(dp(12), dp(8), dp(12), dp(8)) }
    }

    private fun showParentSettings() {
        screen = "parent"
        lateinit var first: EditText
        lateinit var second: EditText
        page("Parent Settings", "Names, progress and stars are saved on this TV") {
            first = nameField(0)
            second = nameField(1)
            addView(first)
            addView(second)
            addView(button("Save Kid Names", "#2E7D32") {
                prefs.edit()
                    .putString("profile_0_name", first.text.toString().trim().ifBlank { "Kid 1" })
                    .putString("profile_1_name", second.text.toString().trim().ifBlank { "Kid 2" })
                    .apply()
                Toast.makeText(this@MainActivity, "Names saved", Toast.LENGTH_SHORT).show()
                showHome()
            })
            addView(button("Reset ${profileName()} progress", "#B71C1C") {
                prefs.edit()
                    .putInt("profile_${profile}_day", 0)
                    .putInt("profile_${profile}_stars", 0)
                    .apply()
                Toast.makeText(this@MainActivity, "Progress reset", Toast.LENGTH_SHORT).show()
                showHome()
            })
            addView(button("←  Back Home") { showHome() })
        }
    }
}
