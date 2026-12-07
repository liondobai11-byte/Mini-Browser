import re

kt_path = "app/src/main/java/com/example/minibrowser/MainActivity.kt"
s = open(kt_path, encoding="utf-8").read()

# 1. MenuTile-Definition & tiles-Liste per Regex ersetzen
m = re.search(r'data class MenuTile\([\s\S]*?MenuTile\("×", "Cache leeren"\) \{', s)
assert m, "MENU_TILES_REGEX_NOT_FOUND"

new_menu_tiles = '''data class MenuTile(val iconRes: Int, val label: String, val action: () -> Unit)
        val tiles = listOf(
            MenuTile(R.drawable.ic_lk_add, "Neuer Tab") { dialog.dismiss(); createNewTab(switchTo = true) },
            MenuTile(R.drawable.ic_lk_incognito, "Privater Tab") { dialog.dismiss(); openPrivateTab() },
            MenuTile(R.drawable.ic_lk_reader, "Lese-Modus") { dialog.dismiss(); toggleReaderMode() },
            MenuTile(R.drawable.ic_lk_zoom, "Seiten-Zoom") { dialog.dismiss(); showPageZoomDialog() },
            MenuTile(R.drawable.ic_lk_settings, "Einstellungen") { dialog.dismiss(); showFullSettingsDialog() },
            MenuTile(R.drawable.ic_lk_home_add, "Zum Startbildschirm") { dialog.dismiss(); showAddToHomeScreenDialog() },
            MenuTile(R.drawable.ic_lk_fullscreen, if (isFullscreenMode) "Vollbild AN" else "Vollbild AUS") {
                isFullscreenMode = !isFullscreenMode
                applyFullscreenMode(isFullscreenMode)
                dialog.dismiss()
            },
            MenuTile(R.drawable.ic_lk_search, "Suche: $selectedSearchEngine") {
                dialog.dismiss()
                showSearchEngineDialog()
            },
            MenuTile(R.drawable.ic_lk_gaming, if (gamingModeEnabled) "Gaming AN" else "Gaming AUS") {
                gamingModeEnabled = !gamingModeEnabled
                saveSettings()
                applyGamingMode(showToast = true)
                dialog.dismiss()
            },
            MenuTile(R.drawable.ic_lk_shield, "Adblocker") { dialog.dismiss(); showExtensionsDialog() },
            MenuTile(R.drawable.ic_lk_bluetooth, "Bluetooth") { dialog.dismiss(); openBluetoothSettings() },
            MenuTile(R.drawable.ic_lk_desktop, if (desktopModeEnabled) "Mobil-Seite" else "Desktop-Seite") {
                desktopModeEnabled = !desktopModeEnabled
                val ua = if (desktopModeEnabled) {
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                } else {
                    WebSettings.getDefaultUserAgent(this).replace("; wv", "")
                }
                tabs.forEach { it.webView.settings.userAgentString = ua }
                val tab = currentTab()
                if (!tab.isHome) tab.webView.reload()
                Toast.makeText(this, if (desktopModeEnabled) "Desktop-Ansicht aktiv" else "Mobile Ansicht aktiv", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            },
            MenuTile(R.drawable.ic_lk_refresh, "Neu laden") {
                val tab = currentTab()
                if (!tab.isHome) tab.webView.reload()
                dialog.dismiss()
            },
            MenuTile(R.drawable.ic_lk_trash, "Cache leeren") {'''

s = s[:m.start()] + new_menu_tiles + s[m.end():]

# 2. Schnellmenü-Kachel-Icon (TextView -> ImageView mit Vektor-Icon)
old_tile_icon_view = re.search(r'val iconView = TextView\(this\)\.apply \{[\s\S]*?text = tile\.icon[\s\S]*?\}', s)
assert old_tile_icon_view, "TILE_ICON_VIEW_NOT_FOUND"
new_tile_icon_view = '''val iconView = android.widget.ImageView(this).apply {
                setImageResource(tile.iconRes)
                setColorFilter(getAccentColor())
                setPadding(28, 28, 28, 28)
                layoutParams = LinearLayout.LayoutParams(120, 120)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#232938"))
                    cornerRadius = 32f
                }
            }'''
s = s[:old_tile_icon_view.start()] + new_tile_icon_view + s[old_tile_icon_view.end():]

