kt_path = "app/src/main/java/com/example/minibrowser/MainActivity.kt"
with open(kt_path, "r", encoding="utf-8") as f:
    kt = f.read()

clock_overlay_code = '''
    fun showFullScreenClockMode() {
        val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
        val clockStyle = prefs.getString("clock_style", "digital_sec") ?: "digital_sec"
        val clockColorHex = prefs.getString("clock_color", "#FFC107") ?: "#FFC107"
        val dimAlpha = prefs.getInt("clock_dim_alpha", 215)

        val clockDialog = android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val root = android.widget.FrameLayout(this).apply {
            setBackgroundColor(Color.argb(dimAlpha.coerceIn(120, 255), 8, 11, 18))
        }

        val centerBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
            layoutParams = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val dateView = TextView(this).apply {
            setTextColor(Color.parseColor("#B0BEC5"))
            textSize = 15f
            letterSpacing = 0.14f
            gravity = Gravity.CENTER
        }

        val timeView = TextView(this).apply {
            setTextColor(Color.parseColor(clockColorHex))
            textSize = if (clockStyle == "minimal") 62f else 74f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 16)
        }

        val batteryView = TextView(this).apply {
            setTextColor(Color.parseColor("#90A4AE"))
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 32)
        }

        val quickRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val quickApps = listOf(
            "YouTube" to "https://m.youtube.com",
            "Google" to "https://www.google.com",
            "GitHub" to "https://github.com"
        )
        for ((name, url) in quickApps) {
            val chip = TextView(this).apply {
                text = name
                setTextColor(Color.WHITE)
                textSize = 13f
                setPadding(28, 14, 28, 14)
                setBackgroundColor(Color.parseColor("#263047"))
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.setMargins(10, 0, 10, 0)
                layoutParams = lp
                setOnClickListener {
                    clockDialog.dismiss()
                    val tab = currentTab()
                    tab.isHome = false
                    tab.url = url
                    findViewById<View>(R.id.homeContainer)?.visibility = View.GONE
                    tab.webView.visibility = View.VISIBLE
                    tab.webView.loadUrl(url)
                }
            }
            quickRow.addView(chip)
        }

        val hintView = TextView(this).apply {
            text = "Tippen zum Schließen"
            setTextColor(Color.parseColor("#607D8B"))
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, 48, 0, 0)
        }

        centerBox.addView(dateView)
        centerBox.addView(timeView)
        centerBox.addView(batteryView)
        centerBox.addView(quickRow)
        centerBox.addView(hintView)
        root.addView(centerBox)

        root.setOnClickListener { clockDialog.dismiss() }

        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        val timeFmt = java.text.SimpleDateFormat(if (clockStyle == "digital_sec") "HH:mm:ss" else "HH:mm", java.util.Locale.GERMANY)
        val dateFmt = java.text.SimpleDateFormat("EEEE, d. MMMM yyyy", java.util.Locale.GERMANY)

        val ticker = object : Runnable {
            override fun run() {
                if (!clockDialog.isShowing) return
                val now = java.util.Date()
                timeView.text = timeFmt.format(now)
                dateView.text = dateFmt.format(now).uppercase()

                val bm = getSystemService(BATTERY_SERVICE) as? android.os.BatteryManager
                val pct = bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
                batteryView.text = if (pct in 0..100) "🔋 $pct %" else ""
                handler.postDelayed(this, 1000L)
            }
        }

        clockDialog.setContentView(root)
        clockDialog.setOnDismissListener { handler.removeCallbacks(ticker) }
        clockDialog.show()
        handler.post(ticker)
    }

    fun showLockStarClockSettings() {
        val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
        val dlg = android.app.AlertDialog.Builder(this)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 36, 48, 24)
            setBackgroundColor(Color.parseColor("#141926"))
        }

        val header = TextView(this).apply {
            text = "🕒 LockStar Uhrenbildschirm anpassen"
            setTextColor(Color.parseColor("#FFC107"))
            textSize = 17f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, 24)
        }
        box.addView(header)

        val styles = listOf(
            "Digital mit Sekunden (HH:mm:ss)" to "digital_sec",
            "Digital klassisch (HH:mm)" to "digital_min",
            "Minimalistisch kompakt" to "minimal"
        )
        for ((label, key) in styles) {
            box.addView(android.widget.Button(this).apply {
                text = "Stil: $label"
                setBackgroundColor(Color.parseColor("#1E2436"))
                setTextColor(Color.WHITE)
                isAllCaps = false
                setOnClickListener {
                    prefs.edit().putString("clock_style", key).apply()
                    android.widget.Toast.makeText(this@MainActivity, "Uhrenstil gespeichert", android.widget.Toast.LENGTH_SHORT).show()
                }
            })
        }

        val colors = listOf(
            "🟡 Lion King Gold" to "#FFC107",
            "⚪ Reines Weiß" to "#FFFFFF",
            "🔵 Eis-Cyan" to "#00E5FF"
        )
        for ((label, hex) in colors) {
            box.addView(android.widget.Button(this).apply {
                text = "Farbe: $label"
                setBackgroundColor(Color.parseColor("#1E2436"))
                setTextColor(Color.parseColor(hex))
                isAllCaps = false
                setOnClickListener {
                    prefs.edit().putString("clock_color", hex).apply()
                    android.widget.Toast.makeText(this@MainActivity, "Farbe gespeichert", android.widget.Toast.LENGTH_SHORT).show()
                }
            })
        }

        dlg.setView(box)
        dlg.setPositiveButton("Uhrenbildschirm starten") { d, _ ->
            d.dismiss()
            showFullScreenClockMode()
        }
        dlg.setNegativeButton("Fertig", null)
        dlg.show()
    }
'''

if "fun showFullScreenClockMode" not in kt:
    last_brace = kt.rfind("}")
    kt = kt[:last_brace] + clock_overlay_code + "\n}\n"

hook = 'text = "⊞  LockStar UI-Studio (Layout & Raster)"'
if hook in kt and "Uhrenbildschirm starten" not in kt:
    clock_buttons = '''text = "🕒  Uhrenbildschirm starten"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.parseColor("#00E5FF"))
            isAllCaps = false
            setOnClickListener { dialog.dismiss(); showFullScreenClockMode() }
        })
        root.addView(android.widget.Button(this).apply {
            text = "🎨  LockStar Uhr-Design & Farbe"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.parseColor("#FFC107"))
            isAllCaps = false
            setOnClickListener { dialog.dismiss(); showLockStarClockSettings() }
        })
        root.addView(android.widget.Button(this).apply {
            ''' + hook
    kt = kt.replace(hook, clock_buttons, 1)

with open(kt_path, "w", encoding="utf-8") as f:
    f.write(kt)

print("V150_LOCKSTAR_CLOCK_READY")
