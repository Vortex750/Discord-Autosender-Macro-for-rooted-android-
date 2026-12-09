package com.example.discordmacro

import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

// Discord macro for ROOTED Android.
// Paste a channel link, type your messages, pick a gap, hit Start.
// It waits for Discord to be ready by itself, finds the message box and
// send button by itself, sends, and (optionally) closes Discord.

class MainActivity : AppCompatActivity() {

    @Volatile private var worker: Thread? = null
    private lateinit var startBtn: Button
    private lateinit var status: TextView
    private lateinit var rootText: TextView
    private lateinit var stateText: TextView

    private data class Node(val cls: String, val desc: String, val pkg: String,
                            val clickable: Boolean, val cx: Int, val cy: Int)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        fun label(t: String) = root.addView(TextView(this).apply { text = t })
        fun field(hint: String, value: String = "", number: Boolean = false, lines: Int = 1): EditText {
            val e = EditText(this).apply {
                this.hint = hint
                setText(value)
                if (number) inputType = android.text.InputType.TYPE_CLASS_NUMBER
                if (lines > 1) { minLines = lines; gravity = android.view.Gravity.TOP }
            }
            root.addView(e)
            return e
        }

        rootText = TextView(this).apply { text = "Root: checking..."; textSize = 16f }
        stateText = TextView(this).apply { text = "State: Idle"; textSize = 16f }
        root.addView(rootText)
        root.addView(stateText)
        root.addView(Button(this).apply {
            text = "Check root"
            setOnClickListener { checkRoot() }
        })

        label("Channel link (long-press the channel in Discord > Copy Link)")
        val linkF = field("https://discord.com/channels/...")

        label("Messages (one per line, plain text)")
        val msgF = field("hey\nsecond message", lines = 4)

        label("Seconds between messages (minimum 10)")
        val gapF = field("Seconds, e.g. 30", number = true)

        label("Times to go through the list")
        val loopF = field("Times, e.g. 1", number = true)
        val foreverBox = CheckBox(this).apply { text = "Repeat forever (until you press Stop)" }
        root.addView(foreverBox)

        val closeBox = CheckBox(this).apply { text = "Close Discord when done"; isChecked = true }
        root.addView(closeBox)

        label("Backup tap spots. Leave empty. Only used if auto-detect fails.")
        val boxX = field("Message box X", number = true)
        val boxY = field("Message box Y (keyboard closed)", number = true)
        val sendX = field("Send button X", number = true)
        val sendY = field("Send button Y (keyboard open)", number = true)

        startBtn = Button(this).apply { text = "Start" }
        root.addView(startBtn)
        status = TextView(this).apply { text = "Ready." }
        root.addView(status)

        setContentView(ScrollView(this).apply { addView(root) })
        checkRoot()

