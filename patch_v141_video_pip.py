kt_path = "app/src/main/java/com/example/minibrowser/MainActivity.kt"
with open(kt_path, "r", encoding="utf-8") as f:
    kt = f.read()

# 1. Felder für den Video-Vollbild-Container in MainActivity ergänzen
if "private var customVideoView:" not in kt:
    kt = kt.replace(
        "private var activeTabIndex = 0",
        "private var activeTabIndex = 0\n    private var customVideoView: View? = null\n    private var customVideoCallback: WebChromeClient.CustomViewCallback? = null",
        1
    )

# 2. onShowCustomView & onHideCustomView in wv.webChromeClient einbauen
target_on_create = """            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?
            ): Boolean {
                showWebPopupDialog(resultMsg)
                return true
            }"""

fullscreen_chrome_methods = target_on_create + """
            override fun onShowCustomView(view: View?, callback: WebChromeClient.CustomViewCallback?) {
                if (customVideoView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customVideoView = view
                customVideoCallback = callback
                val decor = window.decorView as android.widget.FrameLayout
                decor.addView(
                    view,
                    android.widget.FrameLayout.LayoutParams(
                        android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                        android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                    )
                )
                findViewById<View>(R.id.bottomDock)?.visibility = View.GONE
            }

            override fun onHideCustomView() {
                val decor = window.decorView as android.widget.FrameLayout
                customVideoView?.let { decor.removeView(it) }
                customVideoView = null
                customVideoCallback?.onCustomViewHidden()
                customVideoCallback = null
                findViewById<View>(R.id.bottomDock)?.visibility = View.VISIBLE
            }"""

assert target_on_create in kt, "ON_CREATE_WINDOW_NOT_FOUND"
if "override fun onShowCustomView(" not in kt:
    kt = kt.replace(target_on_create, fullscreen_chrome_methods, 1)

# 3. onUserLeaveHint & onPictureInPictureModeChanged verbessern: Video-Element per JS vollflächig anzeigen
old_pip_block = kt[kt.index("    override fun onUserLeaveHint()"):kt.index("    override fun onPictureInPictureModeChanged(") + 260]
# Exaktes Ende von onPictureInPictureModeChanged finden
start_idx = kt.index("    override fun onUserLeaveHint()")
end_idx = kt.index("}", kt.index("bottomDock?.visibility = if (isInPictureInPictureMode)")) + 1

new_pip_block = '''    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val tab = currentTab()
            val currentUrl = tab.url.lowercase()
            if (!tab.isHome && (currentUrl.contains("youtube.com") || currentUrl.contains("youtu.be") || currentUrl.contains("twitch.tv"))) {
                // Aktives Video per JavaScript in den Vollbildmodus schicken (wie Firefox)
                val jsFullscreen = """
                    (function() {
                        var v = document.querySelector('video');
                        if (v) {
                            if (v.paused) { try { v.play(); } catch(e){} }
                            if (v.requestFullscreen) { v.requestFullscreen(); }
                            else if (v.webkitRequestFullscreen) { v.webkitRequestFullscreen(); }
                            else if (v.webkitEnterFullscreen) { v.webkitEnterFullscreen(); }
                        }
                    })();
                """.trimIndent()
                tab.webView.evaluateJavascript(jsFullscreen, null)

                tab.webView.postDelayed({
                    try {
                        val params = android.app.PictureInPictureParams.Builder()
                            .setAspectRatio(android.util.Rational(16, 9))
                            .build()
                        enterPictureInPictureMode(params)
                    } catch (_: Exception) {}
                }, 120)
            }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        val bottomDock = findViewById<View>(R.id.bottomDock)
        val progressBar = findViewById<View>(R.id.progressBar)
        if (isInPictureInPictureMode) {
            bottomDock?.visibility = View.GONE
            progressBar?.visibility = View.GONE
            // Fallback: Falls Webseite kein natives Fullscreen erlaubt, Video-Element CSS-vollflächig ziehen
            val cssPinVideo = """
                (function() {
                    var v = document.querySelector('video');
                    if (v && !document.fullscreenElement) {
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
            currentTab().webView.evaluateJavascript(cssPinVideo, null)
        } else {
            bottomDock?.visibility = View.VISIBLE
            val cssRestoreVideo = """
                (function() {
                    var v = document.querySelector('video');
                    if (v && v.dataset.origStyle !== undefined) {
                        v.setAttribute('style', v.dataset.origStyle);
                    }
                })();
            """.trimIndent()
            currentTab().webView.evaluateJavascript(cssRestoreVideo, null)
        }
    }'''

kt = kt[:start_idx] + new_pip_block + kt[end_idx:]

with open(kt_path, "w", encoding="utf-8") as f:
    f.write(kt)

print("V141_VIDEO_PIP_PATCH_OK")
