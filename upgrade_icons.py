import os, re

drawable_dir = "app/src/main/res/drawable"
os.makedirs(drawable_dir, exist_ok=True)

icons = {
    "ic_lk_add": "M19,13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z",
    "ic_lk_incognito": "M12,4.5C7,4.5 2.73,7.61 1,12c1.73,4.39 6,7.5 11,7.5s9.27,-3.11 11,-7.5c-1.73,-4.39 -6,-7.5 -11,-7.5zM12,17c-2.76,0 -5,-2.24 -5,-5s2.24,-5 5,-5 5,2.24 5,5 -2.24,5 -5,5zm0,-8c-1.66,0 -3,1.34 -3,3s1.34,3 3,3 3,-1.34 3,-3 -1.34,-3 -3,-3z",
    "ic_lk_reader": "M21,5c-1.11,-0.35 -2.33,-0.5 -3.5,-0.5 -1.95,0 -4.05,0.4 -5.5,1.5 -1.45,-1.1 -3.55,-1.5 -5.5,-1.5S2.45,4.9 1,6v14.65c0,0.25 0.25,0.5 0.5,0.5 0.1,0 0.15,-0.05 0.25,-0.05C3.1,20.45 5.05,20 6.5,20c1.95,0 4.05,0.4 5.5,1.5 1.35,-0.85 3.8,-1.5 5.5,-1.5 1.65,0 3.35,0.3 4.75,1.05 0.1,0.05 0.15,0.05 0.25,0.05 0.25,0 0.5,-0.25 0.5,-0.5V6c-0.6,-0.45 -1.25,-0.75 -2,-1zm0,13.5c-1.1,-0.35 -2.3,-0.5 -3.5,-0.5 -1.7,0 -4.15,0.65 -5.5,1.5V8c1.35,-0.85 3.8,-1.5 5.5,-1.5 1.2,0 2.4,0.15 3.5,0.5v11.5z",
    "ic_lk_zoom": "M15.5,14h-0.79l-0.28,-0.27C15.41,12.59 16,11.11 16,9.5 16,5.91 13.09,3 9.5,3S3,5.91 3,9.5 5.91,16 9.5,16c1.61,0 3.09,-0.59 4.23,-1.57l0.27,0.28v0.79l5,4.99L20.49,19l-4.99,-5zm-6,0C7.01,14 5,11.99 5,9.5S7.01,5 9.5,5 14,7.01 14,9.5 11.99,14 9.5,14zM12,10h-2v2H9v-2H7V9h2V7h1v2h2v1z",
    "ic_lk_settings": "M19.14,12.94c0.04,-0.3 0.06,-0.61 0.06,-0.94 0,-0.32 -0.02,-0.64 -0.07,-0.94l2.03,-1.58c0.18,-0.14 0.23,-0.41 0.12,-0.61l-1.92,-3.32c-0.12,-0.22 -0.37,-0.29 -0.59,-0.22l-2.39,0.96c-0.5,-0.38 -1.03,-0.7 -1.62,-0.94L14.4,2.81c-0.04,-0.24 -0.24,-0.41 -0.48,-0.41h-3.84c-0.24,0 -0.43,0.17 -0.47,0.41L9.25,5.35C8.66,5.59 8.12,5.92 7.63,6.29L5.24,5.33c-0.22,-0.08 -0.47,0 -0.59,0.22L2.74,8.87C2.62,9.08 2.66,9.34 2.86,9.48l2.03,1.58C4.84,11.36 4.8,11.69 4.8,12s0.02,0.64 0.07,0.94l-2.03,1.58c-0.18,0.14 -0.23,0.41 -0.12,0.61l1.92,3.32c0.12,0.22 0.37,0.29 0.59,0.22l2.39,-0.96c0.5,0.38 1.03,0.7 1.62,0.94l0.36,2.54c0.05,0.24 0.24,0.41 0.48,0.41h3.84c0.24,0 0.44,-0.17 0.47,-0.41l0.36,-2.54c0.59,-0.24 1.13,-0.56 1.62,-0.94l2.39,0.96c0.22,0.08 0.47,0 0.59,-0.22l1.92,-3.32c0.12,-0.22 0.07,-0.47 -0.12,-0.61l-2.01,-1.58zM12,15.6c-1.98,0 -3.6,-1.62 -3.6,-3.6s1.62,-3.6 3.6,-3.6 3.6,1.62 3.6,3.6 -1.62,3.6 -3.6,3.6z",
    "ic_lk_home_add": "M10,20v-6h4v6h5v-8h3L12,3 2,12h3v8z",
    "ic_lk_fullscreen": "M7,14H5v5h5v-2H7v-3zm-2,-4h2V7h3V5H5v5zm12,7h-3v2h5v-5h-2v3zM14,5v2h3v3h2V5h-5z",
    "ic_lk_search": "M15.5,14h-0.79l-0.28,-0.27C15.41,12.59 16,11.11 16,9.5 16,5.91 13.09,3 9.5,3S3,5.91 3,9.5 5.91,16 9.5,16c1.61,0 3.09,-0.59 4.23,-1.57l0.27,0.28v0.79l5,4.99L20.49,19l-4.99,-5zm-6,0C7.01,14 5,11.99 5,9.5S7.01,5 9.5,5 14,7.01 14,9.5 11.99,14 9.5,14z",
    "ic_lk_gaming": "M21,6H3c-1.1,0 -2,0.9 -2,2v8c0,1.1 0.9,2 2,2h18c1.1,0 2,-0.9 2,-2V8c0,-1.1 -0.9,-2 -2,-2zm-10,7H8v3H6v-3H3v-2h3V8h2v3h3v2zm4.5,2c-0.83,0 -1.5,-0.67 -1.5,-1.5s0.67,-1.5 1.5,-1.5 1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5zm4,-3c-0.83,0 -1.5,-0.67 -1.5,-1.5S18.67,9 19.5,9s1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5z",
    "ic_lk_shield": "M12,1L3,5v6c0,5.55 3.84,10.74 9,12 5.16,-1.26 9,-6.45 9,-12V5l-9,-4zm0,10.99h7c-0.53,4.12 -3.28,7.79 -7,8.94V12H5V6.3l7,-3.11v8.8z",
    "ic_lk_bluetooth": "M17.71,7.71L12,2h-1v7.59L6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 11,14.41V22h1l5.71,-5.71 -4.3,-4.29 4.3,-4.29zM13,5.83l1.88,1.88L13,9.59V5.83zm1.88,10.46L13,18.17v-3.76l1.88,1.88z",
    "ic_lk_desktop": "M21,2H3c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h7l-2,3v1h8v-1l-2,-3h7c1.1,0 2,-0.9 2,-2V4c0,-1.1 -0.9,-2 -2,-2zm0,12H3V4h18v10z",
    "ic_lk_refresh": "M17.65,6.35C16.2,4.9 14.21,4 12,4c-4.42,0 -7.99,3.58 -7.99,8s3.57,8 7.99,8c3.73,0 6.84,-2.55 7.73,-6h-2.08c-0.82,2.33 -3.04,4 -5.65,4 -3.31,0 -6,-2.69 -6,-6s2.69,-6 6,-6c1.66,0 3.14,0.69 4.22,1.78L13,11h7V4l-2.35,2.35z",
    "ic_lk_trash": "M6,19c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V7H6v12zM19,4h-3.5l-1,-1h-5l-1,1H5v2h14V4z",
    "ic_lk_globe": "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zm-1,17.93c-3.95,-0.49 -7,-3.85 -7,-7.93 0,-0.62 0.08,-1.21 0.21,-1.79L9,15v1c0,1.1 0.9,2 2,2v1.93zm6.9,-2.54c-0.26,-0.81 -1,-1.39 -1.9,-1.39h-1v-3c0,-0.55 -0.45,-1 -1,-1H8v-2h2c0.55,0 1,-0.45 1,-1V7h2c1.1,0 2,-0.9 2,-2v-0.41c2.93,1.19 5,4.06 5,7.41 0,2.08 -0.8,3.97 -2.1,5.39z"
}

