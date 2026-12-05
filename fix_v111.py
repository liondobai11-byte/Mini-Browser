with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "r", encoding="utf-8") as f:
    code = f.read()

# 1. Video-Vollbild in WebChromeClient einbauen (unabhängig von Einrückung)
target_title = "if (!title.isNullOrBlank()) tab.title = title"
if target_title in code and "onShowCustomView" not in code:
    idx = code.find("}", code.find(target_title))
    video_code = """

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
    code = code[:idx+1] + video_code + code[idx+1:]

# 2. Hilfsfunktionen applyFullscreenMode & showSearchEngineDialog vor der letzten Klasse-Klammer einfügen
if "fun applyFullscreenMode" not in code:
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
    last_brace = code.rfind("}")
    code = code[:last_brace] + helper_methods + "\n}\n"

with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "w", encoding="utf-8") as f:
    f.write(code)

print("FIX_V111_OK")
