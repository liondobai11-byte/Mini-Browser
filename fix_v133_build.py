import re

with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "r", encoding="utf-8") as f:
    kt = f.read()

# 1. Alle fehlerhaften TextView-Zugriffe auf tvLionEmoji (das ein ImageView ist!) sauber auf ImageView umstellen
kt = kt.replace(
    "findViewById<TextView>(R.id.tvLionEmoji)?.setTextColor(col)",
    "findViewById<android.widget.ImageView>(R.id.tvLionEmoji)?.setColorFilter(col)"
)

kt = kt.replace(
    "findViewById<TextView>(R.id.tvLionEmoji)?.text = logoSym",
    '''findViewById<TextView>(R.id.tvBrandTitle)?.let { tv ->
                val rawTitle = tv.text.toString().replace(Regex("^[👑🦁⚡🎮🔥🚀💎🐺]\\s*"), "")
                tv.text = "$logoSym $rawTitle"
            }'''
)

# 2. Sicherstellen, dass pickWallpaperLauncher in der Klasse existiert
if "private val pickWallpaperLauncher" not in kt:
    class_match = re.search(r'(class MainActivity\s*:[^{]+\{)', kt)
    if class_match:
        launcher_code = '''
    private val pickWallpaperLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {}
            getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
                .edit()
                .putString("home_wallpaper_mode", "image")
                .putString("home_wallpaper_uri", uri.toString())
                .apply()
            applySavedWallpaper()
            android.widget.Toast.makeText(this, "Hintergrundbild gespeichert!", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
'''
        kt = kt[:class_match.end()] + launcher_code + kt[class_match.end():]

# 3. Sicherstellen, dass currentTab() existiert (falls die Property/Methode anders heißt)
# Wir prüfen, wie auf das aktuelle WebView zugegriffen wird, und nutzen einen sicheren Helper
if "fun currentTab(" not in kt and "val currentTab" not in kt:
    # Falls tabs[currentTabIndex] verwendet wird, ersetzen wir currentTab() durch tabs[currentTabIndex]
    if "tabs[currentTabIndex]" in kt:
        kt = kt.replace("currentTab()", "tabs[currentTabIndex]")
    elif "activeTab()" in kt:
        kt = kt.replace("currentTab()", "activeTab()")

with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "w", encoding="utf-8") as f:
    f.write(kt)

print("FIX_V133_APPLIED")