for name, path_data in icons.items():
    xml = f'''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFFFFFFF"
        android:pathData="{path_data}"/>
</vector>
'''
    open(os.path.join(drawable_dir, f"{name}.xml"), "w", encoding="utf-8").write(xml)

kt_path = "app/src/main/java/com/example/minibrowser/MainActivity.kt"
s = open(kt_path, encoding="utf-8").read()

# 1. MenuTile auf echte VectorDrawable-Ressourcen umstellen (ohne Emojis)
old_menu_tiles = '''        data class MenuTile(val icon: String, val label: String, val action: () -> Unit)
        val tiles = listOf(
            MenuTile("+", "Neuer Tab") { dialog.dismiss(); createNewTab(switchTo = true) },
            MenuTile("🕵️", "Privater Tab") { dialog.dismiss(); openPrivateTab() },
            MenuTile("📖", "Lese-Modus") { dialog.dismiss(); toggleReaderMode() },
            MenuTile("🔍", "Seiten-Zoom") { dialog.dismiss(); showPageZoomDialog() },
            MenuTile("⚙", "Einstellungen") { dialog.dismiss(); showFullSettingsDialog() },
            MenuTile("↗", "Zum Startbildschirm") { dialog.dismiss(); showAddToHomeScreenDialog() },
            MenuTile("[ ]", if (isFullscreenMode) "Vollbild AN" else "Vollbild AUS") {
                isFullscreenMode = !isFullscreenMode
                applyFullscreenMode(isFullscreenMode)
                dialog.dismiss()
            },
            MenuTile("?", "Suche: $selectedSearchEngine") {
                dialog.dismiss()
                showSearchEngineDialog()
            },
            MenuTile("G", if (gamingModeEnabled) "Gaming AN" else "Gaming AUS") {
                gamingModeEnabled = !gamingModeEnabled
                saveSettings()
                applyGamingMode(showToast = true)
                dialog.dismiss()
            },
            MenuTile("S", "Adblocker") { dialog.dismiss(); showExtensionsDialog() },
            MenuTile("B", "Bluetooth") { dialog.dismiss(); openBluetoothSettings() },
            MenuTile("PC", if (desktopModeEnabled) "Mobil-Seite" else "Desktop-Seite") {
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
            MenuTile("↻", "Neu laden") {
                val tab = currentTab()
                if (!tab.isHome) tab.webView.reload()
                dialog.dismiss()
            },
            MenuTile("×", "Cache leeren") {'''

