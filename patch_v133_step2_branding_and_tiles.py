with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "r", encoding="utf-8") as f:
    kt = f.read()

# 1. Beim App-Start gespeichertes Logo, Custom-Texte und Kachel-Style anwenden
if "applySavedWallpaper()" in kt and "applySavedBrandingAndTiles()" not in kt:
    kt = kt.replace("applySavedWallpaper()", "applySavedWallpaper()\n        applySavedBrandingAndTiles()", 1)

# 2. Im LockStar UI-Studio (styleRow) Buttons für "Logo & Text" und "Kachel-Stil" ergänzen
studio_bg_hook = 'text = "Hintergrund"'
if studio_bg_hook in kt and 'text = "Logo & Text"' not in kt:
    branding_buttons = '''text = "Logo & Text"
            textSize = 11f
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.WHITE)
            setOnClickListener { showBrandingStudioDialog() }
        })
        styleRow.addView(android.widget.Button(this).apply {
            text = "Kachel-Stil"
            textSize = 11f
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.WHITE)
            setOnClickListener { showTileStyleDialog() }
        })
        styleRow.addView(android.widget.Button(this).apply {
            ''' + studio_bg_hook
    kt = kt.replace(studio_bg_hook, branding_buttons, 1)

# 3. Logik für Logo-Wechsel, Custom-Texte & Neon-Glow Kachel-Stil hinzufügen
branding_methods = '''
    private fun applySavedBrandingAndTiles() {
        val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
        val logoSym = prefs.getString("custom_logo_symbol", "") ?: ""
        val customTitle = prefs.getString("custom_brand_title", "") ?: ""
        val customGreeting = prefs.getString("custom_user_greeting", "") ?: ""
        val tileStyle = prefs.getString("custom_tile_style", "rounded") ?: "rounded"
        val accentHex = prefs.getString("custom_tile_accent", "#FFC107") ?: "#FFC107"

        if (logoSym.isNotEmpty()) {
            findViewById<TextView>(R.id.tvLionEmoji)?.text = logoSym
        }
        if (customTitle.isNotEmpty()) {
            findViewById<TextView>(R.id.tvBrandTitle)?.text = customTitle
        }
        if (customGreeting.isNotEmpty()) {
            findViewById<TextView>(R.id.tvUserGreeting)?.text = customGreeting
        }

        val grid = findViewById<android.view.ViewGroup>(R.id.pinnedGrid) ?: return
        val radius = when (tileStyle) {
            "circle" -> 120f
            "cyber" -> 8f
            else -> 36f
        }
        val hasGlow = (tileStyle == "glow" || tileStyle == "cyber")
        val strokeColor = try { Color.parseColor(accentHex) } catch (_: Exception) { Color.parseColor("#FFC107") }

        for (i in 0 until grid.childCount) {
            val child = grid.getChildAt(i)
            val gd = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.parseColor("#161B28"))
                cornerRadius = radius
                if (hasGlow) {
                    setStroke(3, strokeColor)
                } else {
                    setStroke(1, Color.parseColor("#252D42"))
                }
            }
            child.background = gd
        }
    }

    private fun showBrandingStudioDialog() {
        val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 32, 48, 16)
        }

        val lblSymbol = TextView(this).apply {
            text = "Logo-Symbol wählen:"
            setTextColor(Color.parseColor("#FFC107"))
            textSize = 13f
            setPadding(0, 0, 0, 12)
        }
        layout.addView(lblSymbol)

        val symbols = listOf("👑", "🦁", "⚡", "🎮", "🔥", "🚀", "💎", "🐺")
        val symRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, 20)
        }
        val currentSym = prefs.getString("custom_logo_symbol", "👑") ?: "👑"
        symbols.forEach { sym ->
            symRow.addView(android.widget.Button(this).apply {
                text = sym
                textSize = 16f
                setPadding(12, 8, 12, 8)
                setBackgroundColor(if (sym == currentSym) Color.parseColor("#FFC107") else Color.parseColor("#1E2436"))
                setOnClickListener {
                    prefs.edit().putString("custom_logo_symbol", sym).apply()
                    applySavedBrandingAndTiles()
                    android.widget.Toast.makeText(this@MainActivity, "Symbol $sym gesetzt", android.widget.Toast.LENGTH_SHORT).show()
                }
            })
        }
        val symScroll = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        symScroll.addView(symRow)
        layout.addView(symScroll)

        val etTitle = EditText(this).apply {
            hint = "Haupttitel (z.B. THE LION KING)"
            setText(prefs.getString("custom_brand_title", ""))
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#7E89A6"))
        }
        layout.addView(etTitle)

        val etGreet = EditText(this).apply {
            hint = "Begrüßung (z.B. Willkommen zurück, Liocraft)"
            setText(prefs.getString("custom_user_greeting", ""))
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#7E89A6"))
        }
        layout.addView(etGreet)

        android.app.AlertDialog.Builder(this)
            .setTitle("Logo & Texte anpassen")
            .setView(layout)
            .setPositiveButton("Speichern") { _, _ ->
                prefs.edit()
                    .putString("custom_brand_title", etTitle.text.toString().trim())
                    .putString("custom_user_greeting", etGreet.text.toString().trim())
                    .apply()
                applySavedBrandingAndTiles()
                android.widget.Toast.makeText(this, "Branding gespeichert!", android.widget.Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("Kachel-Stil") { _, _ -> showTileStyleDialog() }
            .setNegativeButton("Schließen", null)
            .show()
    }

    private fun showTileStyleDialog() {
        val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
        val styles = arrayOf(
            "Abgerundet (Standard)",
            "Kreisrund (Modern)",
            "Eckig Cyber + Neon-Rahmen",
            "Abgerundet + Neon-Glow"
        )
        android.app.AlertDialog.Builder(this)
            .setTitle("Schnellzugriff-Kachel-Stil")
            .setItems(styles) { _, which ->
                val mode = when (which) {
                    1 -> "circle"
                    2 -> "cyber"
                    3 -> "glow"
                    else -> "rounded"
                }
                prefs.edit().putString("custom_tile_style", mode).apply()
                applySavedBrandingAndTiles()
                android.widget.Toast.makeText(this, "Kachel-Stil aktiviert!", android.widget.Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Schließen", null)
            .show()
    }
'''

if "fun showBrandingStudioDialog" not in kt:
    last_brace = kt.rfind("}")
    kt = kt[:last_brace] + branding_methods + "\n}\n"

with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "w", encoding="utf-8") as f:
    f.write(kt)

print("STEP2_BRANDING_AND_TILES_OK")
