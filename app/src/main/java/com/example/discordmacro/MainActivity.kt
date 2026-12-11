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
        val gap: Int?, val loops: Int, val forever: Boolean, val enabled: Boolean,
        val one: Boolean = false
    )
    private data class Node(
        val cls: String, val desc: String, val pkg: String,
        val text: String, val hint: String, val resourceId: String,
        val editable: Boolean, val clickable: Boolean, val cx: Int, val cy: Int
    )

    @Volatile private var list: List<Inst> = emptyList()
    @Volatile private var worker: Thread? = null
    private lateinit var root: LinearLayout
    private lateinit var listBox: LinearLayout
    private lateinit var startBtn: Button
    private lateinit var status: TextView
    private lateinit var rootText: TextView
    private lateinit var stateText: TextView
    private lateinit var closeBox: Switch
    private lateinit var rootDot: android.view.View
    private lateinit var activeText: TextView
    private lateinit var totalInstancesText: TextView
    private lateinit var readyInstancesText: TextView

    private val BG = 0xFF080B12.toInt()
    private val CARD = 0xFF111827.toInt()
    private val BORDER = 0xFF1F2A3D.toInt()
    private val FIELD = 0xFF182033.toInt()
    private val PILL = 0xFF1B2335.toInt()
    private val ACCENT = 0xFF5B7CFF.toInt()
    private val TXT = 0xFFF3F5FA.toInt()
    private val MUTED = 0xFF9AA4B8.toInt()
    private val GREEN = 0xFF22C55E.toInt()
    private val RED = 0xFFFF6B81.toInt()
    private val DARKTXT = 0xFF04210F.toInt()
    private val linkRx = Regex("""https://(www\.)?discord(app)?\.com/channels/(@me|\d+)/\d+""")

    private fun prefs() = getSharedPreferences("vx", Context.MODE_PRIVATE)
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun rounded(color: Int, r: Int, stroke: Int = 0) =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(color); cornerRadius = dp(r).toFloat()
            if (stroke != 0) setStroke(dp(1), stroke)
        }
    private fun oval(color: Int) = android.graphics.drawable.GradientDrawable().apply {
        shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(color)
    }
    // "One message" mode keeps the whole text (with line breaks) as a single message.
    private fun parseMsgs(i: Inst): List<String> =
        if (i.one) listOf(i.msgs.trim()).filter { it.isNotBlank() }
        else i.msgs.lines().filter { it.isNotBlank() }

    // Types one message. Line breaks are sent as the Enter key inside the message box.
    private fun typeMessage(msg: String) {
        msg.lines().forEachIndexed { k, ln ->
            if (k > 0) su("input keyevent 66")
            if (ln.isNotEmpty()) su("input text ${q(ln.replace(" ", "%s"))}")
        }
    }

    private fun ok(i: Inst) = linkRx.matches(i.link.trim()) && i.msgs.lines().any { it.isNotBlank() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = BG
        window.navigationBarColor = BG
        load()

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(24), dp(18), dp(28))
            setBackgroundColor(BG)
        }

        // Brand header
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(22))
        }
        val mark = ImageView(this).apply {
            setImageResource(R.drawable.vortexxauto_logo)
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(12) }
            contentDescription = "VortexXAuto logo"
        }
        brand.addView(mark)
        val brandCopy = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        brandCopy.addView(TextView(this).apply {
            text = "VortexXAuto"; setTextColor(TXT); textSize = 22f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        brandCopy.addView(TextView(this).apply {
            text = "DISCORD AUTOMATION"; setTextColor(MUTED); textSize = 10f
            letterSpacing = 0.16f
        })
        brand.addView(brandCopy)
        val menuButton = TextView(this).apply {
            text = "☰"; gravity = Gravity.CENTER
            setTextColor(TXT); textSize = 24f
            background = rounded(CARD, 12, BORDER)
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(10) }
            contentDescription = "Open navigation menu"
            setOnClickListener { showNavigationDrawer() }
        }
        brand.addView(menuButton)
        brand.addView(TextView(this).apply {
            text = "ROOT MODE"; setTextColor(0xFFB7C5FF.toInt()); textSize = 10f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            background = rounded(0xFF202B49.toInt(), 20)
            setPadding(dp(11), dp(7), dp(11), dp(7))
        })
        root.addView(brand)

        // Dashboard introduction
        root.addView(TextView(this).apply {
            text = "Your workspace"; setTextColor(TXT); textSize = 27f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        root.addView(TextView(this).apply {
            text = "Manage your Discord automation from one place."
            setTextColor(MUTED); textSize = 14f
            setPadding(0, dp(5), 0, dp(18))
        })

        // Root readiness card
        val st = card()
        st.setOnClickListener { checkRoot() }
        val stRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        }
        rootDot = android.view.View(this).apply {
            background = oval(MUTED)
            layoutParams = LinearLayout.LayoutParams(dp(12), dp(12)).apply { marginEnd = dp(14) }
        }
        val stCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        stCol.addView(TextView(this).apply {
            text = "Root access"; setTextColor(TXT); textSize = 15f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        rootText = TextView(this).apply {
            text = "Checking root..."; setTextColor(MUTED); textSize = 12f
        }
        stCol.addView(rootText)
        stateText = TextView(this).apply {
            text = "IDLE"; setTextColor(MUTED); textSize = 11f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            background = rounded(PILL, 20); setPadding(dp(12), dp(7), dp(12), dp(7))
        }
        stRow.addView(rootDot); stRow.addView(stCol); stRow.addView(stateText)
        st.addView(stRow)

        // At-a-glance dashboard stats
        val stats = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(18) }
        }
        fun statCard(label: String): Pair<LinearLayout, TextView> {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(15), dp(15), dp(12), dp(15))
                background = rounded(CARD, 17, BORDER)
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            }
            box.addView(TextView(this).apply {
                text = label; setTextColor(MUTED); textSize = 12f
            })
            val value = TextView(this).apply {
                text = "0"; setTextColor(TXT); textSize = 25f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setPadding(0, dp(5), 0, 0)
            }
            box.addView(value)
            return Pair(box, value)
        }
        val totalCard = statCard("TOTAL INSTANCES")
        val readyCard = statCard("READY TO RUN")
        totalInstancesText = totalCard.second
        readyInstancesText = readyCard.second
        stats.addView(totalCard.first)
        stats.addView(android.view.View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(10), 1)
        })
        stats.addView(readyCard.first)
        root.addView(stats)

        val hdr = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(8))
        }
        hdr.addView(TextView(this).apply {
            text = "Automation instances"; setTextColor(TXT); textSize = 19f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        activeText = TextView(this).apply {
            text = "0 enabled"; setTextColor(MUTED); textSize = 12f
        }
        hdr.addView(activeText)
        root.addView(hdr)
        root.addView(TextView(this).apply {
            text = "Your saved channels, ordered by priority."
            setTextColor(MUTED); textSize = 13f
            setPadding(dp(2), 0, 0, dp(12))
        })
        listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(listBox)
        root.addView(btn("+  Add instance", ACCENT, TXT) {
            edit(Inst(System.currentTimeMillis(), "Instance ${list.size + 1}", "", "", null, 1, false, true), true)
        })
        (root.getChildAt(root.childCount - 1).layoutParams as LinearLayout.LayoutParams).bottomMargin = dp(14)

        val opt = card("RUN OPTIONS")
        closeBox = Switch(this).apply {
            text = "Close Discord when everything is done"; isChecked = prefs().getBoolean("close_discord", true); setTextColor(TXT)
            textSize = 13f
            thumbTintList = android.content.res.ColorStateList.valueOf(ACCENT)
            trackTintList = android.content.res.ColorStateList.valueOf(0xFF526078.toInt())
            setOnCheckedChangeListener { _, checked -> prefs().edit().putBoolean("close_discord", checked).apply() }
        }
        opt.addView(closeBox)

        startBtn = btn("Start automation", GREEN, DARKTXT) { toggleRun() }
        startBtn.textSize = 16f
        startBtn.layoutParams = LinearLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(2) }
        root.addView(startBtn)
        status = TextView(this).apply {
            text = "Ready when you are."; setTextColor(MUTED); textSize = 13f
            setPadding(dp(4), dp(12), dp(4), 0)
        }
        root.addView(status)
        setContentView(ScrollView(this).apply {
            setBackgroundColor(BG)
            isFillViewport = true
            addView(root)
        })
        render()
        checkRoot()
    }

    private fun showNavigationDrawer() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(16), dp(20))
            background = rounded(CARD, 22, BORDER)
        }
        val drawerBrand = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(22))
        }
        drawerBrand.addView(ImageView(this).apply {
            setImageResource(R.drawable.vortexxauto_logo)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(12) }
            contentDescription = "VortexXAuto logo"
        })
        val drawerBrandCopy = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        drawerBrandCopy.addView(TextView(this).apply {
            text = "VortexXAuto"; setTextColor(TXT); textSize = 19f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        drawerBrandCopy.addView(TextView(this).apply {
            text = "DISCORD AUTOMATION"; setTextColor(MUTED); textSize = 9f
            letterSpacing = 0.14f
            setPadding(0, dp(3), 0, 0)
        })
        drawerBrand.addView(drawerBrandCopy)
        panel.addView(drawerBrand)
        var drawer: android.widget.PopupWindow? = null
        fun item(label: String, icon: String, selected: Boolean = false, action: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), 0, dp(12), 0)
                background = rounded(if (selected) 0xFF202B49.toInt() else CARD, 13)
                layoutParams = LinearLayout.LayoutParams(-1, dp(50)).apply {
                    bottomMargin = dp(7)
                }
                isClickable = true
                isFocusable = true
                setOnClickListener { drawer?.dismiss(); action() }
            }
            row.addView(TextView(this).apply {
                text = icon; setTextColor(if (selected) 0xFFB7C5FF.toInt() else MUTED)
                textSize = 18f
                layoutParams = LinearLayout.LayoutParams(dp(34), -2)
            })
            row.addView(TextView(this).apply {
                text = label; setTextColor(TXT); textSize = 15f
                typeface = if (selected) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
            })
            panel.addView(row)
        }
        item("Home", "⌂", true) { }
        item("Setup", "☷") { openSetup() }
        item("Logs", "▤") { openLogs() }
        item("Settings", "⚙") { openSettings() }
        val separator = android.view.View(this).apply {
            setBackgroundColor(BORDER)
            layoutParams = LinearLayout.LayoutParams(-1, dp(1)).apply {
                topMargin = dp(10); bottomMargin = dp(12)
            }
        }
        panel.addView(separator)
        item("About", "ⓘ") { openAbout() }
        panel.addView(TextView(this).apply {
            text = "VortexXAuto • Premium"; setTextColor(MUTED); textSize = 11f
            setPadding(dp(4), dp(18), 0, 0)
        })
        drawer = android.widget.PopupWindow(
            panel, dp(286), -1, true
        ).apply {
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            elevation = dp(18).toFloat()
            isOutsideTouchable = true
            animationStyle = android.R.style.Animation_Dialog
        }
        drawer?.showAtLocation(root, Gravity.START or Gravity.TOP, dp(10), dp(8))
    }

    private fun openLogs() {
        val entries = try { JSONArray(prefs().getString("activity_logs", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
        val all = (0 until entries.length()).mapNotNull { entries.optJSONObject(it) }.reversed()
        val successCount = all.count { it.optString("level") == "SUCCESS" }
        val errorCount = all.count { it.optString("level") == "ERROR" }
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(TextView(this).apply {
            text = " $successCount successful     •     $errorCount issues     •     ${all.size} total"
            setTextColor(MUTED); textSize = 12f; setPadding(0, dp(10), 0, dp(12))
        })
        val filters = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(filters); body.addView(rows)
        var selected = "ALL"
        fun renderHistory() {
            rows.removeAllViews()
            val shown = all.filter { selected == "ALL" || it.optString("level", "INFO") == selected }
            if (shown.isEmpty()) rows.addView(TextView(this).apply {
                text = if (all.isEmpty()) "No activity yet. Run an instance to see its history here."
                    else "No ${selected.lowercase()} events recorded."
                setTextColor(MUTED); textSize = 14f; setPadding(0, dp(18), 0, dp(12))
            })
            shown.forEach { item ->
                val level = item.optString("level", "INFO")
                val tint = when (level) { "SUCCESS" -> GREEN; "ERROR" -> RED; else -> ACCENT }
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    background = rounded(CARD, 12, BORDER)
                    layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
                }
                val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                top.addView(TextView(this).apply {
                    text = level; setTextColor(tint); textSize = 11f
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                }, LinearLayout.LayoutParams(0, -2, 1f))
                top.addView(TextView(this).apply {
                    text = item.optString("time"); setTextColor(MUTED); textSize = 10f
                })
                card.addView(top)
                val instance = item.optString("instance")
                if (instance.isNotBlank()) card.addView(TextView(this).apply {
                    text = instance; setTextColor(ACCENT); textSize = 12f
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    setPadding(0, dp(5), 0, dp(2))
                })
                card.addView(TextView(this).apply {
                    text = item.optString("message"); setTextColor(TXT); textSize = 13f
                    setPadding(0, dp(3), 0, 0)
                })
                rows.addView(card)
            }
        }
        listOf("ALL", "SUCCESS", "ERROR", "INFO").forEach { key ->
            filters.addView(outline(if (key == "ALL") "All" else key.lowercase().replaceFirstChar { it.uppercase() }) {
                selected = key; renderHistory()
            })
        }
        renderHistory()
        styledDialog("Automation history", body, "Clear history", RED) {
            prefs().edit().putString("activity_logs", "[]").apply()
            say("Activity history cleared.")
        }
    }

    private fun openSetup() {
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(TextView(this).apply {
            text = "VortexXAuto uses Android root access (su) to open Discord, inspect its interface, and enter messages.\n\n1. Install a rooted Android environment (such as Magisk or KernelSU).\n2. Grant VortexXAuto root access when prompted.\n3. Install Discord and sign in normally.\n4. Add a valid channel link and message, then test with a single instance.\n\nNo Android Accessibility Service is currently required by this app."
            setTextColor(TXT); textSize = 14f; setPadding(0, dp(12), 0, dp(8))
        })
        body.addView(outline("Check root access") { checkRoot() })
        styledDialog("Root & setup", body, "Got it", ACCENT) {}
    }

    private fun openAbout() {
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(TextView(this).apply {
            text = "VortexXAuto\nDiscord automation for rooted Android\n\nVersion 1.0\nDeveloped under VortexXhub\n\nPublic source code and APK releases are available on GitHub."
            setTextColor(TXT); textSize = 14f; setPadding(0, dp(12), 0, dp(14))
        })
        body.addView(outline("Open GitHub repository") {
            try { startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/Vortex750/Discord-Autosender-Macro-for-rooted-android-"))) } catch (_: Exception) {}
        })
        styledDialog("About VortexXAuto", body, "Close", ACCENT) {}
    }

    private fun openSettings() {
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(TextView(this).apply {
            text = "Default interval between messages (seconds)"; setTextColor(MUTED)
            textSize = 13f; setPadding(dp(2), dp(14), 0, dp(6))
        })
        val delay = EditText(this).apply {
            hint = "60"; setText(prefs().getInt("default_gap", 60).toString())
            setTextColor(TXT); setHintTextColor(MUTED); textSize = 15f
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            background = rounded(FIELD, 12, BORDER); setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        body.addView(delay)
        body.addView(TextView(this).apply {
            text = "Used only when an instance has no custom interval. Minimum 10 seconds."
            setTextColor(MUTED); textSize = 12f; setPadding(dp(2), dp(6), 0, dp(8))
        })
        val close = Switch(this).apply {
            text = "Close Discord when automation finishes"
            isChecked = prefs().getBoolean("close_discord", true); setTextColor(TXT)
            buttonTintList = android.content.res.ColorStateList.valueOf(ACCENT)
        }
        val vibrate = Switch(this).apply {
            text = "Vibrate after each successful send"
            isChecked = prefs().getBoolean("vibrate", false); setTextColor(TXT)
            buttonTintList = android.content.res.ColorStateList.valueOf(ACCENT)
            setPadding(0, dp(8), 0, 0)
        }
        body.addView(close); body.addView(vibrate)
        styledDialog("VortexXAuto settings", body, "Save settings", ACCENT) {
            val seconds = (delay.text.toString().toIntOrNull() ?: 60).coerceIn(10, 3600)
            prefs().edit().putInt("default_gap", seconds)
                .putBoolean("close_discord", close.isChecked)
                .putBoolean("vibrate", vibrate.isChecked).apply()
            closeBox.isChecked = close.isChecked
            say("Settings saved.")
        }
    }

    private fun vibrateIfEnabled() {
        if (!prefs().getBoolean("vibrate", false)) return
        try {
            val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as android.os.Vibrator
            if (android.os.Build.VERSION.SDK_INT >= 26)
                vibrator.vibrate(android.os.VibrationEffect.createOneShot(70, 80))
            else @Suppress("DEPRECATION") vibrator.vibrate(70)
        } catch (_: Exception) {}
    }

    // ---------- UI helpers ----------
    private fun card(title: String? = null): LinearLayout {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = rounded(CARD, 18, BORDER)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
        }
        if (title != null) c.addView(TextView(this).apply {
            text = title; setTextColor(MUTED); textSize = 12f
            typeface = android.graphics.Typeface.DEFAULT_BOLD; letterSpacing = 0.08f
        })
        root.addView(c)
        return c
    }

    private fun btn(caption: String, bg: Int, fg: Int, onClick: () -> Unit) = Button(this).apply {
        this.text = caption; isAllCaps = false; setTextColor(fg); textSize = 16f
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        background = rounded(bg, 14)
        layoutParams = LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(6) }
        setOnClickListener { onClick() }
    }

    private fun outline(caption: String, onClick: () -> Unit) = Button(this).apply {
        this.text = caption; isAllCaps = false; setTextColor(TXT); textSize = 14f
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        background = rounded(CARD, 12, BORDER)
        minWidth = 0; minimumWidth = 0; minHeight = 0; minimumHeight = 0
        setPadding(dp(18), 0, dp(18), 0)
        layoutParams = LinearLayout.LayoutParams(-2, dp(42)).apply { marginEnd = dp(8) }
        setOnClickListener { onClick() }
    }

    private fun textBtn(caption: String, color: Int, onClick: () -> Unit) = Button(this).apply {
        this.text = caption; isAllCaps = false; setTextColor(color); textSize = 14f
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        setBackgroundColor(0)
        minWidth = 0; minimumWidth = 0; minHeight = 0; minimumHeight = 0
        setPadding(dp(12), 0, dp(12), 0)
        layoutParams = LinearLayout.LayoutParams(-2, dp(42))
        setOnClickListener { onClick() }
    }

    private fun styleStart(running: Boolean) = runOnUiThread {
        startBtn.text = if (running) "Stop automation" else "Start automation"
        startBtn.setTextColor(if (running) TXT else DARKTXT)
        startBtn.background = rounded(if (running) RED else GREEN, 14)
    }

    // ---------- instance list ----------
    private fun render() {
        listBox.removeAllViews()
        activeText.text = "${list.count { it.enabled && ok(it) }} enabled"
        totalInstancesText.text = list.size.toString()
        readyInstancesText.text = list.count { it.enabled && ok(it) }.toString()
        if (list.isEmpty()) listBox.addView(TextView(this).apply {
            text = "No instances yet. Tap + Add instance."; setTextColor(MUTED)
            setPadding(dp(4), dp(4), dp(4), dp(14))
        })
        fun line(t: String) = TextView(this).apply {
            text = t; setTextColor(MUTED); textSize = 14f; setPadding(0, dp(8), 0, 0)
        }
        list.forEachIndexed { i, ins ->
            val valid = ok(ins)
            val c = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(16), dp(16), dp(14))
                background = rounded(CARD, 18, BORDER)
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
            }
            val top = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            }
            top.addView(TextView(this).apply {
                text = "${i + 1}"; gravity = Gravity.CENTER; setTextColor(TXT); textSize = 16f
                typeface = android.graphics.Typeface.DEFAULT_BOLD; background = oval(FIELD)
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(14) }
            })
            val names = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            }
            names.addView(TextView(this).apply {
                text = ins.name; setTextColor(TXT); textSize = 18f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            })
            names.addView(TextView(this).apply {
                text = "Channel " + ins.link.trim().substringAfterLast('/').ifBlank { "not set" }
                setTextColor(MUTED); textSize = 13f
            })
            top.addView(names)
            top.addView(Switch(this).apply {
                isChecked = ins.enabled
                setOnCheckedChangeListener { _, on ->
                    update(list.map { if (it.id == ins.id) it.copy(enabled = on) else it })
                }
            })
            c.addView(top)

            c.addView(TextView(this).apply {
                text = when { !valid -> "Needs a valid link and a message"; ins.enabled -> "Enabled"; else -> "Saved, disabled" }
                setTextColor(if (!valid) RED else if (ins.enabled) GREEN else MUTED)
                textSize = 12f; typeface = android.graphics.Typeface.DEFAULT_BOLD
                background = rounded(PILL, 20); setPadding(dp(14), dp(7), dp(14), dp(7))
                layoutParams = LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(12) }
            })
            c.addView(line("Messages: ${parseMsgs(ins).size}" + if (ins.one) " (one multi-line message)" else ""))
            c.addView(line("Sends every " + (ins.gap?.let { "${it}s" } ?: "60-75s (random)")))
            c.addView(line("Repeats: " + (if (ins.forever) "forever" else "${ins.loops}x")))

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) }
            }
            row.addView(outline("Edit") { edit(ins, false) })
            row.addView(textBtn("Delete", RED) {
                styledDialog("Delete ${ins.name}?", TextView(this).apply {
                    text = "This can't be undone."; setTextColor(MUTED); textSize = 14f
                    setPadding(0, dp(8), 0, 0)
                }, "Delete", RED) { update(list.filter { it.id != ins.id }) }
            })
            row.addView(android.view.View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
            row.addView(outline("\u25B2") { move(i, -1) })
            row.addView(outline("\u25BC") { move(i, 1) })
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
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun f(label: String, hint: String, v: String, number: Boolean = false, lines: Int = 1): EditText {
            body.addView(TextView(this).apply {
                text = label; setTextColor(MUTED); textSize = 13f; setPadding(dp(2), dp(14), 0, dp(6))
            })
            val e = EditText(this).apply {
                this.hint = hint; setHintTextColor(0xFF5E6A82.toInt()); setText(v)
                setTextColor(TXT); textSize = 15f
                background = rounded(FIELD, 12, BORDER)
                setPadding(dp(14), dp(12), dp(14), dp(12))
                if (number) inputType = android.text.InputType.TYPE_CLASS_NUMBER
                if (lines > 1) { minLines = lines; gravity = Gravity.TOP }
            }
            body.addView(e)
            return e
        }
        val name = f("Name", "Instance name", ins.name)
        val link = f("Channel link", "https://discord.com/channels/...", ins.link)
        val msgs = f("Messages (one per line)", "hey\nsecond message", ins.msgs, lines = 4)
        val oneBox = Switch(this).apply {
            text = "Send all of this as ONE message (keep line breaks)"
            isChecked = ins.one; setTextColor(TXT)
            buttonTintList = android.content.res.ColorStateList.valueOf(ACCENT)
            setPadding(dp(4), dp(10), 0, dp(2))
        }
        body.addView(oneBox)
        val gap = f("Seconds between messages (minimum 10)", "Empty = random 60-75s",
            ins.gap?.toString() ?: "", number = true)
        val loops = f("Times through the list", "e.g. 1", ins.loops.toString(), number = true)
        val forever = Switch(this).apply {
            text = "Repeat forever"; isChecked = ins.forever; setTextColor(TXT)
            buttonTintList = android.content.res.ColorStateList.valueOf(ACCENT)
            setPadding(dp(4), dp(12), 0, dp(4))
        }
        body.addView(forever)
        styledDialog(if (isNew) "New instance" else "Edit instance", body, "Save", ACCENT) {
            val u = ins.copy(
                name = name.text.toString().ifBlank { ins.name },
                link = link.text.toString().trim(),
                msgs = msgs.text.toString(),
                gap = gap.text.toString().toIntOrNull()?.coerceAtLeast(10),
                loops = (loops.text.toString().toIntOrNull() ?: 1).coerceAtLeast(1),
                forever = forever.isChecked,
                one = oneBox.isChecked
            )
            update(if (isNew) list + u else list.map { if (it.id == ins.id) u else it })
        }
    }

    private fun solid(caption: String, bg: Int, onClick: () -> Unit) = Button(this).apply {
        this.text = caption; isAllCaps = false; setTextColor(TXT); textSize = 14f
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        background = rounded(bg, 12)
        minWidth = 0; minimumWidth = 0; minHeight = 0; minimumHeight = 0
        setPadding(dp(24), 0, dp(24), 0)
        layoutParams = LinearLayout.LayoutParams(-2, dp(42))
        setOnClickListener { onClick() }
    }

    // One dark, rounded dialog used for the edit form and the delete confirmation.
    private fun styledDialog(title: String, body: android.view.View, okLabel: String,
                             okColor: Int, onOk: () -> Unit) {
        var dlg: AlertDialog? = null
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(16))
            background = rounded(CARD, 22, BORDER)
        }
        box.addView(TextView(this).apply {
            text = title; setTextColor(TXT); textSize = 20f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        box.addView(body)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(20) }
        }
        row.addView(outline("Cancel") { dlg?.dismiss() })
        row.addView(solid(okLabel, okColor) { dlg?.dismiss(); onOk() })
        box.addView(row)

        val d = AlertDialog.Builder(this).setView(ScrollView(this).apply { addView(box) }).create()
        dlg = d
        d.show()
        d.window?.apply {
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(0))
            setLayout((resources.displayMetrics.widthPixels * 0.92).toInt(),
                WindowManager.LayoutParams.WRAP_CONTENT)
            clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
    }

    // ---------- saving ----------
    private fun save() {
        val a = JSONArray()
        list.forEach {
            a.put(JSONObject().put("id", it.id).put("name", it.name).put("link", it.link)
                .put("msgs", it.msgs).put("gap", it.gap ?: -1).put("loops", it.loops)
                .put("forever", it.forever).put("enabled", it.enabled).put("one", it.one))
        }
        prefs().edit().putString("list", a.toString()).apply()
    }

    private fun load() {
        val raw = prefs().getString("list", null) ?: return
        try {
            val a = JSONArray(raw)
            list = (0 until a.length()).map { k ->
                val o = a.getJSONObject(k)
                Inst(o.getLong("id"), o.getString("name"), o.getString("link"), o.getString("msgs"),
                    o.getInt("gap").takeIf { g -> g >= 0 }, o.getInt("loops"),
                    o.getBoolean("forever"), o.getBoolean("enabled"), o.optBoolean("one", false))
            }
        } catch (_: Exception) {}
    }

    // ---------- the runner ----------
    private fun toggleRun() {
        if (worker != null) { worker?.interrupt(); return }
        if (list.none { it.enabled && ok(it) }) {
            say("Turn on at least one instance that has a valid link and a message."); return
        }
        // Keep the Android app process alive while Discord is opened over this Activity.
        val keepAlive = android.content.Intent(this, AutomationKeepAliveService::class.java)
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(keepAlive)
            else startService(keepAlive)
        } catch (e: Exception) {
            say("Could not start background protection: ${e.message}")
            return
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
                    val msgs = parseMsgs(ready)
                    val link = ready.link.trim()
                    if (link != cur) {
                        say("Opening ${ready.name}...", ready.name, "INFO")
                        su("am start -a android.intent.action.VIEW -d ${q(link)} com.discord")
                        // Wait for Discord's channel UI to settle: the composer
                        // must stay at the same coordinates across 3 consecutive UI dumps.
                        var box: Pair<Int, Int>? = null
                        var lastBox: Pair<Int, Int>? = null
                        var stableReads = 0
                        val deadline = System.currentTimeMillis() + 60_000
                        while (stableReads < 3 && System.currentTimeMillis() < deadline) {
                            val detected = findBox(dumpUi())
                            if (detected != null && detected == lastBox) stableReads++
                            else stableReads = if (detected != null) 1 else 0
                            lastBox = detected
                            box = detected
                            if (stableReads < 3) Thread.sleep(700)
                        }
                        if (box == null || stableReads < 3) {
                            say("Discord didn't finish loading the message box. Will retry.", ready.name, "ERROR")
                            due[ready.id] = System.currentTimeMillis() + 30_000
                            continue
                        }
                        cur = link
                    }
                    val i = (idx[ready.id] ?: 0).coerceAtMost(msgs.size - 1)
                    // Re-find and focus the composer before every message.
                    val boxNow = findBox(dumpUi())
                    if (boxNow == null) {
                        say("Message box isn't ready yet. Waiting for Discord to load.", ready.name, "ERROR")
                        cur = null
                        due[ready.id] = System.currentTimeMillis() + 10_000
                        continue
                    }
                    su("input tap ${boxNow.first} ${boxNow.second}")
                    Thread.sleep(400)
                    typeMessage(msgs[i])
                    Thread.sleep(700)
                    send = null
                    val sendDeadline = System.currentTimeMillis() + 5_000
                    while (send == null && System.currentTimeMillis() < sendDeadline) {
                        send = findSend(dumpUi())
                        if (send == null) Thread.sleep(300)
                    }
                    if (send == null) { say("Couldn't find the send button after typing. Message was not sent.", ready.name, "ERROR"); return@Thread }
                    su("input tap ${send.first} ${send.second}")
                    sent++
                    vibrateIfEnabled()
                    say("Sent $sent messages. Last send completed.", ready.name, "SUCCESS")
                    var ni = i + 1
                    if (ni >= msgs.size) {
                        ni = 0
                        val r = (rounds[ready.id] ?: 0) + 1
                        rounds[ready.id] = r
                        if (!ready.forever && r >= ready.loops) done.add(ready.id)
                    }
                    idx[ready.id] = ni
                    due[ready.id] = System.currentTimeMillis() + (ready.gap ?: prefs().getInt("default_gap", 60)) * 1000L
                }
                say("Done. All instances finished or turned off.")
            } catch (e: InterruptedException) {
                say("Stopped.")
            } catch (e: Exception) {
                say("Error: ${e.message}. Is root granted?")
            } finally {
                if (close) try { su("am force-stop com.discord") } catch (_: Exception) {}
                worker = null
                try { stopService(android.content.Intent(this@MainActivity, AutomationKeepAliveService::class.java)) } catch (_: Exception) {}
                styleStart(false); setState(false)
            }
        }.also { it.start() }
    }

    private fun say(t: String, instanceName: String? = null, eventLevel: String? = null) {
        try {
            val a = JSONArray(prefs().getString("activity_logs", "[]") ?: "[]")
            val stamp = java.text.SimpleDateFormat("dd MMM yyyy, HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())
            val level = eventLevel ?: when {
                t.startsWith("Sent ") || t.startsWith("Done.") -> "SUCCESS"
                t.startsWith("Error:") || t.startsWith("Couldn't") || t.startsWith("Could not") -> "ERROR"
                else -> "INFO"
            }
            val entry = JSONObject().put("time", stamp).put("message", t).put("level", level)
            if (!instanceName.isNullOrBlank()) entry.put("instance", instanceName)
            a.put(entry)
            while (a.length() > 100) a.remove(0)
            prefs().edit().putString("activity_logs", a.toString()).apply()
        } catch (_: Exception) {}
        runOnUiThread { status.text = t }
    }

    private fun setState(running: Boolean) = runOnUiThread {
        stateText.text = if (running) "Running" else "Idle"
        stateText.setTextColor(if (running) GREEN else MUTED)
    }

    private fun checkRoot() {
        runOnUiThread { rootText.text = "Checking root..."; rootDot.background = oval(MUTED) }
        Thread {
            val ok = try {
                val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
                val out = p.inputStream.bufferedReader().readText()
                p.waitFor()
                out.contains("uid=0")
            } catch (e: Exception) { false }
            runOnUiThread {
                rootText.text = if (ok) "Root access is ready. Instances can run in the background."
                    else "Root not available. Turn on root, then tap here to retry."
                rootDot.background = oval(if (ok) GREEN else RED)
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
                text = a("text"), hint = a("hint"), resourceId = a("resource-id"),
                editable = a("editable") == "true",
                clickable = a("clickable") == "true",
                cx = (l.toInt() + r.toInt()) / 2, cy = (t.toInt() + bm.toInt()) / 2
            )
        }.toList()

    // Resolve composer controls from live accessibility bounds, not fixed pixel positions.
    private data class UiBounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width get() = (right - left).coerceAtLeast(0)
        val cx get() = (left + right) / 2
        val cy get() = (top + bottom) / 2
    }

    private fun emulatorScreenSize(): Pair<Int, Int> {
        return try {
            val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "wm size"))
            val out = p.inputStream.bufferedReader().readText()
            p.waitFor()
            val sizes = Regex("(?:Physical|Override) size: (\\d+)x(\\d+)")
                .findAll(out).toList()
            val match = sizes.lastOrNull()
            if (match != null) Pair(match.groupValues[1].toInt(), match.groupValues[2].toInt())
            else Pair(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels)
        } catch (_: Exception) {
            Pair(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels)
        }
    }

    private fun discordIsForeground(): Boolean {
        return try {
            val p = Runtime.getRuntime().exec(arrayOf(
                "su", "-c", "dumpsys activity activities | grep mResumedActivity"
            ))
            val out = p.inputStream.bufferedReader().readText()
            p.waitFor()
            out.contains("com.discord")
        } catch (_: Exception) { false }
    }

    private fun findBox(xml: String): Pair<Int, Int>? {
        val rects = Regex("<node [^>]*>").findAll(xml).mapNotNull { match ->
            val tag = match.value
            fun attr(name: String) = Regex("\\b$name=\"([^\"]*)\"").find(tag)?.groupValues?.get(1).orEmpty()
            val pkg = attr("package")
            if (pkg.isNotBlank() && pkg != "com.discord" && pkg != "com.discord.android") return@mapNotNull null
            val b = Regex("\\bbounds=\"\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]\"").find(tag)
                ?: return@mapNotNull null
            val v = b.groupValues.drop(1).mapNotNull { it.toIntOrNull() }
            if (v.size != 4) null else UiBounds(v[0], v[1], v[2], v[3])
        }.toList()
        val measured = emulatorScreenSize()
        val screenRight = (rects.maxOfOrNull { it.right } ?: measured.first).coerceAtLeast(1)
        val screenBottom = (rects.maxOfOrNull { it.bottom } ?: measured.second).coerceAtLeast(1)

        data class Candidate(val x: Int, val y: Int, val score: Int)
        val candidates = Regex("<node [^>]*>").findAll(xml).mapNotNull { match ->
            val tag = match.value
            fun attr(name: String) = Regex("\\b$name=\"([^\"]*)\"").find(tag)?.groupValues?.get(1).orEmpty()
            val pkg = attr("package")
            if (pkg.isNotBlank() && pkg != "com.discord" && pkg != "com.discord.android") return@mapNotNull null
            val b = Regex("\\bbounds=\"\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]\"").find(tag)
                ?: return@mapNotNull null
            val v = b.groupValues.drop(1).mapNotNull { it.toIntOrNull() }
            if (v.size != 4) return@mapNotNull null
            val rect = UiBounds(v[0], v[1], v[2], v[3])
            val cls = attr("class")
            val clues = (attr("text") + " " + attr("hint") + " " +
                attr("content-desc") + " " + attr("resource-id")).lowercase()
            val explicitComposer = clues.contains("message") || clues.contains("chat input") ||
                clues.contains("text input") || clues.contains("send a message")
            val editable = attr("editable") == "true"
            val editLike = editable || cls.contains("EditText", true) ||
                cls.contains("TextInput", true) || cls.contains("Compose", true)
            val wide = rect.width >= (screenRight * 0.30).toInt()
            val low = rect.cy >= (screenBottom * 0.50).toInt()
            if (!wide || !low || (!explicitComposer && !editLike)) return@mapNotNull null
            val score = (if (explicitComposer) 100 else 0) +
                (if (editable) 80 else 0) +
                (if (cls.contains("EditText", true)) 50 else 0) +
                (if (rect.cy >= (screenBottom * 0.70).toInt()) 30 else 0) +
                (rect.width * 20 / screenRight)
            Candidate(rect.cx, rect.cy, score)
        }.toList()
        candidates.maxByOrNull { it.score }?.let { return Pair(it.x, it.y) }

        // Discord's landscape/tablet composer can be a non-editable Compose/WebView
        // container with no useful text or resource ID. Fall back to the widest
        // app-owned control anchored at the bottom of the chat pane.
        val bottomBars = Regex("<node [^>]*>").findAll(xml).mapNotNull { match ->
            val tag = match.value
            fun attr(name: String) = Regex("\\b$name=\"([^\"]*)\"").find(tag)?.groupValues?.get(1).orEmpty()
            val pkg = attr("package")
            if (pkg.isNotBlank() && pkg != "com.discord" && pkg != "com.discord.android") return@mapNotNull null
            val b = Regex("\\bbounds=\"\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]\"").find(tag)
                ?: return@mapNotNull null
            val v = b.groupValues.drop(1).mapNotNull { it.toIntOrNull() }
            if (v.size != 4) return@mapNotNull null
            val rect = UiBounds(v[0], v[1], v[2], v[3])
            if (rect.width < (screenRight * 0.45).toInt() ||
                rect.top < (screenBottom * 0.72).toInt() ||
                rect.bottom < (screenBottom * 0.88).toInt() ||
                rect.bottom - rect.top > (screenBottom * 0.22).toInt()) return@mapNotNull null
            rect
        }.maxByOrNull { it.width }
        if (bottomBars != null) return Pair(bottomBars.cx, bottomBars.cy)

        // Last-resort adaptive position for Discord's bottom composer. This is
        // used only after confirming Discord is the resumed app, so an empty or
        // incomplete accessibility tree cannot cause taps in another app.
        if (!discordIsForeground()) return null
        val chatLeft = if (screenRight > screenBottom) (screenRight * 0.30).toInt() else 0
        return Pair((chatLeft + screenRight) / 2, (screenBottom * 0.94).toInt())
    }

    private fun findSend(xml: String): Pair<Int, Int>? {
        data class Candidate(val x: Int, val y: Int, val score: Int)
        val tags = Regex("<node [^>]*>").findAll(xml).map { it.value }.toList()
        if (tags.isEmpty()) return null
        val rects = tags.mapNotNull { tag ->
            val b = Regex("\\bbounds=\"\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]\"").find(tag)
                ?: return@mapNotNull null
            b.groupValues.drop(1).mapNotNull { it.toIntOrNull() }.takeIf { it.size == 4 }
        }
        if (rects.isEmpty()) return null
        val screenRight = rects.maxOf { it[2] }.coerceAtLeast(1)
        val screenBottom = rects.maxOf { it[3] }.coerceAtLeast(1)
        val composerY = findBox(xml)?.second ?: (screenBottom * 0.90).toInt()

        val candidates = tags.mapNotNull { tag ->
            fun attr(name: String) = Regex("\\b$name=\"([^\"]*)\"").find(tag)?.groupValues?.get(1).orEmpty()
            val pkg = attr("package")
            if (pkg.isNotBlank() && pkg != "com.discord" && pkg != "com.discord.android") return@mapNotNull null
            if (attr("clickable") != "true") return@mapNotNull null
            val b = Regex("\\bbounds=\"\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]\"").find(tag)
                ?: return@mapNotNull null
            val v = b.groupValues.drop(1).mapNotNull { it.toIntOrNull() }
            if (v.size != 4) return@mapNotNull null
            val (l, t, r, bottom) = v
            val x = (l + r) / 2
            val y = (t + bottom) / 2
            val label = (attr("content-desc") + " " + attr("text") + " " +
                attr("resource-id")).lowercase()
            val explicit = label.contains("send") || label.contains("submit")
            val nearComposer = kotlin.math.abs(y - composerY) <= (screenBottom * 0.16).toInt()
            val bottomRight = x >= (screenRight * 0.72).toInt() &&
                y >= (screenBottom * 0.68).toInt() &&
                (r - l) <= (screenRight * 0.22).toInt() &&
                (bottom - t) <= (screenBottom * 0.22).toInt()
            if (!explicit && !(nearComposer && bottomRight)) return@mapNotNull null
            val score = if (explicit) 1000 else 100 + (x * 100 / screenRight)
            Candidate(x, y, score)
        }.toList()
        candidates.maxByOrNull { it.score }?.let { return Pair(it.x, it.y) }

        // Some Discord builds don't expose the send arrow as a clickable node.
        // Tap the trailing edge of the detected composer instead of failing the run.
        val box = findBox(xml) ?: return null
        return Pair((screenRight * 0.95).toInt(), box.second)
    }
}
