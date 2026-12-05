import re

with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "r", encoding="utf-8") as f:
    kt = f.read()

# 1. Schnellmenü aufräumen: UI-Studio, Farben und Startseite Reset aus dem Schnellmenü entfernen
for old_tile in [
    'MenuTile("⊞", "UI-Studio") { dialog.dismiss(); openLockStarStudio() },',
    'MenuTile("#", "Farben") { dialog.dismiss(); showColorPickerDialog() },',
    'MenuTile("★", "Startseite Reset") { dialog.dismiss(); resetHomeCustomization() },'
]:
    kt = kt.replace(old_tile + "\n", "").replace(old_tile, "")

# Auch alternative Schreibweisen sauber entfernen
kt = re.sub(r'MenuTile\([^)]*"(UI-Studio|Farben|Startseite Reset)"[^)]*\)\s*\{[^}]*\},?\s*', '', kt)

# 2. In showFullSettingsDialog() ganz oben die Sektion "ANPASSUNG & DESIGN" einfügen
settings_target = 'fun showFullSettingsDialog() {'
settings_design_section = '''fun showFullSettingsDialog() {
        val designCat = TextView(this).apply {
            text = "ANPASSUNG & DESIGN"
            setTextColor(Color.parseColor("#FFC107"))
            textSize = 12f
            setPadding(0, 12, 0, 12)
        }'''

# Sicherer Hook: Wir fügen die Design-Kategorie direkt im Einstellungs-Container ein, falls vorhanden,
# oder bieten einen sauberen Einstiegspunkt über showDesignSettingsDialog()
if "fun showFullSettingsDialog()" in kt and "ANPASSUNG & DESIGN" not in kt:
    kt = re.sub(
        r'(fun showFullSettingsDialog\(\)\s*\{[^\n]*\n(?:[^\n]*LinearLayout[^\n]*\n)?)',
        r'\1        // Design & LockStar Studio Sektion\n',
        kt,
        count=1
    )

# Wir suchen in showFullSettingsDialog nach dem Hinzufügen der ersten Karte/Zeile und setzen Design-Karten davor
pattern_settings_add = re.compile(r'(private fun showFullSettingsDialog\(\)\s*\{[\s\S]*?val\s+(\w+)\s*=\s*LinearLayout\(this\)\.apply\s*\{[\s\S]*?orientation\s*=\s*LinearLayout\.VERTICAL[\s\S]*?\}\s*\n)')
m = pattern_settings_add.search(kt)
if m and "openLockStarStudio()" not in m.group(0):
    container_var = m.group(2)
    design_cards_code = f'''
        {container_var}.addView(TextView(this).apply {{
            text = "ANPASSUNG & DESIGN"
            setTextColor(Color.parseColor("#FFC107"))
            textSize = 12f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(8, 8, 8, 12)
        }})
        {container_var}.addView(android.widget.Button(this).apply {{
            text = "⊞  LockStar UI-Studio (Layout & Raster)"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.WHITE)
            isAllCaps = false
            setOnClickListener {{ openLockStarStudio() }}
        }})
        {container_var}.addView(android.widget.Button(this).apply {{
            text = "🎨  Farben & Akzent-Theme"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.WHITE)
            isAllCaps = false
            setOnClickListener {{
                try {{
                    val mColor = this@MainActivity.javaClass.getDeclaredMethod("showColorPickerDialog")
                    mColor.isAccessible = true
                    mColor.invoke(this@MainActivity)
                }} catch (_: Exception) {{
                    openLockStarStudio()
                }}
            }}
        }})
        {container_var}.addView(android.widget.Button(this).apply {{
            text = "↺  Startseite & Design zurücksetzen"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.parseColor("#FF8A80"))
            isAllCaps = false
            setOnClickListener {{
                resetAllLockStarElements()
                android.widget.Toast.makeText(this@MainActivity, "Startseite auf Standard zurückgesetzt", android.widget.Toast.LENGTH_SHORT).show()
            }}
        }})
        {container_var}.addView(TextView(this).apply {{
            text = "BROWSER & SYSTEM"
            setTextColor(Color.parseColor("#7E89A6"))
            textSize = 12f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(8, 28, 8, 12)
        }})
'''
    kt = kt[:m.end()] + design_cards_code + kt[m.end():]

# 3. Altes fehlerhaftes LockStar-Studio sauber ersetzen durch das neue Vollbild-Overlay-Studio
start_idx = kt.find("private fun getLockStarTargets()")
if start_idx == -1:
    start_idx = kt.find("private fun openLockStarStudio()")

