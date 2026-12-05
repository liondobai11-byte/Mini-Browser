with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "r", encoding="utf-8") as f:
    kt = f.read()

# 1. Neue Kacheln "Privater Tab", "Lese-Modus" und "Zoom" im Schnellmenü ergänzen
target_tile = 'MenuTile("+", "Neuer Tab")'
if target_tile in kt and "openPrivateTab()" not in kt:
    idx = kt.find(target_tile)
    line_end = kt.find("\n", idx)
    extra_tiles = '''
            MenuTile("🕵️", "Privater Tab") { dialog.dismiss(); openPrivateTab() },
            MenuTile("📖", "Lese-Modus") { dialog.dismiss(); toggleReaderMode() },
            MenuTile("🔍", "Seiten-Zoom") { dialog.dismiss(); showPageZoomDialog() },'''
    kt = kt[:line_end] + extra_tiles + kt[line_end:]

# 2. Methoden für Privaten Tab, Reader-View & Seiten-Zoom einfügen
features_code = '''
    private var isPrivateModeActive = false

    private fun openPrivateTab() {
        isPrivateModeActive = true
        try {
            val cm = android.webkit.CookieManager.getInstance()
            cm.setAcceptCookie(false)
        } catch (_: Exception) {}

        val wv = currentTab().webView
        wv.settings.saveFormData = false
        wv.settings.domStorageEnabled = false
        wv.settings.cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
        wv.clearHistory()
        wv.clearCache(true)

        findViewById<EditText>(R.id.etUrl)?.apply {
            hint = "🕵️ Privater Modus – Keine Daten gespeichert"
            setHintTextColor(Color.parseColor("#CE93D8"))
        }
        android.widget.Toast.makeText(this, "🕵️ Privater Tab aktiv (Verlauf & Cookies deaktiviert)", android.widget.Toast.LENGTH_LONG).show()
    }

    private fun toggleReaderMode() {
        val tab = currentTab()
        if (tab.isHome) {
            android.widget.Toast.makeText(this, "Bitte zuerst eine Webseite öffnen", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val readerJs = """
            (function() {
                if (window.__lionReaderActive) {
                    location.reload();
                    return;
                }
                window.__lionReaderActive = true;
                var title = document.title || '';
                var paragraphs = Array.from(document.querySelectorAll('p, h1, h2, h3, article'))
                    .map(el => el.innerText.trim())
                    .filter(t => t.length > 40);
                var bodyHtml = paragraphs.map(p => '<p style="margin-bottom:18px;">' + p + '</p>').join('');
                if (!bodyHtml) bodyHtml = '<p>' + document.body.innerText + '</p>';
                document.body.innerHTML = '<div style="max-width:680px;margin:0 auto;padding:24px;background:#0F131E;color:#ECEFF4;font-family:sans-serif;font-size:19px;line-height:1.65;">'
                    + '<div style="color:#FFC107;font-size:12px;margin-bottom:8px;">📖 THE LION KING • LESE-MODUS</div>'
                    + '<h1 style="font-size:24px;color:#FFFFFF;margin-bottom:20px;">' + title + '</h1>'
                    + bodyHtml + '</div>';
                document.body.style.background = '#0F131E';
            })();
        """.trimIndent()
        tab.webView.evaluateJavascript(readerJs, null)
        android.widget.Toast.makeText(this, "📖 Lese-Modus umgeschaltet", android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun showPageZoomDialog() {
        val wv = currentTab().webView
        val currentZoom = wv.settings.textZoom
        val levels = arrayOf("75 % (Kompakt)", "100 % (Standard)", "125 % (Größer)", "150 % (Sehr groß)", "175 % (Maximal)")
        val values = intArrayOf(75, 100, 125, 150, 175)

        android.app.AlertDialog.Builder(this)
            .setTitle("Seiten-Zoom (Aktuell: $currentZoom %)")
            .setItems(levels) { _, which ->
                wv.settings.textZoom = values[which]
                android.widget.Toast.makeText(this, "Zoom auf ${values[which]} % gesetzt", android.widget.Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Schließen", null)
            .show()
    }
'''

if "fun openPrivateTab" not in kt:
    last_brace = kt.rfind("}")
    kt = kt[:last_brace] + features_code + "\n}\n"

with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "w", encoding="utf-8") as f:
    f.write(kt)

print("STEP3_AND_4_OK")
