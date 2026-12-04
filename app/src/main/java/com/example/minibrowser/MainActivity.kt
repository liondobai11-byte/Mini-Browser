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
    private lateinit var tvLionEmoji: TextView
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
    private var gamingModeEnabled = false
    private var desktopModeEnabled = false
    private var currentTheme = "gold"
    private var blockedCount = 0

    private val adHosts = listOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "adservice.google", "pagead2.googlesyndication", "amazon-adsystem.com",
        "taboola.com", "outbrain.com", "adnxs.com", "criteo.com",
        "scorecardresearch.com", "moatads.com", "pubmatic.com", "rubiconproject.com",
        "youtube.com/api/stats/ads", "youtube.com/pagead/", "youtube.com/ptracking",
        "youtube.com/get_midroll_info", "googlevideo.com/initplayback?source=youtube&oad",
        "s0.2mdn.net", "static.doubleclick.net", "adclick.g.doubleclick.net"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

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
        createNewTab(switchTo = true)
        setupTopAndHomeControls()
        setupBottomBar()
        applyTheme()
        applyGamingMode(showToast = false)
        renderPinnedGrid()
        updateStatusCard()
        startLionAnimation()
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

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
    }

    private fun currentTab(): BrowserTab {
        if (tabs.isEmpty()) createNewTab(switchTo = true)
        if (activeTabIndex !in tabs.indices) activeTabIndex = 0
        return tabs[activeTabIndex]
    }

    private fun createNewTab(url: String? = null, switchTo: Boolean = true): BrowserTab {
        val wv = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            visibility = View.GONE
        }
        val tab = BrowserTab(webView = wv)
        configureWebView(tab)
        tabContainer.addView(wv)
        tabs.add(tab)
        updateTabCounter()

        if (switchTo) {
            switchToTab(tabs.lastIndex)
        }
        if (!url.isNullOrBlank()) {
            navigateTo(url)
        }
        return tab
    }

    private fun switchToTab(index: Int) {
        if (index !in tabs.indices) return
        activeTabIndex = index
        val active = tabs[index]

        tabs.forEachIndexed { i, t ->
            t.webView.visibility = if (i == index && !t.isHome) View.VISIBLE else View.GONE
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
    }

    private fun closeTab(index: Int) {
        if (index !in tabs.indices) return
        val removed = tabs.removeAt(index)
        tabContainer.removeView(removed.webView)
        removed.webView.destroy()

        if (tabs.isEmpty()) {
            createNewTab(switchTo = true)
        } else {
            val nextIdx = (index - 1).coerceIn(0, tabs.lastIndex)
            switchToTab(nextIdx)
        }
    }

    private fun closeAllTabs() {
        tabs.forEach {
            tabContainer.removeView(it.webView)
            it.webView.destroy()
        }
        tabs.clear()
        createNewTab(switchTo = true)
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
            tvGamingBadge.text = "🎮 Gaming: AN"
            tvGamingBadge.setTextColor(getAccentColor())
        } else {
            tvGamingBadge.text = "🎮 Gaming: AUS"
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
                                video.currentTime = video.duration;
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

        if (hideShortsEnabled && url.contains("youtube.com")) {
            sb.append("""
                const shortsCss = document.getElementById('lion-shorts-css') || document.createElement('style');
                shortsCss.id = 'lion-shorts-css';
                shortsCss.innerHTML = `
                    ytm-reel-shelf-renderer, ytd-reel-shelf-renderer,
                    ytm-rich-section-renderer:has(a[href*="/shorts"]),
                    ytd-rich-section-renderer:has(a[href*="/shorts"]),
                    ytm-pivot-bar-item-renderer:has(.pivot-shorts),
                    ytm-pivot-bar-item-renderer:nth-child(2),
                    a[href*="/shorts"] {
                        display: none !important;
                    }
                `;
                if (!shortsCss.parentNode) document.head.appendChild(shortsCss);

                if (!window.lionShortsObserver) {
                    const hideShortsDom = () => {
                        document.querySelectorAll('ytm-reel-shelf-renderer, ytd-reel-shelf-renderer, ytm-pivot-bar-item-renderer').forEach(el => {
                            if (el.innerText && el.innerText.toLowerCase().includes('shorts')) {
                                el.style.display = 'none';
                            }
                        });
                    };
                    window.lionShortsObserver = new MutationObserver(hideShortsDom);
                    window.lionShortsObserver.observe(document.documentElement, { childList: true, subtree: true });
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
        }

        wv.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                if (!adBlockEnabled) return super.shouldInterceptRequest(view, request)
                val url = request?.url?.toString()?.lowercase() ?: return null
                if (adHosts.any { url.contains(it) }) {
                    blockedCount++
                    runOnUiThread { updateStatusCard() }
                    return WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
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

    private fun showTabSwitcherSheet() {
        val dialog = Dialog(this)
        val accent = getAccentColor()

        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 26, 36, 36)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#141824"))
                cornerRadii = floatArrayOf(48f, 48f, 48f, 48f, 0f, 0f, 0f, 0f)
            }
        }

        val handle = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(96, 10).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = 22
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#4A5568"))
                cornerRadius = 10f
            }
        }
        sheet.addView(handle)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 0, 4, 20)
        }
        val title = TextView(this).apply {
            text = "🦁 Geöffnete Tabs (${tabs.size})"
            setTextColor(accent)
            textSize = 17f
            setTypeface(null, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnCloseAll = TextView(this).apply {
            text = "Alle schließen"
            setTextColor(Color.parseColor("#FF5964"))
            textSize = 12f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(24, 12, 24, 12)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#222736"))
                cornerRadius = 24f
            }
            setOnClickListener {
                dialog.dismiss()
                closeAllTabs()
            }
        }
        header.addView(title)
        header.addView(btnCloseAll)
        sheet.addView(header)

        val listScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val listLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        tabs.forEachIndexed { idx, tab ->
            val isSelected = idx == activeTabIndex
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(28, 22, 20, 22)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 16 }
                background = GradientDrawable().apply {
                    setColor(if (isSelected) Color.parseColor("#22293A") else Color.parseColor("#1B202E"))
                    cornerRadius = 28f
                    if (isSelected) {
                        setStroke(3, accent)
                    }
                }
                setOnClickListener {
                    dialog.dismiss()
                    switchToTab(idx)
                }
            }

            val icon = TextView(this).apply {
                text = if (tab.isHome) "🏠" else "🌐"
                textSize = 20f
                setPadding(0, 0, 22, 0)
            }

            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val tvTitle = TextView(this).apply {
                text = if (tab.isHome) "Startseite (The Lion King)" else tab.title
                setTextColor(if (isSelected) accent else Color.WHITE)
                textSize = 14f
                setTypeface(null, android.graphics.Typeface.BOLD)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val tvSub = TextView(this).apply {
                text = if (tab.isHome) "Xbox • YouTube • GitHub" else tab.url
                setTextColor(Color.parseColor("#8A96B2"))
                textSize = 11f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            textCol.addView(tvTitle)
            textCol.addView(tvSub)

            val btnClose = TextView(this).apply {
                text = "✕"
                setTextColor(Color.parseColor("#CBD5E1"))
                textSize = 16f
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(76, 76)
                setOnClickListener {
                    dialog.dismiss()
                    closeTab(idx)
                }
            }

            card.addView(icon)
            card.addView(textCol)
            card.addView(btnClose)
            listLayout.addView(card)
        }

        listScroll.addView(listLayout)
        sheet.addView(listScroll)

        val btnNewTab = TextView(this).apply {
            text = "＋  Neuer Tab"
            setTextColor(Color.parseColor("#0B0D12"))
            textSize = 15f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, 26, 0, 26)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 14 }
            background = GradientDrawable().apply {
                setColor(accent)
                cornerRadius = 32f
            }
            setOnClickListener {
                dialog.dismiss()
                createNewTab(switchTo = true)
            }
        }
        sheet.addView(btnNewTab)

        dialog.setContentView(sheet)
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setGravity(Gravity.BOTTOM)
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
        }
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
            text = "🦁 The Lion King • Schnellmenü"
            setTextColor(getAccentColor())
            textSize = 16f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(8, 0, 8, 24)
        }
        sheet.addView(titleView)

        val grid = GridLayout(this).apply {
            columnCount = 3
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        data class MenuTile(val icon: String, val label: String, val action: () -> Unit)
        val tiles = listOf(
            MenuTile("➕", "Neuer Tab") { dialog.dismiss(); createNewTab(switchTo = true) },
            MenuTile("🎨", "Farben") { dialog.dismiss(); showColorPickerDialog() },
            MenuTile("🎮", if (gamingModeEnabled) "Gaming AN" else "Gaming AUS") {
                gamingModeEnabled = !gamingModeEnabled
                saveSettings()
                applyGamingMode(showToast = true)
                dialog.dismiss()
            },
            MenuTile("🛡️", "Adblocker") { dialog.dismiss(); showExtensionsDialog() },
            MenuTile("🔵", "Bluetooth") { dialog.dismiss(); openBluetoothSettings() },
            MenuTile("🖥️", if (desktopModeEnabled) "Mobil-Seite" else "Desktop-Seite") {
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
                dialog.dismiss()
            },
            MenuTile("🔄", "Neu laden") {
                val tab = currentTab()
                if (!tab.isHome) tab.webView.reload()
                dialog.dismiss()
            },
            MenuTile("⭐", "Startseite Reset") {
                getSharedPreferences("lion_prefs", Context.MODE_PRIVATE).edit().remove("pinned_pages").apply()
                renderPinnedGrid()
                Toast.makeText(this, "Xbox, YouTube & GitHub wiederhergestellt", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            },
            MenuTile("🧹", "Cache leeren") {
                tabs.forEach { it.webView.clearCache(true) }
                blockedCount = 0
                updateStatusCard()
                Toast.makeText(this, "Cache geleert (Logins bleiben erhalten)", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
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
            val tvIcon = TextView(this).apply {
                text = tile.icon
                textSize = 24f
                gravity = Gravity.CENTER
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
        val query = rawInput.trim()
        if (query.isEmpty()) return

        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(etUrl.windowToken, 0)

        val finalUrl = when {
            query.startsWith("http://") || query.startsWith("https://") -> query
            query.contains(".") && !query.contains(" ") -> "https://$query"
            else -> "https://duckduckgo.com/?q=${java.net.URLEncoder.encode(query, "UTF-8")}"
        }

        val tab = currentTab()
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
        val statusText = if (adBlockEnabled) "🛡️ $blockedCount Ads & Tracker blockiert" else "🛡️ Adblocker pausiert"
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
        defaults.put(JSONObject().put("title", "Xbox Cloud").put("icon", "🎮").put("url", "https://www.xbox.com/de-DE/play"))
        defaults.put(JSONObject().put("title", "YouTube").put("icon", "▶️").put("url", "https://m.youtube.com"))
        defaults.put(JSONObject().put("title", "GitHub").put("icon", "🐙").put("url", "https://github.com"))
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
            updated.put(JSONObject().put("title", title.take(14)).put("icon", "🌐").put("url", url))
            Toast.makeText(this, "Seite angeheftet ★", Toast.LENGTH_SHORT).show()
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

            val box = TextView(this).apply {
                text = icon
                textSize = 26f
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(150, 150)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#181D2B"))
                    cornerRadius = 36f
                    setStroke(2, Color.argb(90, Color.red(accent), Color.green(accent), Color.blue(accent)))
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
            val icon = obj.optString("icon", "🌐")
            addTile(icon, title, i,
                onClick = { navigateTo(url) },
                onLongClick = { togglePin(title, url) }
            )
        }

        addTile("➕", "Hinzufügen", arr.length(), onClick = { showAddPinDialog() })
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
}

    private fun injectPageScripts(webView: WebView, url: String?) {
        if (url.isNullOrBlank()) return
        val js = "(function(){" +
            (if (adBlockEnabled) "const s=document.getElementById('l-ad')||document.createElement('style');s.id='l-ad';s.innerHTML='ytm-promoted-sparkles-web-renderer,ytm-promoted-video-renderer,ytd-display-ad-renderer,#player-ads,.ytp-ad-module,.ytp-ad-overlay-container,ytm-ad-slot-renderer,ytd-ad-slot-renderer,[class*=\"ad-container\"],[id*=\"google_ads\"]{display:none!important}';if(!s.parentNode)document.head.appendChild(s);if(!window.lAd){window.lAd=setInterval(()=>{const b=document.querySelector('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button');if(b)b.click();const p=document.querySelector('.html5-video-player');const v=document.querySelector('video');if(p&&p.classList.contains('ad-showing')&&v){v.muted=true;if(isFinite(v.duration)&&v.duration>0)v.currentTime=v.duration;}},300);}" else "") +
            (if (hideShortsEnabled && url.contains("youtube.com")) "const sh=document.getElementById('l-sh')||document.createElement('style');sh.id='l-sh';sh.innerHTML='ytm-reel-shelf-renderer,ytd-reel-shelf-renderer,ytm-pivot-bar-item-renderer:has(.pivot-shorts),a[href*=\"/shorts\"]{display:none!important}';if(!sh.parentNode)document.head.appendChild(sh);" else "") +
            "})();"
        webView.evaluateJavascript(js, null)
    }

    private fun configureWebView(tab: BrowserTab) {
        val wv = tab.webView
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(wv, true)
        }
        wv.settings.apply {
            javaScriptEnabled = true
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
        if (gamingModeEnabled) wv.setLayerType(View.LAYER_TYPE_HARDWARE, null)

        wv.webChromeClient = object : WebChromeClient() {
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
        }

        wv.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                if (!adBlockEnabled) return super.shouldInterceptRequest(view, request)
                val url = request?.url?.toString()?.lowercase() ?: return null
                if (adHosts.any { url.contains(it) }) {
                    blockedCount++
                    runOnUiThread { updateStatusCard() }
                    return WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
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
                if (currentTab().id == tab.id) updatePinStar(url)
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
            if (actionId == EditorInfo.IME_ACTION_GO || (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)) {
                navigateTo(etUrl.text.toString())
                true
            } else false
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
            if (!tab.isHome && tab.webView.canGoBack()) tab.webView.goBack() else if (!tab.isHome) showHome()
        }
        findViewById<ImageButton>(R.id.btnNavForward).setOnClickListener {
            bounceView(it)
            val tab = currentTab()
            if (!tab.isHome && tab.webView.canGoForward()) tab.webView.goForward()
        }
        btnNavHome.setOnClickListener { bounceView(it); showHome() }
        findViewById<FrameLayout>(R.id.btnTabs).setOnClickListener { bounceView(it); showTabSwitcherSheet() }
        findViewById<ImageButton>(R.id.btnNavMenu).setOnClickListener { bounceView(it); showEdgeBottomMenu() }
    }

    private fun showTabSwitcherSheet() {
        val dialog = Dialog(this)
        val accent = getAccentColor()
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 26, 36, 36)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#141824"))
                cornerRadii = floatArrayOf(48f, 48f, 48f, 48f, 0f, 0f, 0f, 0f)
            }
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 0, 4, 20)
        }
        header.addView(TextView(this).apply {
            text = "🦁 Geöffnete Tabs (${tabs.size})"
            setTextColor(accent)
            textSize = 17f
            setTypeface(null, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(TextView(this).apply {
            text = "Alle schließen"
            setTextColor(Color.parseColor("#FF5964"))
            textSize = 12f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(24, 12, 24, 12)
            background = GradientDrawable().apply { setColor(Color.parseColor("#222736")); cornerRadius = 24f }
            setOnClickListener { dialog.dismiss(); closeAllTabs() }
        })
        sheet.addView(header)

        val listLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tabs.forEachIndexed { idx, tab ->
            val isSelected = idx == activeTabIndex
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(28, 22, 20, 22)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 16 }
                background = GradientDrawable().apply {
                    setColor(if (isSelected) Color.parseColor("#22293A") else Color.parseColor("#1B202E"))
                    cornerRadius = 28f
                    if (isSelected) setStroke(3, accent)
                }
                setOnClickListener { dialog.dismiss(); switchToTab(idx) }
            }
            card.addView(TextView(this).apply { text = if (tab.isHome) "🏠" else "🌐"; textSize = 20f; setPadding(0, 0, 22, 0) })
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
            col.addView(TextView(this).apply {
                text = if (tab.isHome) "Startseite (The Lion King)" else tab.title
                setTextColor(if (isSelected) accent else Color.WHITE)
                textSize = 14f; setTypeface(null, android.graphics.Typeface.BOLD); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            })
            col.addView(TextView(this).apply {
                text = if (tab.isHome) "Xbox • YouTube • GitHub" else tab.url
                setTextColor(Color.parseColor("#8A96B2")); textSize = 11f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            })
            card.addView(col)
            card.addView(TextView(this).apply {
                text = "✕"; setTextColor(Color.parseColor("#CBD5E1")); textSize = 16f; gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(76, 76)
                setOnClickListener { dialog.dismiss(); closeTab(idx) }
            })
            listLayout.addView(card)
        }
        sheet.addView(ScrollView(this).apply { addView(listLayout) })

        sheet.addView(TextView(this).apply {
            text = "＋  Neuer Tab"
            setTextColor(Color.parseColor("#0B0D12")); textSize = 15f; setTypeface(null, android.graphics.Typeface.BOLD); gravity = Gravity.CENTER
            setPadding(0, 26, 0, 26)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 14 }
            background = GradientDrawable().apply { setColor(accent); cornerRadius = 32f }
            setOnClickListener { dialog.dismiss(); createNewTab(switchTo = true) }
        })
        dialog.setContentView(sheet)
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setGravity(Gravity.BOTTOM)
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
        }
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
        sheet.addView(TextView(this).apply {
            text = "🦁 The Lion King • Schnellmenü"
            setTextColor(getAccentColor()); textSize = 16f; setTypeface(null, android.graphics.Typeface.BOLD); setPadding(8, 0, 8, 24)
        })
        val grid = GridLayout(this).apply { columnCount = 3 }
        val tiles = listOf(
            Triple("➕", "Neuer Tab") { dialog.dismiss(); createNewTab(switchTo = true) },
            Triple("🎨", "Farben") { dialog.dismiss(); showColorPickerDialog() },
            Triple("🎮", if (gamingModeEnabled) "Gaming AN" else "Gaming AUS") { gamingModeEnabled = !gamingModeEnabled; saveSettings(); applyGamingMode(true); dialog.dismiss() },
            Triple("🛡️", "Adblocker") { dialog.dismiss(); showExtensionsDialog() },
            Triple("🔵", "Bluetooth") { dialog.dismiss(); openBluetoothSettings() },
            Triple("🖥️", if (desktopModeEnabled) "Mobil-Seite" else "Desktop-Seite") {
                desktopModeEnabled = !desktopModeEnabled
                val ua = if (desktopModeEnabled) "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36" else WebSettings.getDefaultUserAgent(this).replace("; wv", "")
                tabs.forEach { it.webView.settings.userAgentString = ua }
                if (!currentTab().isHome) currentTab().webView.reload()
                dialog.dismiss()
            },
            Triple("🔄", "Neu laden") { if (!currentTab().isHome) currentTab().webView.reload(); dialog.dismiss() },
            Triple("⭐", "Startseite Reset") { getSharedPreferences("lion_prefs", Context.MODE_PRIVATE).edit().remove("pinned_pages").apply(); renderPinnedGrid(); dialog.dismiss() },
            Triple("🧹", "Cache leeren") { tabs.forEach { it.webView.clearCache(true) }; blockedCount = 0; updateStatusCard(); dialog.dismiss() }
        )
        for ((icon, label, action) in tiles) {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(12, 24, 12, 24)
                background = GradientDrawable().apply { setColor(Color.parseColor("#222736")); cornerRadius = 28f }
                layoutParams = GridLayout.LayoutParams().apply { width = 0; columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f); setMargins(10, 10, 10, 10) }
                setOnClickListener { action() }
            }
            cell.addView(TextView(this).apply { text = icon; textSize = 24f; gravity = Gravity.CENTER })
            cell.addView(TextView(this).apply { text = label; setTextColor(Color.WHITE); textSize = 12f; gravity = Gravity.CENTER; setPadding(0, 8, 0, 0) })
            grid.addView(cell)
        }
        sheet.addView(grid)
        dialog.setContentView(sheet)
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent); setGravity(Gravity.BOTTOM)
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
        }
        dialog.show()
    }

    private fun showColorPickerDialog() {
        val names = arrayOf("🦁 Löwen-Gold", "🌊 Königs-Blau", "🌿 Smaragd-Grün", "🔥 Rubin-Rot")
        val keys = arrayOf("gold", "blue", "green", "red")
        AlertDialog.Builder(this).setTitle("Design-Farbe wählen")
            .setSingleChoiceItems(names, keys.indexOf(currentTheme).coerceAtLeast(0)) { d, w ->
                currentTheme = keys[w]; saveSettings(); applyTheme(); d.dismiss()
            }.setNegativeButton("Abbrechen", null).show()
    }

    private fun showExtensionsDialog() {
        val labels = arrayOf("Werbung & YouTube-Ads blockieren", "YouTube Shorts ausblenden")
        val checked = booleanArrayOf(adBlockEnabled, hideShortsEnabled)
        AlertDialog.Builder(this).setTitle("Erweiterungen")
            .setMultiChoiceItems(labels, checked) { _, w, c -> if (w == 0) adBlockEnabled = c else hideShortsEnabled = c }
            .setPositiveButton("Speichern") { _, _ -> saveSettings(); updateStatusCard(); if (!currentTab().isHome) currentTab().webView.reload() }
            .setNegativeButton("Abbrechen", null).show()
    }

    private fun navigateTo(rawInput: String) {
        val query = rawInput.trim()
        if (query.isEmpty()) return
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(etUrl.windowToken, 0)
        val finalUrl = when {
            query.startsWith("http://") || query.startsWith("https://") -> query
            query.contains(".") && !query.contains(" ") -> "https://$query"
            else -> "https://duckduckgo.com/?q=${java.net.URLEncoder.encode(query, "UTF-8")}"
        }
        val tab = currentTab()
        tab.isHome = false; tab.url = finalUrl
        homeScrollView.visibility = View.GONE; tabContainer.visibility = View.VISIBLE
        tab.webView.visibility = View.VISIBLE; tab.webView.loadUrl(finalUrl)
    }

    private fun showHome() {
        val tab = currentTab()
        tab.isHome = true; tab.webView.visibility = View.GONE; tabContainer.visibility = View.GONE
        progressBar.visibility = View.GONE; homeScrollView.visibility = View.VISIBLE
        playEntranceAnimation(); etUrl.setText(""); btnPinPage.setImageResource(android.R.drawable.btn_star_big_off)
        renderPinnedGrid(); updateStatusCard()
    }

    private fun updateStatusCard() {
        tvCardHeading.text = if (adBlockEnabled) "🛡️ $blockedCount Ads & Tracker blockiert" else "🛡️ Adblocker pausiert"
        tvCardSubtext.text = if (hideShortsEnabled) "YouTube-Ads & Shorts dauerhaft gefiltert" else "YouTube-Ads gefiltert • Shorts sichtbar"
    }

    private fun getPinnedArray(): JSONArray {
        val prefs = getSharedPreferences("lion_prefs", Context.MODE_PRIVATE)
        val raw = prefs.getString("pinned_pages", null)
        if (raw != null && prefs.getBoolean("migrated_v06", false)) return JSONArray(raw)
        val defaults = JSONArray().apply {
            put(JSONObject().put("title", "Xbox Cloud").put("icon", "🎮").put("url", "https://www.xbox.com/de-DE/play"))
            put(JSONObject().put("title", "YouTube").put("icon", "▶️").put("url", "https://m.youtube.com"))
            put(JSONObject().put("title", "GitHub").put("icon", "🐙").put("url", "https://github.com"))
        }
        prefs.edit().putString("pinned_pages", defaults.toString()).putBoolean("migrated_v06", true).apply()
        return defaults
    }

    private fun togglePin(title: String, url: String) {
        val arr = getPinnedArray(); val updated = JSONArray(); var removed = false
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            if (item.getString("url") == url) removed = true else updated.put(item)
        }
        if (!removed) updated.put(JSONObject().put("title", title.take(14)).put("icon", "🌐").put("url", url))
        getSharedPreferences("lion_prefs", Context.MODE_PRIVATE).edit().putString("pinned_pages", updated.toString()).apply()
        updatePinStar(url); renderPinnedGrid()
    }

    private fun updatePinStar(url: String?) {
        val arr = getPinnedArray(); var pinned = false
        if (!url.isNullOrBlank()) for (i in 0 until arr.length()) if (arr.getJSONObject(i).getString("url") == url) pinned = true
        btnPinPage.setImageResource(if (pinned) android.R.drawable.btn_star_big_on else android.R.drawable.btn_star_big_off)
    }

    private fun showAddPinDialog() {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 24, 48, 8) }
        val inputTitle = EditText(this).apply { hint = "Name (z. B. Need for Fun)" }
        val inputUrl = EditText(this).apply { hint = "Adresse (z. B. poki.com)" }
        layout.addView(inputTitle); layout.addView(inputUrl)
        AlertDialog.Builder(this).setTitle("Seite hinzufügen").setView(layout)
            .setPositiveButton("Speichern") { _, _ ->
                val rawUrl = inputUrl.text.toString().trim()
                if (rawUrl.isNotEmpty()) togglePin(inputTitle.text.toString().trim().ifEmpty { rawUrl }, if (rawUrl.startsWith("http")) rawUrl else "https://$rawUrl")
            }.setNegativeButton("Abbrechen", null).show()
    }

    private fun renderPinnedGrid() {
        pinnedGrid.removeAllViews()
        val arr = getPinnedArray(); val accent = getAccentColor()
        fun addTile(icon: String, title: String, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
            val w = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                layoutParams = GridLayout.LayoutParams().apply { width = 0; columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f); setMargins(8, 12, 8, 12) }
                setOnClickListener { bounceView(this); onClick() }
                if (onLongClick != null) setOnLongClickListener { onLongClick(); true }
            }
            w.addView(TextView(this).apply {
                text = icon; textSize = 26f; gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(150, 150)
                background = GradientDrawable().apply { setColor(Color.parseColor("#181D2B")); cornerRadius = 36f; setStroke(2, Color.argb(90, Color.red(accent), Color.green(accent), Color.blue(accent))) }
            })
            w.addView(TextView(this).apply { text = title; setTextColor(Color.WHITE); textSize = 12f; gravity = Gravity.CENTER; maxLines = 1; setPadding(0, 12, 0, 0) })
            pinnedGrid.addView(w)
        }
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            addTile(o.optString("icon", "🌐"), o.getString("title"), { navigateTo(o.getString("url")) }, { togglePin(o.getString("title"), o.getString("url")) })
        }
        addTile("➕", "Hinzufügen", { showAddPinDialog() })
    }

    private fun loadSettings() {
        val p = getSharedPreferences("lion_prefs", Context.MODE_PRIVATE)
        adBlockEnabled = p.getBoolean("adblock", true); hideShortsEnabled = p.getBoolean("hideshorts", true)
        gamingModeEnabled = p.getBoolean("gaming", false); currentTheme = p.getString("theme", "gold") ?: "gold"
    }

    private fun saveSettings() {
        getSharedPreferences("lion_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean("adblock", adBlockEnabled).putBoolean("hideshorts", hideShortsEnabled)
            .putBoolean("gaming", gamingModeEnabled).putString("theme", currentTheme).apply()
    }
}
