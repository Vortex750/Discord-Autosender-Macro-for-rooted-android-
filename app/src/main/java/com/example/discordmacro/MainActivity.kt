package com.example.discordmacro

import android.content.Context
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject

// VortexXhub: multi-instance Discord auto-sender for ROOTED Android.
// One instance = one channel + its own messages and timing.
// Top of the list = highest priority. Each enabled instance runs on its own timer;
// if two are due at the same time, the higher one goes first.

class MainActivity : AppCompatActivity() {

    private data class Inst(
        val id: Long, val name: String, val link: String, val msgs: String,
        val gap: Int?, val loops: Int, val forever: Boolean, val enabled: Boolean
    )
    private data class Node(val cls: String, val desc: String, val pkg: String,
                            val clickable: Boolean, val cx: Int, val cy: Int)

    @Volatile private var list: List<Inst> = emptyList()
    @Volatile private var worker: Thread? = null
    private lateinit var root: LinearLayout
    private lateinit var listBox: LinearLayout
    private lateinit var startBtn: Button
    private lateinit var status: TextView
    private lateinit var rootText: TextView
    private lateinit var stateText: TextView
    private lateinit var closeBox: CheckBox

    private val BG = 0xFF0E1014.toInt()
    private val CARD = 0xFF171A21.toInt()
    private val FIELD = 0xFF20242D.toInt()
    private val ACCENT = 0xFF7C5CFF.toInt()
    private val TXT = 0xFFF2F3F7.toInt()
    private val MUTED = 0xFF8A90A0.toInt()
    private val GREEN = 0xFF3DDC84.toInt()
    private val RED = 0xFFE5484D.toInt()
    private val linkRx = Regex("""https://(www\.)?discord(app)?\.com/channels/(@me|\d+)/\d+""")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun rounded(color: Int, r: Int) = android.graphics.drawable.GradientDrawable().apply {
        setColor(color); cornerRadius = dp(r).toFloat()
    }
    private fun ok(i: Inst) = linkRx.matches(i.link.trim()) && i.msgs.lines().any { it.isNotBlank() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = BG
        load()

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(24))
            setBackgroundColor(BG)
        }
        root.addView(TextView(this).apply {
            text = "VortexXhub"; setTextColor(TXT); textSize = 26f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        root.addView(TextView(this).apply {
            text = "Discord auto-sender for rooted Android"; setTextColor(MUTED); textSize = 13f
            setPadding(0, dp(2), 0, dp(16))
        })

        val st = card("STATUS")
        rootText = TextView(this).apply {
            text = "Root: checking..."; setTextColor(MUTED); textSize = 15f; setPadding(0, dp(8), 0, 0)
        }
        stateText = TextView(this).apply {
            text = "State: Idle"; setTextColor(MUTED); textSize = 15f; setPadding(0, dp(4), 0, 0)
        }
        st.addView(rootText); st.addView(stateText)
        st.addView(btn("Check root", FIELD, ACCENT) { checkRoot() })

        root.addView(TextView(this).apply {
            text = "INSTANCES  (top = highest priority)"; setTextColor(ACCENT); textSize = 12f
            typeface = android.graphics.Typeface.DEFAULT_BOLD; letterSpacing = 0.08f
            setPadding(dp(4), dp(4), 0, dp(8))
        })
        listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(listBox)
        root.addView(btn("+ Add instance", FIELD, ACCENT) {
            edit(Inst(System.currentTimeMillis(), "Instance ${list.size + 1}", "", "", null, 1, false, true), true)
        })

        val opt = card("OPTIONS")
        closeBox = CheckBox(this).apply {
            text = "Close Discord when everything is done"; isChecked = true; setTextColor(TXT)
            buttonTintList = android.content.res.ColorStateList.valueOf(ACCENT)
        }
        opt.addView(closeBox)

        startBtn = btn("Start", ACCENT, TXT) { toggleRun() }
        startBtn.textSize = 16f
        startBtn.layoutParams = LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(4) }
        root.addView(startBtn)
        status = TextView(this).apply {
            text = "Ready."; setTextColor(MUTED); textSize = 14f; setPadding(dp(4), dp(12), dp(4), 0)
        }
        root.addView(status)

        setContentView(ScrollView(this).apply { setBackgroundColor(BG); addView(root) })
        render()
        checkRoot()
    }

    // ---------- UI helpers ----------
    private fun card(title: String): LinearLayout {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(14))
            background = rounded(CARD, 16)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
        }
        c.addView(TextView(this).apply {
            text = title; setTextColor(ACCENT); textSize = 12f
            typeface = android.graphics.Typeface.DEFAULT_BOLD; letterSpacing = 0.08f
        })
        root.addView(c)
        return c
    }

    private fun btn(caption: String, bg: Int, fg: Int, onClick: () -> Unit) = Button(this).apply {
        this.text = caption; isAllCaps = false; setTextColor(fg)
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        background = rounded(bg, 12)
        layoutParams = LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) }
        setOnClickListener { onClick() }
    }

    private fun small(caption: String, onClick: () -> Unit) = Button(this).apply {
        this.text = caption; isAllCaps = false; setTextColor(TXT); textSize = 13f
        background = rounded(FIELD, 10)
        layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(6) }
        setOnClickListener { onClick() }
    }

    private fun styleStart(running: Boolean) = runOnUiThread {
        startBtn.text = if (running) "Stop" else "Start"
        startBtn.background = rounded(if (running) RED else ACCENT, 12)
    }

    // ---------- instance list ----------
    private fun render() {
        listBox.removeAllViews()
        if (list.isEmpty()) listBox.addView(TextView(this).apply {
            text = "No instances yet. Tap + Add instance."; setTextColor(MUTED)
            setPadding(dp(4), dp(4), dp(4), dp(8))
        })
        list.forEachIndexed { i, ins ->
            val c = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = rounded(CARD, 16)
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
            }
            val top = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            }
            top.addView(TextView(this).apply {
                text = "#${i + 1}  ${ins.name}"; setTextColor(TXT); textSize = 16f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            })
            top.addView(Switch(this).apply {
                isChecked = ins.enabled
                setOnCheckedChangeListener { _, on ->
                    update(list.map { if (it.id == ins.id) it.copy(enabled = on) else it })
                }
            })
            c.addView(top)
            val n = ins.msgs.lines().count { it.isNotBlank() }
            val warn = if (ok(ins)) "" else "\nNeeds a valid link and a message"
            c.addView(TextView(this).apply {
                text = "$n msg  |  every ${ins.gap ?: "60-75"}s  |  " +
                    (if (ins.forever) "forever" else "${ins.loops}x") + warn
                setTextColor(if (ok(ins)) MUTED else RED); textSize = 13f
                setPadding(0, dp(4), 0, dp(8))
            })
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(small("Up") { move(i, -1) })
            row.addView(small("Down") { move(i, 1) })
            row.addView(small("Edit") { edit(ins, false) })
            row.addView(small("Delete") {
                AlertDialog.Builder(this).setTitle("Delete ${ins.name}?")
                    .setPositiveButton("Delete") { _, _ -> update(list.filter { it.id != ins.id }) }
                    .setNegativeButton("Cancel", null).show()
            })
            c.addView(row)
            listBox.addView(c)
        }
    }

    private fun move(i: Int, d: Int) {
        val j = i + d
        if (j !in list.indices) return
        val m = list.toMutableList()
        val t = m[i]; m[i] = m[j]; m[j] = t
        update(m)
    }

    private fun update(newList: List<Inst>) {
        list = newList; save(); runOnUiThread { render() }
    }

    private fun edit(ins: Inst, isNew: Boolean) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        fun f(hint: String, v: String, number: Boolean = false, lines: Int = 1): EditText {
            val e = EditText(this).apply {
                this.hint = hint; setText(v)
                if (number) inputType = android.text.InputType.TYPE_CLASS_NUMBER
                if (lines > 1) { minLines = lines; gravity = Gravity.TOP }
            }
            box.addView(e); return e
        }
        val name = f("Name", ins.name)
        val link = f("Channel link (long-press channel > Copy Link)", ins.link)
        val msgs = f("Messages, one per line", ins.msgs, lines = 4)
        val gap = f("Seconds between messages (min 10). Empty = random 60-75s", ins.gap?.toString() ?: "", number = true)
        val loops = f("Times through the list", ins.loops.toString(), number = true)
        val forever = CheckBox(this).apply { text = "Repeat forever"; isChecked = ins.forever }
        box.addView(forever)
        AlertDialog.Builder(this)
            .setTitle(if (isNew) "New instance" else "Edit instance")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Save") { _, _ ->
                val u = ins.copy(
                    name = name.text.toString().ifBlank { ins.name },
                    link = link.text.toString().trim(),
                    msgs = msgs.text.toString(),
                    gap = gap.text.toString().toIntOrNull()?.coerceAtLeast(10),
                    loops = (loops.text.toString().toIntOrNull() ?: 1).coerceAtLeast(1),
                    forever = forever.isChecked
                )
                update(if (isNew) list + u else list.map { if (it.id == ins.id) u else it })
            }
            .setNegativeButton("Cancel", null).show()
    }

    // ---------- saving ----------
    private fun save() {
        val a = JSONArray()
        list.forEach {
            a.put(JSONObject().put("id", it.id).put("name", it.name).put("link", it.link)
                .put("msgs", it.msgs).put("gap", it.gap ?: -1).put("loops", it.loops)
                .put("forever", it.forever).put("enabled", it.enabled))
        }
        getSharedPreferences("vx", Context.MODE_PRIVATE).edit().putString("list", a.toString()).apply()
    }

    private fun load() {
        val raw = getSharedPreferences("vx", Context.MODE_PRIVATE).getString("list", null) ?: return
        try {
            val a = JSONArray(raw)
            list = (0 until a.length()).map { k ->
                val o = a.getJSONObject(k)
                Inst(o.getLong("id"), o.getString("name"), o.getString("link"), o.getString("msgs"),
                    o.getInt("gap").takeIf { g -> g >= 0 }, o.getInt("loops"),
                    o.getBoolean("forever"), o.getBoolean("enabled"))
            }
        } catch (_: Exception) {}
    }

    // ---------- the runner ----------
    private fun toggleRun() {
        if (worker != null) { worker?.interrupt(); return }
        if (list.none { it.enabled && ok(it) }) {
            say("Turn on at least one instance that has a valid link and a message."); return
        }
        styleStart(true); setState(true)
        val close = closeBox.isChecked
        worker = Thread {
            try {
                val due = HashMap<Long, Long>()
                val idx = HashMap<Long, Int>()
                val rounds = HashMap<Long, Int>()
                val done = HashSet<Long>()
                var cur: String? = null
                var send: Pair<Int, Int>? = null
                var sent = 0
                while (true) {
                    val now = System.currentTimeMillis()
                    val live = list.filter { it.enabled && ok(it) && it.id !in done }
                    if (live.isEmpty()) break
                    val ready = live.firstOrNull { (due[it.id] ?: 0L) <= now }  // list order = priority
                    if (ready == null) {
                        val next = live.minOf { due[it.id] ?: 0L }
                        say("Waiting. Next one in ${((next - now) / 1000).coerceAtLeast(0)}s")
                        Thread.sleep(minOf(1000L, (next - now).coerceAtLeast(50L)))
                        continue
                    }
                    val msgs = ready.msgs.lines().filter { it.isNotBlank() }
                    val link = ready.link.trim()
                    if (link != cur) {
                        say("Opening ${ready.name}...")
                        su("am start -a android.intent.action.VIEW -d ${q(link)} com.discord")
                        Thread.sleep(2500)
                        var box: Pair<Int, Int>? = null
                        val deadline = System.currentTimeMillis() + 40_000
                        while (box == null && System.currentTimeMillis() < deadline) {
                            box = findBox(dumpUi())
                            if (box == null) Thread.sleep(500)
                        }
                        if (box == null) {
                            say("Couldn't find the message box for ${ready.name}. Retrying soon.")
                            due[ready.id] = System.currentTimeMillis() + 30_000
                            continue
                        }
                        su("input tap ${box.first} ${box.second}")
                        Thread.sleep(800)
                        cur = link
                    }
                    val i = (idx[ready.id] ?: 0).coerceAtMost(msgs.size - 1)
                    su("input text ${q(msgs[i].replace(" ", "%s"))}")
                    Thread.sleep(500)
                    if (send == null) send = findSend(dumpUi())
                    if (send == null) { say("Couldn't find the send button."); return@Thread }
                    su("input tap ${send.first} ${send.second}")
                    sent++
                    say("Sent $sent. Last: ${ready.name}")
                    var ni = i + 1
                    if (ni >= msgs.size) {
                        ni = 0
                        val r = (rounds[ready.id] ?: 0) + 1
                        rounds[ready.id] = r
                        if (!ready.forever && r >= ready.loops) done.add(ready.id)
                    }
                    idx[ready.id] = ni
                    due[ready.id] = System.currentTimeMillis() + (ready.gap ?: (60..75).random()) * 1000L
                }
                say("Done. All instances finished or turned off.")
            } catch (e: InterruptedException) {
                say("Stopped.")
            } catch (e: Exception) {
                say("Error: ${e.message}. Is root granted?")
            } finally {
                if (close) try { su("am force-stop com.discord") } catch (_: Exception) {}
                worker = null
                styleStart(false); setState(false)
            }
        }.also { it.start() }
    }

    private fun say(t: String) = runOnUiThread { status.text = t }

    private fun setState(running: Boolean) = runOnUiThread {
        stateText.text = if (running) "State: RUNNING" else "State: Idle"
        stateText.setTextColor(if (running) GREEN else MUTED)
    }

    private fun checkRoot() {
        runOnUiThread { rootText.text = "Root: checking..."; rootText.setTextColor(MUTED) }
        Thread {
            val ok = try {
                val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
                val out = p.inputStream.bufferedReader().readText()
                p.waitFor()
                out.contains("uid=0")
            } catch (e: Exception) { false }
            runOnUiThread {
                rootText.text = if (ok) "Root: GRANTED (on)" else "Root: NOT available (off or denied)"
                rootText.setTextColor(if (ok) GREEN else RED)
            }
        }.start()
    }

    private fun q(s: String) = "'" + s.replace("'", "'\\''") + "'"

    private fun su(cmd: String) {
        Runtime.getRuntime().exec(arrayOf("su", "-c", cmd)).waitFor()
    }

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
