with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "r", encoding="utf-8") as f:
    kt = f.read()

if "setupUserProfile()" in kt and "applySavedLockStarLayout()" not in kt:
    kt = kt.replace("setupUserProfile()", "setupUserProfile()\n        applySavedLockStarLayout()", 1)

target_tile = 'MenuTile("↗", "Zum Startbildschirm") { dialog.dismiss(); showAddToHomeScreenDialog() },'
new_tile = target_tile + '\n            MenuTile("⊞", "UI-Studio") { dialog.dismiss(); openLockStarStudio() },'
if target_tile in kt and "openLockStarStudio" not in kt:
    kt = kt.replace(target_tile, new_tile, 1)

lockstar_code = '''
    private fun getLockStarTargets(): List<Pair<String, View?>> {
        return listOf(
            "logo" to findViewById<View>(R.id.tvLionEmoji),
            "title" to findViewById<View>(R.id.tvBrandTitle),
            "greeting" to findViewById<View>(R.id.tvUserGreeting),
            "pinned" to findViewById<View>(R.id.pinnedGrid),
            "tracker" to findViewById<View>(R.id.trackerPill),
            "dock" to findViewById<View>(R.id.bottomDock)
        )
    }

    private fun applySavedLockStarLayout() {
        val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
        val raw = prefs.getString("lockstar_active_layout", "") ?: ""
        if (raw.isBlank()) return
        try {
            val json = org.json.JSONObject(raw)
            getLockStarTargets().forEach { (key, view) ->
                if (view != null && json.has(key)) {
                    val obj = json.getJSONObject(key)
                    view.translationX = obj.optDouble("tx", 0.0).toFloat()
                    view.translationY = obj.optDouble("ty", 0.0).toFloat()
                    val sc = obj.optDouble("sc", 1.0).toFloat()
                    view.scaleX = sc
                    view.scaleY = sc
                }
            }
        } catch (_: Exception) {}
    }

    private fun saveCurrentLockStarAsActive() {
        val json = org.json.JSONObject()
        getLockStarTargets().forEach { (key, view) ->
            if (view != null) {
                val obj = org.json.JSONObject()
                obj.put("tx", view.translationX.toDouble())
                obj.put("ty", view.translationY.toDouble())
                obj.put("sc", view.scaleX.toDouble())
                json.put(key, obj)
            }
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
        val root = findViewById<android.view.ViewGroup>(R.id.rootContainer) ?: return
        if (!currentTab().isHome) {
            showHome()
        }
        var snapToGrid = true
        val gridStep = 24f
        var selectedKey = "logo"

        val gridOverlay = object : View(this) {
            private val paint = android.graphics.Paint().apply {
                color = android.graphics.Color.argb(48, 255, 193, 7)
                strokeWidth = 2f
            }
            override fun onDraw(canvas: android.graphics.Canvas) {
                super.onDraw(canvas)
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
            isClickable = false
        }
        root.addView(gridOverlay, 1)

        val targets = getLockStarTargets()
        val originalBackgrounds = mutableMapOf<String, android.graphics.drawable.Drawable?>()

        fun highlightSelected(activeKey: String) {
            selectedKey = activeKey
            targets.forEach { (key, view) ->
                if (view != null) {
                    val border = android.graphics.drawable.GradientDrawable().apply {
                        setColor(android.graphics.Color.argb(if (key == activeKey) 35 else 15, 255, 193, 7))
                        setStroke(if (key == activeKey) 4 else 2, if (key == activeKey) android.graphics.Color.parseColor("#FFC107") else android.graphics.Color.parseColor("#66FFC107"))
                        cornerRadius = 18f
                    }
                    view.background = border
                }
            }
        }

        targets.forEach { (key, view) ->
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
        highlightSelected("logo")

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(android.graphics.Color.parseColor("#E6121622"))
            setPadding(32, 24, 32, 28)
            elevation = 24f
            layoutParams = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.BOTTOM
            )
        }

        val infoText = TextView(this).apply {
            text = "LockStar UI-Studio: Elemente frei ziehen • Raster aktiv"
            setTextColor(android.graphics.Color.parseColor("#FFC107"))
            textSize = 13f
            setPadding(0, 0, 0, 14)
        }
        panel.addView(infoText)

        val scaleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 16)
        }
        val btnSmaller = android.widget.Button(this).apply {
            text = "Kleiner -"
            setOnClickListener {
                val v = targets.firstOrNull { it.first == selectedKey }?.second ?: return@setOnClickListener
                val ns = (v.scaleX - 0.1f).coerceIn(0.6f, 1.6f)
                v.scaleX = ns; v.scaleY = ns
            }
        }
        val btnBigger = android.widget.Button(this).apply {
            text = "Größer +"
            setOnClickListener {
                val v = targets.firstOrNull { it.first == selectedKey }?.second ?: return@setOnClickListener
                val ns = (v.scaleX + 0.1f).coerceIn(0.6f, 1.6f)
                v.scaleX = ns; v.scaleY = ns
            }
        }
        val btnSnap = android.widget.Button(this).apply {
            text = "Raster: AN"
            setOnClickListener {
                snapToGrid = !snapToGrid
                text = if (snapToGrid) "Raster: AN" else "Raster: AUS"
                infoText.text = if (snapToGrid) "LockStar UI-Studio: Raster-Magnet AN" else "LockStar UI-Studio: Freies Platzieren"
            }
        }
        scaleRow.addView(btnSmaller)
        scaleRow.addView(btnBigger)
        scaleRow.addView(btnSnap)
        panel.addView(scaleRow)

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }

        val btnPresets = android.widget.Button(this).apply {
            text = "Presets & Speicher"
            setOnClickListener {
                showLockStarPresetsMenu { highlightSelected(selectedKey) }
            }
        }

        val btnReset = android.widget.Button(this).apply {
            text = "Reset"
            setOnClickListener {
                targets.forEach { (_, v) ->
                    v?.translationX = 0f
                    v?.translationY = 0f
                    v?.scaleX = 1f
                    v?.scaleY = 1f
                }
                android.widget.Toast.makeText(this@MainActivity, "Positionen zurückgesetzt", android.widget.Toast.LENGTH_SHORT).show()
            }
        }

        val btnDone = android.widget.Button(this).apply {
            text = "Speichern & Fertig"
            setBackgroundColor(android.graphics.Color.parseColor("#FFC107"))
            setTextColor(android.graphics.Color.BLACK)
            setOnClickListener {
                saveCurrentLockStarAsActive()
                targets.forEach { (key, view) ->
                    view?.setOnTouchListener(null)
                    view?.background = originalBackgrounds[key]
                }
                root.removeView(gridOverlay)
                root.removeView(panel)
                android.widget.Toast.makeText(this@MainActivity, "Dein LockStar-Design wurde gespeichert!", android.widget.Toast.LENGTH_SHORT).show()
            }
        }

        actionRow.addView(btnPresets)
        actionRow.addView(btnReset)
        actionRow.addView(btnDone)
        panel.addView(actionRow)
        root.addView(panel)
    }

    private fun showLockStarPresetsMenu(onApplied: () -> Unit) {
        val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
        val savedMapRaw = prefs.getString("lockstar_saved_profiles", "{}") ?: "{}"
        val savedMap = try { org.json.JSONObject(savedMapRaw) } catch (_: Exception) { org.json.JSONObject() }

        val builtInPresets = linkedMapOf(
            "Preset: Classic Lion (Standard)" to """{"logo":{"tx":0,"ty":0,"sc":1.0},"title":{"tx":0,"ty":0,"sc":1.0},"greeting":{"tx":0,"ty":0,"sc":1.0},"pinned":{"tx":0,"ty":0,"sc":1.0},"tracker":{"tx":0,"ty":0,"sc":1.0},"dock":{"tx":0,"ty":0,"sc":1.0}}""",
            "Preset: One-Handed Bottom (Alles unten)" to """{"logo":{"tx":0,"ty":260,"sc":0.9},"title":{"tx":0,"ty":240,"sc":0.95},"greeting":{"tx":0,"ty":220,"sc":0.95},"pinned":{"tx":0,"ty":180,"sc":1.0},"tracker":{"tx":0,"ty":160,"sc":0.9},"dock":{"tx":0,"ty":0,"sc":1.0}}""",
            "Preset: Minimalist Top (Oben kompakt)" to """{"logo":{"tx":-240,"ty":-40,"sc":0.75},"title":{"tx":60,"ty":-130,"sc":0.9},"greeting":{"tx":60,"ty":-130,"sc":0.85},"pinned":{"tx":0,"ty":-90,"sc":1.0},"tracker":{"tx":0,"ty":-80,"sc":0.95},"dock":{"tx":0,"ty":0,"sc":1.0}}""",
            "Preset: Gaming HUD (Fokus Mitte)" to """{"logo":{"tx":0,"ty":-20,"sc":1.2},"title":{"tx":0,"ty":-10,"sc":1.1},"greeting":{"tx":0,"ty":0,"sc":1.0},"pinned":{"tx":0,"ty":40,"sc":1.05},"tracker":{"tx":0,"ty":60,"sc":1.0},"dock":{"tx":0,"ty":0,"sc":1.0}}"""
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

if "fun openLockStarStudio" not in kt:
    last_brace = kt.rfind("}")
    kt = kt[:last_brace] + lockstar_code + "\n}\n"

with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "w", encoding="utf-8") as f:
    f.write(kt)

print("V130_LOCKSTAR_OK")