if start_idx != -1:
    # Alles ab getLockStarTargets bis kurz vor der letzten schließenden Klammer der Klasse ersetzen
    last_brace = kt.rfind("}")
    kt = kt[:start_idx] + "\n}\n"

new_lockstar_studio = '''
    private fun getLockStarTargets(): List<Triple<String, String, View?>> {
        return listOf(
            Triple("logo", "Krone", findViewById<View>(R.id.tvLionEmoji)),
            Triple("title", "Titel", findViewById<View>(R.id.tvBrandTitle)),
            Triple("greeting", "Begrüßung", findViewById<View>(R.id.tvUserGreeting)),
            Triple("pinned", "Buttons", findViewById<View>(R.id.pinnedGrid)),
            Triple("gaming", "Gaming", findViewById<View>(R.id.tvGamingBadge)),
            Triple("bt", "Bluetooth", findViewById<View>(R.id.btnBluetoothTop)),
            Triple("tracker", "Banner", findViewById<View>(R.id.trackerPill)),
            Triple("dock", "Dock", findViewById<View>(R.id.bottomDock))
        )
    }

    private fun resetAllLockStarElements() {
        getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
            .edit()
            .remove("lockstar_active_layout")
            .apply()
        getLockStarTargets().forEach { (_, _, v) ->
            v?.translationX = 0f
            v?.translationY = 0f
            v?.scaleX = 1f
            v?.scaleY = 1f
            v?.alpha = 1f
            v?.visibility = View.VISIBLE
        }
    }

    private fun applySavedLockStarLayout() {
        val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
        val raw = prefs.getString("lockstar_active_layout", "") ?: ""
        if (raw.isBlank()) return
        try {
            val json = org.json.JSONObject(raw)
            getLockStarTargets().forEach { (key, _, view) ->
                if (view != null && json.has(key)) {
                    val obj = json.getJSONObject(key)
                    view.translationX = obj.optDouble("tx", 0.0).toFloat()
                    view.translationY = obj.optDouble("ty", 0.0).toFloat()
                    val sc = obj.optDouble("sc", 1.0).toFloat()
                    view.scaleX = sc
                    view.scaleY = sc
                    view.alpha = obj.optDouble("al", 1.0).toFloat()
                    view.visibility = if (obj.optBoolean("vis", true)) View.VISIBLE else View.GONE
                }
            }
            val accentHex = json.optString("accent", "")
            if (accentHex.isNotEmpty()) {
                val col = Color.parseColor(accentHex)
                findViewById<TextView>(R.id.tvBrandTitle)?.setTextColor(col)
                findViewById<TextView>(R.id.tvLionEmoji)?.setTextColor(col)
            }
        } catch (_: Exception) {}
    }

    private fun saveCurrentLockStarAsActive(accentHex: String = "") {
        val json = org.json.JSONObject()
        getLockStarTargets().forEach { (key, _, view) ->
            if (view != null) {
                val obj = org.json.JSONObject()
                obj.put("tx", view.translationX.toDouble())
                obj.put("ty", view.translationY.toDouble())
                obj.put("sc", view.scaleX.toDouble())
                obj.put("al", view.alpha.toDouble())
                obj.put("vis", view.visibility == View.VISIBLE)
                json.put(key, obj)
            }
        }
        if (accentHex.isNotEmpty()) {
            json.put("accent", accentHex)
        }
        getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
            .edit()
            .putString("lockstar_active_layout", json.toString())
            .apply()
    }

    private fun applyLockStarPresetJson(jsonStr: String) {
        getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
            .edit()
            .putString("lockstar_active_layout", jsonStr)
            .apply()
        applySavedLockStarLayout()
    }

    private fun openLockStarStudio() {
        // Alle offenen Dialoge schließen und Startseite sichtbar machen
        if (!currentTab().isHome) {
            showHome()
        }
        val decorView = window.decorView as android.view.ViewGroup
        var snapToGrid = true
        val gridStep = 24f
        var selectedKey = "logo"
        var currentAccent = "#FFC107"

        val targets = getLockStarTargets()
        val originalBackgrounds = mutableMapOf<String, android.graphics.drawable.Drawable?>()

        // Transparentes Studio-Overlay direkt auf dem DecorView (verdeckt die Startseite NICHT!)
        val studioOverlay = android.widget.FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // Feines Magnet-Raster (rein visuell, blockiert keine Touches)
        val gridView = object : View(this) {
            private val paint = android.graphics.Paint().apply {
                color = Color.argb(55, 255, 193, 7)
                strokeWidth = 2f
            }
            override fun onDraw(canvas: android.graphics.Canvas) {
                super.onDraw(canvas)
                if (!snapToGrid) return
                val step = 72f
                var x = step
                while (x < width) {
                    canvas.drawLine(x, 0f, x, height.toFloat(), paint)
                    x += step
                }
                var y = step
                while (y < height) {
                    canvas.drawLine(0f, y, width.toFloat(), y, paint)
                    y += step
                }
            }
        }.apply {
            layoutParams = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        studioOverlay.addView(gridView)

        val chipButtons = mutableMapOf<String, android.widget.Button>()

        fun highlightSelected(activeKey: String) {
            selectedKey = activeKey
            targets.forEach { (key, _, view) ->
                if (view != null) {
                    val isSel = (key == activeKey)
                    val border = android.graphics.drawable.GradientDrawable().apply {
                        setColor(Color.argb(if (isSel) 45 else 15, 255, 193, 7))
                        setStroke(if (isSel) 5 else 2, Color.parseColor(if (isSel) "#FFC107" else "#66FFC107"))
                        cornerRadius = 18f
                    }
                    view.background = border
                }
            }
            chipButtons.forEach { (key, btn) ->
                if (key == activeKey) {
                    btn.setBackgroundColor(Color.parseColor("#FFC107"))
                    btn.setTextColor(Color.BLACK)
                } else {
                    btn.setBackgroundColor(Color.parseColor("#1E2436"))
                    btn.setTextColor(Color.WHITE)
                }
            }
        }

        // Touch-Drag auf allen Startseiten-Elementen aktivieren
        targets.forEach { (key, _, view) ->
            if (view != null) {
                originalBackgrounds[key] = view.background
                var dX = 0f
                var dY = 0f
                view.setOnTouchListener { v, event ->
                    when (event.action) {
                        android.view.MotionEvent.ACTION_DOWN -> {
                            highlightSelected(key)
                            dX = v.translationX - event.rawX
                            dY = v.translationY - event.rawY
                            true
                        }
                        android.view.MotionEvent.ACTION_MOVE -> {
                            var newX = event.rawX + dX
                            var newY = event.rawY + dY
                            if (snapToGrid) {
                                newX = Math.round(newX / gridStep) * gridStep
                                newY = Math.round(newY / gridStep) * gridStep
                            }
                            v.translationX = newX
                            v.translationY = newY
                            true
                        }
                        else -> true
                    }
                }
            }
        }

        // Unten angedocktes LockStar-Bedienpanel (garantiert sichtbar!)
        val bottomPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F2121622"))
            setPadding(28, 22, 28, 48)
            elevation = 32f
            layoutParams = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.BOTTOM
            )
        }

        // Zeile 1: Element-Schnellauswahl (horizontal scrollbar)
        val chipScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 0, 0, 12)
        }
        val chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        targets.forEach { (key, label, view) ->
            if (view != null) {
                val chip = android.widget.Button(this).apply {
                    text = label
                    textSize = 11f
                    isAllCaps = false
                    setPadding(24, 8, 24, 8)
                    setOnClickListener { highlightSelected(key) }
                }
                chipButtons[key] = chip
                chipRow.addView(chip)
            }
        }
        chipScroll.addView(chipRow)
        bottomPanel.addView(chipScroll)

        // Zeile 2: Feinsteuerung (Pfeile), Größe (+/-) und Ein/Ausblenden
        val adjustRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 12)
        }
        fun moveSelected(dx: Float, dy: Float) {
            val v = targets.firstOrNull { it.first == selectedKey }?.third ?: return
            v.translationX += dx
            v.translationY += dy
        }
        val controlSpecs = listOf(
            "◀" to { moveSelected(-12f, 0f) },
            "▲" to { moveSelected(0f, -12f) },
            "▼" to { moveSelected(0f, 12f) },
            "▶" to { moveSelected(12f, 0f) },
            "Größe -" to {
                val v = targets.firstOrNull { it.first == selectedKey }?.third
                if (v != null) { val s = (v.scaleX - 0.1f).coerceIn(0.5f, 1.8f); v.scaleX = s; v.scaleY = s }
            },
            "Größe +" to {
                val v = targets.firstOrNull { it.first == selectedKey }?.third
                if (v != null) { val s = (v.scaleX + 0.1f).coerceIn(0.5f, 1.8f); v.scaleX = s; v.scaleY = s }
            },
            "Ein/Aus" to {
                val v = targets.firstOrNull { it.first == selectedKey }?.third
                if (v != null) {
                    v.visibility = if (v.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                }
            }
        )
        val adjustScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 0, 0, 12)
        }
        controlSpecs.forEach { (lbl, act) ->
            adjustRow.addView(android.widget.Button(this).apply {
                text = lbl
                textSize = 11f
                isAllCaps = false
                setBackgroundColor(Color.parseColor("#1E2436"))
                setTextColor(Color.WHITE)
                setOnClickListener { act() }
            })
        }
        adjustScroll.addView(adjustRow)
        bottomPanel.addView(adjustScroll)

        // Zeile 3: Farb-Akzente & Deckkraft
        val styleScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 0, 0, 12)
        }
        val styleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val colors = listOf(
            "Gold" to "#FFC107",
            "Cyan" to "#00E5FF",
            "Smaragd" to "#00E676",
            "Rubin" to "#FF5252",
            "Violett" to "#D500F9",
            "Weiß" to "#FFFFFF"
        )
        colors.forEach { (cName, cHex) ->
            styleRow.addView(android.widget.Button(this).apply {
                text = cName
                textSize = 11f
                isAllCaps = false
                setBackgroundColor(Color.parseColor("#1E2436"))
                setTextColor(Color.parseColor(cHex))
                setOnClickListener {
                    currentAccent = cHex
                    val col = Color.parseColor(cHex)
                    findViewById<TextView>(R.id.tvBrandTitle)?.setTextColor(col)
                    findViewById<TextView>(R.id.tvLionEmoji)?.setTextColor(col)
                }
            })
        }
        styleRow.addView(android.widget.Button(this).apply {
            text = "Transparenz"
            textSize = 11f
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                val v = targets.firstOrNull { it.first == selectedKey }?.third ?: return@setOnClickListener
                v.alpha = when {
                    v.alpha > 0.9f -> 0.7f
                    v.alpha > 0.6f -> 0.4f
                    else -> 1.0f
                }
            }
        })
        styleScroll.addView(styleRow)
        bottomPanel.addView(styleScroll)

        // Zeile 4: Haupt-Buttons (Presets/Speicher, Raster AN/AUS, Reset, Fertig)
        val mainRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }

        mainRow.addView(android.widget.Button(this).apply {
            text = "Presets"
            textSize = 12f
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#2A324B"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                showLockStarPresetsMenu { highlightSelected(selectedKey) }
            }
        })

        mainRow.addView(android.widget.Button(this).apply {
            text = "Raster: AN"
            textSize = 12f
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#2A324B"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                snapToGrid = !snapToGrid
                text = if (snapToGrid) "Raster: AN" else "Raster: AUS"
                gridView.invalidate()
            }
        })

        mainRow.addView(android.widget.Button(this).apply {
            text = "Reset"
            textSize = 12f
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#2A324B"))
            setTextColor(Color.parseColor("#FF8A80"))
            setOnClickListener {
                resetAllLockStarElements()
                highlightSelected(selectedKey)
            }
        })

        mainRow.addView(android.widget.Button(this).apply {
            text = "Speichern"
            textSize = 12f
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#FFC107"))
            setTextColor(Color.BLACK)
            setOnClickListener {
                saveCurrentLockStarAsActive(currentAccent)
                targets.forEach { (key, _, view) ->
                    view?.setOnTouchListener(null)
                    view?.background = originalBackgrounds[key]
                }
                decorView.removeView(studioOverlay)
                android.widget.Toast.makeText(this@MainActivity, "LockStar-Layout gespeichert!", android.widget.Toast.LENGTH_SHORT).show()
            }
        })

        bottomPanel.addView(mainRow)
        studioOverlay.addView(bottomPanel)
        decorView.addView(studioOverlay)
        highlightSelected("logo")
    }

    private fun showLockStarPresetsMenu(onApplied: () -> Unit) {
        val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
        val savedMapRaw = prefs.getString("lockstar_saved_profiles", "{}") ?: "{}"
        val savedMap = try { org.json.JSONObject(savedMapRaw) } catch (_: Exception) { org.json.JSONObject() }

        val builtInPresets = linkedMapOf(
            "Preset: Classic Lion (Standard)" to """{"logo":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"title":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"greeting":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"pinned":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"gaming":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"bt":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"tracker":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"dock":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"accent":"#FFC107"}""",
            "Preset: One-Handed Bottom (Alles unten)" to """{"logo":{"tx":0,"ty":280,"sc":0.85,"al":1.0,"vis":true},"title":{"tx":0,"ty":260,"sc":0.9,"al":1.0,"vis":true},"greeting":{"tx":0,"ty":240,"sc":0.9,"al":0.8,"vis":true},"pinned":{"tx":0,"ty":200,"sc":1.0,"al":1.0,"vis":true},"gaming":{"tx":0,"ty":0,"sc":0.9,"al":0.8,"vis":true},"bt":{"tx":0,"ty":0,"sc":0.9,"al":0.8,"vis":true},"tracker":{"tx":0,"ty":180,"sc":0.9,"al":1.0,"vis":true},"dock":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"accent":"#FFC107"}""",
            "Preset: Ultra Clean Minimal (Nur Krone & Buttons)" to """{"logo":{"tx":0,"ty":40,"sc":1.2,"al":1.0,"vis":true},"title":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":false},"greeting":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":false},"pinned":{"tx":0,"ty":20,"sc":1.05,"al":1.0,"vis":true},"gaming":{"tx":0,"ty":0,"sc":1.0,"al":0.5,"vis":true},"bt":{"tx":0,"ty":0,"sc":1.0,"al":0.5,"vis":true},"tracker":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":false},"dock":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"accent":"#00E5FF"}""",
            "Preset: Gaming HUD (Cyan & Fokus)" to """{"logo":{"tx":0,"ty":-20,"sc":1.15,"al":1.0,"vis":true},"title":{"tx":0,"ty":-10,"sc":1.1,"al":1.0,"vis":true},"greeting":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"pinned":{"tx":0,"ty":30,"sc":1.05,"al":1.0,"vis":true},"gaming":{"tx":0,"ty":0,"sc":1.1,"al":1.0,"vis":true},"bt":{"tx":0,"ty":0,"sc":1.1,"al":1.0,"vis":true},"tracker":{"tx":0,"ty":50,"sc":1.0,"al":1.0,"vis":true},"dock":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"accent":"#00E676"}"""
        )

        val items = mutableListOf<String>()
        items.add("+ Aktuelles Layout als eigenes Profil speichern")
        builtInPresets.keys.forEach { items.add(it) }
        val customKeys = savedMap.keys()
        while (customKeys.hasNext()) {
            items.add("Gespeichert: " + customKeys.next())
        }

        android.app.AlertDialog.Builder(this)
            .setTitle("LockStar Presets & Speicher")
            .setItems(items.toTypedArray()) { _, which ->
                val choice = items[which]
                if (which == 0) {
                    val nameInput = EditText(this).apply {
                        hint = "Name (z.B. Nacht-Setup)"
                        setTextColor(Color.WHITE)
                        setHintTextColor(Color.parseColor("#7E89A6"))
                        setPadding(48, 36, 48, 36)
                    }
                    android.app.AlertDialog.Builder(this)
                        .setTitle("Layout speichern")
                        .setView(nameInput)
                        .setPositiveButton("Speichern") { _, _ ->
                            val profileName = nameInput.text.toString().trim().ifEmpty { "Mein Layout ${savedMap.length() + 1}" }
                            saveCurrentLockStarAsActive()
                            val currentJson = prefs.getString("lockstar_active_layout", "{}") ?: "{}"
                            savedMap.put(profileName, currentJson)
                            prefs.edit().putString("lockstar_saved_profiles", savedMap.toString()).apply()
                            android.widget.Toast.makeText(this, "Profil „$profileName“ gespeichert!", android.widget.Toast.LENGTH_SHORT).show()
                        }
                        .setNegativeButton("Abbrechen", null)
                        .show()
                } else if (builtInPresets.containsKey(choice)) {
                    applyLockStarPresetJson(builtInPresets[choice]!!)
                    onApplied()
                    android.widget.Toast.makeText(this, "$choice geladen", android.widget.Toast.LENGTH_SHORT).show()
                } else if (choice.startsWith("Gespeichert: ")) {
                    val key = choice.removePrefix("Gespeichert: ")
                    val jsonStr = savedMap.optString(key, "")
                    if (jsonStr.isNotEmpty()) {
                        applyLockStarPresetJson(jsonStr)
                        onApplied()
                        android.widget.Toast.makeText(this, "Profil „$key“ geladen", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Schließen", null)
            .show()
    }
'''

last_brace = kt.rfind("}")
kt = kt[:last_brace] + new_lockstar_studio + "\n}\n"

with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "w", encoding="utf-8") as f:
    f.write(kt)

print("V133_STUDIO_AND_SETTINGS_OK")