new_menu_tiles = '''        data class MenuTile(val iconRes: Int, val label: String, val action: () -> Unit)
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

assert old_menu_tiles in s, "MENU_TILES_NOT_FOUND"
s = s.replace(old_menu_tiles, new_menu_tiles, 1)

# Auch die Darstellung der MenuTile-Karten im Schnellmenü auf ImageView mit Vektor-Icon umstellen
s = s.replace("tile.icon", "tile.iconRes")

# 2. Startseiten-Status & Standard-Pins ohne Emojis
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

# 3. Startseiten-Kacheln (renderPinnedGrid): Echte Webseiten-Favicons + Vektor-Icon für Hinzufügen!
old_add_tile_box = '''            val box = TextView(this).apply {
                text = icon
                textSize = 26f
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(150, 150)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#181D2B"))
                    cornerRadius = 36f
                    setStroke(2, Color.argb(90, Color.red(accent), Color.green(accent), Color.blue(accent)))
                }
            }'''

new_add_tile_box = '''            val box = android.widget.FrameLayout(this).apply {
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

assert old_add_tile_box in s, "ADD_TILE_BOX_NOT_FOUND"
s = s.replace(old_add_tile_box, new_add_tile_box, 1)

# Beim Rendern der Pins die Favicon-URL an addTile übergeben & für Hinzufügen "ADD_ICON" nutzen
s = s.replace('val icon = obj.optString("icon", "🌐")',
              'val rawUrl = obj.optString("url", "")\n            val host = try { android.net.Uri.parse(rawUrl).host ?: "" } catch (_: Exception) { "" }\n            val icon = if (host.isNotBlank()) "https://www.google.com/s2/favicons?domain=$host&sz=128" else obj.optString("title", "W")')
s = s.replace('addTile("➕", "Hinzufügen", arr.length(), onClick = { showAddPinDialog() })',
              'addTile("ADD_ICON", "Hinzufügen", arr.length(), onClick = { showAddPinDialog() })')

open(kt_path, "w", encoding="utf-8").write(s)
print("UPGRADE_ICONS_SUCCESS")
