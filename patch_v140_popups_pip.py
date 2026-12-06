# 1. AndroidManifest.xml: Picture-in-Picture aktivieren
manifest_path = "app/src/main/AndroidManifest.xml"
with open(manifest_path, "r", encoding="utf-8") as f:
    mf = f.read()

if "supportsPictureInPicture" not in mf:
    mf = mf.replace(
        'android:name=".MainActivity"',
        'android:name=".MainActivity"\n            android:supportsPictureInPicture="true"\n            android:configChanges="screenSize|smallestScreenSize|screenLayout|orientation"',
        1
    )
    with open(manifest_path, "w", encoding="utf-8") as f:
        f.write(mf)

# 2. MainActivity.kt: WebView-Popups (onCreateWindow) + PiP-Mini-Player einbauen
kt_path = "app/src/main/java/com/example/minibrowser/MainActivity.kt"
with open(kt_path, "r", encoding="utf-8") as f:
    kt = f.read()

# Multi-Window & JS-Popups in WebView-Settings aktivieren
if "setSupportMultipleWindows(true)" not in kt:
    kt = kt.replace(
        "javaScriptEnabled = true",
        "javaScriptEnabled = true\n            javaScriptCanOpenWindowsAutomatically = true\n            setSupportMultipleWindows(true)",
        1
    )

# onCreateWindow direkt im bestehenden wv.webChromeClient (Zeile 576) anhängen
target_chrome = "wv.webChromeClient = object : WebChromeClient() {"
popup_override = """wv.webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?
            ): Boolean {
                showWebPopupDialog(resultMsg)
                return true
            }"""

assert target_chrome in kt, "WEBCHROMECLIENT_NOT_FOUND"
if "override fun onCreateWindow(" not in kt:
    kt = kt.replace(target_chrome, popup_override, 1)

# Popup-Overlay-Dialog & PiP-Handler am Ende der Klasse einfügen
popup_and_pip_methods = '''
    private fun showWebPopupDialog(resultMsg: android.os.Message?) {
        val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return
        val popupDialog = android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F131C"))
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(24, 16, 24, 16)
            setBackgroundColor(Color.parseColor("#181E2C"))
        }

        val titleView = TextView(this).apply {
            text = "Popup-Fenster"
            setTextColor(Color.WHITE)
            textSize = 14f
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val closeBtn = TextView(this).apply {
            text = "✕"
            setTextColor(Color.parseColor("#FFC107"))
            textSize = 18f
            setPadding(24, 8, 12, 8)
            setOnClickListener { popupDialog.dismiss() }
        }

        topBar.addView(titleView)
        topBar.addView(closeBtn)

        val popupWebView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.setSupportMultipleWindows(true)
            android.webkit.CookieManager.getInstance().setAcceptCookie(true)
            android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

            webViewClient = object : android.webkit.WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    titleView.text = view?.title ?: url ?: "Popup"
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onCloseWindow(window: WebView?) {
                    popupDialog.dismiss()
                }
            }
        }

        container.addView(topBar)
        container.addView(popupWebView)
        popupDialog.setContentView(container)
        popupDialog.setOnDismissListener {
            popupWebView.destroy()
            android.webkit.CookieManager.getInstance().flush()
        }
        popupDialog.show()

        transport.webView = popupWebView
        resultMsg.sendToTarget()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val currentUrl = currentTab().url.lowercase()
            if (!currentTab().isHome && (currentUrl.contains("youtube.com") || currentUrl.contains("youtu.be") || currentUrl.contains("twitch.tv"))) {
                try {
                    val params = android.app.PictureInPictureParams.Builder()
                        .setAspectRatio(android.util.Rational(16, 9))
                        .build()
                    enterPictureInPictureMode(params)
                } catch (_: Exception) {}
            }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        val bottomDock = findViewById<View>(R.id.bottomDock)
        bottomDock?.visibility = if (isInPictureInPictureMode) View.GONE else View.VISIBLE
    }
'''

if "fun showWebPopupDialog" not in kt:
    last_brace = kt.rfind("}")
    kt = kt[:last_brace] + popup_and_pip_methods + "\n}\n"

with open(kt_path, "w", encoding="utf-8") as f:
    f.write(kt)

print("V140_POPUPS_PIP_PATCH_OK")
