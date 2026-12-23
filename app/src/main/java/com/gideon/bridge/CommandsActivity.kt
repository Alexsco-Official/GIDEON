package com.gideon.bridge

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class CommandsActivity : AppCompatActivity() {

    private val darkBg = Color.parseColor("#060D18")
    private val darkHeader = Color.parseColor("#0D1B2E")
    private val darkSurface = Color.parseColor("#0D1117")
    private val darkDivider = Color.parseColor("#1E3A5F")
    private val accentBlue = Color.parseColor("#2563EB")
    private val textPrimary = Color.WHITE
    private val textSecondary = Color.parseColor("#94A3B8")
    private val textMuted = Color.parseColor("#475569")

    data class Command(val phrase: String, val description: String)
    data class Category(val title: String, val icon: String, val commands: List<Command>)

    private val categories = listOf(
        Category("Apps and Navigation", "📱", listOf(
            Command("Open WhatsApp", "Opens any installed app by name"),
            Command("Launch YouTube", "Alternative to open"),
            Command("Start Instagram", "Alternative to open"),
            Command("Go back", "Unavailable: no active accessibility/global-action integration"),
            Command("Go home", "Unavailable: no active accessibility/global-action integration"),
            Command("Recent apps", "Unavailable: no active accessibility/global-action integration"),
            Command("Open notifications", "Unavailable: no active accessibility/global-action integration"),
            Command("Open settings", "Opens phone settings"),
            Command("Open WiFi settings", "Opens WiFi settings directly"),
            Command("Open Bluetooth settings", "Opens Bluetooth settings directly"),
            Command("Open accessibility settings", "Opens general Android Settings; dedicated accessibility settings navigation is not implemented")
        )),
        Category("Communication", "📞", listOf(
            Command("Call mom", "Calls a contact by name"),
            Command("Call John", "Calls any contact by name"),
            Command("Dial 0800123456", "Dials a number directly"),
            Command("Read my notifications", "Reads all pending notifications aloud"),
            Command("Read clipboard", "Reads whatever you last copied"),
            Command("What did I copy", "Alternative for read clipboard")
        )),
        Category("Screen and Vision", "👁️", listOf(
            Command("What's on my screen", "Unavailable: screen reading is not implemented in this app configuration"),
            Command("Read my screen", "Unavailable: screen reading is not implemented in this app configuration"),
            Command("What do you see", "Unavailable: screen reading is not implemented in this app configuration"),
            Command("Take a screenshot", "Unavailable: screen capture is not implemented in this app configuration")
        )),
        Category("Device Control", "🔧", listOf(
            Command("Lock my phone", "Locks the screen immediately"),
            Command("Lock device", "Alternative for lock"),
            Command("Lock screen", "Alternative for lock"),
            Command("Flashlight on", "Turns on the flashlight"),
            Command("Flashlight off", "Turns off the flashlight"),
            Command("Turn on flashlight", "Alternative for flashlight on"),
            Command("Turn off flashlight", "Alternative for flashlight off"),
            Command("Silent mode", "Sets phone to silent"),
            Command("Vibrate mode", "Sets phone to vibrate"),
            Command("Ring mode", "Sets phone to ring"),
            Command("Do not disturb on", "Enables do not disturb"),
            Command("Do not disturb off", "Disables do not disturb")
        )),
        Category("Volume", "🔊", listOf(
            Command("Volume up", "Increases media volume"),
            Command("Volume down", "Decreases media volume"),
            Command("Max volume", "Sets volume to maximum"),
            Command("Min volume", "Sets volume to minimum"),
            Command("Full volume", "Alternative for max volume"),
            Command("Mute", "Mutes the phone"),
            Command("Unmute", "Unmutes the phone")
        )),
        Category("Brightness", "☀️", listOf(
            Command("Increase brightness", "Increases screen brightness"),
            Command("Decrease brightness", "Decreases screen brightness"),
            Command("Max brightness", "Sets brightness to maximum"),
            Command("Min brightness", "Sets brightness to minimum"),
            Command("Full brightness", "Alternative for max brightness"),
            Command("Lowest brightness", "Alternative for min brightness")
        )),
        Category("Media", "🎵", listOf(
            Command("Play music", "Plays or resumes media"),
            Command("Pause music", "Pauses media playback"),
            Command("Next song", "Skips to next track"),
            Command("Skip", "Alternative for next song"),
            Command("Pause that", "Alternative for pause")
        )),
        Category("Alarms and Timers", "⏰", listOf(
            Command("Set alarm for 7am", "Sets an alarm at the specified time"),
            Command("Wake me at 6:30", "Alternative for set alarm"),
            Command("Set timer for 10 minutes", "Starts a countdown timer"),
            Command("Timer for 30 seconds", "Short countdown timer"),
            Command("Remind me to take medicine at 2pm",
                "Sets a reminder at a specific time")
        )),
        Category("Tasks and Focus", "✅", listOf(
            Command("Add task finish project", "Adds a task to your list"),
            Command("Add task sleep by 11pm", "Adds a task with deadline"),
            Command("Show my tasks", "Lists all active tasks"),
            Command("My tasks", "Alternative for show tasks"),
            Command("Complete task", "Marks the top task as done"),
            Command("Complete task finish project", "Marks a specific task as done"),
            Command("Strict mode on", "Unavailable: Strict Mode is not implemented"),
            Command("Strict mode focus", "Unavailable: Strict Mode is not implemented"),
            Command("Strict mode discipline", "Unavailable: Strict Mode is not implemented"),
            Command("Strict mode off", "Unavailable: Strict Mode is not implemented"),
            Command("My productivity score", "Shows today's productivity score"),
            Command("Screen time", "Unavailable: app usage statistics are not collected"),
            Command("Daily report", "Productivity and task report; screen-time data is unavailable")
        )),
        Category("Multi-Step Agent Tasks", "🤖", listOf(
            Command("Morning routine", "Checks time, battery, tasks and internet"),
            Command("Study mode", "Strict Mode focus is unavailable; other actions depend on agent support"),
            Command("Sleep mode", "Lowers volume, brightness, enables DND"),
            Command("Work mode", "Strict Mode focus is unavailable; other actions depend on agent support"),
            Command("Going out", "Checks battery, WiFi and pending tasks"),
            Command("Focus session", "Unavailable: Strict Mode enforcement and session timers are not implemented"),
            Command("Start a 25 minute focus session",
                "Unavailable: Strict Mode enforcement and session timers are not implemented"),
            Command("Commute mode", "Raises volume, checks battery"),
            Command("Presentation mode", "Silent, max brightness, DND on"),
            Command("Gaming mode", "Strict Mode control is unavailable; other actions depend on agent support"),
            Command("Reading mode", "Low brightness, silent, DND on"),
            Command("Emergency", "Max volume, max brightness, DND off"),
            Command("Daily report", "Tasks and productivity score; screen-time data is unavailable"),
            Command("Optimize my phone", "Checks storage, battery, connection"),
            Command("Prepare my class materials",
                "Opens files, creates checklist")
        )),
        Category("Search and Web", "🔍", listOf(
            Command("Search for Nigerian recipes", "Opens browser search"),
            Command("Google how to code in Python", "Alternative for search"),
            Command("YouTube search lofi music", "Searches YouTube directly")
        )),
        Category("Information", "ℹ️", listOf(
            Command("What time is it", "Tells the current time"),
            Command("What date is it", "Tells today's date"),
            Command("Battery level", "Reports current battery percentage"),
            Command("Battery percentage", "Alternative for battery level"),
            Command("Check internet", "Checks internet connection type"),
            Command("Am I connected", "Alternative for check internet"),
            Command("What WiFi am I on", "Reports current WiFi network name"),
            Command("How much storage", "Reports available storage space"),
            Command("What phone do I have", "Reports device model and Android version"),
            Command("Weather in Lagos", "Gets weather for any city"),
            Command("Latest news", "Gets today's top headlines")
        )),
        Category("Calculations", "🧮", listOf(
            Command("Calculate 25 times 4", "Performs any calculation"),
            Command("What is 500 divided by 8", "Alternative calculation phrase"),
            Command("What is 15 percent of 200", "Percentage calculation")
        )),
        Category("Conversation", "💬", listOf(
            Command("Tell me a joke", "Gideon tells a joke"),
            Command("How are you", "Conversational greeting"),
            Command("Who are you", "Gideon introduces himself"),
            Command("Who created you", "Tells you about Alexsco"),
            Command("What can you do", "Lists Gideon's capabilities"),
            Command("Help", "Shows available help")
        ))
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUI()
    }

    private fun buildUI() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(darkBg)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

        root.addView(buildHeader())

        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 8.dp, 0, 60.dp)
        }

        // intro card
        content.addView(buildIntroCard())

        categories.forEach { category ->
            content.addView(buildCategory(category))
        }

        scroll.addView(content)
        root.addView(scroll)
        setContentView(root)
        window.statusBarColor = darkHeader
    }

    private fun buildHeader(): LinearLayout {
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(darkHeader)
            setPadding(16.dp, 20.dp, 16.dp, 20.dp)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val backBtn = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_revert)
            setColorFilter(accentBlue)
            background = null
            val p = LinearLayout.LayoutParams(40.dp, 40.dp)
            p.setMargins(0, 0, 12.dp, 0)
            layoutParams = p
            setOnClickListener { finish() }
        }

        val title = TextView(this).apply {
            text = "COMMANDS"
            textSize = 18f
            setTextColor(accentBlue)
            setTypeface(null, Typeface.BOLD)
            letterSpacing = 0.1f
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
        }

        val countLabel = TextView(this).apply {
            val total = categories.sumOf { it.commands.size }
            text = "$total commands"
            textSize = 12f
            setTextColor(textMuted)
        }

        header.addView(backBtn)
        header.addView(title)
        header.addView(countLabel)
        return header
    }

    private fun buildIntroCard(): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                setColor(Color.parseColor("#0A1628"))
                setStroke(1, Color.parseColor("#1E3A5F"))
                cornerRadius = 14f.dp
            }
            setPadding(20.dp, 16.dp, 20.dp, 16.dp)
            val p = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            p.setMargins(16.dp, 16.dp, 16.dp, 8.dp)
            layoutParams = p
        }

        val title = TextView(this).apply {
            text = "How to use Gideon"
            textSize = 14f
            setTextColor(textPrimary)
            setTypeface(null, Typeface.BOLD)
            val p = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            p.bottomMargin = 8.dp
            layoutParams = p
        }

        val body = TextView(this).apply {
            text = "Type or say any command below. You can also say " +
                "\"Hey Gideon\" when the app is open to activate voice mode. " +
                "Commands are not case sensitive. Gideon understands natural " +
                "variations, so you do not need to say the exact phrase shown."
            textSize = 13f
            setTextColor(textSecondary)
            setLineSpacing(4f, 1f)
        }

        card.addView(title)
        card.addView(body)
        return card
    }

    private fun buildCategory(category: Category): LinearLayout {
        val section = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            p.topMargin = 8.dp
            layoutParams = p
        }

        // category header
        val catHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(20.dp, 14.dp, 20.dp, 10.dp)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val iconView = TextView(this).apply {
            text = category.icon
            textSize = 18f
            val p = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            p.setMargins(0, 0, 10.dp, 0)
            layoutParams = p
        }

        val titleView = TextView(this).apply {
            text = category.title.uppercase()
            textSize = 11f
            setTextColor(accentBlue)
            setTypeface(null, Typeface.BOLD)
            letterSpacing = 0.12f
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
        }

        val countView = TextView(this).apply {
            text = "${category.commands.size}"
            textSize = 11f
            setTextColor(textMuted)
        }

        catHeader.addView(iconView)
        catHeader.addView(titleView)
        catHeader.addView(countView)
        section.addView(catHeader)

        // command rows
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                setColor(darkSurface)
                setStroke(1, darkDivider)
                cornerRadius = 12f.dp
            }
            val p = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            p.setMargins(16.dp, 0, 16.dp, 4.dp)
            layoutParams = p
        }

        category.commands.forEachIndexed { index, command ->
            card.addView(buildCommandRow(command))
            if (index < category.commands.size - 1) {
                card.addView(buildDivider())
            }
        }

        section.addView(card)
        return section
    }

    private fun buildCommandRow(command: Command): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16.dp, 12.dp, 16.dp, 12.dp)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val phraseRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val micDot = View(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.parseColor("#1E3A5F"))
            }
            val p = LinearLayout.LayoutParams(6.dp, 6.dp)
            p.setMargins(0, 0, 10.dp, 0)
            p.gravity = Gravity.CENTER_VERTICAL
            layoutParams = p
        }

        val phraseView = TextView(this).apply {
            text = "\"${command.phrase}\""
            textSize = 14f
            setTextColor(textPrimary)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
        }

        phraseRow.addView(micDot)
        phraseRow.addView(phraseView)

        val descView = TextView(this).apply {
            text = command.description
            textSize = 12f
            setTextColor(textSecondary)
            val p = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            p.topMargin = 3.dp
            p.setMargins(16.dp, 3.dp, 0, 0)
            layoutParams = p
        }

        row.addView(phraseRow)
        row.addView(descView)
        return row
    }

    private fun buildDivider(): View {
        return View(this).apply {
            setBackgroundColor(darkDivider)
            val p = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 1
            )
            p.setMargins(16.dp, 0, 16.dp, 0)
            layoutParams = p
        }
    }

    override fun onBackPressed() {
        super.onBackPressed()
        overridePendingTransition(
            android.R.anim.slide_in_left,
            android.R.anim.slide_out_right
        )
    }

    private val Int.dp: Int
        get() = (this * resources.displayMetrics.density).toInt()

    private val Float.dp: Float
        get() = (this * resources.displayMetrics.density)
}