        startBtn.setOnClickListener {
            if (worker != null) { worker?.interrupt(); return@setOnClickListener }

            val link = Regex("""https://(www\.)?discord(app)?\.com/channels/(@me|\d+)/\d+""")
                .find(linkF.text.toString().trim())?.value
            if (link == null) { say("That doesn't look like a Discord channel link."); return@setOnClickListener }

            val msgs = msgF.text.toString().lines().filter { it.isNotBlank() }
            if (msgs.isEmpty()) { say("Add at least one message."); return@setOnClickListener }

            val gap = (gapF.text.toString().toIntOrNull() ?: 30).coerceAtLeast(10)
            val loops = (loopF.text.toString().toIntOrNull() ?: 1).coerceAtLeast(1)
            val forever = foreverBox.isChecked
            val close = closeBox.isChecked
            val bx = boxX.text.toString().toIntOrNull()
            val by = boxY.text.toString().toIntOrNull()
            val sx = sendX.text.toString().toIntOrNull()
            val sy = sendY.text.toString().toIntOrNull()

            startBtn.text = "Stop"
            setState(true)
            worker = Thread {
                try {
                    say("Opening channel...")
                    su("am start -a android.intent.action.VIEW -d ${q(link)} com.discord")

                    // Wait until the message box shows up. No fixed delay.
                    say("Waiting for Discord to be ready...")
                    var box: Pair<Int, Int>? = null
                    val deadline = System.currentTimeMillis() + 60_000
                    while (box == null && System.currentTimeMillis() < deadline) {
                        box = findBox(dumpUi())
                        if (box == null) Thread.sleep(500)
                    }
                    if (box == null && bx != null && by != null) box = Pair(bx, by)
                    if (box == null) {
                        say("Couldn't find the message box. Fill in the backup tap spots.")
                        return@Thread
                    }

                    su("input tap ${box.first} ${box.second}")  // keyboard opens and stays open
                    Thread.sleep(800)

                    var send: Pair<Int, Int>? = null
                    var n = 0
                    var round = 0
                    while (forever || round < loops) {
                        for (t in msgs) {
                            if (n > 0) Thread.sleep(gap * 1000L)
                            su("input text ${q(t.replace(" ", "%s"))}")
                            Thread.sleep(500)
                            if (send == null) {
                                send = findSend(dumpUi())
                                if (send == null && sx != null && sy != null) send = Pair(sx, sy)
                            }
                            if (send == null) {
                                say("Couldn't find the send button. Fill in the backup tap spots.")
                                return@Thread
                            }
                            su("input tap ${send.first} ${send.second}")
                            n++
                            say(if (forever) "Sent $n" else "Sent $n/${loops * msgs.size}")
                        }
                        round++
                    }
                    say("Done.")
                } catch (e: InterruptedException) {
                    say("Stopped.")
                } catch (e: Exception) {
                    say("Error: ${e.message}. Is root granted?")
                } finally {
                    if (close) try { su("am force-stop com.discord") } catch (_: Exception) {}
                    worker = null
                    runOnUiThread { startBtn.text = "Start" }
                    setState(false)
                }
            }.also { it.start() }
        }
    }

    private fun say(t: String) = runOnUiThread { status.text = t }

    private fun setState(running: Boolean) = runOnUiThread {
        stateText.text = if (running) "State: RUNNING" else "State: Idle"
    }

    // Asks for root and checks that we really got uid 0.
    private fun checkRoot() {
        runOnUiThread { rootText.text = "Root: checking..." }
        Thread {
            val ok = try {
                val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
                val out = p.inputStream.bufferedReader().readText()
                p.waitFor()
                out.contains("uid=0")
            } catch (e: Exception) {
                false
            }
            runOnUiThread {
                rootText.text = if (ok) "Root: GRANTED (on)" else "Root: NOT available (off or denied)"
            }
        }.start()
    }

    private fun q(s: String) = "'" + s.replace("'", "'\\''") + "'"

    private fun su(cmd: String) {
        Runtime.getRuntime().exec(arrayOf("su", "-c", cmd)).waitFor()
    }

    // Reads what's on screen right now as XML.
    private fun dumpUi(): String {
        val f = "/data/local/tmp/dc_ui.xml"
        val p = Runtime.getRuntime().exec(arrayOf(
            "su", "-c", "rm -f $f; uiautomator dump $f >/dev/null 2>&1; cat $f"
        ))
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        return out
    }

    private fun nodes(xml: String): List<Node> =
        Regex("<node [^>]*>").findAll(xml).mapNotNull { m ->
            val s = m.value
            fun a(name: String) =
                Regex("\\b$name=\"([^\"]*)\"").find(s)?.groupValues?.get(1) ?: ""
            val b = Regex("\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]").find(a("bounds"))
                ?: return@mapNotNull null
            val (l, t, r, bm) = b.destructured
            Node(
                cls = a("class"), desc = a("content-desc"), pkg = a("package"),
                clickable = a("clickable") == "true",
                cx = (l.toInt() + r.toInt()) / 2, cy = (t.toInt() + bm.toInt()) / 2
            )
        }.toList()

    private fun findBox(xml: String): Pair<Int, Int>? =
        nodes(xml).firstOrNull { it.pkg == "com.discord" && it.cls == "android.widget.EditText" }
            ?.let { Pair(it.cx, it.cy) }

    private fun findSend(xml: String): Pair<Int, Int>? =
        nodes(xml).firstOrNull {
            it.pkg == "com.discord" && it.clickable &&
                it.cls != "android.widget.EditText" &&
                it.desc.contains("send", ignoreCase = true)
        }?.let { Pair(it.cx, it.cy) }
}
