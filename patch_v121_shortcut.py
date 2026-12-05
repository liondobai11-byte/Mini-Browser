with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "r", encoding="utf-8") as f:
    kt = f.read()

# 1. Schnellmenü-Kachel "Zum Startbildschirm" hinzufügen
target_tile = 'MenuTile("⚙", "Einstellungen") { dialog.dismiss(); showFullSettingsDialog() },'
new_tile = target_tile + '\n            MenuTile("↗", "Zum Startbildschirm") { dialog.dismiss(); showAddToHomeScreenDialog() },'
if target_tile in kt and "showAddToHomeScreenDialog" not in kt:
    kt = kt.replace(target_tile, new_tile, 1)

# 2. Beim Start prüfen, ob die App über eine Startbildschirm-Verknüpfung geöffnet wurde
target_setup = 'checkForAppUpdates(silent = true)'
shortcut_launch_check = '''checkForAppUpdates(silent = true)
        intent?.getStringExtra("shortcut_url")?.let { scUrl ->
            if (scUrl.isNotBlank()) {
                loadUrlInCurrentTab(scUrl)
            }
        }'''
if target_setup in kt and "shortcut_url" not in kt:
    kt = kt.replace(target_setup, shortcut_launch_check, 1)

# 3. Dialog & ShortcutManager-Logik am Ende der Klasse einfügen
shortcut_code = """
    private fun showAddToHomeScreenDialog() {
        val tab = currentTab()
        val currentUrl = tab.webView.url ?: ""
        if (tab.isHome || currentUrl.isBlank()) {
            android.widget.Toast.makeText(this, "Bitte öffne zuerst eine Webseite.", android.widget.Toast.LENGTH_SHORT).show()
            return
        }

        val defaultTitle = tab.title.ifBlank {
            try { android.net.Uri.parse(currentUrl).host ?: "Webseite" } catch (e: Exception) { "Webseite" }
        }

        val input = EditText(this).apply {
            setText(defaultTitle)
            hint = "Name der Verknüpfung"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#7E89A6"))
            setPadding(48, 36, 48, 36)
        }

        android.app.AlertDialog.Builder(this)
            .setTitle("Zum Startbildschirm hinzufügen")
            .setMessage("Erstellt eine direkte App-Verknüpfung für:\\n$currentUrl")
            .setView(input)
            .setPositiveButton("Hinzufügen") { _, _ ->
                val label = input.text.toString().trim().ifEmpty { defaultTitle }
                createHomeScreenShortcut(label, currentUrl)
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun createHomeScreenShortcut(label: String, url: String) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val shortcutManager = getSystemService(android.content.pm.ShortcutManager::class.java)
            if (shortcutManager != null && shortcutManager.isRequestPinShortcutSupported) {
                val launchIntent = android.content.Intent(this, MainActivity::class.java).apply {
                    action = android.content.Intent.ACTION_VIEW
                    putExtra("shortcut_url", url)
                }
                val shortcutId = "lion_sc_" + url.hashCode()
                val pinShortcutInfo = android.content.pm.ShortcutInfo.Builder(this, shortcutId)
                    .setShortLabel(label)
                    .setLongLabel(label)
                    .setIcon(android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_lion_crown))
                    .setIntent(launchIntent)
                    .build()

                shortcutManager.requestPinShortcut(pinShortcutInfo, null)
                android.widget.Toast.makeText(this, "Verknüpfung „$label“ wird erstellt...", android.widget.Toast.LENGTH_SHORT).show()
            } else {
                android.widget.Toast.makeText(this, "Dein Launcher unterstützt keine Startbildschirm-Verknüpfungen.", android.widget.Toast.LENGTH_SHORT).show()
            }
        } else {
            android.widget.Toast.makeText(this, "Erfordert Android 8.0 oder höher.", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
"""

if "fun showAddToHomeScreenDialog" not in kt:
    last_brace = kt.rfind("}")
    kt = kt[:last_brace] + shortcut_code + "\n}\n"

with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "w", encoding="utf-8") as f:
    f.write(kt)

print("V121_SHORTCUT_OK")
