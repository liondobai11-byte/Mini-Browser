package com.example.minibrowser

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream

class MainActivity : AppCompatActivity() {
    private val exportBackupLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                val allPrefs = org.json.JSONObject()
                for (prefName in listOf("LionKingPrefs", "MiniBrowserPrefs")) {
                    val sp = getSharedPreferences(prefName, MODE_PRIVATE)
                    val obj = org.json.JSONObject()
                    for ((k, v) in sp.all) {
                        obj.put(k, v ?: org.json.JSONObject.NULL)
                    }
                    allPrefs.put(prefName, obj)
                }
                // Aktive YouTube- & Google-Login-Cookies mitsichern
                val cm = android.webkit.CookieManager.getInstance()
                cm.flush()
                val cookieDomains = listOf(
                    "https://www.youtube.com",
                    "https://m.youtube.com",
                    "https://youtube.com",
                    "https://accounts.google.com",
                    "https://www.google.com",
                    "https://google.com"
                )
                val cookiesObj = org.json.JSONObject()
                for (dom in cookieDomains) {
                    val rawCookie = cm.getCookie(dom)
                    if (!rawCookie.isNullOrBlank()) {
                        cookiesObj.put(dom, rawCookie)
                    }
                }
                allPrefs.put("__web_cookies__", cookiesObj)

                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(allPrefs.toString(2).toByteArray(Charsets.UTF_8))
                }
                android.widget.Toast.makeText(this, "💾 Backup erfolgreich gespeichert!", android.widget.Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                android.widget.Toast.makeText(this, "Backup-Fehler: ${e.message}", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    private val importBackupLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val jsonStr = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: return@registerForActivityResult
                val rootObj = org.json.JSONObject(jsonStr)
                val keys = rootObj.keys()
                // Gesicherte Login-Cookies wiederherstellen
                val cookiesObj = rootObj.optJSONObject("__web_cookies__")
                if (cookiesObj != null) {
                    val cm = android.webkit.CookieManager.getInstance()
                    cm.setAcceptCookie(true)
                    val domKeys = cookiesObj.keys()
                    while (domKeys.hasNext()) {
                        val dom = domKeys.next()
                        val rawCookieStr = cookiesObj.optString(dom, "")
                        for (pair in rawCookieStr.split(";")) {
                            val trimmed = pair.trim()
                            if (trimmed.isNotEmpty()) {
                                cm.setCookie(dom, "$trimmed; Path=/; Secure")
                            }
                        }
                    }
                    cm.flush()
                }

                while (keys.hasNext()) {
                    val prefName = keys.next()
                    if (prefName == "__web_cookies__") continue
                    val obj = rootObj.optJSONObject(prefName) ?: continue
                    val ed = getSharedPreferences(prefName, MODE_PRIVATE).edit()
                    val innerKeys = obj.keys()
                    while (innerKeys.hasNext()) {
                        val k = innerKeys.next()
                        val v = obj.get(k)
                        when (v) {
                            is Boolean -> ed.putBoolean(k, v)
                            is Int -> ed.putInt(k, v)
                            is Long -> ed.putLong(k, v)
                            is Float -> ed.putFloat(k, v)
                            is Double -> ed.putFloat(k, v.toFloat())
                            is String -> ed.putString(k, v)
                        }
                    }
                    ed.apply()
                }
                applySavedLockStarLayout()
                applySavedWallpaper()
                applySavedBrandingAndTiles()
                renderPinnedGrid()
                android.widget.Toast.makeText(this, "✅ Backup erfolgreich wiederhergestellt!", android.widget.Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                android.widget.Toast.makeText(this, "Wiederherstellungs-Fehler: ${e.message}", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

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
        applySavedBrandingAndTiles()
            android.widget.Toast.makeText(this, "Hintergrundbild gespeichert!", android.widget.Toast.LENGTH_SHORT).show()
        }
    }


    data class BrowserTab(
        val id: Long = System.nanoTime(),
        val webView: WebView,
        var title: String = "Startseite",
        var url: String = "",
        var isHome: Boolean = true
    )

    private lateinit var rootContainer: LinearLayout
    private lateinit var bottomDock: LinearLayout
    private lateinit var etUrl: EditText
    private lateinit var btnPinPage: ImageButton
    private lateinit var btnNavHome: ImageButton
    private lateinit var homeScrollView: ScrollView
    private lateinit var tabContainer: FrameLayout
    private lateinit var progressBar: ProgressBar
    private lateinit var tvLionEmoji: android.widget.ImageView
    private lateinit var tvBrandTitle: TextView
    private lateinit var tvGamingBadge: TextView
    private lateinit var btnBluetoothTop: TextView
    private lateinit var tvCardHeading: TextView
    private lateinit var tvCardSubtext: TextView
    private lateinit var pinnedGrid: GridLayout
    private lateinit var tvTabCount: TextView

    private val tabs = mutableListOf<BrowserTab>()
    private var activeTabIndex = 0

    private var lionPulseAnimator: ObjectAnimator? = null
    private var adBlockEnabled = true
    private var hideShortsEnabled = true
    private var isFullscreenMode = false
    private var customVideoView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var selectedSearchEngine = "DuckDuckGo"
    private var userName = ""
    private var gamingModeEnabled = false
    private var desktopModeEnabled = false
    private var currentTheme = "gold"
    private var blockedCount = 0
    private fun getAppPrefs() = getSharedPreferences("minibrowser_prefs", android.content.Context.MODE_PRIVATE)
    private fun isPipEnabled(): Boolean = getAppPrefs().getBoolean("pip_dev_enabled", false)
    private fun setPipEnabled(v: Boolean) { getAppPrefs().edit().putBoolean("pip_dev_enabled", v).apply() }
    private fun isPopupBlockEnabled(): Boolean = getAppPrefs().getBoolean("block_popups", true)
    private fun setPopupBlockEnabled(v: Boolean) { getAppPrefs().edit().putBoolean("block_popups", v).apply() }


    private val adHosts = listOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "adservice.google", "pagead2.googlesyndication", "amazon-adsystem.com",
        "taboola.com", "outbrain.com", "adnxs.com", "criteo.com",
        "scorecardresearch.com", "moatads.com", "pubmatic.com", "rubiconproject.com",
        "youtube.com/api/stats/ads", "youtube.com/pagead/", "youtube.com/ptracking",
        "youtube.com/get_midroll_info", "googlevideo.com/initplayback?source=youtube&oad",
        "s0.2mdn.net", "static.doubleclick.net", "adclick.g.doubleclick.net",
        "pagead2.googlesyndication.com", "googleads.g.doubleclick.net", "adservice.google.com",
        "adservice.google.de", "tpc.googlesyndication.com", "fundingchoicesmessages.google.com",
        "ads.youtube.com", "youtubei.googleapis.com/youtubei/v1/player/ad_break",
        "taboola.com", "outbrain.com", "criteo.com", "criteo.net", "pubmatic.com",
        "rubiconproject.com", "openx.net", "adnxs.com", "advertising.com", "moatads.com",
        "scorecardresearch.com", "quantserve.com", "amazon-adsystem.com", "media.net",
        "zedo.com", "adform.net", "smartadserver.com", "teads.tv", "mgid.com",
        "revcontent.com", "propellerads.com", "popads.net", "popcash.net", "exoclick.com",
        "trafficjunky.net", "juicyads.com", "adsterra.com", "hilltopads.net", "bidswitch.net",
        "casalemedia.com", "contextweb.com", "lijit.com", "sovrn.com", "indexww.com",
        "sharethrough.com", "triplelift.com", "33across.com", "yieldmo.com", "kargo.com",
        "hotjar.com", "mouseflow.com", "crazyegg.com", "fullstory.com", "clarity.ms"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedSearchEngine = getSharedPreferences("LionKingPrefs", MODE_PRIVATE).getString("search_engine", "DuckDuckGo") ?: "DuckDuckGo"
        val bootPrefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
        userName = bootPrefs.getString("user_name", "") ?: ""
        val bootDevCodes = setOf("LION-DEV-01","LION-DEV-02","LION-DEV-03","LION-DEV-04","LION-DEV-05","LION-DEV-06","LION-DEV-07","LION-DEV-08","LION-DEV-09","LION-DEV-10")
        if (userName.uppercase() in bootDevCodes) {
            bootPrefs.edit().putBoolean("is_developer", true).putString("dev_code_used", userName.uppercase()).putString("user_name", "Entwickler").apply()
            userName = "Entwickler"
        }
        setContentView(R.layout.activity_main)
        installServiceWorkerAdBlocker()

        rootContainer = findViewById(R.id.rootContainer)
        bottomDock = findViewById(R.id.bottomDock)
        etUrl = findViewById(R.id.etUrl)
        btnPinPage = findViewById(R.id.btnPinPage)
        btnNavHome = findViewById(R.id.btnNavHome)
        homeScrollView = findViewById(R.id.homeScrollView)
        tabContainer = findViewById(R.id.tabContainer)
        progressBar = findViewById(R.id.progressBar)
        tvLionEmoji = findViewById(R.id.tvLionEmoji)
        tvBrandTitle = findViewById(R.id.tvBrandTitle)
        tvGamingBadge = findViewById(R.id.tvGamingBadge)
        btnBluetoothTop = findViewById(R.id.btnBluetoothTop)
        tvCardHeading = findViewById(R.id.tvCardHeading)
        tvCardSubtext = findViewById(R.id.tvCardSubtext)
        pinnedGrid = findViewById(R.id.pinnedGrid)
        tvTabCount = findViewById(R.id.tvTabCount)

        loadSettings()
        restoreTabsState()
        intent?.dataString?.let { startLink ->
            if (startLink.startsWith("http://") || startLink.startsWith("https://")) {
                createNewTab(url = startLink, switchTo = true)
            }
        }
        setupTopAndHomeControls()
        setupBottomBar()
        applyTheme()
        applyGamingMode(showToast = false)
        renderPinnedGrid()
        updateStatusCard()
        startLionAnimation()
        setupUserProfile()
        applySavedLockStarLayout()
        applySavedWallpaper()
        checkForAppUpdates(silent = true)
        handleIncomingShortcutIntent(intent)
        playEntranceAnimation()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val tab = currentTab()
                if (!tab.isHome && tab.webView.canGoBack()) {
                    tab.webView.goBack()
                } else if (!tab.isHome) {
                    showHome()
                } else if (tabs.size > 1) {
                    closeTab(activeTabIndex)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    private var lastClosedTabUrl: String? = null

    override fun onResume() {
        super.onResume()
        if (tabs.isNotEmpty() && activeTabIndex in tabs.indices) {
            tabs[activeTabIndex].webView.onResume()
            tabs[activeTabIndex].webView.resumeTimers()
        }
    }

    override fun onPause() {
        super.onPause()
        val inPip = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N && isInPictureInPictureMode
        tabs.forEachIndexed { i, t ->
            if (!inPip || i != activeTabIndex) {
                t.webView.onPause()
            }
        }
        saveTabsState()
        CookieManager.getInstance().flush()
    }

    override fun onStop() {
        super.onStop()
        saveTabsState()
    }

    private fun saveTabsState() {
        try {
            val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
            val arr = org.json.JSONArray()
            tabs.forEach { t ->
                val obj = org.json.JSONObject()
                obj.put("url", t.url)
                obj.put("title", t.title)
                obj.put("isHome", t.isHome)
                arr.put(obj)
            }
            prefs.edit()
                .putString("saved_tabs_json", arr.toString())
                .putInt("saved_active_tab", activeTabIndex)
                .apply()
        } catch (_: Exception) {}
    }

    private fun restoreTabsState() {
        try {
            val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
            val raw = prefs.getString("saved_tabs_json", null)
            val savedIdx = prefs.getInt("saved_active_tab", 0)
            if (!raw.isNullOrBlank()) {
                val arr = org.json.JSONArray(raw)
                if (arr.length() > 0) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val url = obj.optString("url", "")
                        val title = obj.optString("title", "Startseite")
                        val isHome = obj.optBoolean("isHome", url.isBlank())
                        val tab = createNewTab(url = null, switchTo = false, skipSave = true)
                        tab.title = title
                        tab.isHome = isHome
                        if (!isHome && url.isNotBlank()) {
                            tab.url = url
                            tab.webView.loadUrl(url)
                        }
                    }
                    switchToTab(savedIdx.coerceIn(0, tabs.lastIndex))
                    return
                }
            }
        } catch (_: Exception) {}
        createNewTab(switchTo = true)
    }

    private fun currentTab(): BrowserTab {
        if (tabs.isEmpty()) createNewTab(switchTo = true)
        if (activeTabIndex !in tabs.indices) activeTabIndex = 0
        return tabs[activeTabIndex]
    }

    private fun createNewTab(url: String? = null, switchTo: Boolean = true, skipSave: Boolean = false): BrowserTab {
        var pullStartY = 0f
        var pullCanRefresh = false
        val wv = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            visibility = View.GONE
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        pullStartY = event.y
                        pullCanRefresh = (v.scrollY == 0)
                    }
                    android.view.MotionEvent.ACTION_UP -> {
                        if (pullCanRefresh && v.scrollY == 0 && (event.y - pullStartY) > 260f) {
                            pullCanRefresh = false
                            Toast.makeText(this@MainActivity, "↻ Seite wird aktualisiert...", Toast.LENGTH_SHORT).show()
                            reload()
                        }
                    }
                }
                false
            }
        }
        val tab = BrowserTab(webView = wv)
        configureWebView(tab)
        wv.setDownloadListener { dlUrl, userAgent, contentDisposition, mimetype, _ ->
            try {
                val fileName = android.webkit.URLUtil.guessFileName(dlUrl, contentDisposition, mimetype)
                val request = android.app.DownloadManager.Request(android.net.Uri.parse(dlUrl)).apply {
                    setMimeType(mimetype)
                    val cookies = android.webkit.CookieManager.getInstance().getCookie(dlUrl)
                    if (!cookies.isNullOrEmpty()) addRequestHeader("cookie", cookies)
                    addRequestHeader("User-Agent", userAgent)
                    setDescription("Download über MiniBrowser")
                    setTitle(fileName)
                    setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    setDestinationInExternalPublicDir(
                        android.os.Environment.DIRECTORY_DOWNLOADS,
                        "MiniBrowser/$fileName"
                    )
                }
                val dm = getSystemService(DOWNLOAD_SERVICE) as android.app.DownloadManager
                dm.enqueue(request)
                runOnUiThread {
                    androidx.appcompat.app.AlertDialog.Builder(this@MainActivity)
                        .setTitle("Download gestartet")
                        .setMessage("Die Datei '$fileName' wird in Downloads/MiniBrowser gespeichert.")
                        .setPositiveButton("Dateimanager öffnen") { _, _ -> openFileManager() }
                        .setNegativeButton("OK", null)
                        .show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Download fehlgeschlagen: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
        tabContainer.addView(wv)
        tabs.add(tab)
        updateTabCounter()

        if (switchTo) {
            switchToTab(tabs.lastIndex)
        }
        if (!url.isNullOrBlank()) {
            navigateTo(url)
        }
        if (!skipSave) saveTabsState()
        return tab
    }

    private fun switchToTab(index: Int) {
        if (index !in tabs.indices) return
        activeTabIndex = index
        val active = tabs[index]

        tabs.forEachIndexed { i, t ->
            if (i == index) {
                t.webView.onResume()
                t.webView.visibility = if (!t.isHome) View.VISIBLE else View.GONE
            } else {
                t.webView.visibility = View.GONE
                t.webView.onPause()
            }
        }

        if (active.isHome) {
            tabContainer.visibility = View.GONE
            progressBar.visibility = View.GONE
            homeScrollView.visibility = View.VISIBLE
            etUrl.setText("")
            btnPinPage.setImageResource(android.R.drawable.btn_star_big_off)
            renderPinnedGrid()
            updateStatusCard()
            playEntranceAnimation()
        } else {
            homeScrollView.visibility = View.GONE
            tabContainer.visibility = View.VISIBLE
            active.webView.alpha = 0f
            active.webView.visibility = View.VISIBLE
            active.webView.animate().alpha(1f).setDuration(200).start()
            etUrl.setText(active.url)
            updatePinStar(active.url)
        }
        updateTabCounter()
        saveTabsState()
    }

    private fun closeTab(index: Int) {
        if (index !in tabs.indices) return
        val removed = tabs.removeAt(index)
        if (!removed.isHome && removed.url.isNotBlank()) {
            lastClosedTabUrl = removed.url
            Toast.makeText(this, "Tab geschlossen (Tipp: im Menü wiederherstellbar)", Toast.LENGTH_SHORT).show()
        }
        tabContainer.removeView(removed.webView)
        removed.webView.destroy()

        if (tabs.isEmpty()) {
            createNewTab(switchTo = true)
        } else {
            val nextIdx = (index - 1).coerceIn(0, tabs.lastIndex)
            switchToTab(nextIdx)
        }
        saveTabsState()
    }

    private fun closeAllTabs() {
        tabs.forEach {
            tabContainer.removeView(it.webView)
            it.webView.destroy()
        }
        tabs.clear()
        createNewTab(switchTo = true)
        saveTabsState()
        Toast.makeText(this, "Alle Tabs geschlossen", Toast.LENGTH_SHORT).show()
    }

    private fun updateTabCounter() {
        tvTabCount.text = tabs.size.toString()
    }

    private fun getAccentColor(): Int {
        return when (currentTheme) {
            "blue" -> Color.parseColor("#4DA6FF")
            "green" -> Color.parseColor("#2EC4B6")
            "red" -> Color.parseColor("#FF5964")
            else -> Color.parseColor("#FFD166")
        }
    }

    private fun applyTheme() {
        val accent = getAccentColor()
        tvBrandTitle.setTextColor(accent)
        btnBluetoothTop.setTextColor(accent)
        tvTabCount.setTextColor(accent)
        btnPinPage.imageTintList = ColorStateList.valueOf(accent)
        btnNavHome.imageTintList = ColorStateList.valueOf(accent)
        updateGamingBadge()
        renderPinnedGrid()
    }

    private fun updateGamingBadge() {
        if (gamingModeEnabled) {
            tvGamingBadge.text = "Gaming: AN"
            tvGamingBadge.setTextColor(getAccentColor())
        } else {
            tvGamingBadge.text = "Gaming: AUS"
            tvGamingBadge.setTextColor(Color.parseColor("#9AA6C4"))
        }
    }

    private fun applyGamingMode(showToast: Boolean) {
        updateGamingBadge()
        if (gamingModeEnabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            tabs.forEach {
                it.webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)
                it.webView.settings.setSupportZoom(false)
            }
            if (showToast) {
                Toast.makeText(this, "🎮 Gaming-Modus aktiv: Hardware-Boost & Display wach", Toast.LENGTH_SHORT).show()
            }
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            tabs.forEach { it.webView.settings.setSupportZoom(true) }
            if (showToast) {
                Toast.makeText(this, "Gaming-Modus deaktiviert", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun openBluetoothSettings() {
        try {
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        } catch (e: Exception) {
            Toast.makeText(this, "Bluetooth-Einstellungen konnten nicht geöffnet werden", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startLionAnimation() {
        lionPulseAnimator?.cancel()
        val scaleX = PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.08f)
        val scaleY = PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.08f)
        val floatY = PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, 0f, -8f)
        lionPulseAnimator = ObjectAnimator.ofPropertyValuesHolder(tvLionEmoji, scaleX, scaleY, floatY).apply {
            duration = 1750
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    private fun playEntranceAnimation() {
        homeScrollView.alpha = 0f
        homeScrollView.translationY = 40f
        homeScrollView.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(360)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun bounceView(view: View) {
        view.animate()
            .scaleX(0.84f)
            .scaleY(0.84f)
            .setDuration(75)
            .withEndAction {
                view.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(130)
                    .setInterpolator(OvershootInterpolator())
                    .start()
            }
            .start()
    }

    private fun injectPageScripts(webView: WebView, url: String?) {
        if (adBlockEnabled) {
            val ublockJs = """
                (function() {
                    if (!document.getElementById('__lk_ublock_css')) {
                        var st = document.createElement('style');
                        st.id = '__lk_ublock_css';
                        st.textContent =
                            'ins.adsbygoogle, [id^="div-gpt-ad"], [id*="google_ads"], [class*="adsbygoogle"], ' +
                            '[class*="ad-banner"], [class*="ad-container"], [class*="sponsored-ad"], ' +
                            'ytd-ad-slot-renderer, ytm-promoted-sparkles-web-renderer, ytm-promoted-video-renderer, ' +
                            '.ytp-ad-module, .ytp-ad-overlay-container, #player-ads, ytd-banner-promo-renderer, ' +
                            'iframe[src*="doubleclick"], iframe[src*="googlesyndication"], iframe[id*="google_ads"] ' +
                            '{ display: none !important; height: 0 !important; min-height: 0 !important; pointer-events: none !important; }';
                        (document.head || document.documentElement).appendChild(st);
                    }
                    if (!window.__lkYtAdGuard && (location.hostname.includes('youtube.com') || location.hostname.includes('youtu.be'))) {
                        window.__lkYtAdGuard = setInterval(function() {
                            var player = document.querySelector('.html5-video-player');
                            var v = document.querySelector('video');
                            if (player && v) {
                                if (player.classList.contains('ad-showing')) {
                                    v.muted = true;
                                    if (isFinite(v.duration) && v.duration > 0) {
                                        // deaktiviert gegen schwarzes Video (nur Stummschalten + Skip-Button)
                                    }
                                } else if (v.muted && !window.__lkPipUserPaused) {
                                    v.muted = false;
                                }
                            }
                            var skip = document.querySelector('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button');
                            if (skip) skip.click();
                        }, 500);
                    }
                })();
            """.trimIndent()
            webView.evaluateJavascript(ublockJs, null)
        }
        val lowUrl = (url ?: "").lowercase()
        if (lowUrl.contains("youtube.com") || lowUrl.contains("youtu.be")) {
            val shortsJs = """
                (function() {
                    if (!document.getElementById('__lk_shorts_css')) {
                        var s = document.createElement('style');
                        s.id = '__lk_shorts_css';
                        s.textContent =
                            'ytm-reel-shelf-renderer, ytd-reel-shelf-renderer, ' +
                            'ytm-rich-section-renderer:has(a[href*="/shorts/"]), ' +
                            'ytd-rich-section-renderer:has(a[href*="/shorts/"]), ' +
                            'grid-shelf-view-model:has(a[href*="/shorts/"]), ' +
                            'ytm-video-with-context-renderer:has(a[href*="/shorts/"]), ' +
                            'ytd-video-renderer:has(a[href*="/shorts/"]), ' +
                            'ytm-pivot-bar-item-renderer:has(.pivot-shorts), ' +
                            'ytd-guide-entry-renderer:has(a[title="Shorts"]), ' +
                            'ytd-mini-guide-entry-renderer:has(a[title="Shorts"]), ' +
                            'a[href^="/shorts/"] { display: none !important; }';
                        (document.head || document.documentElement).appendChild(s);
                    }
                    function cleanShorts() {
                        if (location.pathname.startsWith('/shorts/')) {
                            var vid = location.pathname.split('/shorts/')[1]?.split(/[?/]/)[0];
                            if (vid) location.replace('https://m.youtube.com/watch?v=' + vid);
                        }
                        document.querySelectorAll('ytm-reel-shelf-renderer, ytd-reel-shelf-renderer, ytm-rich-section-renderer, grid-shelf-view-model, ytm-pivot-bar-item-renderer').forEach(function(el) {
                            var txt = (el.innerText || '').trim();
                            if (el.tagName.toLowerCase().includes('reel') || el.querySelector('a[href*="/shorts/"]') || /^shorts$/i.test(txt)) {
                                el.style.setProperty('display', 'none', 'important');
                            }
                        });
                    }
                    cleanShorts();
                    if (!window.__lkShortsObs) {
                        var __lkShortsTimer = null;
                        window.__lkShortsObs = new MutationObserver(function() {
                            if (__lkShortsTimer) return;
                            __lkShortsTimer = setTimeout(function() {
                                __lkShortsTimer = null;
                                cleanShorts();
                            }, 400);
                        });
                        window.__lkShortsObs.observe(document.documentElement, { childList: true, subtree: true });
                        window.addEventListener('yt-navigate-finish', cleanShorts);
                        window.addEventListener('popstate', cleanShorts);
                    }
                })();
            """.trimIndent()
            webView.evaluateJavascript(shortsJs, null)
        }
        if (url.isNullOrBlank()) return
        val sb = StringBuilder("(function() {")

        if (adBlockEnabled) {
            sb.append("""
                const adCss = document.getElementById('lion-ad-css') || document.createElement('style');
                adCss.id = 'lion-ad-css';
                adCss.innerHTML = `
                    ytm-promoted-sparkles-web-renderer, ytm-promoted-video-renderer,
                    ytd-display-ad-renderer, ytd-promoted-sparkles-web-renderer,
                    ytm-companion-slot, #player-ads, .ytp-ad-module, .ytp-ad-overlay-container,
                    .ad-showing .ytp-ad-text, ytm-statement-banner-renderer,
                    ytm-ad-slot-renderer, ytd-ad-slot-renderer, ytm-in-feed-ad-layout-renderer,
                    [class*="ad-container"], [id*="google_ads"], iframe[src*="doubleclick"] {
                        display: none !important;
                    }
                `;
                if (!adCss.parentNode) document.head.appendChild(adCss);

                if (!window.lionAdObserver) {
                    const cleanAds = () => {
                        const player = document.querySelector('.html5-video-player');
                        const video = document.querySelector('video');
                        const skipBtn = document.querySelector('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button, button[aria-label*="berspringen"], button[aria-label*="Skip"]');
                        if (skipBtn) skipBtn.click();
                        if (player && player.classList.contains('ad-showing') && video) {
                            video.muted = true;
                            if (isFinite(video.duration) && video.duration > 0) {
                                // deaktiviert gegen schwarzes Video (nur Stummschalten + Skip-Button)
                            } else {
                                video.playbackRate = 16.0;
                            }
                        }
                    };
                    window.lionAdObserver = new MutationObserver(cleanAds);
                    window.lionAdObserver.observe(document.documentElement, { childList: true, subtree: true, attributes: true });
                    setInterval(cleanAds, 300);
                }
            """.trimIndent())
        }

        if (adBlockEnabled) {
            sb.append("""
                const lionCosmeticCss = document.getElementById('lion-cosmetic-adblock') || document.createElement('style');
                lionCosmeticCss.id = 'lion-cosmetic-adblock';
                lionCosmeticCss.innerHTML = `
                    ins.adsbygoogle, [id^="google_ads_iframe"], [id^="div-gpt-ad"],
                    .adsbygoogle, .ad-banner, .ad-container, .ad-wrapper, .sponsored-ad,
                    ytm-promoted-sparkles-web-renderer, ytm-promoted-video-renderer,
                    ytd-promoted-sparkles-web-renderer, ytd-display-ad-renderer,
                    ytd-ad-slot-renderer, ytm-companion-slot, #masthead-ad, #player-ads {
                        display: none !important;
                        height: 0 !important;
                        min-height: 0 !important;
                    }
                `;
                if (!lionCosmeticCss.parentNode && document.head) document.head.appendChild(lionCosmeticCss);
            """.trimIndent())
        }

        if (hideShortsEnabled && url.contains("youtube.com")) {
            sb.append("""
                if (window.location.pathname.startsWith('/shorts/')) {
                    const vid = window.location.pathname.replace('/shorts/', '').split('/')[0].split('?')[0];
                    if (vid) window.location.replace('https://m.youtube.com/watch?v=' + vid);
                }
                const shortsCss = document.getElementById('lion-shorts-css') || document.createElement('style');
                shortsCss.id = 'lion-shorts-css';
                shortsCss.innerHTML = `
                    ytm-reel-shelf-renderer, ytd-reel-shelf-renderer,
                    ytm-shorts-lockup-view-model, ytm-shorts-lockup-view-model-v2,
                    grid-shelf-view-model:has(a[href*="/shorts"]),
                    ytm-rich-section-renderer:has(a[href*="/shorts"]),
                    ytd-rich-section-renderer:has(a[href*="/shorts"]),
                    ytm-rich-item-renderer:has(a[href*="/shorts"]),
                    ytm-video-with-context-renderer:has(a[href*="/shorts"]),
                    ytm-pivot-bar-item-renderer:has(.pivot-shorts),
                    a[href*="/shorts/"] {
                        display: none !important;
                    }
                `;
                if (!shortsCss.parentNode && document.head) document.head.appendChild(shortsCss);

                if (!window.lionShortsObserver) {
                    const hideShortsDom = () => {
                        if (window.location.pathname.startsWith('/shorts/')) {
                            const vid = window.location.pathname.replace('/shorts/', '').split('/')[0].split('?')[0];
                            if (vid) { window.location.replace('https://m.youtube.com/watch?v=' + vid); return; }
                        }
                        document.querySelectorAll('ytm-reel-shelf-renderer, ytd-reel-shelf-renderer, ytm-shorts-lockup-view-model, ytm-shorts-lockup-view-model-v2, grid-shelf-view-model, ytm-pivot-bar-item-renderer, ytm-rich-item-renderer, ytm-video-with-context-renderer').forEach(el => {
                            const hasShortLink = el.querySelector && el.querySelector('a[href*="/shorts"]');
                            const isShortsTab = el.tagName.toLowerCase() === 'ytm-pivot-bar-item-renderer' && el.innerText && el.innerText.trim().toLowerCase() === 'shorts';
                            if (hasShortLink || isShortsTab || el.tagName.toLowerCase().includes('reel-shelf') || el.tagName.toLowerCase().includes('shorts-lockup')) {
                                el.style.setProperty('display', 'none', 'important');
                            }
                        });
                    };
                    window.lionShortsObserver = new MutationObserver(hideShortsDom);
                    window.lionShortsObserver.observe(document.documentElement, { childList: true, subtree: true });
                    setInterval(hideShortsDom, 800);
                    hideShortsDom();
                }
            """.trimIndent())
        }

        sb.append("})();")
        webView.evaluateJavascript(sb.toString(), null)
    }

    private fun configureWebView(tab: BrowserTab) {
        val wv = tab.webView
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(wv, true)

        wv.settings.apply {
            javaScriptEnabled = true
            javaScriptCanOpenWindowsAutomatically = !isPopupBlockEnabled()
            setSupportMultipleWindows(!isPopupBlockEnabled())
            domStorageEnabled = true
            databaseEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            setSupportZoom(!gamingModeEnabled)
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            userAgentString = if (desktopModeEnabled) {
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
            } else {
                WebSettings.getDefaultUserAgent(this@MainActivity).replace("; wv", "")
            }
        }

        if (gamingModeEnabled) {
            wv.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        }

        wv.webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?
            ): Boolean {
                showWebPopupDialog(resultMsg)
                return true
            }
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (currentTab().id == tab.id && !tab.isHome) {
                    progressBar.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                    progressBar.progress = newProgress
                }
                if (newProgress >= 35) injectPageScripts(wv, view?.url)
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) tab.title = title
            }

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
                }
        }

        wv.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                if (shouldBlockRequestUrl(request?.url?.toString())) {
                    return emptyBlockedResponse()
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                tab.url = url ?: ""
                if (tab.title == "Startseite" && !url.isNullOrBlank()) {
                    tab.title = url.removePrefix("https://").removePrefix("http://").take(26)
                }
                if (currentTab().id == tab.id) {
                    etUrl.setText(url ?: "")
                    updatePinStar(url)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                CookieManager.getInstance().flush()
                tab.url = url ?: tab.url
                if (!view?.title.isNullOrBlank()) tab.title = view?.title ?: tab.title
                if (currentTab().id == tab.id) {
                    updatePinStar(url)
                }
                saveTabsState()
                injectPageScripts(wv, url)
            }
        }
    }

    private fun setupTopAndHomeControls() {
        tvGamingBadge.setOnClickListener {
            bounceView(it)
            gamingModeEnabled = !gamingModeEnabled
            saveSettings()
            applyGamingMode(showToast = true)
        }

        btnBluetoothTop.setOnClickListener {
            bounceView(it)
            openBluetoothSettings()
        }

        etUrl.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            ) {
                navigateTo(etUrl.text.toString())
                true
            } else {
                false
            }
        }

        btnPinPage.setOnClickListener {
            bounceView(it)
            val tab = currentTab()
            if (tab.isHome || tab.url.isBlank()) {
                Toast.makeText(this, "Öffne zuerst eine Webseite zum Anheften", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            togglePin(tab.title.ifBlank { tab.url }, tab.url)
        }
    }

    private fun setupBottomBar() {
        findViewById<ImageButton>(R.id.btnNavBack).setOnClickListener {
            bounceView(it)
            val tab = currentTab()
            if (!tab.isHome && tab.webView.canGoBack()) {
                tab.webView.goBack()
            } else if (!tab.isHome) {
                showHome()
            }
        }

        findViewById<ImageButton>(R.id.btnNavForward).setOnClickListener {
            bounceView(it)
            val tab = currentTab()
            if (!tab.isHome && tab.webView.canGoForward()) {
                tab.webView.goForward()
            }
        }

        btnNavHome.setOnClickListener {
            bounceView(it)
            showHome()
        }

        findViewById<FrameLayout>(R.id.btnTabs).setOnClickListener {
            bounceView(it)
            showTabSwitcherSheet()
        }

        findViewById<ImageButton>(R.id.btnNavMenu).setOnClickListener {
            bounceView(it)
            showEdgeBottomMenu()
        }
    }

    private fun optimizeTabMemory() {
        val active = currentTab()
        tabs.forEach { tab ->
            if (tab == active) {
                tab.webView.onResume()
            } else {
                tab.webView.onPause()
            }
        }
    }

    private fun showTabSwitcherSheet() {
        optimizeTabMemory()
        val dialog = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val accent = getAccentColor()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0D12"))
        }

        // Kopfzeile
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#0F131C"))
            setPadding(28, 26, 28, 26)
        }
        val btnCloseSheet = TextView(this).apply {
            text = "←"
            setTextColor(Color.WHITE)
            textSize = 22f
            setPadding(8, 4, 24, 4)
            setOnClickListener { dialog.dismiss() }
        }
        val tvTitle = TextView(this).apply {
            text = "Geöffnete Tabs (${tabs.size})"
            setTextColor(Color.WHITE)
            textSize = 18f
            setTypeface(null, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tvRamBadge = TextView(this).apply {
            text = "RAM-Sparer AKTIV"
            setTextColor(accent)
            textSize = 11f
            setTypeface(null, android.graphics.Typeface.BOLD)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#182030"))
                cornerRadius = 20f
            }
            setPadding(20, 10, 20, 10)
        }
        header.addView(btnCloseSheet)
        header.addView(tvTitle)
        header.addView(tvRamBadge)
        root.addView(header)

        // 2-Spalten Karten-Raster
        val scroll = android.widget.ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        val grid = android.widget.GridLayout(this).apply {
            columnCount = 2
            setPadding(20, 20, 20, 20)
        }

        tabs.forEachIndexed { index, tab ->
            val isActive = (index == activeTabIndex)
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#141923"))
                    cornerRadius = 28f
                    setStroke(if (isActive) 4 else 2, if (isActive) accent else Color.parseColor("#232B3B"))
                }
                setPadding(24, 22, 24, 24)
                layoutParams = android.widget.GridLayout.LayoutParams().apply {
                    width = 0
                    height = android.widget.GridLayout.LayoutParams.WRAP_CONTENT
                    columnSpec = android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f)
                    setMargins(10, 10, 10, 10)
                }
                setOnClickListener {
                    switchToTab(index)
                    optimizeTabMemory()
                    dialog.dismiss()
                }
            }

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val tvStatus = TextView(this).apply {
                text = if (isActive) "AKTIV" else "RUHEMODUS"
                setTextColor(if (isActive) accent else Color.parseColor("#7E89A6"))
                textSize = 10f
                setTypeface(null, android.graphics.Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val btnCloseTab = TextView(this).apply {
                text = "×"
                setTextColor(Color.parseColor("#9AA6C4"))
                textSize = 18f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(16, 0, 4, 0)
                setOnClickListener {
                    closeTab(index)
                    optimizeTabMemory()
                    dialog.dismiss()
                    if (tabs.isNotEmpty()) showTabSwitcherSheet()
                }
            }
            topRow.addView(tvStatus)
            topRow.addView(btnCloseTab)

            val tvCardTitle = TextView(this).apply {
                text = tab.title.ifBlank { "Startseite" }
                setTextColor(Color.WHITE)
                textSize = 14f
                setTypeface(null, android.graphics.Typeface.BOLD)
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(0, 16, 0, 8)
            }

            val rawUrl = tab.webView.url ?: ""
            val domain = try {
                if (rawUrl.isBlank()) "thelionking://home" else android.net.Uri.parse(rawUrl).host ?: rawUrl
            } catch (e: Exception) { "Startseite" }

            val tvDomain = TextView(this).apply {
                text = domain
                setTextColor(Color.parseColor("#7E89A6"))
                textSize = 11.5f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }

            card.addView(topRow)
            card.addView(tvCardTitle)
            card.addView(tvDomain)
            grid.addView(card)
        }

        scroll.addView(grid)
        root.addView(scroll)

        // Untere Aktionsleiste
        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#0F131C"))
            setPadding(24, 20, 24, 24)
        }
        val btnNew = TextView(this).apply {
            text = "+ Neuer Tab"
            setTextColor(Color.parseColor("#0B0D12"))
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(accent)
                cornerRadius = 24f
            }
            setPadding(24, 24, 24, 24)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 12
            }
            setOnClickListener {
                dialog.dismiss()
                createNewTab(switchTo = true)
                optimizeTabMemory()
            }
        }
        val btnCloseAll = TextView(this).apply {
            text = "Alle schließen"
            setTextColor(Color.WHITE)
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1A202E"))
                cornerRadius = 24f
            }
            setPadding(24, 24, 24, 24)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 12
            }
            setOnClickListener {
                while (tabs.size > 1) {
                    closeTab(tabs.size - 1)
                }
                showHome()
                optimizeTabMemory()
                dialog.dismiss()
            }
        }
        bottomBar.addView(btnNew)
        bottomBar.addView(btnCloseAll)
        root.addView(bottomBar)

        dialog.setContentView(root)
        dialog.show()
    }

    private fun showEdgeBottomMenu() {
        val dialog = Dialog(this)
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 28, 36, 36)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#181C26"))
                cornerRadii = floatArrayOf(48f, 48f, 48f, 48f, 0f, 0f, 0f, 0f)
            }
        }

        val handle = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(96, 10).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = 24
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#4A5568"))
                cornerRadius = 10f
            }
        }
        sheet.addView(handle)

        val titleView = TextView(this).apply {
            text = "The Lion King • Schnellmenü"
            setTextColor(getAccentColor())
            textSize = 16f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(8, 0, 8, 24)
        }
        sheet.addView(titleView)

        val grid = GridLayout(this).apply {
            columnCount = 1
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        data class MenuTile(val iconRes: Int, val label: String, val action: () -> Unit)
        val tiles = listOf(
            MenuTile(R.drawable.ic_lk_settings, "Einstellungen") { dialog.dismiss(); showFullSettingsDialog() }
        )

        for (tile in tiles) {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(12, 24, 12, 24)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#222736"))
                    cornerRadius = 28f
                }
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(10, 10, 10, 10)
                }
                setOnClickListener { tile.action() }
            }
            val tvIcon = android.widget.ImageView(this).apply {
                setImageResource(tile.iconRes)
                setColorFilter(getAccentColor())
                layoutParams = LinearLayout.LayoutParams(72, 72)
            }
            val tvLabel = TextView(this).apply {
                text = tile.label
                setTextColor(Color.WHITE)
                textSize = 12f
                gravity = Gravity.CENTER
                setPadding(0, 8, 0, 0)
            }
            cell.addView(tvIcon)
            cell.addView(tvLabel)
            grid.addView(cell)
        }

        sheet.addView(grid)
        dialog.setContentView(sheet)
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setGravity(Gravity.BOTTOM)
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
        }
        dialog.show()
    }

    private fun showColorPickerDialog() {
        val names = arrayOf("🦁 Löwen-Gold", "🌊 Königs-Blau", "🌿 Smaragd-Grün", "🔥 Rubin-Rot")
        val keys = arrayOf("gold", "blue", "green", "red")
        val currentIdx = keys.indexOf(currentTheme).coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle("Design-Farbe wählen")
            .setSingleChoiceItems(names, currentIdx) { dialog, which ->
                currentTheme = keys[which]
                saveSettings()
                applyTheme()
                Toast.makeText(this, "Farbe geändert: ${names[which]}", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun showExtensionsDialog() {
        val labels = arrayOf(
            "Werbung & YouTube-Ads blockieren",
            "YouTube Shorts dauerhaft ausblenden"
        )
        val checked = booleanArrayOf(adBlockEnabled, hideShortsEnabled)

        AlertDialog.Builder(this)
            .setTitle("Erweiterungen")
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                if (which == 0) adBlockEnabled = isChecked
                if (which == 1) hideShortsEnabled = isChecked
            }
            .setPositiveButton("Speichern") { _, _ ->
                saveSettings()
                updateStatusCard()
                val tab = currentTab()
                if (!tab.isHome) tab.webView.reload()
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun navigateTo(rawInput: String) {
        val cleanCheck = rawInput.trim().lowercase()
        if (cleanCheck == "lion://game" || cleanCheck == "lion://dino" || cleanCheck == "chrome://dino") {
            openLionRunnerGame()
            return
        }
        val query = rawInput.trim()
        if (query.isEmpty()) return

        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(etUrl.windowToken, 0)

        val finalUrl = when {
            query.startsWith("http://") || query.startsWith("https://") -> query
            query.contains(".") && !query.contains(" ") -> "https://$query"
            else -> {
                val enc = java.net.URLEncoder.encode(query, "UTF-8")
                when (selectedSearchEngine) {
                    "Google" -> "https://www.google.com/search?q=$enc"
                    "Bing" -> "https://www.bing.com/search?q=$enc"
                    "Brave" -> "https://search.brave.com/search?q=$enc"
                    "YouTube" -> "https://m.youtube.com/results?search_query=$enc"
                    else -> "https://duckduckgo.com/?q=$enc"
                }
            }
        }

        val tab = if (currentTab().isHome) currentTab() else createNewTab(switchTo = true, skipSave = true)
        tab.isHome = false
        tab.url = finalUrl

        if (tabContainer.visibility != View.VISIBLE) {
            homeScrollView.visibility = View.GONE
            tabContainer.visibility = View.VISIBLE
        }
        tab.webView.alpha = 0f
        tab.webView.scaleX = 0.96f
        tab.webView.scaleY = 0.96f
        tab.webView.visibility = View.VISIBLE
        tab.webView.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(250)
            .setInterpolator(DecelerateInterpolator())
            .start()

        tab.webView.loadUrl(finalUrl)
    }

    private fun showHome() {
        val tab = currentTab()
        if (tab.isHome && tab.url.isNotBlank() && tab.url != "about:blank") {
            tab.isHome = false
            homeScrollView.visibility = View.GONE
            tabContainer.visibility = View.VISIBLE
            tab.webView.visibility = View.VISIBLE
            etUrl.setText(tab.url)
            return
        }
        tab.isHome = true
        tab.webView.visibility = View.GONE
        tabContainer.visibility = View.GONE
        progressBar.visibility = View.GONE
        homeScrollView.visibility = View.VISIBLE
        playEntranceAnimation()
        etUrl.setText("")
        btnPinPage.setImageResource(android.R.drawable.btn_star_big_off)
        renderPinnedGrid()
        updateStatusCard()
    }

    private fun updateStatusCard() {
        val statusText = if (adBlockEnabled) "$blockedCount Ads & Tracker blockiert" else "Adblocker pausiert"
        val subText = if (hideShortsEnabled) "YouTube-Ads & Shorts dauerhaft gefiltert" else "YouTube-Ads gefiltert • Shorts sichtbar"
        tvCardHeading.text = statusText
        tvCardSubtext.text = subText
    }

    private fun getPinnedArray(): JSONArray {
        val prefs = getSharedPreferences("lion_prefs", Context.MODE_PRIVATE)
        val migrated = prefs.getBoolean("migrated_v06", false)
        val raw = prefs.getString("pinned_pages", null)
        if (raw != null && migrated) return JSONArray(raw)

        val defaults = JSONArray()
        defaults.put(JSONObject().put("title", "Xbox Cloud").put("icon", "X").put("url", "https://www.xbox.com/de-DE/play"))
        defaults.put(JSONObject().put("title", "YouTube").put("icon", "Y").put("url", "https://m.youtube.com"))
        defaults.put(JSONObject().put("title", "GitHub").put("icon", "G").put("url", "https://github.com"))
        prefs.edit()
            .putString("pinned_pages", defaults.toString())
            .putBoolean("migrated_v06", true)
            .apply()
        return defaults
    }

    private fun savePinnedArray(arr: JSONArray) {
        getSharedPreferences("lion_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("pinned_pages", arr.toString())
            .apply()
    }

    private fun togglePin(title: String, url: String) {
        val arr = getPinnedArray()
        val updated = JSONArray()
        var removed = false
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            if (item.getString("url") == url) {
                removed = true
            } else {
                updated.put(item)
            }
        }
        if (!removed) {
            updated.put(JSONObject().put("title", title.take(14)).put("icon", title.take(1).uppercase()).put("url", url))
            Toast.makeText(this, "Seite angeheftet", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Von Startseite entfernt", Toast.LENGTH_SHORT).show()
        }
        savePinnedArray(updated)
        updatePinStar(url)
        renderPinnedGrid()
    }

    private fun updatePinStar(url: String?) {
        if (url.isNullOrBlank()) {
            btnPinPage.setImageResource(android.R.drawable.btn_star_big_off)
            return
        }
        val arr = getPinnedArray()
        var pinned = false
        for (i in 0 until arr.length()) {
            if (arr.getJSONObject(i).getString("url") == url) pinned = true
        }
        btnPinPage.setImageResource(
            if (pinned) android.R.drawable.btn_star_big_on else android.R.drawable.btn_star_big_off
        )
    }

    private fun showAddPinDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }
        val inputTitle = EditText(this).apply { hint = "Name (z. B. Need for Fun)" }
        val inputUrl = EditText(this).apply { hint = "Adresse (z. B. poki.com)" }
        layout.addView(inputTitle)
        layout.addView(inputUrl)

        AlertDialog.Builder(this)
            .setTitle("Seite zur Startseite hinzufügen")
            .setView(layout)
            .setPositiveButton("Speichern") { _, _ ->
                val rawUrl = inputUrl.text.toString().trim()
                if (rawUrl.isNotEmpty()) {
                    val fullUrl = if (rawUrl.startsWith("http")) rawUrl else "https://$rawUrl"
                    val label = inputTitle.text.toString().trim().ifEmpty { rawUrl }
                    togglePin(label, fullUrl)
                }
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun renderPinnedGrid() {
        pinnedGrid.removeAllViews()
        val arr = getPinnedArray()
        val accent = getAccentColor()

        fun addTile(icon: String, title: String, index: Int, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
            val wrapper = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(8, 12, 8, 12)
                }
                alpha = 0f
                translationY = 24f
                animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay((index * 60).toLong())
                    .setDuration(280)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
                setOnClickListener {
                    bounceView(this)
                    onClick()
                }
                if (onLongClick != null) {
                    setOnLongClickListener {
                        onLongClick()
                        true
                    }
                }
            }

            val box = android.widget.FrameLayout(this).apply {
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
                        layoutParams = android.widget.FrameLayout.LayoutParams(-1, -1)
                    }
                    addView(iv)
                } else {
                    val tvLetter = TextView(this@MainActivity).apply {
                        text = title.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "W"
                        setTextColor(accent)
                        textSize = 22f
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        gravity = Gravity.CENTER
                        layoutParams = android.widget.FrameLayout.LayoutParams(-1, -1)
                    }
                    addView(tvLetter)
                    if (icon.startsWith("http")) {
                        val ivFav = android.widget.ImageView(this@MainActivity).apply {
                            setPadding(34, 34, 34, 34)
                            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                            layoutParams = android.widget.FrameLayout.LayoutParams(-1, -1)
                        }
                        addView(ivFav)
                        Thread {
                            try {
                                val bmp = android.graphics.BitmapFactory.decodeStream(java.net.URL(icon).openStream())
                                if (bmp != null) runOnUiThread { ivFav.setImageBitmap(bmp); tvLetter.visibility = View.GONE }
                            } catch (_: Exception) {}
                        }.start()
                    }
                }
            }

            val label = TextView(this).apply {
                text = title
                setTextColor(Color.WHITE)
                textSize = 12f
                gravity = Gravity.CENTER
                maxLines = 1
                setPadding(0, 12, 0, 0)
            }

            wrapper.addView(box)
            wrapper.addView(label)
            pinnedGrid.addView(wrapper)
        }

        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val title = obj.getString("title")
            val url = obj.getString("url")
            val rawUrl = obj.optString("url", "")
            val host = try { android.net.Uri.parse(rawUrl).host ?: "" } catch (_: Exception) { "" }
            val icon = if (host.isNotBlank()) "https://www.google.com/s2/favicons?domain=$host&sz=128" else obj.optString("title", "W")
            addTile(icon, title, i,
                onClick = { navigateTo(url) },
                onLongClick = { togglePin(title, url) }
            )
        }

        addTile("ADD_ICON", "Hinzufügen", arr.length(), onClick = { showAddPinDialog() })
    }

    private fun loadSettings() {
        val prefs = getSharedPreferences("lion_prefs", Context.MODE_PRIVATE)
        adBlockEnabled = prefs.getBoolean("adblock", true)
        hideShortsEnabled = prefs.getBoolean("hideshorts", true)
        gamingModeEnabled = prefs.getBoolean("gaming", false)
        currentTheme = prefs.getString("theme", "gold") ?: "gold"
    }

    private fun saveSettings() {
        getSharedPreferences("lion_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("adblock", adBlockEnabled)
            .putBoolean("hideshorts", hideShortsEnabled)
            .putBoolean("gaming", gamingModeEnabled)
            .putString("theme", currentTheme)
            .apply()
    }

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


    private fun setupUserProfile() {
        val tvGreeting = findViewById<TextView>(R.id.tvUserGreeting)
        updateGreetingText()
        tvGreeting?.setOnClickListener { showUsernameDialog(isFirstSetup = false) }
        if (userName.isBlank()) {
            showUsernameDialog(isFirstSetup = true)
        }
    }

    private fun updateGreetingText() {
        val tvGreeting = findViewById<TextView>(R.id.tvUserGreeting) ?: return
        tvGreeting.text = if (userName.isNotBlank()) "Willkommen zurück, $userName" else "Tippe hier, um deinen Namen festzulegen"
    }

    private fun showUsernameDialog(isFirstSetup: Boolean) {
        val input = EditText(this).apply {
            hint = "Dein Benutzername (z. B. Liocraft)"
            setText(userName)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#7E89A6"))
            setPadding(48, 36, 48, 36)
        }
        val builder = android.app.AlertDialog.Builder(this)
            .setTitle(if (isFirstSetup) "Profil einrichten" else "Benutzername ändern")
            .setMessage("Wie möchtest du im Browser begrüßt werden?")
            .setView(input)
            .setPositiveButton("Speichern") { _, _ ->
                val entered = input.text.toString().trim()
                val devCodes = setOf(
                    "LION-DEV-01", "LION-DEV-02", "LION-DEV-03", "LION-DEV-04", "LION-DEV-05",
                    "LION-DEV-06", "LION-DEV-07", "LION-DEV-08", "LION-DEV-09", "LION-DEV-10"
                )
                val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
                if (entered.uppercase() in devCodes) {
                    prefs.edit().putBoolean("is_developer", true).putString("dev_code_used", entered.uppercase()).apply()
                    android.widget.Toast.makeText(this, "🛠️ Entwickler-Modus freigeschaltet! Öffne jetzt die Einstellungen.", android.widget.Toast.LENGTH_LONG).show()
                } else if (entered.isNotEmpty()) {
                    userName = entered
                    prefs.edit().putString("user_name", userName).apply()
                    updateGreetingText()
                }
            }
        if (!isFirstSetup) {
            builder.setNegativeButton("Abbrechen", null)
        } else {
            builder.setNegativeButton("Später", null)
        }
        builder.show()
    }


        private fun requestSetDefaultBrowser() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                val roleManager = getSystemService(android.app.role.RoleManager::class.java)
                if (roleManager != null && roleManager.isRoleAvailable(android.app.role.RoleManager.ROLE_BROWSER)) {
                    if (roleManager.isRoleHeld(android.app.role.RoleManager.ROLE_BROWSER)) {
                        Toast.makeText(this, "Mini-Browser ist bereits dein Standard-Browser ✓", Toast.LENGTH_SHORT).show()
                        return
                    }
                    val intent = roleManager.createRequestRoleIntent(android.app.role.RoleManager.ROLE_BROWSER)
                    @Suppress("DEPRECATION")
                    startActivityForResult(intent, 9021)
                    return
                }
            }
            startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
        } catch (_: Exception) {
            Toast.makeText(this, "Bitte in Android-Einstellungen -> Apps -> Standard-Apps wählen", Toast.LENGTH_LONG).show()
        }
    }

        private fun showDeveloperOptionsDialog() {
        val dm = resources.displayMetrics
        val maxDialogHeight = (dm.heightPixels * 0.72).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#161922"))
            setPadding(36, 28, 36, 16)
        }

        root.addView(TextView(this).apply {
            text = "🛠️ Entwickleroptionen (Beta)"
            setTextColor(getAccentColor())
            textSize = 18f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, 16)
        })

        val scroll = android.widget.ScrollView(this).apply {
            isFillViewport = false
            isScrollbarFadingEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
            )
            setPadding(0, 4, 0, 64)
        }
        scroll.addView(container)
        root.addView(scroll)

        val dlg = android.app.AlertDialog.Builder(this)
            .setView(root)
            .setNegativeButton("Zurück") { _, _ -> showFullSettingsDialog() }
            .create()

        fun addDevOptionCard(title: String, subtitle: String, onClick: () -> Unit) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(24, 22, 24, 22)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#222736"))
                    cornerRadius = 20f
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 10, 0, 10) }
                setOnClickListener { onClick() }
            }
            card.addView(TextView(this).apply {
                text = title
                setTextColor(Color.WHITE)
                textSize = 15f
                setTypeface(null, android.graphics.Typeface.BOLD)
            })
            card.addView(TextView(this).apply {
                text = subtitle
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 12f
                setPadding(0, 6, 0, 0)
            })
            container.addView(card)
        }

        addDevOptionCard(
            if (isPipEnabled()) "Bild-im-Bild Pop-up (Beta): AN" else "Bild-im-Bild Pop-up (Beta): AUS",
            "Standardmäßig deaktiviert. Öffnet Videos beim Verlassen im Mini-Fenster (experimentell)."
        ) {
            val next = !isPipEnabled()
            setPipEnabled(next)
            Toast.makeText(this, if (next) "PiP Pop-up aktiviert" else "PiP Pop-up deaktiviert", Toast.LENGTH_SHORT).show()
            dlg.dismiss()
            showDeveloperOptionsDialog()
        }

        addDevOptionCard(
            if (isPopupBlockEnabled()) "🛡️ Web-Pop-ups blockieren: AN" else "🛡️ Web-Pop-ups blockieren: AUS",
            "Verhindert unerwünschte Werbe-Pop-ups und neue Fenster auf Webseiten."
        ) {
            val next = !isPopupBlockEnabled()
            setPopupBlockEnabled(next)
            val s = currentTab().webView.settings
            s.javaScriptCanOpenWindowsAutomatically = !next
            s.setSupportMultipleWindows(!next)
            Toast.makeText(this, if (next) "Web-Pop-ups blockiert" else "Web-Pop-ups erlaubt", Toast.LENGTH_SHORT).show()
            dlg.dismiss()
            showDeveloperOptionsDialog()
        }

        dlg.show()
    }

    private fun showFullSettingsDialog() {
        // Design & LockStar Studio Sektion
        val dialog = android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0D12"))
        }
        val menuContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, 24)
        }

        fun addSettingsCategory(title: String) {
            menuContent.addView(TextView(this).apply {
                text = title
                setTextColor(getAccentColor())
                textSize = 13f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(8, 22, 8, 8)
            })
        }

        fun addSettingsRowButton(iconRes: Int, label: String, onClick: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(24, 22, 24, 22)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#222736"))
                    cornerRadius = 22f
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 6, 0, 6) }
                setOnClickListener { onClick() }
            }
            val ic = android.widget.ImageView(this).apply {
                setImageResource(iconRes)
                setColorFilter(getAccentColor())
                layoutParams = LinearLayout.LayoutParams(52, 52).apply { setMargins(0, 0, 20, 0) }
            }
            val tv = TextView(this).apply {
                text = label
                setTextColor(Color.WHITE)
                textSize = 14f
                setTypeface(null, android.graphics.Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val arrow = TextView(this).apply {
                text = "›"
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 18f
            }
            row.addView(ic)
            row.addView(tv)
            row.addView(arrow)
            menuContent.addView(row)
        }

        addSettingsCategory("TABS & NAVIGATION")
        addSettingsRowButton(R.drawable.ic_lk_add, "Neuer Tab") { createNewTab(switchTo = true) }
        addSettingsRowButton(R.drawable.ic_lk_incognito, "Privater Tab") { openPrivateTab() }
        if (!lastClosedTabUrl.isNullOrBlank()) {
            addSettingsRowButton(R.drawable.ic_lk_refresh, "Letzten Tab wiederherstellen") {
                val u = lastClosedTabUrl
                lastClosedTabUrl = null
                if (!u.isNullOrBlank()) createNewTab(url = u, switchTo = true)
            }
        }
        addSettingsRowButton(R.drawable.ic_lk_refresh, "Aktuelle Seite neu laden") {
            val tab = currentTab()
            if (!tab.isHome) tab.webView.reload()
        }
        addSettingsRowButton(R.drawable.ic_lk_home_add, "Zum Startbildschirm hinzufügen") { showAddToHomeScreenDialog() }

        addSettingsCategory("ANSICHT & KOMFORT")
        addSettingsRowButton(R.drawable.ic_lk_reader, "Lese-Modus umschalten") { toggleReaderMode() }
        addSettingsRowButton(R.drawable.ic_lk_zoom, "Seiten-Zoom anpassen") { showPageZoomDialog() }
        addSettingsRowButton(R.drawable.ic_lk_fullscreen, if (isFullscreenMode) "Vollbild: AN (ausschalten)" else "Vollbild: AUS (einschalten)") {
            isFullscreenMode = !isFullscreenMode
            applyFullscreenMode(isFullscreenMode)
        }
        addSettingsRowButton(R.drawable.ic_lk_desktop, if (desktopModeEnabled) "Desktop-Seite: AN (Mobil wählen)" else "Desktop-Seite: AUS (Desktop wählen)") {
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
        }
        addSettingsRowButton(R.drawable.ic_lk_search, "Suchmaschine: $selectedSearchEngine") { showSearchEngineDialog() }

        addSettingsCategory("LEISTUNG, SCHUTZ & EXTRAS")
        addSettingsRowButton(R.drawable.ic_lk_gaming, if (gamingModeEnabled) "Gaming-Modus: AN" else "Gaming-Modus: AUS") {
            gamingModeEnabled = !gamingModeEnabled
            saveSettings()
            applyGamingMode(showToast = true)
        }
        addSettingsRowButton(R.drawable.ic_lk_shield, "Adblocker & Erweiterungen") { showExtensionsDialog() }
        addSettingsRowButton(R.drawable.ic_lk_gaming, "🎮 Lion Runner Minispiel starten") { openLionRunnerGame() }
        addSettingsRowButton(R.drawable.ic_lk_settings, "🌐 Als Standard-Browser festlegen") { requestSetDefaultBrowser() }
        addSettingsRowButton(R.drawable.ic_lk_bluetooth, "Bluetooth-Einstellungen") { openBluetoothSettings() }
        addSettingsRowButton(R.drawable.ic_lk_trash, "Cache leeren (Logins bleiben erhalten)") {
            tabs.forEach { it.webView.clearCache(true) }
            blockedCount = 0
            updateStatusCard()
            Toast.makeText(this, "Cache geleert (Logins bleiben erhalten)", Toast.LENGTH_SHORT).show()
        }

        addSettingsCategory("ENTWICKLEROPTIONEN")
        addSettingsRowButton(
            R.drawable.ic_lk_fullscreen,
            if (pipDevEnabled) "Bild-im-Bild Pop-up (Beta): AN" else "Bild-im-Bild Pop-up (Beta): AUS"
        ) {
            pipDevEnabled = !pipDevEnabled
            Toast.makeText(
                this,
                if (pipDevEnabled) "Entwickleroption: PiP Pop-up aktiviert" else "Entwickleroption: PiP Pop-up deaktiviert",
                Toast.LENGTH_SHORT
            ).show()
        }
        addSettingsRowButton(R.drawable.ic_lk_fullscreen, "Bild-im-Bild Pop-up jetzt testen") {
            if (pipDevEnabled) {
                triggerMiniPlayerPip()
            } else {
                Toast.makeText(this, "Bitte zuerst PiP Pop-up (Beta) aktivieren", Toast.LENGTH_SHORT).show()
            }
        }

        addSettingsCategory("ERWEITERTE BROWSER-EINSTELLUNGEN")


        // Kopfzeile mit Zurück-Pfeil
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#0F131C"))
            setPadding(24, 28, 24, 28)
        }
        val btnBack = TextView(this).apply {
            text = "←"
            setTextColor(Color.WHITE)
            textSize = 22f
            setPadding(16, 4, 28, 4)
            setOnClickListener { dialog.dismiss() }
        }
        val tvHeader = TextView(this).apply {
            text = "Einstellungen"
            setTextColor(Color.WHITE)
            textSize = 19f
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        topBar.addView(btnBack)
        topBar.addView(tvHeader)
        root.addView(topBar)

        val scroll = android.widget.ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            isFillViewport = true
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 24, 32, 220)
        }
        content.addView(menuContent)
        content.addView(TextView(this).apply {
            text = "ANPASSUNG & DESIGN"
            setTextColor(Color.parseColor("#FFC107"))
            textSize = 12f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(8, 8, 8, 12)
        })
        content.addView(android.widget.Button(this).apply {
            text = "📺  Mini-Player (PiP) starten"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.parseColor("#FFC107"))
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, 14) }
            setOnClickListener { dialog.dismiss(); triggerMiniPlayerPip() }
        })
        content.addView(android.widget.Button(this).apply {
            text = "⊞  LockStar UI-Studio (Layout & Raster)"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.WHITE)
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, 14) }
            setOnClickListener { dialog.dismiss(); openLockStarStudio() }
        })
        content.addView(android.widget.Button(this).apply {
            text = "🖼️  Wallpaper & Hintergründe"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.WHITE)
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, 14) }
            setOnClickListener { showWallpaperStudioDialog() }
        })
        content.addView(android.widget.Button(this).apply {
            text = "👑  Logo, Titel & Kachel-Design"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.WHITE)
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, 14) }
            setOnClickListener { showBrandingStudioDialog() }
        })
        content.addView(android.widget.Button(this).apply {
            text = "🎨  Farben & Akzent-Theme"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.WHITE)
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, 14) }
            setOnClickListener {
                try {
                    val mColor = this@MainActivity.javaClass.getDeclaredMethod("showColorPickerDialog")
                    mColor.isAccessible = true
                    mColor.invoke(this@MainActivity)
                } catch (_: Exception) {
                    dialog.dismiss()
                    openLockStarStudio()
                }
            }
        })
        content.addView(android.widget.Button(this).apply {
            text = "💾  Backup auf Handy-Speicher sichern"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.parseColor("#81C784"))
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, 14) }
            setOnClickListener { exportBackupLauncher.launch("TheLionKing_Backup.json") }
        })
        content.addView(android.widget.Button(this).apply {
            text = "📂  Backup aus Datei wiederherstellen"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.parseColor("#64B5F6"))
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, 14) }
            setOnClickListener { importBackupLauncher.launch(arrayOf("application/json", "*/*")) }
        })
        content.addView(android.widget.Button(this).apply {
            text = "↺  Startseite & Design zurücksetzen"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.parseColor("#FF8A80"))
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, 14) }
            setOnClickListener {
                resetAllLockStarElements()
                android.widget.Toast.makeText(this@MainActivity, "Startseite auf Standard zurückgesetzt", android.widget.Toast.LENGTH_SHORT).show()
            }
        })
        content.addView(TextView(this).apply {
            text = "BROWSER & SYSTEM"
            setTextColor(Color.parseColor("#7E89A6"))
            textSize = 12f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(8, 28, 8, 12)
        })





        fun addCategoryHeader(title: String) {
            val tv = TextView(this).apply {
                text = title.uppercase()
                setTextColor(getAccentColor())
                textSize = 12f
                setTypeface(null, android.graphics.Typeface.BOLD)
                letterSpacing = 0.08f
                setPadding(8, 28, 8, 12)
            }
            content.addView(tv)
        }

        fun addSettingRow(title: String, subtitle: String, onClick: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(Color.parseColor("#141923"))
                    cornerRadius = 24f
                }
                setPadding(32, 26, 32, 26)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 14 }
                setOnClickListener { onClick() }
            }
            val tvTitle = TextView(this).apply {
                text = title
                setTextColor(Color.WHITE)
                textSize = 15f
                setTypeface(null, android.graphics.Typeface.BOLD)
            }
            val tvSub = TextView(this).apply {
                text = subtitle
                setTextColor(Color.parseColor("#8E9AB8"))
                textSize = 12.5f
                setPadding(0, 6, 0, 0)
            }
            row.addView(tvTitle)
            row.addView(tvSub)
            content.addView(row)
        }

        // Profil-Karte ganz oben (inkl. Entwickler-Code & Optionen)
        val devPrefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
        val devCodesCheck = setOf("LION-DEV-01","LION-DEV-02","LION-DEV-03","LION-DEV-04","LION-DEV-05","LION-DEV-06","LION-DEV-07","LION-DEV-08","LION-DEV-09","LION-DEV-10")
        if (userName.uppercase() in devCodesCheck) {
            devPrefs.edit().putBoolean("is_developer", true).putString("dev_code_used", userName.uppercase()).putString("user_name", "Entwickler").apply()
            userName = "Entwickler"
            updateGreetingText()
        }
        val isDev = devPrefs.getBoolean("is_developer", false)
        val displayName = if (userName.isNotBlank()) userName else "Gast-Nutzer"
        addCategoryHeader(if (isDev) "Profil (Entwickler 🛠️)" else "Profil")
        addSettingRow(
            displayName,
            if (isDev) "Entwickler-Modus aktiv • Tippen für Name oder Code" else "Tippen für Benutzernamen oder geheimen Entwickler-Code"
        ) {
            dialog.dismiss()
            showUsernameDialog(isFirstSetup = false)
        }

        if (isDev) {
            addCategoryHeader("🛠️ Entwickler-Optionen")
            val aiPreview = devPrefs.getBoolean("dev_ai_tools", false)
            addSettingRow(
                if (aiPreview) "🤖 KI-Tools Vorschau (Aktiviert)" else "🤖 KI-Tools Vorschau (Deaktiviert)",
                "Experimentelle KI-Assistenten & Seiten-Zusammenfassung vorbereiten"
            ) {
                val next = !devPrefs.getBoolean("dev_ai_tools", false)
                devPrefs.edit().putBoolean("dev_ai_tools", next).apply()
                android.widget.Toast.makeText(this, if (next) "KI-Tools Vorschau aktiviert" else "KI-Tools Vorschau deaktiviert", android.widget.Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                showFullSettingsDialog()
            }
            val debugInfo = devPrefs.getBoolean("dev_debug_logs", false)
            addSettingRow(
                if (debugInfo) "📊 WebView Debug- & Netzwerk-Logs (An)" else "📊 WebView Debug- & Netzwerk-Logs (Aus)",
                "Erweiterte Diagnose-Meldungen beim Laden von Seiten anzeigen"
            ) {
                val next = !devPrefs.getBoolean("dev_debug_logs", false)
                devPrefs.edit().putBoolean("dev_debug_logs", next).apply()
                android.widget.Toast.makeText(this, if (next) "Debug-Logs aktiviert" else "Debug-Logs deaktiviert", android.widget.Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                showFullSettingsDialog()
            }
            addSettingRow(
                "🔒 Entwickler-Modus wieder ausblenden",
                "Versteckt die Entwickler-Optionen bis zur erneuten Code-Eingabe"
            ) {
                devPrefs.edit().putBoolean("is_developer", false).apply()
                android.widget.Toast.makeText(this, "Entwickler-Modus deaktiviert", android.widget.Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                showFullSettingsDialog()
            }
        }

        // Kategorie: Allgemein
        addCategoryHeader("Allgemein")
        addSettingRow("Suchen", "Standardsuchmaschine: $selectedSearchEngine") {
            dialog.dismiss()
            showSearchEngineDialog()
        }
        addSettingRow("Vollbildmodus", if (isFullscreenMode) "Aktiviert (Statusleiste ausgeblendet)" else "Deaktiviert") {
            isFullscreenMode = !isFullscreenMode
            applyFullscreenMode(isFullscreenMode)
            dialog.dismiss()
            showFullSettingsDialog()
        }
        addSettingRow("Anpassen & Farben", "Akzentfarbe des Browsers wählen") {
            dialog.dismiss()
            showColorPickerDialog()
        }
        addSettingRow("Gaming-Modus", if (gamingModeEnabled) "Aktiviert" else "Deaktiviert") {
            gamingModeEnabled = !gamingModeEnabled
            saveSettings()
            applyGamingMode(showToast = true)
            dialog.dismiss()
            showFullSettingsDialog()
        }
        addSettingRow("Desktop-Webseite", if (desktopModeEnabled) "Standardmäßig Desktop-Ansicht" else "Mobile Ansicht") {
            desktopModeEnabled = !desktopModeEnabled
            saveSettings()
            dialog.dismiss()
            showFullSettingsDialog()
        }

        // Kategorie: Datenschutz & Sicherheit
        addCategoryHeader("Datenschutz & Sicherheit")
        addSettingRow("Adblocker & Tracker-Schutz", "$blockedCount Ads & Tracker blockiert • Filter verwalten") {
            dialog.dismiss()
            showExtensionsDialog()
        }
        addSettingRow("Browser-Daten löschen", "Cache, Cookies und Web-Speicher leeren") {
            android.webkit.WebStorage.getInstance().deleteAllData()
            android.webkit.CookieManager.getInstance().removeAllCookies(null)
            currentTab().webView.clearCache(true)
            android.widget.Toast.makeText(this, "Browser-Daten gelöscht", android.widget.Toast.LENGTH_SHORT).show()
        }

        addCategoryHeader("App & Updates")
        val currentVer = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "1.2.1"
        } catch (e: Exception) { "1.2.1" }
        addSettingRow("Nach Updates suchen", "Installierte Version: v$currentVer • Auf neue Releases prüfen") {
            dialog.dismiss()
            checkForAppUpdates(silent = false)
        }

        addSettingRow("📱 QR-Code erstellen", "Aktuelle Seite als QR-Code anzeigen & teilen") {
            dialog.dismiss()
            showQrCodeDialog()
        }

        addSettingRow("📁 Dateimanager", "Heruntergeladene Dateien in Downloads/MiniBrowser öffnen") {
            dialog.dismiss()
            openFileManager()
        }

        addSettingRow("🛠️ Entwickleroptionen", "Experimentelle Funktionen & Beta-Tests verwalten") {
            dialog.dismiss()
            showDeveloperOptionsDialog()
        }

        scroll.addView(content)
        root.addView(scroll)
        dialog.setContentView(root)
        dialog.show()
    }


    private fun checkForAppUpdates(silent: Boolean) {
        if (!silent) {
            android.widget.Toast.makeText(this, "Suche nach Updates...", android.widget.Toast.LENGTH_SHORT).show()
        }
        Thread {
            try {
                val url = java.net.URL("https://api.github.com/repos/liondobai11-byte/Mini-Browser/releases/latest")
                val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/vnd.github.v3+json")
                    setRequestProperty("User-Agent", "MiniBrowser-Updater")
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                if (conn.responseCode == 200) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = org.json.JSONObject(body)
                    val latestTag = json.optString("tag_name", "").removePrefix("v").trim()
                    val releaseNotes = json.optString("body", "Neue Version verfügbar.")
                    val assets = json.optJSONArray("assets")
                    var apkUrl = ""
                    var apkName = "TheLionKing-v$latestTag.apk"
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val asset = assets.getJSONObject(i)
                            val name = asset.optString("name", "")
                            if (name.endsWith(".apk")) {
                                apkUrl = asset.optString("browser_download_url", "")
                                apkName = name
                                break
                            }
                        }
                    }

                    val installedVer = try {
                        packageManager.getPackageInfo(packageName, 0).versionName?.removePrefix("v")?.trim() ?: "0"
                    } catch (e: Exception) { "0" }

                    runOnUiThread {
                        if (latestTag.isNotEmpty() && isNewerVersion(latestTag, installedVer) && apkUrl.isNotEmpty()) {
                            showUpdateAvailableDialog(latestTag, releaseNotes, apkUrl, apkName)
                        } else if (!silent) {
                            android.widget.Toast.makeText(this, "Du nutzt bereits die neueste Version (v$installedVer).", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                } else if (!silent) {
                    runOnUiThread {
                        android.widget.Toast.makeText(this, "Update-Prüfung fehlgeschlagen (HTTP ${conn.responseCode}).", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                if (!silent) {
                    runOnUiThread {
                        android.widget.Toast.makeText(this, "Keine Verbindung zum Update-Server.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }.start()
    }

    private fun isNewerVersion(latest: String, current: String): Boolean {
        val lParts = latest.split(".").mapNotNull { it.toIntOrNull() }
        val cParts = current.split(".").mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(lParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val l = lParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (l > c) return true
            if (l < c) return false
        }
        return false
    }

    private fun showUpdateAvailableDialog(version: String, notes: String, apkUrl: String, fileName: String) {
        android.app.AlertDialog.Builder(this)
            .setTitle("Update verfügbar: v$version")
            .setMessage(notes)
            .setPositiveButton("Herunterladen") { _, _ ->
                try {
                    val request = android.app.DownloadManager.Request(android.net.Uri.parse(apkUrl)).apply {
                        setTitle("The Lion King v$version")
                        setDescription("Update wird heruntergeladen...")
                        setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, fileName)
                        setMimeType("application/vnd.android.package-archive")
                    }
                    val dm = getSystemService(DOWNLOAD_SERVICE) as android.app.DownloadManager
                    dm.enqueue(request)
                    android.widget.Toast.makeText(this, "Download gestartet! Siehe Benachrichtigungsleiste.", android.widget.Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                    startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(apkUrl)))
                }
            }
            .setNegativeButton("Später", null)
            .show()
    }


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
            .setMessage("Erstellt eine direkte App-Verknüpfung für:\n$currentUrl")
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


    

    private fun getLockStarTargets(): List<Triple<String, String, View?>> {
        return listOf(
            Triple("logo", "Krone", findViewById<View>(R.id.tvLionEmoji)),
            Triple("title", "Titel", findViewById<View>(R.id.tvBrandTitle)),
            Triple("greeting", "Begrüßung", findViewById<View>(R.id.tvUserGreeting)),
            Triple("pinned", "Buttons", findViewById<View>(R.id.pinnedGrid)),
            Triple("gaming", "Gaming", findViewById<View>(R.id.tvGamingBadge)),
            Triple("bt", "Bluetooth", findViewById<View>(R.id.btnBluetoothTop)),
            Triple("tracker", "Banner", findViewById<View>(R.id.trackerPill)),
            Triple("dock", "Dock", findViewById<View>(R.id.bottomDock))
        )
    }

    private fun resetAllLockStarElements() {
        getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
            .edit()
            .remove("lockstar_active_layout")
            .apply()
        getLockStarTargets().forEach { (_, _, v) ->
            v?.translationX = 0f
            v?.translationY = 0f
            v?.scaleX = 1f
            v?.scaleY = 1f
            v?.alpha = 1f
            v?.visibility = View.VISIBLE
        }
    }

    private fun applySavedLockStarLayout() {
        val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
        val raw = prefs.getString("lockstar_active_layout", "") ?: ""
        if (raw.isBlank()) return
        try {
            val json = org.json.JSONObject(raw)
            getLockStarTargets().forEach { (key, _, view) ->
                if (view != null && json.has(key)) {
                    val obj = json.getJSONObject(key)
                    view.translationX = obj.optDouble("tx", 0.0).toFloat()
                    view.translationY = obj.optDouble("ty", 0.0).toFloat()
                    val sc = obj.optDouble("sc", 1.0).toFloat()
                    view.scaleX = sc
                    view.scaleY = sc
                    view.alpha = obj.optDouble("al", 1.0).toFloat()
                    view.visibility = if (obj.optBoolean("vis", true)) View.VISIBLE else View.GONE
                }
            }
            val accentHex = json.optString("accent", "")
            if (accentHex.isNotEmpty()) {
                val col = Color.parseColor(accentHex)
                findViewById<TextView>(R.id.tvBrandTitle)?.setTextColor(col)
                findViewById<android.widget.ImageView>(R.id.tvLionEmoji)?.setColorFilter(col)
            }
        } catch (_: Exception) {}
    }

    private fun saveCurrentLockStarAsActive(accentHex: String = "") {
        val json = org.json.JSONObject()
        getLockStarTargets().forEach { (key, _, view) ->
            if (view != null) {
                val obj = org.json.JSONObject()
                obj.put("tx", view.translationX.toDouble())
                obj.put("ty", view.translationY.toDouble())
                obj.put("sc", view.scaleX.toDouble())
                obj.put("al", view.alpha.toDouble())
                obj.put("vis", view.visibility == View.VISIBLE)
                json.put(key, obj)
            }
        }
        if (accentHex.isNotEmpty()) {
            json.put("accent", accentHex)
        }
        getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
            .edit()
            .putString("lockstar_active_layout", json.toString())
            .apply()
    }

    private fun applyLockStarPresetJson(jsonStr: String) {
        getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
            .edit()
            .putString("lockstar_active_layout", jsonStr)
            .apply()
        applySavedLockStarLayout()
    }

    private fun openLockStarStudio() {
        // Alle offenen Dialoge schließen und Startseite sichtbar machen
        if (!currentTab().isHome) {
            showHome()
        }
        val decorView = window.decorView as android.view.ViewGroup
        var snapToGrid = true
        val gridStep = 24f
        var selectedKey = "logo"
        var currentAccent = "#FFC107"

        val targets = getLockStarTargets()
        val originalBackgrounds = mutableMapOf<String, android.graphics.drawable.Drawable?>()

        // Transparentes Studio-Overlay direkt auf dem DecorView (verdeckt die Startseite NICHT!)
        val studioOverlay = android.widget.FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // Feines Magnet-Raster (rein visuell, blockiert keine Touches)
        val gridView = object : View(this) {
            private val paint = android.graphics.Paint().apply {
                color = Color.argb(55, 255, 193, 7)
                strokeWidth = 2f
            }
            override fun onDraw(canvas: android.graphics.Canvas) {
                super.onDraw(canvas)
                if (!snapToGrid) return
                val step = 72f
                var x = step
                while (x < width) {
                    canvas.drawLine(x, 0f, x, height.toFloat(), paint)
                    x += step
                }
                var y = step
                while (y < height) {
                    canvas.drawLine(0f, y, width.toFloat(), y, paint)
                    y += step
                }
            }
        }.apply {
            layoutParams = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        studioOverlay.addView(gridView)

        val chipButtons = mutableMapOf<String, android.widget.Button>()

        fun highlightSelected(activeKey: String) {
            selectedKey = activeKey
            targets.forEach { (key, _, view) ->
                if (view != null) {
                    val isSel = (key == activeKey)
                    val border = android.graphics.drawable.GradientDrawable().apply {
                        setColor(Color.argb(if (isSel) 45 else 15, 255, 193, 7))
                        setStroke(if (isSel) 5 else 2, Color.parseColor(if (isSel) "#FFC107" else "#66FFC107"))
                        cornerRadius = 18f
                    }
                    view.background = border
                }
            }
            chipButtons.forEach { (key, btn) ->
                if (key == activeKey) {
                    btn.setBackgroundColor(Color.parseColor("#FFC107"))
                    btn.setTextColor(Color.BLACK)
                } else {
                    btn.setBackgroundColor(Color.parseColor("#1E2436"))
                    btn.setTextColor(Color.WHITE)
                }
            }
        }

        // Touch-Drag auf allen Startseiten-Elementen aktivieren
        targets.forEach { (key, _, view) ->
            if (view != null) {
                originalBackgrounds[key] = view.background
                var dX = 0f
                var dY = 0f
                view.setOnTouchListener { v, event ->
                    when (event.action) {
                        android.view.MotionEvent.ACTION_DOWN -> {
                            highlightSelected(key)
                            dX = v.translationX - event.rawX
                            dY = v.translationY - event.rawY
                            true
                        }
                        android.view.MotionEvent.ACTION_MOVE -> {
                            var newX = event.rawX + dX
                            var newY = event.rawY + dY
                            if (snapToGrid) {
                                newX = Math.round(newX / gridStep) * gridStep
                                newY = Math.round(newY / gridStep) * gridStep
                            }
                            v.translationX = newX
                            v.translationY = newY
                            true
                        }
                        else -> true
                    }
                }
            }
        }

        // Unten angedocktes LockStar-Bedienpanel (garantiert sichtbar!)
        val bottomPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F2121622"))
            setPadding(28, 22, 28, 48)
            elevation = 32f
            layoutParams = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.BOTTOM
            )
        }

        // Zeile 1: Element-Schnellauswahl (horizontal scrollbar)
        val chipScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 0, 0, 12)
        }
        val chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        targets.forEach { (key, label, view) ->
            if (view != null) {
                val chip = android.widget.Button(this).apply {
                    text = label
                    textSize = 11f
                    isAllCaps = false
                    setPadding(24, 8, 24, 8)
                    setOnClickListener { highlightSelected(key) }
                }
                chipButtons[key] = chip
                chipRow.addView(chip)
            }
        }
        chipScroll.addView(chipRow)
        bottomPanel.addView(chipScroll)

        // Zeile 2: Feinsteuerung (Pfeile), Größe (+/-) und Ein/Ausblenden
        val adjustRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 12)
        }
        fun moveSelected(dx: Float, dy: Float) {
            val v = targets.firstOrNull { it.first == selectedKey }?.third ?: return
            v.translationX += dx
            v.translationY += dy
        }
        val controlSpecs = listOf(
            "◀" to { moveSelected(-12f, 0f) },
            "▲" to { moveSelected(0f, -12f) },
            "▼" to { moveSelected(0f, 12f) },
            "▶" to { moveSelected(12f, 0f) },
            "Größe -" to {
                val v = targets.firstOrNull { it.first == selectedKey }?.third
                if (v != null) { val s = (v.scaleX - 0.1f).coerceIn(0.5f, 1.8f); v.scaleX = s; v.scaleY = s }
            },
            "Größe +" to {
                val v = targets.firstOrNull { it.first == selectedKey }?.third
                if (v != null) { val s = (v.scaleX + 0.1f).coerceIn(0.5f, 1.8f); v.scaleX = s; v.scaleY = s }
            },
            "Ein/Aus" to {
                val v = targets.firstOrNull { it.first == selectedKey }?.third
                if (v != null) {
                    v.visibility = if (v.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                }
            }
        )
        val adjustScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 0, 0, 12)
        }
        controlSpecs.forEach { (lbl, act) ->
            adjustRow.addView(android.widget.Button(this).apply {
                text = lbl
                textSize = 11f
                isAllCaps = false
                setBackgroundColor(Color.parseColor("#1E2436"))
                setTextColor(Color.WHITE)
                setOnClickListener { act() }
            })
        }
        adjustScroll.addView(adjustRow)
        bottomPanel.addView(adjustScroll)

        // Zeile 3: Farb-Akzente & Deckkraft
        val styleScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 0, 0, 12)
        }
        val styleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val colors = listOf(
            "Gold" to "#FFC107",
            "Cyan" to "#00E5FF",
            "Smaragd" to "#00E676",
            "Rubin" to "#FF5252",
            "Violett" to "#D500F9",
            "Weiß" to "#FFFFFF"
        )
        colors.forEach { (cName, cHex) ->
            styleRow.addView(android.widget.Button(this).apply {
                text = cName
                textSize = 11f
                isAllCaps = false
                setBackgroundColor(Color.parseColor("#1E2436"))
                setTextColor(Color.parseColor(cHex))
                setOnClickListener {
                    currentAccent = cHex
                    val col = Color.parseColor(cHex)
                    findViewById<TextView>(R.id.tvBrandTitle)?.setTextColor(col)
                    findViewById<android.widget.ImageView>(R.id.tvLionEmoji)?.setColorFilter(col)
                }
            })
        }
        styleRow.addView(android.widget.Button(this).apply {
            text = "Logo & Text"
            textSize = 11f
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.WHITE)
            setOnClickListener { showBrandingStudioDialog() }
        })
        styleRow.addView(android.widget.Button(this).apply {
            text = "Kachel-Stil"
            textSize = 11f
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.WHITE)
            setOnClickListener { showTileStyleDialog() }
        })
        styleRow.addView(android.widget.Button(this).apply {
            text = "Hintergrund"
            textSize = 11f
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.parseColor("#FFC107"))
            setOnClickListener { showWallpaperStudioDialog() }
        })
        styleRow.addView(android.widget.Button(this).apply {
            text = "Transparenz"
            textSize = 11f
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                val v = targets.firstOrNull { it.first == selectedKey }?.third ?: return@setOnClickListener
                v.alpha = when {
                    v.alpha > 0.9f -> 0.7f
                    v.alpha > 0.6f -> 0.4f
                    else -> 1.0f
                }
            }
        })
        styleScroll.addView(styleRow)
        bottomPanel.addView(styleScroll)

        // Zeile 4: Haupt-Buttons (Presets/Speicher, Raster AN/AUS, Reset, Fertig)
        val mainRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }

        mainRow.addView(android.widget.Button(this).apply {
            text = "Presets"
            textSize = 12f
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#2A324B"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                showLockStarPresetsMenu { highlightSelected(selectedKey) }
            }
        })

        mainRow.addView(android.widget.Button(this).apply {
            text = "Raster: AN"
            textSize = 12f
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#2A324B"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                snapToGrid = !snapToGrid
                text = if (snapToGrid) "Raster: AN" else "Raster: AUS"
                gridView.invalidate()
            }
        })

        mainRow.addView(android.widget.Button(this).apply {
            text = "Reset"
            textSize = 12f
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#2A324B"))
            setTextColor(Color.parseColor("#FF8A80"))
            setOnClickListener {
                resetAllLockStarElements()
                highlightSelected(selectedKey)
            }
        })

        mainRow.addView(android.widget.Button(this).apply {
            text = "Speichern"
            textSize = 12f
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#FFC107"))
            setTextColor(Color.BLACK)
            setOnClickListener {
                saveCurrentLockStarAsActive(currentAccent)
                targets.forEach { (key, _, view) ->
                    view?.setOnTouchListener(null)
                    view?.background = originalBackgrounds[key]
                }
                decorView.removeView(studioOverlay)
                android.widget.Toast.makeText(this@MainActivity, "LockStar-Layout gespeichert!", android.widget.Toast.LENGTH_SHORT).show()
            }
        })

        bottomPanel.addView(mainRow)
        studioOverlay.addView(bottomPanel)
        decorView.addView(studioOverlay)
        highlightSelected("logo")
    }

    private fun showLockStarPresetsMenu(onApplied: () -> Unit) {
        val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
        val savedMapRaw = prefs.getString("lockstar_saved_profiles", "{}") ?: "{}"
        val savedMap = try { org.json.JSONObject(savedMapRaw) } catch (_: Exception) { org.json.JSONObject() }

        val builtInPresets = linkedMapOf(
            "Preset: Classic Lion (Standard)" to """{"logo":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"title":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"greeting":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"pinned":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"gaming":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"bt":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"tracker":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"dock":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"accent":"#FFC107"}""",
            "Preset: One-Handed Bottom (Alles unten)" to """{"logo":{"tx":0,"ty":280,"sc":0.85,"al":1.0,"vis":true},"title":{"tx":0,"ty":260,"sc":0.9,"al":1.0,"vis":true},"greeting":{"tx":0,"ty":240,"sc":0.9,"al":0.8,"vis":true},"pinned":{"tx":0,"ty":200,"sc":1.0,"al":1.0,"vis":true},"gaming":{"tx":0,"ty":0,"sc":0.9,"al":0.8,"vis":true},"bt":{"tx":0,"ty":0,"sc":0.9,"al":0.8,"vis":true},"tracker":{"tx":0,"ty":180,"sc":0.9,"al":1.0,"vis":true},"dock":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"accent":"#FFC107"}""",
            "Preset: Ultra Clean Minimal (Nur Krone & Buttons)" to """{"logo":{"tx":0,"ty":40,"sc":1.2,"al":1.0,"vis":true},"title":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":false},"greeting":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":false},"pinned":{"tx":0,"ty":20,"sc":1.05,"al":1.0,"vis":true},"gaming":{"tx":0,"ty":0,"sc":1.0,"al":0.5,"vis":true},"bt":{"tx":0,"ty":0,"sc":1.0,"al":0.5,"vis":true},"tracker":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":false},"dock":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"accent":"#00E5FF"}""",
            "Preset: Gaming HUD (Cyan & Fokus)" to """{"logo":{"tx":0,"ty":-20,"sc":1.15,"al":1.0,"vis":true},"title":{"tx":0,"ty":-10,"sc":1.1,"al":1.0,"vis":true},"greeting":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"pinned":{"tx":0,"ty":30,"sc":1.05,"al":1.0,"vis":true},"gaming":{"tx":0,"ty":0,"sc":1.1,"al":1.0,"vis":true},"bt":{"tx":0,"ty":0,"sc":1.1,"al":1.0,"vis":true},"tracker":{"tx":0,"ty":50,"sc":1.0,"al":1.0,"vis":true},"dock":{"tx":0,"ty":0,"sc":1.0,"al":1.0,"vis":true},"accent":"#00E676"}"""
        )

        val items = mutableListOf<String>()
        items.add("+ Aktuelles Layout als eigenes Profil speichern")
        builtInPresets.keys.forEach { items.add(it) }
        val customKeys = savedMap.keys()
        while (customKeys.hasNext()) {
            items.add("Gespeichert: " + customKeys.next())
        }

        android.app.AlertDialog.Builder(this)
            .setTitle("LockStar Presets & Speicher")
            .setItems(items.toTypedArray()) { _, which ->
                val choice = items[which]
                if (which == 0) {
                    val nameInput = EditText(this).apply {
                        hint = "Name (z.B. Nacht-Setup)"
                        setTextColor(Color.WHITE)
                        setHintTextColor(Color.parseColor("#7E89A6"))
                        setPadding(48, 36, 48, 36)
                    }
                    android.app.AlertDialog.Builder(this)
                        .setTitle("Layout speichern")
                        .setView(nameInput)
                        .setPositiveButton("Speichern") { _, _ ->
                            val profileName = nameInput.text.toString().trim().ifEmpty { "Mein Layout ${savedMap.length() + 1}" }
                            saveCurrentLockStarAsActive()
                            val currentJson = prefs.getString("lockstar_active_layout", "{}") ?: "{}"
                            savedMap.put(profileName, currentJson)
                            prefs.edit().putString("lockstar_saved_profiles", savedMap.toString()).apply()
                            android.widget.Toast.makeText(this, "Profil „$profileName“ gespeichert!", android.widget.Toast.LENGTH_SHORT).show()
                        }
                        .setNegativeButton("Abbrechen", null)
                        .show()
                } else if (builtInPresets.containsKey(choice)) {
                    applyLockStarPresetJson(builtInPresets[choice]!!)
                    onApplied()
                    android.widget.Toast.makeText(this, "$choice geladen", android.widget.Toast.LENGTH_SHORT).show()
                } else if (choice.startsWith("Gespeichert: ")) {
                    val key = choice.removePrefix("Gespeichert: ")
                    val jsonStr = savedMap.optString(key, "")
                    if (jsonStr.isNotEmpty()) {
                        applyLockStarPresetJson(jsonStr)
                        onApplied()
                        android.widget.Toast.makeText(this, "Profil „$key“ geladen", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Schließen", null)
            .show()
    }


    private fun applySavedWallpaper() {
        val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
        val mode = prefs.getString("home_wallpaper_mode", "default") ?: "default"
        val homeView = findViewById<View>(R.id.homeScrollView) ?: findViewById<View>(R.id.rootContainer) ?: return

        when (mode) {
            "gradient" -> {
                val c1 = prefs.getString("home_grad_c1", "#0B0E17") ?: "#0B0E17"
                val c2 = prefs.getString("home_grad_c2", "#1A2238") ?: "#1A2238"
                val gd = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(Color.parseColor(c1), Color.parseColor(c2))
                )
                homeView.background = gd
            }
            "image" -> {
                val uriStr = prefs.getString("home_wallpaper_uri", "") ?: ""
                if (uriStr.isNotEmpty()) {
                    try {
                        val uri = android.net.Uri.parse(uriStr)
                        contentResolver.openInputStream(uri)?.use { stream ->
                            val bmp = android.graphics.BitmapFactory.decodeStream(stream)
                            if (bmp != null) {
                                homeView.background = android.graphics.drawable.BitmapDrawable(resources, bmp)
                            }
                        }
                    } catch (_: Exception) {}
                }
            }
            else -> {
                homeView.setBackgroundColor(Color.parseColor("#0B0E17"))
            }
        }
    }

    private fun showWallpaperStudioDialog() {
        val options = arrayOf(
            "🖼️ Eigenes Bild aus Galerie wählen",
            "🌑 Standard (Dark Navy)",
            "⚫ OLED Pitch Black (Akku-Sparmodus)",
            "👑 Midnight Gold (Edler Verlauf)",
            "⚡ Cyber Neon (Blau-Violett)",
            "🌊 Deep Ocean (Tiefsee)",
            "🔥 Crimson Royal (Dunkelrot)"
        )
        android.app.AlertDialog.Builder(this)
            .setTitle("Startseiten-Hintergrund")
            .setItems(options) { _, which ->
                val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE).edit()
                when (which) {
                    0 -> pickWallpaperLauncher.launch(arrayOf("image/*"))
                    1 -> { prefs.putString("home_wallpaper_mode", "default").apply(); applySavedWallpaper() }
                    2 -> { prefs.putString("home_wallpaper_mode", "gradient").putString("home_grad_c1", "#000000").putString("home_grad_c2", "#050505").apply(); applySavedWallpaper() }
                    3 -> { prefs.putString("home_wallpaper_mode", "gradient").putString("home_grad_c1", "#1A1405").putString("home_grad_c2", "#0B0E17").apply(); applySavedWallpaper() }
                    4 -> { prefs.putString("home_wallpaper_mode", "gradient").putString("home_grad_c1", "#09192F").putString("home_grad_c2", "#1B0B2E").apply(); applySavedWallpaper() }
                    5 -> { prefs.putString("home_wallpaper_mode", "gradient").putString("home_grad_c1", "#041C2C").putString("home_grad_c2", "#090D16").apply(); applySavedWallpaper() }
                    6 -> { prefs.putString("home_wallpaper_mode", "gradient").putString("home_grad_c1", "#26080E").putString("home_grad_c2", "#0B0E17").apply(); applySavedWallpaper() }
                }
            }
            .setNegativeButton("Schließen", null)
            .show()
    }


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


    private fun applySavedBrandingAndTiles() {
        val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
        val logoSym = prefs.getString("custom_logo_symbol", "") ?: ""
        val customTitle = prefs.getString("custom_brand_title", "") ?: ""
        val customGreeting = prefs.getString("custom_user_greeting", "") ?: ""
        val tileStyle = prefs.getString("custom_tile_style", "rounded") ?: "rounded"
        val accentHex = prefs.getString("custom_tile_accent", "#FFC107") ?: "#FFC107"

        if (logoSym.isNotEmpty()) {
            findViewById<TextView>(R.id.tvBrandTitle)?.let { tv ->
                val rawTitle = tv.text.toString().replace(Regex("^[👑🦁⚡🎮🔥🚀💎🐺]\\s*"), "")
                tv.text = "$logoSym $rawTitle"
            }
        }
        if (customTitle.isNotEmpty()) {
            findViewById<TextView>(R.id.tvBrandTitle)?.text = customTitle
        }
        if (customGreeting.isNotEmpty()) {
            findViewById<TextView>(R.id.tvUserGreeting)?.text = customGreeting
        }

        val grid = findViewById<android.view.ViewGroup>(R.id.pinnedGrid) ?: return
        val radius = when (tileStyle) {
            "circle" -> 120f
            "cyber" -> 8f
            else -> 36f
        }
        val hasGlow = (tileStyle == "glow" || tileStyle == "cyber")
        val strokeColor = try { Color.parseColor(accentHex) } catch (_: Exception) { Color.parseColor("#FFC107") }

        for (i in 0 until grid.childCount) {
            val child = grid.getChildAt(i)
            val gd = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.parseColor("#161B28"))
                cornerRadius = radius
                if (hasGlow) {
                    setStroke(3, strokeColor)
                } else {
                    setStroke(1, Color.parseColor("#252D42"))
                }
            }
            child.background = gd
        }
    }

    private fun showBrandingStudioDialog() {
        val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 32, 48, 16)
        }

        val lblSymbol = TextView(this).apply {
            text = "Logo-Symbol wählen:"
            setTextColor(Color.parseColor("#FFC107"))
            textSize = 13f
            setPadding(0, 0, 0, 12)
        }
        layout.addView(lblSymbol)

        val symbols = listOf("👑", "🦁", "⚡", "🎮", "🔥", "🚀", "💎", "🐺")
        val symRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, 20)
        }
        val currentSym = prefs.getString("custom_logo_symbol", "👑") ?: "👑"
        symbols.forEach { sym ->
            symRow.addView(android.widget.Button(this).apply {
                text = sym
                textSize = 16f
                setPadding(12, 8, 12, 8)
                setBackgroundColor(if (sym == currentSym) Color.parseColor("#FFC107") else Color.parseColor("#1E2436"))
                setOnClickListener {
                    prefs.edit().putString("custom_logo_symbol", sym).apply()
                    applySavedBrandingAndTiles()
                    android.widget.Toast.makeText(this@MainActivity, "Symbol $sym gesetzt", android.widget.Toast.LENGTH_SHORT).show()
                }
            })
        }
        val symScroll = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        symScroll.addView(symRow)
        layout.addView(symScroll)

        val etTitle = EditText(this).apply {
            hint = "Haupttitel (z.B. THE LION KING)"
            setText(prefs.getString("custom_brand_title", ""))
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#7E89A6"))
        }
        layout.addView(etTitle)

        val etGreet = EditText(this).apply {
            hint = "Begrüßung (z.B. Willkommen zurück, Liocraft)"
            setText(prefs.getString("custom_user_greeting", ""))
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#7E89A6"))
        }
        layout.addView(etGreet)

        android.app.AlertDialog.Builder(this)
            .setTitle("Logo & Texte anpassen")
            .setView(layout)
            .setPositiveButton("Speichern") { _, _ ->
                prefs.edit()
                    .putString("custom_brand_title", etTitle.text.toString().trim())
                    .putString("custom_user_greeting", etGreet.text.toString().trim())
                    .apply()
                applySavedBrandingAndTiles()
                android.widget.Toast.makeText(this, "Branding gespeichert!", android.widget.Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("Kachel-Stil") { _, _ -> showTileStyleDialog() }
            .setNegativeButton("Schließen", null)
            .show()
    }

    private fun showTileStyleDialog() {
        val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
        val styles = arrayOf(
            "Abgerundet (Standard)",
            "Kreisrund (Modern)",
            "Eckig Cyber + Neon-Rahmen",
            "Abgerundet + Neon-Glow"
        )
        android.app.AlertDialog.Builder(this)
            .setTitle("Schnellzugriff-Kachel-Stil")
            .setItems(styles) { _, which ->
                val mode = when (which) {
                    1 -> "circle"
                    2 -> "cyber"
                    3 -> "glow"
                    else -> "rounded"
                }
                prefs.edit().putString("custom_tile_style", mode).apply()
                applySavedBrandingAndTiles()
                android.widget.Toast.makeText(this, "Kachel-Stil aktiviert!", android.widget.Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Schließen", null)
            .show()
    }


    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShortcutIntent(intent)
    }

    private fun handleIncomingShortcutIntent(incoming: android.content.Intent?) {
        val rawUrl = incoming?.getStringExtra("shortcut_url")
            ?: incoming?.dataString
            ?: return
        if (rawUrl.isBlank()) return

        val finalUrl = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
            rawUrl
        } else {
            "https://$rawUrl"
        }

        val tab = currentTab()
        tab.isHome = false
        tab.url = finalUrl

        homeScrollView.visibility = View.GONE
        tabContainer.visibility = View.VISIBLE
        tab.webView.visibility = View.VISIBLE
        tab.webView.alpha = 1f
        tab.webView.scaleX = 1f
        tab.webView.scaleY = 1f

        findViewById<EditText>(R.id.etUrl)?.setText(finalUrl)
        tab.webView.loadUrl(finalUrl)
    }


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

        val cleanUa = currentTab().webView.settings.userAgentString
            ?.replace("; wv)", ")")
            ?.replace("Version/4.0 ", "")
        val popupWebView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.javaScriptCanOpenWindowsAutomatically = !isPopupBlockEnabled()
            settings.setSupportMultipleWindows(!isPopupBlockEnabled())
            if (!cleanUa.isNullOrBlank()) settings.userAgentString = cleanUa
            android.webkit.CookieManager.getInstance().setAcceptCookie(true)
            android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

            webViewClient = object : android.webkit.WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: android.webkit.WebResourceRequest?
                ): Boolean {
                    val u = request?.url?.toString() ?: return false
                    if (u.startsWith("http://") || u.startsWith("https://")) {
                        return false
                    }
                    try {
                        startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u)))
                    } catch (_: Exception) {}
                    return true
                }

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

    private var lastStatusUpdateMs: Long = 0L

    private val uBlockPatterns = listOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.",
        "pagead2.googlesyndication.com", "tpc.googlesyndication.com", "imasdk.googleapis.com",
        "/pagead/", "/ptracking", "/api/stats/ads", "youtube.com/pagead/", "youtube.com/api/stats/qoe?ad",
        "youtubei/v1/player/ad_break", "ads.youtube.com", "s.youtube.com/api/stats/ads",
        "taboola.com", "outbrain.com", "criteo.com", "criteo.net", "adnxs.com",
        "rubiconproject.com", "pubmatic.com", "openx.net", "casalemedia.com", "indexww.com",
        "smartadserver.com", "bidswitch.net", "yieldmo.com", "sharethrough.com", "triplelift.com",
        "moatads.com", "scorecardresearch.com", "quantserve.com", "zedo.com", "adform.net",
        "adcolony.com", "applovin.com", "unityads.unity3d.com", "vungle.com", "inmobi.com",
        "chartboost.com", "mopub.com", "flurry.com", "adjust.com", "appsflyer.com",
        "branch.io", "hotjar.com", "clarity.ms", "mouseflow.com", "fullstory.com",
        "amazon-adsystem.com", "aax.amazon", "media.net", "propellerads.com", "popads.net",
        "popcash.net", "exoclick.com", "juicyads.com", "trafficjunky.net", "mgid.com",
        "revcontent.com", "zemanta.com", "ligatus.com", "plista.com", "adroll.com",
        "adsafeprotected.com", "doubleverify.com", "iasds01.com", "innovid.com", "spotxchange.com",
        "teads.tv", "tremorhub.com", "freewheel.tv", "fwmrm.net", "demdex.net", "omtrdc.net",
        "krxd.net", "bluekai.com", "exelator.com", "eyeota.net", "tapad.com", "rlcdn.com",
        "adobedtm.com", "assets.adobedtm.com", "googletagmanager.com/gtm.js", "connect.facebook.net/en_US/fbevents.js",
        "analytics.tiktok.com", "ads-twitter.com", "static.ads-twitter.com", "bat.bing.com",
        "yandex.ru/ads", "an.yandex.ru", "mc.yandex.ru", "adtech.de", "emetriq.de", "ioam.de"
    )

    private fun shouldBlockRequestUrl(rawUrl: String?): Boolean {
        if (!adBlockEnabled || rawUrl.isNullOrBlank()) return false
        val u = rawUrl.lowercase()
        if (u.startsWith("data:") || u.startsWith("blob:") || u.startsWith("about:")) return false
        if (u.contains("googlevideo.com/videoplayback") && !u.contains("&oad=") && !u.contains("&ctier=l")) return false
        val hit = adHosts.any { u.contains(it) } || uBlockPatterns.any { u.contains(it) }
        if (hit) {
            blockedCount++
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastStatusUpdateMs > 1000L) {
                lastStatusUpdateMs = now
                runOnUiThread { updateStatusCard() }
            }
        }
        return hit
    }

    private fun emptyBlockedResponse(): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "UTF-8",
            200,
            "OK",
            mapOf("Access-Control-Allow-Origin" to "*"),
            ByteArrayInputStream(ByteArray(0))
        )
    }

    private fun installServiceWorkerAdBlocker() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            try {
                val swController = android.webkit.ServiceWorkerController.getInstance()
                swController.serviceWorkerWebSettings.allowContentAccess = true
                swController.setServiceWorkerClient(object : android.webkit.ServiceWorkerClient() {
                    override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? {
                        return if (shouldBlockRequestUrl(request.url?.toString())) {
                            emptyBlockedResponse()
                        } else {
                            null
                        }
                    }
                })
            } catch (_: Exception) {}
        }
    }

    private fun buildPipPinJs(enable: Boolean): String {
        return if (enable) {
            """
            (function() {
                var vids = Array.from(document.querySelectorAll('video'));
                var v = vids.find(function(x) { return !x.paused && x.readyState > 1; }) || vids[0];
                if (!v) return;
                window.__lkPipActive = true;
                window.__lkPipUserPaused = false;
                window.__lkPipVideoRef = v;

                try {
                    Object.defineProperty(document, 'hidden', { configurable: true, get: function() { return false; } });
                    Object.defineProperty(document, 'visibilityState', { configurable: true, get: function() { return 'visible'; } });
                } catch(e) {}
                if (!window.__lkPipVisBlocker) {
                    window.__lkPipVisBlocker = function(e) {
                        if (window.__lkPipActive) e.stopImmediatePropagation();
                    };
                    document.addEventListener('visibilitychange', window.__lkPipVisBlocker, true);
                    window.addEventListener('visibilitychange', window.__lkPipVisBlocker, true);
                }

                try { v.muted = false; v.volume = 1.0; } catch(e){}
                if (v.paused && !v.ended) { try { v.play(); } catch(e){} }
                if (!v.__lkPauseGuard) {
                    v.__lkPauseGuard = true;
                    v.addEventListener('pause', function() {
                        if (window.__lkPipActive && !window.__lkPipUserPaused && !v.ended) {
                            setTimeout(function() {
                                if (window.__lkPipActive && !window.__lkPipUserPaused && v.paused && !v.ended) {
                                    try { v.play(); } catch(e){}
                                }
                            }, 60);
                        }
                    });
                }

                // Eltern-Kette markieren, ohne das <video> im DOM zu verschieben (kein Player-Reset!)
                v.classList.add('__lk_pip_vid');
                var p = v.parentElement;
                while (p && p !== document.body && p !== document.documentElement) {
                    p.classList.add('__lk_pip_chain');
                    p = p.parentElement;
                }

                // Einmaliges reines CSS ohne Timer/Observer -> 0% CPU-Last, kein Ruckeln, kein linker Rand
                var st = document.getElementById('__lk_pip_style');
                if (!st) {
                    st = document.createElement('style');
                    st.id = '__lk_pip_style';
                    document.head.appendChild(st);
                }
                st.textContent =
                    'html, body { background: #000 !important; overflow: hidden !important; margin: 0 !important; padding: 0 !important; width: 100vw !important; height: 100vh !important; }' +
                    'body * { visibility: hidden !important; }' +
                    '.__lk_pip_chain { visibility: visible !important; position: static !important; transform: none !important; contain: none !important; overflow: visible !important; clip-path: none !important; mask: none !important; width: auto !important; height: auto !important; left: auto !important; top: auto !important; }' +
                    'video.__lk_pip_vid { visibility: visible !important; display: block !important; position: fixed !important; inset: 0 !important; top: 0 !important; left: 0 !important; right: 0 !important; bottom: 0 !important; width: 100vw !important; height: 100vh !important; max-width: 100vw !important; max-height: 100vh !important; margin: 0 !important; padding: 0 !important; transform: none !important; z-index: 2147483647 !important; background: #000 !important; object-fit: contain !important; }';
            })();
            """.trimIndent()
        } else {
            """
            (function() {
                window.__lkPipActive = false;
                window.__lkPipUserPaused = false;
                var st = document.getElementById('__lk_pip_style');
                if (st) st.remove();
                document.querySelectorAll('.__lk_pip_vid').forEach(function(el) { el.classList.remove('__lk_pip_vid'); });
                document.querySelectorAll('.__lk_pip_chain').forEach(function(el) { el.classList.remove('__lk_pip_chain'); });
                window.__lkPipVideoRef = null;
            })();
            """.trimIndent()
        }
    }

    private var pipDevEnabled: Boolean
        get() = isPipEnabled()
        set(v) { setPipEnabled(v) }
    private var pipWakeLock: android.os.PowerManager.WakeLock? = null
    private var isPipVideoPlaying: Boolean = true
    private var pipControlReceiver: android.content.BroadcastReceiver? = null

    private fun updatePipRemoteActions() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) return
        try {
            val intent = android.content.Intent("com.example.minibrowser.PIP_TOGGLE_PLAY").setPackage(packageName)
            val pendingIntent = android.app.PendingIntent.getBroadcast(
                this,
                401,
                intent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
            val iconRes = if (isPipVideoPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            val title = if (isPipVideoPlaying) "Pause" else "Start"
            val action = android.app.RemoteAction(
                android.graphics.drawable.Icon.createWithResource(this, iconRes),
                title,
                title,
                pendingIntent
            )
            val params = android.app.PictureInPictureParams.Builder()
                .setAspectRatio(android.util.Rational(16, 9))
                .setActions(listOf(action))
                .build()
            setPictureInPictureParams(params)
        } catch (_: Exception) {}
    }

    private fun registerPipReceiver() {
        if (pipControlReceiver != null) return
        pipControlReceiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
                if (intent?.action == "com.example.minibrowser.PIP_TOGGLE_PLAY") {
                    val toggleJs = """
                        (function() {
                            var v = window.__lkPipVideoRef || document.querySelector('video');
                            if (!v) return 'paused';
                            if (v.paused) {
                                window.__lkPipUserPaused = false;
                                v.play();
                                return 'playing';
                            } else {
                                window.__lkPipUserPaused = true;
                                v.pause();
                                return 'paused';
                            }
                        })();
                    """.trimIndent()
                    currentTab().webView.evaluateJavascript(toggleJs) { res ->
                        isPipVideoPlaying = res?.contains("playing") == true
                        updatePipRemoteActions()
                    }
                }
            }
        }
        val filter = android.content.IntentFilter("com.example.minibrowser.PIP_TOGGLE_PLAY")
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(pipControlReceiver, filter, android.content.Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(pipControlReceiver, filter)
        }
    }

    private fun unregisterPipReceiver() {
        pipControlReceiver?.let {
            try { unregisterReceiver(it) } catch (_: Exception) {}
        }
        pipControlReceiver = null
    }

    fun triggerMiniPlayerPip() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val tab = currentTab()
            isPipVideoPlaying = true
            registerPipReceiver()
            tab.webView.evaluateJavascript(buildPipPinJs(true), null)
            try {
                val intent = android.content.Intent("com.example.minibrowser.PIP_TOGGLE_PLAY").setPackage(packageName)
                val pendingIntent = android.app.PendingIntent.getBroadcast(
                    this,
                    401,
                    intent,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                )
                val action = android.app.RemoteAction(
                    android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_media_pause),
                    "Pause",
                    "Pause",
                    pendingIntent
                )
                val builder = android.app.PictureInPictureParams.Builder()
                    .setAspectRatio(android.util.Rational(16, 9))
                    .setActions(listOf(action))
                val entered = enterPictureInPictureMode(builder.build())
                if (!entered) {
                    unregisterPipReceiver()
                    tab.webView.evaluateJavascript(buildPipPinJs(false), null)
                    android.widget.Toast.makeText(this, "PiP wurde vom System blockiert", android.widget.Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                unregisterPipReceiver()
                tab.webView.evaluateJavascript(buildPipPinJs(false), null)
                android.widget.Toast.makeText(this, "PiP-Fehler: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val tab = currentTab()
        val liveUrl = (tab.webView.url ?: tab.url).lowercase()
        if (pipDevEnabled && !tab.isHome && (liveUrl.contains("youtube.com") || liveUrl.contains("youtu.be") || liveUrl.contains("twitch.tv"))) {
            triggerMiniPlayerPip()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        val bottomDock = findViewById<View>(R.id.bottomDock)
        val progressBar = findViewById<View>(R.id.progressBar)
        if (isInPictureInPictureMode) {
            bottomDock?.visibility = View.GONE
            progressBar?.visibility = View.GONE
            try {
                val am = getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    val req = android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(
                            android.media.AudioAttributes.Builder()
                                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MOVIE)
                                .build()
                        )
                        .build()
                    am.requestAudioFocus(req)
                }
                val pm = getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
                if (pipWakeLock == null) {
                    pipWakeLock = pm.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "MiniBrowser::PipAudioLock")
                }
                if (pipWakeLock?.isHeld == false) pipWakeLock?.acquire(60 * 60 * 1000L)
            } catch (_: Exception) {}
            registerPipReceiver()
            val activeWv = currentTab().webView
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                activeWv.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            }
            activeWv.onResume()
            activeWv.resumeTimers()
            activeWv.evaluateJavascript(buildPipPinJs(true), null)
            activeWv.evaluateJavascript("(function(){var v=window.__lkPipVideoRef||document.querySelector('video');return v&&!v.paused?'playing':'paused';})()") { res ->
                isPipVideoPlaying = res?.contains("playing") == true
                updatePipRemoteActions()
            }
        } else {
            try {
                if (pipWakeLock?.isHeld == true) pipWakeLock?.release()
            } catch (_: Exception) {}
            unregisterPipReceiver()
            bottomDock?.visibility = View.VISIBLE
            currentTab().webView.evaluateJavascript(buildPipPinJs(false), null)
        }
    }


    fun openLionRunnerGame() {
        val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
        val highScore = prefs.getInt("lion_runner_highscore", 0)
        val gameDialog = android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val html = """
            <!DOCTYPE html>
            <html><head><meta name="viewport" content="width=device-width,initial-scale=1,user-scalable=no">
            <style>
              html,body{margin:0;padding:0;background:#0F131C;color:#FFD166;font-family:sans-serif;overflow:hidden;touch-action:manipulation;}
              #hud{position:fixed;top:14px;left:16px;right:16px;display:flex;justify-content:space-between;align-items:center;font-weight:bold;font-size:15px;z-index:2;}
              button{background:#FFD166;color:#0F131C;border:none;border-radius:10px;padding:7px 14px;font-weight:bold;}
              canvas{display:block;width:100vw;height:100vh;}
            </style></head><body>
            <div id="hud"><span id="sc">Score: 0 | Best: $highScore</span><button onclick="AndroidGame.close()">✕ Schließen</button></div>
            <canvas id="c"></canvas>
            <script>
              const c=document.getElementById('c'),x=c.getContext('2d');
              let W,H,ground;
              function res(){W=c.width=innerWidth;H=c.height=innerHeight;ground=H*0.74;}
              res(); addEventListener('resize',res);
              let best=$highScore, score=0, speed=4.2, over=false, bgOffset=0;
              let lion={x:56,y:0,vy:0,w:36,h:36,jumps:0};
              lion.y=ground-lion.h;
              let obs=[], coins=[], parts=[], spawn=40, coinSpawn=90;
              const stars=Array.from({length:36},()=>({x:Math.random(),y:Math.random()*0.55,r:1+Math.random()*1.8}));
              function spawnDust(px,py){for(let i=0;i<6;i++)parts.push({x:px,y:py,vx:-1-Math.random()*2,vy:-Math.random()*2.5,life:18});}
              function jump(){
                if(over){over=false;score=0;speed=4.2;obs=[];coins=[];parts=[];lion.y=ground-lion.h;lion.vy=0;lion.jumps=0;return;}
                if(lion.jumps<2){lion.vy=lion.jumps===0?-12.2:-10.8;lion.jumps++;spawnDust(lion.x+14,lion.y+lion.h);}
              }
              addEventListener('touchstart',e=>{if(e.target.tagName!=='BUTTON'){e.preventDefault();jump();}},{passive:false});
              addEventListener('mousedown',e=>{if(e.target.tagName!=='BUTTON')jump();});
              function drawBg(){
                const stage=Math.floor(score/200)%3;
                const g=x.createLinearGradient(0,0,0,ground);
                if(stage===0){g.addColorStop(0,'#090D16');g.addColorStop(1,'#16213E');}
                else if(stage===1){g.addColorStop(0,'#2B1055');g.addColorStop(1,'#B5651D');}
                else{g.addColorStop(0,'#1A2A3A');g.addColorStop(1,'#3E5C76');}
                x.fillStyle=g; x.fillRect(0,0,W,H);
                if(stage===0){
                  x.fillStyle='rgba(255,209,102,0.75)';
                  stars.forEach(s=>{x.beginPath();x.arc(s.x*W,s.y*H,s.r,0,Math.PI*2);x.fill();});
                }
                x.fillStyle=stage===1?'rgba(255,209,102,0.18)':'rgba(255,255,255,0.06)';
                bgOffset=(bgOffset+speed*0.25)%240;
                for(let mx=-bgOffset;mx<W+240;mx+=240){
                  x.beginPath();x.moveTo(mx,ground);x.lineTo(mx+120,ground-85);x.lineTo(mx+240,ground);x.closePath();x.fill();
                }
                x.fillStyle='#121622'; x.fillRect(0,ground,W,H-ground);
                x.strokeStyle='#FFD166'; x.lineWidth=2.5; x.beginPath(); x.moveTo(0,ground); x.lineTo(W,ground); x.stroke();
              }
              function loop(){
                drawBg();
                if(!over){
                  score+=0.11; speed=4.2+Math.min(5.5,score/180);
                  lion.vy+=0.56; lion.y+=lion.vy;
                  if(lion.y>=ground-lion.h){
                    if(lion.jumps>0)spawnDust(lion.x+16,ground);
                    lion.y=ground-lion.h;lion.vy=0;lion.jumps=0;
                  }
                  spawn--;
                  if(spawn<=0){
                    const tall=Math.random()>0.5;
                    obs.push({x:W+20,y:ground-(tall?40:25),w:22,h:tall?40:25});
                    spawn=Math.floor(72+Math.random()*65);
                  }
                  coinSpawn--;
                  if(coinSpawn<=0){
                    coins.push({x:W+20,y:ground-75-Math.random()*45,r:11});
                    coinSpawn=Math.floor(130+Math.random()*110);
                  }
                  for(let i=coins.length-1;i>=0;i--){
                    coins[i].x-=speed;
                    if(coins[i].x<-20)coins.splice(i,1);
                    else if(Math.hypot((lion.x+18)-coins[i].x,(lion.y+18)-coins[i].y)<26){
                      score+=25; spawnDust(coins[i].x,coins[i].y); coins.splice(i,1);
                    }
                  }
                  for(let i=obs.length-1;i>=0;i--){
                    obs[i].x-=speed;
                    if(obs[i].x+obs[i].w<0) obs.splice(i,1);
                    else if(lion.x+6<obs[i].x+obs[i].w-4 && lion.x+lion.w-6>obs[i].x+4 && lion.y+lion.h-4>obs[i].y+3){
                      over=true;
                      const sInt=Math.floor(score);
                      if(sInt>best){best=sInt; AndroidGame.saveBest(best);}
                    }
                  }
                  document.getElementById('sc').textContent='Score: '+Math.floor(score)+' | Best: '+best;
                }
                parts.forEach((p,idx)=>{p.x+=p.vx;p.y+=p.vy;p.life--;x.fillStyle='rgba(255,209,102,'+(p.life/18)+')';x.fillRect(p.x,p.y,4,4);if(p.life<=0)parts.splice(idx,1);});
                x.font='30px serif'; x.fillText('🦁',lion.x,lion.y+30);
                coins.forEach(cn=>{x.font='20px serif';x.fillText('👑',cn.x-10,cn.y+7);});
                obs.forEach(o=>{
                  const og=x.createLinearGradient(o.x,o.y,o.x,o.y+o.h);
                  og.addColorStop(0,'#FFE082'); og.addColorStop(1,'#D49B27');
                  x.fillStyle=og; x.beginPath(); x.roundRect(o.x,o.y,o.w,o.h,6); x.fill();
                  x.strokeStyle='#FFF3B0'; x.lineWidth=1.2; x.stroke();
                });
                if(over){
                  x.fillStyle='#FFD166'; x.font='bold 22px sans-serif'; x.textAlign='center';
                  x.fillText('Game Over! Tippen zum Neustart',W/2,H*0.40);
                  x.font='14px sans-serif'; x.fillText('Tipp: 2x tippen = Doppelsprung • 👑 = +25 Punkte',W/2,H*0.46);
                  x.textAlign='left';
                }
                requestAnimationFrame(loop);
              }
              loop();
            </script></body></html>
        """.trimIndent()
        val gameWebView = WebView(this).apply {
            settings.javaScriptEnabled = true
            addJavascriptInterface(object {
                @android.webkit.JavascriptInterface
                fun saveBest(score: Int) {
                    prefs.edit().putInt("lion_runner_highscore", score).apply()
                }
                @android.webkit.JavascriptInterface
                fun close() {
                    runOnUiThread { gameDialog.dismiss() }
                }
            }, "AndroidGame")
            loadDataWithBaseURL("https://lion.local/", html, "text/html", "UTF-8", null)
        }
        gameDialog.setContentView(gameWebView)
        gameDialog.setOnDismissListener { gameWebView.destroy() }
        gameDialog.show()
    }

    fun showFullScreenClockMode() {
        val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
        val clockStyle = prefs.getString("clock_style", "digital_sec") ?: "digital_sec"
        val clockColorHex = prefs.getString("clock_color", "#FFC107") ?: "#FFC107"
        val dimAlpha = prefs.getInt("clock_dim_alpha", 215)

        val clockDialog = android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val root = android.widget.FrameLayout(this).apply {
            setBackgroundColor(Color.argb(dimAlpha.coerceIn(120, 255), 8, 11, 18))
        }

        val centerBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
            layoutParams = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val dateView = TextView(this).apply {
            setTextColor(Color.parseColor("#B0BEC5"))
            textSize = 15f
            letterSpacing = 0.14f
            gravity = Gravity.CENTER
        }

        val timeView = TextView(this).apply {
            setTextColor(Color.parseColor(clockColorHex))
            textSize = if (clockStyle == "minimal") 62f else 74f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 16)
        }

        val batteryView = TextView(this).apply {
            setTextColor(Color.parseColor("#90A4AE"))
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 32)
        }

        val quickRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val quickApps = listOf(
            "YouTube" to "https://m.youtube.com",
            "Google" to "https://www.google.com",
            "GitHub" to "https://github.com"
        )
        for ((name, url) in quickApps) {
            val chip = TextView(this).apply {
                text = name
                setTextColor(Color.WHITE)
                textSize = 13f
                setPadding(28, 14, 28, 14)
                setBackgroundColor(Color.parseColor("#263047"))
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.setMargins(10, 0, 10, 0)
                layoutParams = lp
                setOnClickListener {
                    clockDialog.dismiss()
                    val tab = currentTab()
                    tab.isHome = false
                    tab.url = url
                    homeScrollView.visibility = View.GONE
                    tabContainer.visibility = View.VISIBLE
                    tab.webView.visibility = View.VISIBLE
                    etUrl.setText(url)
                    tab.webView.loadUrl(url)
                }
            }
            quickRow.addView(chip)
        }

        val hintView = TextView(this).apply {
            text = "Tippen zum Schließen"
            setTextColor(Color.parseColor("#607D8B"))
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, 48, 0, 0)
        }

        centerBox.addView(dateView)
        centerBox.addView(timeView)
        centerBox.addView(batteryView)
        centerBox.addView(quickRow)
        centerBox.addView(hintView)
        root.addView(centerBox)

        root.setOnClickListener { clockDialog.dismiss() }

        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        val timeFmt = java.text.SimpleDateFormat(if (clockStyle == "digital_sec") "HH:mm:ss" else "HH:mm", java.util.Locale.GERMANY)
        val dateFmt = java.text.SimpleDateFormat("EEEE, d. MMMM yyyy", java.util.Locale.GERMANY)

        val ticker = object : Runnable {
            override fun run() {
                if (!clockDialog.isShowing) return
                val now = java.util.Date()
                timeView.text = timeFmt.format(now)
                dateView.text = dateFmt.format(now).uppercase()

                val bm = getSystemService(BATTERY_SERVICE) as? android.os.BatteryManager
                val pct = bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
                batteryView.text = if (pct in 0..100) "🔋 $pct %" else ""
                handler.postDelayed(this, 1000L)
            }
        }

        clockDialog.setContentView(root)
        clockDialog.setOnDismissListener { handler.removeCallbacks(ticker) }
        clockDialog.show()
        handler.post(ticker)
    }

    fun showLockStarClockSettings() {
        val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
        val dlg = android.app.AlertDialog.Builder(this)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 36, 48, 24)
            setBackgroundColor(Color.parseColor("#141926"))
        }

        val header = TextView(this).apply {
            text = "🕒 LockStar Uhrenbildschirm anpassen"
            setTextColor(Color.parseColor("#FFC107"))
            textSize = 17f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, 24)
        }
        box.addView(header)

        val styles = listOf(
            "Digital mit Sekunden (HH:mm:ss)" to "digital_sec",
            "Digital klassisch (HH:mm)" to "digital_min",
            "Minimalistisch kompakt" to "minimal"
        )
        for ((label, key) in styles) {
            box.addView(android.widget.Button(this).apply {
                text = "Stil: $label"
                setBackgroundColor(Color.parseColor("#1E2436"))
                setTextColor(Color.WHITE)
                isAllCaps = false
                setOnClickListener {
                    prefs.edit().putString("clock_style", key).apply()
                    android.widget.Toast.makeText(this@MainActivity, "Uhrenstil gespeichert", android.widget.Toast.LENGTH_SHORT).show()
                }
            })
        }

        val colors = listOf(
            "🟡 Lion King Gold" to "#FFC107",
            "⚪ Reines Weiß" to "#FFFFFF",
            "🔵 Eis-Cyan" to "#00E5FF"
        )
        for ((label, hex) in colors) {
            box.addView(android.widget.Button(this).apply {
                text = "Farbe: $label"
                setBackgroundColor(Color.parseColor("#1E2436"))
                setTextColor(Color.parseColor(hex))
                isAllCaps = false
                setOnClickListener {
                    prefs.edit().putString("clock_color", hex).apply()
                    android.widget.Toast.makeText(this@MainActivity, "Farbe gespeichert", android.widget.Toast.LENGTH_SHORT).show()
                }
            })
        }

        dlg.setView(box)
        dlg.setPositiveButton("Uhrenbildschirm starten") { d, _ ->
            d.dismiss()
            showFullScreenClockMode()
        }
        dlg.setNegativeButton("Fertig", null)
        dlg.show()
    }


    private fun openFileManager() {
        try {
            val intent = android.content.Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS)
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (e: Exception) {
            try {
                val fallback = android.content.Intent(android.content.Intent.ACTION_GET_CONTENT).apply {
                    type = "*/*"
                    addCategory(android.content.Intent.CATEGORY_OPENABLE)
                }
                startActivity(android.content.Intent.createChooser(fallback, "Dateimanager öffnen"))
            } catch (e2: Exception) {
                Toast.makeText(this, "Kein Dateimanager gefunden", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showQrCodeDialog() {
        val url = currentTab().webView.url
        if (url.isNullOrBlank()) {
            Toast.makeText(this, "Keine aktive Webseite zum Teilen", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val size = 720
            val hints = mapOf(com.google.zxing.EncodeHintType.MARGIN to 2)
            val matrix = com.google.zxing.MultiFormatWriter().encode(
                url,
                com.google.zxing.BarcodeFormat.QR_CODE,
                size,
                size,
                hints
            )
            val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.RGB_565)
            for (x in 0 until size) {
                for (y in 0 until size) {
                    bmp.setPixel(
                        x, y,
                        if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
                    )
                }
            }
            val layout = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(40, 32, 40, 16)
            }
            val img = android.widget.ImageView(this).apply {
                setImageBitmap(bmp)
                layoutParams = LinearLayout.LayoutParams(620, 620)
            }
            val tvUrl = TextView(this).apply {
                text = url
                textSize = 12f
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(0, 24, 0, 8)
                gravity = Gravity.CENTER
            }
            layout.addView(img)
            layout.addView(tvUrl)

            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("QR-Code für diese Seite")
                .setView(layout)
                .setPositiveButton("Link teilen") { _, _ ->
                    val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(android.content.Intent.EXTRA_TEXT, url)
                    }
                    startActivity(android.content.Intent.createChooser(shareIntent, "Link teilen"))
                }
                .setNegativeButton("Schließen", null)
                .show()
        } catch (e: Exception) {
            Toast.makeText(this, "QR-Code Fehler: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
