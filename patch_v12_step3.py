with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "r", encoding="utf-8") as f:
    kt = f.read()

# 1. Bestehendes showTabSwitcherSheet() durch den modernen 2-Spalten-Karten-Switcher + Tab-Sleeping ersetzen
start_idx = kt.find("private fun showTabSwitcherSheet()")
if start_idx != -1:
    # Finde das passende Ende der Funktion über Klammer-Zählung
    brace_count = 0
    end_idx = -1
    in_func = False
    for i in range(start_idx, len(kt)):
        if kt[i] == '{':
            brace_count += 1
            in_func = True
        elif kt[i] == '}':
            brace_count -= 1
            if in_func and brace_count == 0:
                end_idx = i + 1
                break

    new_tab_switcher = """private fun optimizeTabMemory() {
        val active = currentTab()
        tabs.forEach { tab ->
            if (tab == active) {
                tab.webView.onResume()
            } else {
                tab.webView.onPause()
            }
        }
    }

    private fun showTabSwitcherSheet() {
        optimizeTabMemory()
        val dialog = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val accent = getAccentColor()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0D12"))
        }

        // Kopfzeile
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#0F131C"))
            setPadding(28, 26, 28, 26)
        }
        val btnCloseSheet = TextView(this).apply {
            text = "←"
            setTextColor(Color.WHITE)
            textSize = 22f
            setPadding(8, 4, 24, 4)
            setOnClickListener { dialog.dismiss() }
        }
        val tvTitle = TextView(this).apply {
            text = "Geöffnete Tabs (${tabs.size})"
            setTextColor(Color.WHITE)
            textSize = 18f
            setTypeface(null, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tvRamBadge = TextView(this).apply {
            text = "RAM-Sparer AKTIV"
            setTextColor(accent)
            textSize = 11f
            setTypeface(null, android.graphics.Typeface.BOLD)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#182030"))
                cornerRadius = 20f
            }
            setPadding(20, 10, 20, 10)
        }
        header.addView(btnCloseSheet)
        header.addView(tvTitle)
        header.addView(tvRamBadge)
        root.addView(header)

        // 2-Spalten Karten-Raster
        val scroll = android.widget.ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        val grid = android.widget.GridLayout(this).apply {
            columnCount = 2
            setPadding(20, 20, 20, 20)
        }

        tabs.forEachIndexed { index, tab ->
            val isActive = (index == currentTabIndex)
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#141923"))
                    cornerRadius = 28f
                    setStroke(if (isActive) 4 else 2, if (isActive) accent else Color.parseColor("#232B3B"))
                }
                setPadding(24, 22, 24, 24)
                layoutParams = android.widget.GridLayout.LayoutParams().apply {
                    width = 0
                    height = android.widget.GridLayout.LayoutParams.WRAP_CONTENT
                    columnSpec = android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f)
                    setMargins(10, 10, 10, 10)
                }
                setOnClickListener {
                    switchToTab(index)
                    optimizeTabMemory()
                    dialog.dismiss()
                }
            }

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val tvStatus = TextView(this).apply {
                text = if (isActive) "AKTIV" else "RUHEMODUS"
                setTextColor(if (isActive) accent else Color.parseColor("#7E89A6"))
                textSize = 10f
                setTypeface(null, android.graphics.Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val btnCloseTab = TextView(this).apply {
                text = "×"
                setTextColor(Color.parseColor("#9AA6C4"))
                textSize = 18f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(16, 0, 4, 0)
                setOnClickListener {
                    closeTab(index)
                    optimizeTabMemory()
                    dialog.dismiss()
                    if (tabs.isNotEmpty()) showTabSwitcherSheet()
                }
            }
            topRow.addView(tvStatus)
            topRow.addView(btnCloseTab)

            val tvCardTitle = TextView(this).apply {
                text = tab.title.ifBlank { "Startseite" }
                setTextColor(Color.WHITE)
                textSize = 14f
                setTypeface(null, android.graphics.Typeface.BOLD)
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(0, 16, 0, 8)
            }

            val rawUrl = tab.webView.url ?: ""
            val domain = try {
                if (rawUrl.isBlank()) "thelionking://home" else android.net.Uri.parse(rawUrl).host ?: rawUrl
            } catch (e: Exception) { "Startseite" }

            val tvDomain = TextView(this).apply {
                text = domain
                setTextColor(Color.parseColor("#7E89A6"))
                textSize = 11.5f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }

            card.addView(topRow)
            card.addView(tvCardTitle)
            card.addView(tvDomain)
            grid.addView(card)
        }

        scroll.addView(grid)
        root.addView(scroll)

        // Untere Aktionsleiste
        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#0F131C"))
            setPadding(24, 20, 24, 24)
        }
        val btnNew = TextView(this).apply {
            text = "+ Neuer Tab"
            setTextColor(Color.parseColor("#0B0D12"))
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(accent)
                cornerRadius = 24f
            }
            setPadding(24, 24, 24, 24)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 12
            }
            setOnClickListener {
                dialog.dismiss()
                createNewTab(switchTo = true)
                optimizeTabMemory()
            }
        }
        val btnCloseAll = TextView(this).apply {
            text = "Alle schließen"
            setTextColor(Color.WHITE)
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1A202E"))
                cornerRadius = 24f
            }
            setPadding(24, 24, 24, 24)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 12
            }
            setOnClickListener {
                while (tabs.size > 1) {
                    closeTab(tabs.size - 1)
                }
                showHome()
                optimizeTabMemory()
                dialog.dismiss()
            }
        }
        bottomBar.addView(btnNew)
        bottomBar.addView(btnCloseAll)
        root.addView(bottomBar)

        dialog.setContentView(root)
        dialog.show()
    }"""

    if end_idx != -1:
        kt = kt[:start_idx] + new_tab_switcher + kt[end_idx:]

with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "w", encoding="utf-8") as f:
    f.write(kt)

print("STEP3_V12_OK")
