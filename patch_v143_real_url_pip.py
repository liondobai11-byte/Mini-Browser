kt_path = "app/src/main/java/com/example/minibrowser/MainActivity.kt"
with open(kt_path, "r", encoding="utf-8") as f:
    kt = f.read()

start_idx = kt.index("    fun triggerMiniPlayerPip()")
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

with open(kt_path, "w", encoding="utf-8") as f:
    f.write(kt)

print("V143_LIVE_URL_PIP_OK")
