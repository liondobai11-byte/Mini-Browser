with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "r", encoding="utf-8") as f:
    code = f.read()

# 1. Zustandsvariablen für Vollbild & Suchmaschine ergänzen
target_var = "private var gamingModeEnabled"
if target_var in code and "isFullscreenMode" not in code:
    addition = """private var isFullscreenMode = false
    private var customVideoView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var selectedSearchEngine = "DuckDuckGo"
    """
    code = code.replace(target_var, addition + target_var, 1)

# 2. Video-Vollbild in WebChromeClient einbauen
old_title = """override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) tab.title = title
                }"""
new_title = old_title + """

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (customVideoView != null) {
                        callback?.onCustomViewHidden()
                        return
                    }
                    customVideoView = view
                    customViewCallback = callback
                    val decor = window.decorView as android.widget.FrameLayout
                    decor.addView(view, android.widget.FrameLayout.LayoutParams(
                        android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                        android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                    ))
                    applyFullscreenMode(true)
                }

                override fun onHideCustomView() {
                    val decor = window.decorView as android.widget.FrameLayout
                    customVideoView?.let { decor.removeView(it) }
                    customVideoView = null
                    customViewCallback?.onCustomViewHidden()
                    customViewCallback = null
                    applyFullscreenMode(isFullscreenMode)
                }"""
if old_title in code and "onShowCustomView" not in code:
    code = code.replace(old_title, new_title, 1)

# 3. Suchmaschinen-Auswahl in navigateTo einbauen
old_search = 'else -> "https://duckduckgo.com/?q=${java.net.URLEncoder.encode(query, "UTF-8")}"'
new_search = '''else -> {
                val enc = java.net.URLEncoder.encode(query, "UTF-8")
                when (selectedSearchEngine) {
                    "Google" -> "https://www.google.com/search?q=$enc"
                    "Bing" -> "https://www.bing.com/search?q=$enc"
                    "Brave" -> "https://search.brave.com/search?q=$enc"
                    "YouTube" -> "https://m.youtube.com/results?search_query=$enc"
                    else -> "https://duckduckgo.com/?q=$enc"
                }
            }'''
if old_search in code:
    code = code.replace(old_search, new_search, 1)

# 4. Zwei neue Kacheln (Vollbild + Suchmaschine) ins Schnellmenü einfügen
old_tile = 'MenuTile("➕", "Neuer Tab") { dialog.dismiss(); createNewTab(switchTo = true) },'
new_tiles = old_tile + '''
            MenuTile("🖥️", if (isFullscreenMode) "Vollbild AN" else "Vollbild AUS") {
                isFullscreenMode = !isFullscreenMode
                applyFullscreenMode(isFullscreenMode)
                dialog.dismiss()
            },
            MenuTile("🔍", "Suche: $selectedSearchEngine") {
                dialog.dismiss()
                showSearchEngineDialog()
            },'''
if old_tile in code and "Vollbild AUS" not in code:
    code = code.replace(old_tile, new_tiles, 1)

# 5. showHome() erweitern (erneutes Tippen kehrt zur offenen Seite zurück) + Hilfsfunktionen anhängen
old_show_home = """    private fun showHome() {
        val tab = currentTab()
        tab.isHome = true"""
new_show_home = """    private fun showHome() {
        val tab = currentTab()
        if (tab.isHome && tab.url.isNotBlank() && tab.url != "about:blank") {
            tab.isHome = false
            homeScrollView.visibility = View.GONE
            tabContainer.visibility = View.VISIBLE
            tab.webView.visibility = View.VISIBLE
            etUrl.setText(tab.url)
            return
        }
        tab.isHome = true"""
if old_show_home in code:
    code = code.replace(old_show_home, new_show_home, 1)

helper_methods = """
    private fun applyFullscreenMode(enable: Boolean) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            window.insetsController?.let { controller ->
                if (enable) {
                    controller.hide(android.view.WindowInsets.Type.statusBars() or android.view.WindowInsets.Type.navigationBars())
                    controller.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                } else {
                    controller.show(android.view.WindowInsets.Type.statusBars() or android.view.WindowInsets.Type.navigationBars())
                }
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = if (enable) {
                (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        or View.SYSTEM_UI_FLAG_FULLSCREEN
                        or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN)
            } else {
                View.SYSTEM_UI_FLAG_VISIBLE
            }
        }
    }

    private fun showSearchEngineDialog() {
        val engines = arrayOf("Google", "DuckDuckGo", "Bing", "Brave", "YouTube")
        val currentIdx = engines.indexOf(selectedSearchEngine).coerceAtLeast(0)
        android.app.AlertDialog.Builder(this)
            .setTitle("🔍 Suchmaschine wählen")
            .setSingleChoiceItems(engines, currentIdx) { dialog, which ->
                selectedSearchEngine = engines[which]
                getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
                    .edit().putString("search_engine", selectedSearchEngine).apply()
                android.widget.Toast.makeText(this, "Suchmaschine: $selectedSearchEngine", android.widget.Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }
"""

if "applyFullscreenMode" not in code:
    last_brace = code.rfind("}")
    code = code[:last_brace] + helper_methods + "\n}\n"

# 6. Gespeicherte Suchmaschine beim Start in onCreate laden
old_super = "super.onCreate(savedInstanceState)"
new_super = old_super + '\n        selectedSearchEngine = getSharedPreferences("LionKingPrefs", MODE_PRIVATE).getString("search_engine", "DuckDuckGo") ?: "DuckDuckGo"'
if old_super in code and "search_engine" not in code:
    code = code.replace(old_super, new_super, 1)

with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "w", encoding="utf-8") as f:
    f.write(code)

print("PATCH_V11_OK")
