package com.example.minibrowser

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.AlertDialog
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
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

    private lateinit var etUrl: EditText
    private lateinit var btnPinPage: ImageButton
    private lateinit var homeScrollView: ScrollView
    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar
    private lateinit var tvLionEmoji: TextView
    private lateinit var tvCardHeading: TextView
    private lateinit var tvCardSubtext: TextView
    private lateinit var pinnedContainer: LinearLayout
    private lateinit var tvTabCount: TextView

    private var lionPulseAnimator: ObjectAnimator? = null
    private var adBlockEnabled = true
    private var hideShortsEnabled = true
    private var blockedCount = 0

    private val adHosts = listOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "adservice.google", "pagead2.googlesyndication", "amazon-adsystem.com",
        "taboola.com", "outbrain.com", "adnxs.com", "criteo.com",
        "scorecardresearch.com", "moatads.com", "pubmatic.com", "rubiconproject.com",
        "youtube.com/api/stats/ads", "youtube.com/pagead/", "youtube.com/ptracking",
        "youtube.com/get_midroll_info", "googlevideo.com/initplayback?source=youtube&oad",
        "s0.2mdn.net", "static.doubleclick.net"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        etUrl = findViewById(R.id.etUrl)
        btnPinPage = findViewById(R.id.btnPinPage)
        homeScrollView = findViewById(R.id.homeScrollView)
        webView = findViewById(R.id.webView)
        progressBar = findViewById(R.id.progressBar)
        tvLionEmoji = findViewById(R.id.tvLionEmoji)
        tvCardHeading = findViewById(R.id.tvCardHeading)
        tvCardSubtext = findViewById(R.id.tvCardSubtext)
        pinnedContainer = findViewById(R.id.pinnedContainer)
        tvTabCount = findViewById(R.id.tvTabCount)

        loadSettings()
        setupWebView()
        setupTopBar()
        setupBottomBar()
        renderPinnedPages()
        updateStatusCard()
        startLionAnimation()
        playEntranceAnimation()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.visibility == View.VISIBLE && webView.canGoBack()) {
                    webView.goBack()
                } else if (webView.visibility == View.VISIBLE) {
                    showHome()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    private fun startLionAnimation() {
        lionPulseAnimator?.cancel()
        val scaleX = PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.09f)
        val scaleY = PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.09f)
        val floatY = PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, 0f, -10f)
        lionPulseAnimator = ObjectAnimator.ofPropertyValuesHolder(tvLionEmoji, scaleX, scaleY, floatY).apply {
            duration = 1800
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    private fun playEntranceAnimation() {
        homeScrollView.alpha = 0f
        homeScrollView.translationY = 50f
        homeScrollView.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(450)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun bounceView(view: View) {
        view.animate()
            .scaleX(0.84f)
            .scaleY(0.84f)
            .setDuration(80)
            .withEndAction {
                view.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(140)
                    .setInterpolator(OvershootInterpolator())
                    .start()
            }
            .start()
    }

    private fun injectPageScripts(url: String?) {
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
                    [class*="ad-container"], [id*="google_ads"], iframe[src*="doubleclick"] {
                        display: none !important;
                    }
                `;
                if (!adCss.parentNode) document.head.appendChild(adCss);

                if (!window.lionAdInterval) {
                    window.lionAdInterval = setInterval(() => {
                        const player = document.querySelector('.html5-video-player');
                        const video = document.querySelector('video');
                        const skipBtn = document.querySelector('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button');
                        if (skipBtn) skipBtn.click();
                        if (player && player.classList.contains('ad-showing') && video) {
                            video.muted = true;
                            if (isFinite(video.duration) && video.duration > 0) {
                                video.currentTime = video.duration;
                            } else {
                                video.playbackRate = 16.0;
                            }
                        }
                    }, 350);
                }
            """.trimIndent())
        }

        if (hideShortsEnabled && url.contains("youtube.com")) {
            sb.append("""
                const shortsCss = document.getElementById('lion-shorts-css') || document.createElement('style');
                shortsCss.id = 'lion-shorts-css';
                shortsCss.innerHTML = 'ytm-reel-shelf-renderer, ytd-reel-shelf-renderer, ytm-pivot-bar-item-renderer:has(.pivot-shorts), a[href*="/shorts"] { display: none !important; }';
                if (!shortsCss.parentNode) document.head.appendChild(shortsCss);
            """.trimIndent())
        }

        sb.append("})();")
        webView.evaluateJavascript(sb.toString(), null)
    }

    private fun setupWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            userAgentString = userAgentString.replace("; wv", "")
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progressBar.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                progressBar.progress = newProgress
                if (newProgress >= 40) injectPageScripts(view?.url)
            }
        }

        webView.webViewClient = object : WebViewClient() {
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
                etUrl.setText(url ?: "")
                updatePinStar(url)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                updatePinStar(url)
                injectPageScripts(url)
            }
        }
    }

    private fun setupTopBar() {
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
            val currentUrl = webView.url
            if (webView.visibility != View.VISIBLE || currentUrl.isNullOrBlank()) {
                Toast.makeText(this, "Öffne zuerst eine Webseite zum Anheften", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            togglePin(webView.title ?: currentUrl, currentUrl)
        }

        findViewById<TextView>(R.id.tvAddCustomPin).setOnClickListener {
            bounceView(it)
            showAddPinDialog()
        }
    }

    private fun setupBottomBar() {
        findViewById<ImageButton>(R.id.btnNavBack).setOnClickListener {
            bounceView(it)
            if (webView.visibility == View.VISIBLE && webView.canGoBack()) {
                webView.goBack()
            } else if (webView.visibility == View.VISIBLE) {
                showHome()
            }
        }

        findViewById<ImageButton>(R.id.btnNavForward).setOnClickListener {
            bounceView(it)
            if (webView.visibility == View.VISIBLE && webView.canGoForward()) {
                webView.goForward()
            }
        }

        findViewById<ImageButton>(R.id.btnNavHome).setOnClickListener {
            bounceView(it)
            showHome()
        }

        findViewById<FrameLayout>(R.id.btnTabs).setOnClickListener {
            bounceView(it)
            val currentTitle = if (webView.visibility == View.VISIBLE) (webView.title ?: webView.url ?: "Aktiver Tab") else "Startseite (The Lion King)"
            AlertDialog.Builder(this)
                .setTitle("Geöffnete Tabs (1)")
                .setItems(arrayOf("🦁 $currentTitle", "+ Neuer Tab (Startseite)")) { _, which ->
                    if (which == 1) showHome()
                }
                .show()
        }

        findViewById<ImageButton>(R.id.btnNavMenu).setOnClickListener {
            bounceView(it)
            showMainMenu()
        }
    }

    private fun showMainMenu() {
        val items = arrayOf(
            "🛡️ Erweiterungen & Adblocker",
            "🔄 Aktuelle Seite neu laden",
            "🧹 Cache & Verlauf leeren"
        )
        AlertDialog.Builder(this)
            .setTitle("The Lion King • Menü")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> showExtensionsDialog()
                    1 -> if (webView.visibility == View.VISIBLE) webView.reload()
                    2 -> {
                        webView.clearCache(true)
                        webView.clearHistory()
                        blockedCount = 0
                        updateStatusCard()
                        Toast.makeText(this, "Cache & Verlauf geleert", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .show()
    }

    private fun showExtensionsDialog() {
        val labels = arrayOf(
            "Werbung & YouTube-Ads blockieren",
            "YouTube Shorts ausblenden"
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
                if (webView.visibility == View.VISIBLE) webView.reload()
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

        if (webView.visibility != View.VISIBLE) {
            webView.alpha = 0f
            webView.scaleX = 0.96f
            webView.scaleY = 0.96f
            webView.visibility = View.VISIBLE
            webView.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(280)
                .setInterpolator(DecelerateInterpolator())
                .start()
            homeScrollView.visibility = View.GONE
        }
        webView.loadUrl(finalUrl)
    }

    private fun showHome() {
        if (homeScrollView.visibility != View.VISIBLE) {
            webView.visibility = View.GONE
            progressBar.visibility = View.GONE
            homeScrollView.visibility = View.VISIBLE
            playEntranceAnimation()
        }
        etUrl.setText("")
        btnPinPage.setImageResource(android.R.drawable.btn_star_big_off)
        renderPinnedPages()
        updateStatusCard()
    }

    private fun updateStatusCard() {
        val statusText = if (adBlockEnabled) "Adblocker aktiv • $blockedCount blockiert" else "Adblocker pausiert"
        val subText = if (hideShortsEnabled) "YouTube-Werbung & Shorts blockiert" else "YouTube-Ads blockiert • Shorts sichtbar"
        tvCardHeading.text = statusText
        tvCardSubtext.text = subText
    }

    private fun getPinnedArray(): JSONArray {
        val prefs = getSharedPreferences("lion_prefs", Context.MODE_PRIVATE)
        val raw = prefs.getString("pinned_pages", null)
        if (raw != null) return JSONArray(raw)

        val defaults = JSONArray()
        defaults.put(JSONObject().put("title", "DuckDuckGo Suche").put("url", "https://duckduckgo.com"))
        defaults.put(JSONObject().put("title", "YouTube (ohne Ads & Shorts)").put("url", "https://m.youtube.com"))
        defaults.put(JSONObject().put("title", "Wikipedia").put("url", "https://de.m.wikipedia.org"))
        prefs.edit().putString("pinned_pages", defaults.toString()).apply()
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
            updated.put(JSONObject().put("title", title.take(32)).put("url", url))
            Toast.makeText(this, "Seite angeheftet ★", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Von Startseite entfernt", Toast.LENGTH_SHORT).show()
        }
        savePinnedArray(updated)
        updatePinStar(url)
        renderPinnedPages()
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
        val inputTitle = EditText(this).apply { hint = "Name (z. B. Nachrichten)" }
        val inputUrl = EditText(this).apply { hint = "Adresse (z. B. tagesschau.de)" }
        layout.addView(inputTitle)
        layout.addView(inputUrl)

        AlertDialog.Builder(this)
            .setTitle("Seite anheften")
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

    private fun renderPinnedPages() {
        pinnedContainer.removeAllViews()
        val arr = getPinnedArray()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val title = obj.getString("title")
            val url = obj.getString("url")

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.card_bg)
                setPadding(36, 28, 36, 28)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = 20
                layoutParams = lp
                alpha = 0f
                translationY = 30f
                animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay((i * 75).toLong())
                    .setDuration(320)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
                setOnClickListener {
                    bounceView(this)
                    navigateTo(url)
                }
                setOnLongClickListener {
                    togglePin(title, url)
                    true
                }
            }

            val tvTitle = TextView(this).apply {
                text = title
                setTextColor(0xFFFFD166.toInt())
                textSize = 15f
                setTypeface(null, android.graphics.Typeface.BOLD)
            }
            val tvSub = TextView(this).apply {
                text = url
                setTextColor(0xFF9AA6C4.toInt())
                textSize = 12f
            }

            row.addView(tvTitle)
            row.addView(tvSub)
            pinnedContainer.addView(row)
        }
    }

    private fun loadSettings() {
        val prefs = getSharedPreferences("lion_prefs", Context.MODE_PRIVATE)
        adBlockEnabled = prefs.getBoolean("adblock", true)
        hideShortsEnabled = prefs.getBoolean("hideshorts", true)
    }

    private fun saveSettings() {
        getSharedPreferences("lion_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("adblock", adBlockEnabled)
            .putBoolean("hideshorts", hideShortsEnabled)
            .apply()
    }
}
