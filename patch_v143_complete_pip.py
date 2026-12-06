# 1. AndroidManifest.xml absichern
mf_path = "app/src/main/AndroidManifest.xml"
with open(mf_path, "r", encoding="utf-8") as f:
    mf = f.read()

if 'android:supportsPictureInPicture="true"' not in mf:
    mf = mf.replace(
        'android:name=".MainActivity"',
        'android:name=".MainActivity"\n            android:supportsPictureInPicture="true"',
        1
    )
    with open(mf_path, "w", encoding="utf-8") as f:
        f.write(mf)

# 2. MainActivity.kt: flexibler Austausch ab triggerMiniPlayerPip oder onUserLeaveHint
kt_path = "app/src/main/java/com/example/minibrowser/MainActivity.kt"
with open(kt_path, "r", encoding="utf-8") as f:
    kt = f.read()

start_idx = kt.index("    fun triggerMiniPlayerPip()") if "    fun triggerMiniPlayerPip()" in kt else kt.index("    override fun onUserLeaveHint()")
end_idx = kt.index("    override fun onPictureInPictureModeChanged(")

fixed_pip_block = '''    fun triggerMiniPlayerPip() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val tab = currentTab()
            val prepJs = """
                (function() {
                    var v = document.querySelector('video');
                    if (v) {
                        if (v.paused) { try { v.play(); } catch(e){} }
                        v.dataset.origStyle = v.getAttribute('style') || '';
                        v.style.position = 'fixed';
                        v.style.top = '0';
                        v.style.left = '0';
                        v.style.width = '100vw';
                        v.style.height = '100vh';
                        v.style.zIndex = '2147483647';
                        v.style.backgroundColor = '#000';
                        v.style.objectFit = 'contain';
                    }
                })();
            """.trimIndent()
            tab.webView.evaluateJavascript(prepJs, null)
            try {
                val builder = android.app.PictureInPictureParams.Builder()
                    .setAspectRatio(android.util.Rational(16, 9))
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    builder.setAutoEnterEnabled(true)
                }
                val entered = enterPictureInPictureMode(builder.build())
                if (!entered) {
                    android.widget.Toast.makeText(this, "PiP wurde vom System blockiert", android.widget.Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                android.widget.Toast.makeText(this, "PiP-Fehler: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val tab = currentTab()
        val liveUrl = (tab.webView.url ?: tab.url).lowercase()
        if (!tab.isHome && (liveUrl.contains("youtube.com") || liveUrl.contains("youtu.be") || liveUrl.contains("twitch.tv"))) {
            triggerMiniPlayerPip()
        }
    }

'''

kt = kt[:start_idx] + fixed_pip_block + kt[end_idx:]

# Direkten PiP-Button in den Einstellungen ergänzen, falls noch nicht vorhanden
hook = 'text = "⊞  LockStar UI-Studio (Layout & Raster)"'
if hook in kt and "Mini-Player (PiP) starten" not in kt:
    pip_btn = '''text = "📺  Mini-Player (PiP) starten"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.parseColor("#FFC107"))
            isAllCaps = false
            setOnClickListener { dialog.dismiss(); triggerMiniPlayerPip() }
        })
        root.addView(android.widget.Button(this).apply {
            ''' + hook
    kt = kt.replace(hook, pip_btn, 1)

with open(kt_path, "w", encoding="utf-8") as f:
    f.write(kt)

print("V143_COMPLETE_PIP_OK")