# 3. Startseiten-Status & Standard-Pins ohne Emojis
s = s.replace('else "🛡️ Adblocker pausiert"', 'else "Adblocker pausiert"')
s = s.replace('defaults.put(JSONObject().put("title", "Xbox Cloud").put("icon", "🎮").put("url", "https://www.xbox.com/de-DE/play"))',
              'defaults.put(JSONObject().put("title", "Xbox Cloud").put("icon", "X").put("url", "https://www.xbox.com/de-DE/play"))')
s = s.replace('defaults.put(JSONObject().put("title", "YouTube").put("icon", "▶️").put("url", "https://m.youtube.com"))',
              'defaults.put(JSONObject().put("title", "YouTube").put("icon", "Y").put("url", "https://m.youtube.com"))')
s = s.replace('defaults.put(JSONObject().put("title", "GitHub").put("icon", "🐙").put("url", "https://github.com"))',
              'defaults.put(JSONObject().put("title", "GitHub").put("icon", "G").put("url", "https://github.com"))')
s = s.replace('updated.put(JSONObject().put("title", title.take(14)).put("icon", "🌐").put("url", url))',
              'updated.put(JSONObject().put("title", title.take(14)).put("icon", title.take(1).uppercase()).put("url", url))')
s = s.replace('Toast.makeText(this, "Seite angeheftet ★", Toast.LENGTH_SHORT).show()',
              'Toast.makeText(this, "Seite angeheftet", Toast.LENGTH_SHORT).show()')

# 4. Startseiten-Kacheln (renderPinnedGrid): Echte Webseiten-Favicons + Vektor-Icon für Hinzufügen
old_box = re.search(r'val box = TextView\(this\)\.apply \{[\s\S]*?text = icon[\s\S]*?setStroke\(2, Color\.argb\(90, Color\.red\(accent\), Color\.green\(accent\), Color\.blue\(accent\)\)\)\s*\}\s*\}', s)
assert old_box, "START_TILE_BOX_NOT_FOUND"

new_box = '''val box = android.widget.FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(150, 150)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#181D2B"))
                    cornerRadius = 36f
                    setStroke(2, Color.argb(90, Color.red(accent), Color.green(accent), Color.blue(accent)))
                }
                if (icon == "ADD_ICON") {
                    val iv = android.widget.ImageView(this@MainActivity).apply {
                        setImageResource(R.drawable.ic_lk_add)
                        setColorFilter(accent)
                        setPadding(42, 42, 42, 42)
                        layoutParams = android.widget.FrameLayout.LayoutParams(
                            android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                            android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                        )
                    }
                    addView(iv)
                } else {
                    val cleanLetter = title.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "W"
                    val tvLetter = TextView(this@MainActivity).apply {
                        text = cleanLetter
                        setTextColor(accent)
                        textSize = 22f
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        gravity = Gravity.CENTER
                        layoutParams = android.widget.FrameLayout.LayoutParams(
                            android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                            android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                        )
                    }
                    addView(tvLetter)
                    val favUrl = icon.takeIf { it.startsWith("http") }
                    if (favUrl != null) {
                        val ivFav = android.widget.ImageView(this@MainActivity).apply {
                            setPadding(34, 34, 34, 34)
                            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                            layoutParams = android.widget.FrameLayout.LayoutParams(
                                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                                android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                            )
                        }
                        addView(ivFav)
                        Thread {
                            try {
                                val bmp = android.graphics.BitmapFactory.decodeStream(java.net.URL(favUrl).openStream())
                                if (bmp != null) {
                                    runOnUiThread {
                                        ivFav.setImageBitmap(bmp)
                                        tvLetter.visibility = View.GONE
                                    }
                                }
                            } catch (_: Exception) {}
                        }.start()
                    }
                }
            }'''
s = s[:old_box.start()] + new_box + s[old_box.end():]

s = s.replace('val icon = obj.optString("icon", "🌐")',
              'val rawUrl = obj.optString("url", "")\n            val host = try { android.net.Uri.parse(rawUrl).host ?: "" } catch (_: Exception) { "" }\n            val icon = if (host.isNotBlank()) "https://www.google.com/s2/favicons?domain=$host&sz=128" else obj.optString("title", "W")')
s = s.replace('addTile("➕", "Hinzufügen", arr.length(), onClick = { showAddPinDialog() })',
              'addTile("ADD_ICON", "Hinzufügen", arr.length(), onClick = { showAddPinDialog() })')

open(kt_path, "w", encoding="utf-8").write(s)
print("ICONS_AND_FAVICONS_APPLIED_OK")
