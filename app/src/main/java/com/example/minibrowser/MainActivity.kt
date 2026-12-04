package com.example.minibrowser

import android.app.AlertDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.*
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    data class BrowserTab(var title: String = "Startseite", var url: String = "", var isHome: Boolean = true)
    data class PinnedSite(val title: String, val url: String)

    private lateinit var etUrl: EditText
    private lateinit var webView: WebView
    private lateinit var homeScrollView: ScrollView
    private lateinit var progressBar: ProgressBar
    private lateinit var tvCardHeading: TextView
    private lateinit var tvCardSubtext: TextView
    private lateinit var tvExtensionSummary: TextView
    private lateinit var tvTabCount: TextView
    private lateinit var pinnedContainer: LinearLayout
    private lateinit var btnPinPage: ImageButton

    private val blockedDomains = ConcurrentHashMap.newKeySet<String>()
    private var blockedAdsCount = 0
    private var adblockEnabled = true
    private var blockYoutubeShorts = true
    private var desktopMode = false

    private val tabs = mutableListOf(BrowserTab())
    private var currentTabIndex = 0
    private val pinnedSites = mutableListOf<PinnedSite>()
    private val prefs by lazy { getSharedPreferences("lion_king_prefs", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        etUrl = findViewById(R.id.etUrl)
        webView = findViewById(R.id.webView)
        homeScrollView = findViewById(R.id.homeScrollView)
        progressBar = findViewById(R.id.progressBar)
        tvCardHeading = findViewById(R.id.tvCardHeading)
        tvCardSubtext = findViewById(R.id.tvCardSubtext)
        tvExtensionSummary = findViewById(R.id.tvExtensionSummary)
        tvTabCount = findViewById(R.id.tvTabCount)
        pinnedContainer = findViewById(R.id.pinnedContainer)
        btnPinPage = findViewById(R.id.btnPinPage)

        loadSettings()
        loadPinnedSites()
        seedDefaultBlocklist()
        loadCachedOrRemoteBlocklists(false)

        setupWebView()
        setupUrlBar()
        setupBottomNavigation()
        setupTopButtons()

        renderPinnedSites()
        updateStatusCard()
        updateTabBadge()
    }

    private fun loadSettings() {
        adblockEnabled = prefs.getBoolean("adblock_enabled", true)
        blockYoutubeShorts = prefs.getBoolean("block_yt_shorts", true)
        desktopMode = prefs.getBoolean("desktop_mode", false)
    }

    private fun saveSettings() {
        prefs.edit()
            .putBoolean("adblock_enabled", adblockEnabled)
            .putBoolean("block_yt_shorts", blockYoutubeShorts)
            .putBoolean("desktop_mode", desktopMode)
            .apply()
    }

    private fun loadPinnedSites() {
        pinnedSites.clear()
        val raw = prefs.getString("pinned_sites", null)
        if (raw == null) {
            pinnedSites.add(PinnedSite("YouTube", "https://m.youtube.com"))
            pinnedSites.add(PinnedSite("Google", "https://www.google.com"))
            pinnedSites.add(PinnedSite("Wikipedia", "https://de.m.wikipedia.org"))
            savePinnedSites()
        } else {
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    pinnedSites.add(PinnedSite(obj.getString("title"), obj.getString("url")))
                }
            } catch (_: Exception) {
                pinnedSites.add(PinnedSite("YouTube", "https://m.youtube.com"))
            }
        }
    }

    private fun savePinnedSites() {
        val arr = JSONArray()
        for (site in pinnedSites) {
            arr.put(JSONObject().put("title", site.title).put("url", site.url))
        }
        prefs.edit().putString("pinned_sites", arr.toString()).apply()
    }

    private fun seedDefaultBlocklist() {
        blockedDomains.addAll(listOf(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "adservice.google.com", "pagead2.googlesyndication.com",
            "google-analytics.com", "googletagmanager.com", "taboola.com",
            "outbrain.com", "criteo.com", "pubmatic.com", "rubiconproject.com",
            "openx.net", "adnxs.com", "ads.youtube.com", "amazon-adsystem.com",
            "scorecardresearch.com", "moatads.com"
        ))
    }

    private fun loadCachedOrRemoteBlocklists(forceDownload: Boolean) {
        val cacheFile = File(filesDir, "lion_hosts_blocklist.txt")
        if (cacheFile.exists() && !forceDownload) {
            thread {
                try {
                    cacheFile.forEachLine { line ->
                        val clean = line.trim().lowercase()
                        if (clean.isNotEmpty() && !clean.startsWith("#")) blockedDomains.add(clean)
                    }
                    runOnUiThread { updateStatusCard() }
                } catch (_: Exception) {}
            }
            if ((System.currentTimeMillis() - cacheFile.lastModified()) / (1000 * 60 * 60) < 48) return
        }

        thread {
            val sources = listOf(
                "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts",
                "https://adguardteam.github.io/AdGuardSDNSFilter/Filters/filter.txt"
            )
            val collected = HashSet<String>()
            for (src in sources) {
                try {
                    val conn = URL(src).openConnection() as HttpURLConnection
                    conn.connectTimeout = 10000
                    conn.readTimeout = 15000
                    conn.inputStream.bufferedReader().useLines { lines ->
                        lines.forEach { raw ->
                            val line = raw.trim()
                            if (line.isEmpty() || line.startsWith("#") || line.startsWith("!")) return@forEach
                            if (line.startsWith("0.0.0.0 ") || line.startsWith("127.0.0.1 ")) {
                                val parts = line.split("\\s+".toRegex())
                                if (parts.size >= 2 && parts[1] != "0.0.0.0" && parts[1] != "localhost") {
                                    collected.add(parts[1].lowercase())
                                }
                            } else if (line.startsWith("||") && line.endsWith("^")) {
                                val domain = line.removePrefix("||").removeSuffix("^").lowercase()
                                if (!domain.contains("/") && !domain.contains("*")) collected.add(domain)
                            }
                        }
                    }
                } catch (_: Exception) {}
            }
            if (collected.isNotEmpty()) {
                blockedDomains.addAll(collected)
                try { cacheFile.writeText(collected.joinToString("\n")) } catch (_: Exception) {}
                runOnUiThread {
                    updateStatusCard()
                    if (forceDownload) {
                        Toast.makeText(this, "Filterlisten aktualisiert (${blockedDomains.size} Domains)", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private fun isDomainBlocked(host: String): Boolean {
        if (!adblockEnabled) return false
        var current = host.lowercase()
        while (current.contains(".")) {
            if (blockedDomains.contains(current)) return true
            current = current.substringAfter(".")
        }
        return false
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
            mediaPlaybackRequiresUserGesture = false
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                val url = request?.url ?: return super.shouldInterceptRequest(view, request)
                val host = url.host ?: return super.shouldInterceptRequest(view, request)
                val full = url.toString().lowercase()
                if (adblockEnabled) {
                    val isYtAd = (host.contains("youtube.com") || host.contains("googlevideo.com")) &&
                        (full.contains("/pagead/") || full.contains("/ptracking") || full.contains("/api/stats/ads") || full.contains("&adformat="))
                    if (isDomainBlocked(host) || isYtAd) {
                        blockedAdsCount++
                        runOnUiThread { updateStatusCard() }
                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    }
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                progressBar.visibility = View.VISIBLE
                if (url != null) {
                    etUrl.setText(url)
                    tabs[currentTabIndex].url = url
                    tabs[currentTabIndex].isHome = false
                    updatePinIcon(url)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                progressBar.visibility = View.GONE
                val title = view?.title
                if (!title.isNullOrBlank()) tabs[currentTabIndex].title = title
                injectScripts(url ?: "")
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progressBar.progress = newProgress
                if (newProgress == 100) progressBar.visibility = View.GONE
            }
        }
    }

    private fun injectScripts(url: String) {
        val js = StringBuilder()
        if (adblockEnabled) {
            js.append("""
                (function() {
                    const adSel = ['.adsbygoogle','[id^="google_ads"]','[class*="ad-banner"]','.ytp-ad-module','.ytp-ad-overlay-container','ytm-promoted-sparkles-web-renderer','ytm-companion-ad-renderer','ad-slot-renderer'];
                    function cleanAds() {
                        adSel.forEach(s => document.querySelectorAll(s).forEach(e => e.remove()));
                        const skip = document.querySelector('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button');
                        if (skip) skip.click();
                        const v = document.querySelector('.ad-showing video,.ad-interrupting video');
                        if (v && isFinite(v.duration) && v.duration > 0) { v.muted = true; v.currentTime = v.duration; }
                    }
                    cleanAds();
                    if (!window._lionAdObs) {
                        window._lionAdObs = new MutationObserver(cleanAds);
                        window._lionAdObs.observe(document.documentElement, { childList: true, subtree: true });
                    }
                })();
            """.trimIndent())
        }
        if (blockYoutubeShorts && url.contains("youtube.com")) {
            js.append("""
                (function() {
                    function hideShorts() {
                        document.querySelectorAll('ytm-reel-shelf-renderer,ytd-reel-shelf-renderer,ytd-rich-shelf-renderer[is-shorts],[is-shorts]').forEach(e => e.remove());
                        document.querySelectorAll('ytm-pivot-bar-item-renderer,a[href*="/shorts"]').forEach(e => {
                            if (e.innerText && e.innerText.toLowerCase().includes('shorts')) e.style.display = 'none';
                            else if (e.tagName === 'A' && e.href && e.href.includes('/shorts/')) {
                                const c = e.closest('ytm-video-with-context-renderer,ytm-rich-item-renderer,ytd-video-renderer');
                                if (c) c.remove();
                            }
                        });
                    }
                    hideShorts();
                    if (!window._lionShortsObs) {
                        window._lionShortsObs = new MutationObserver(hideShorts);
                        window._lionShortsObs.observe(document.documentElement, { childList: true, subtree: true });
                    }
                })();
            """.trimIndent())
        }
        if (js.isNotEmpty()) webView.evaluateJavascript(js.toString(), null)
    }

    private fun setupUrlBar() {
        etUrl.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                loadInput(etUrl.text.toString())
                true
            } else false
        }
    }

    private fun loadInput(raw: String) {
        val input = raw.trim()
        if (input.isEmpty()) return
        hideKeyboard()
        val finalUrl = when {
            input.startsWith("http://") || input.startsWith("https://") -> input
            input.contains(".") && !input.contains(" ") -> "https://$input"
            else -> "https://www.google.com/search?q=${Uri.encode(input)}"
        }
        openUrlInCurrentTab(finalUrl)
    }

    private fun openUrlInCurrentTab(url: String) {
        tabs[currentTabIndex].url = url
        tabs[currentTabIndex].isHome = false
        homeScrollView.visibility = View.GONE
        webView.visibility = View.VISIBLE
        etUrl.setText(url)
        updatePinIcon(url)
        webView.loadUrl(url)
    }

    private fun showHomeScreen() {
        tabs[currentTabIndex].isHome = true
        tabs[currentTabIndex].title = "Startseite"
        webView.visibility = View.GONE
        progressBar.visibility = View.GONE
        homeScrollView.visibility = View.VISIBLE
        etUrl.setText("")
        btnPinPage.setImageResource(android.R.drawable.btn_star_big_off)
        renderPinnedSites()
        updateStatusCard()
    }

    private fun updatePinIcon(url: String) {
        val isPinned = pinnedSites.any { it.url.equals(url, ignoreCase = true) }
        btnPinPage.setImageResource(if (isPinned) android.R.drawable.btn_star_big_on else android.R.drawable.btn_star_big_off)
    }

    private fun renderPinnedSites() {
        pinnedContainer.removeAllViews()
        for (site in pinnedSites) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.card_bg)
                setPadding(36, 28, 24, 28)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 16 }
                setOnClickListener { openUrlInCurrentTab(site.url) }
            }
            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            textCol.addView(TextView(this).apply {
                text = site.title
                setTextColor(Color.WHITE)
                textSize = 15f
                setTypeface(null, android.graphics.Typeface.BOLD)
            })
            textCol.addView(TextView(this).apply {
                text = site.url
                setTextColor(Color.parseColor("#8D99B8"))
                textSize = 12f
                maxLines = 1
            })
            val btnUnpin = TextView(this).apply {
                text = "✕"
                setTextColor(Color.parseColor("#8D99B8"))
                textSize = 16f
                setPadding(24, 8, 16, 8)
                setOnClickListener {
                    pinnedSites.remove(site)
                    savePinnedSites()
                    renderPinnedSites()
                }
            }
            row.addView(textCol)
            row.addView(btnUnpin)
            pinnedContainer.addView(row)
        }
    }

    private fun setupTopButtons() {
        findViewById<ImageButton>(R.id.btnExtensions).setOnClickListener { showExtensionsDialog() }
        findViewById<LinearLayout>(R.id.cardExtensionsQuick).setOnClickListener { showExtensionsDialog() }
        findViewById<TextView>(R.id.tvAddCustomPin).setOnClickListener { showAddPinDialog() }

        btnPinPage.setOnClickListener {
            val currentUrl = if (webView.visibility == View.VISIBLE) webView.url ?: etUrl.text.toString() else ""
            if (currentUrl.isBlank()) {
                showAddPinDialog()
                return@setOnClickListener
            }
            val existing = pinnedSites.find { it.url.equals(currentUrl, ignoreCase = true) }
            if (existing != null) {
                pinnedSites.remove(existing)
                savePinnedSites()
                updatePinIcon(currentUrl)
                Toast.makeText(this, "Von Startseite gelöst", Toast.LENGTH_SHORT).show()
            } else {
                val defaultTitle = webView.title?.takeIf { it.isNotBlank() } ?: Uri.parse(currentUrl).host ?: currentUrl
                pinnedSites.add(PinnedSite(defaultTitle, currentUrl))
                savePinnedSites()
                updatePinIcon(currentUrl)
                Toast.makeText(this, "Auf Startseite angeheftet!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showAddPinDialog() {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 24, 48, 8) }
        val etName = EditText(this).apply { hint = "Name (z. B. YouTube)" }
        val etLink = EditText(this).apply { hint = "Adresse (z. B. youtube.com)" }
        layout.addView(etName)
        layout.addView(etLink)
        AlertDialog.Builder(this)
            .setTitle("Seite auf Startseite anheften")
            .setView(layout)
            .setPositiveButton("Anheften") { _, _ ->
                val title = etName.text.toString().trim().ifEmpty { "Website" }
                var link = etLink.text.toString().trim()
                if (link.isNotEmpty()) {
                    if (!link.startsWith("http://") && !link.startsWith("https://")) link = "https://$link"
                    pinnedSites.add(PinnedSite(title, link))
                    savePinnedSites()
                    renderPinnedSites()
                }
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun showExtensionsDialog() {
        val items = arrayOf(
            "Adblocker (${blockedDomains.size} Filter-Domains)",
            "YouTube Shorts komplett ausblenden",
            "Desktop-Website anfordern"
        )
        val checked = booleanArrayOf(adblockEnabled, blockYoutubeShorts, desktopMode)
        AlertDialog.Builder(this)
            .setTitle("Erweiterungen • The Lion King")
            .setMultiChoiceItems(items, checked) { _, which, isChecked ->
                when (which) {
                    0 -> adblockEnabled = isChecked
                    1 -> blockYoutubeShorts = isChecked
                    2 -> {
                        desktopMode = isChecked
                        webView.settings.userAgentString = if (desktopMode)
                            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
                        else null
                    }
                }
                saveSettings()
                updateStatusCard()
            }
            .setPositiveButton("Übernehmen & Neu laden") { _, _ -> if (webView.visibility == View.VISIBLE) webView.reload() }
            .setNeutralButton("Filterlisten updaten") { _, _ ->
                Toast.makeText(this, "Lade aktuelle Filterlisten...", Toast.LENGTH_SHORT).show()
                loadCachedOrRemoteBlocklists(true)
            }
            .show()
    }

    private fun showTabsDialog() {
        val labels = tabs.mapIndexed { idx, tab -> (if (idx == currentTabIndex) "● " else "") + tab.title }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Offene Tabs (${tabs.size})")
            .setItems(labels) { _, which -> switchToTab(which) }
            .setPositiveButton("+ Neuer Tab") { _, _ ->
                tabs.add(BrowserTab())
                switchToTab(tabs.size - 1)
            }
            .setNeutralButton("Aktuellen schließen") { _, _ ->
                if (tabs.size > 1) {
                    tabs.removeAt(currentTabIndex)
                    switchToTab((currentTabIndex - 1).coerceAtLeast(0))
                } else showHomeScreen()
            }
            .show()
    }

    private fun switchToTab(index: Int) {
        currentTabIndex = index.coerceIn(0, tabs.size - 1)
        updateTabBadge()
        val tab = tabs[currentTabIndex]
        if (tab.isHome || tab.url.isEmpty()) showHomeScreen() else openUrlInCurrentTab(tab.url)
    }

    private fun updateTabBadge() { tvTabCount.text = tabs.size.toString() }

    private fun updateStatusCard() {
        val shield = if (adblockEnabled) "Adblocker aktiv" else "Adblocker pausiert"
        tvCardHeading.text = "$shield • $blockedAdsCount blockiert"
        val shortsText = if (blockYoutubeShorts) "Shorts ausgeblendet" else "Shorts sichtbar"
        tvCardSubtext.text = "${blockedDomains.size} Filter-Domains • $shortsText"
        tvExtensionSummary.text = "Adblocker: ${if (adblockEnabled) "AN" else "AUS"}  •  YouTube Shorts Block: ${if (blockYoutubeShorts) "AN" else "AUS"}"
    }

    private fun setupBottomNavigation() {
        findViewById<ImageButton>(R.id.btnNavBack).setOnClickListener {
            if (webView.visibility == View.VISIBLE && webView.canGoBack()) webView.goBack() else showHomeScreen()
        }
        findViewById<ImageButton>(R.id.btnNavForward).setOnClickListener {
            if (webView.visibility == View.VISIBLE && webView.canGoForward()) webView.goForward()
        }
        findViewById<ImageButton>(R.id.btnNavHome).setOnClickListener { showHomeScreen() }
        findViewById<FrameLayout>(R.id.btnTabs).setOnClickListener { showTabsDialog() }
        findViewById<ImageButton>(R.id.btnNavMenu).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("The Lion King")
                .setItems(arrayOf("Erweiterungen (Adblocker & Shorts)", "Aktuelle Seite auf Startseite anheften", "Seite neu laden", "Verlauf & Cache leeren")) { _, which ->
                    when (which) {
                        0 -> showExtensionsDialog()
                        1 -> btnPinPage.performClick()
                        2 -> if (webView.visibility == View.VISIBLE) webView.reload()
                        3 -> { webView.clearCache(true); webView.clearHistory(); Toast.makeText(this, "Cache & Verlauf geleert", Toast.LENGTH_SHORT).show() }
                    }
                }
                .show()
        }
    }

    private fun hideKeyboard() {
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(etUrl.windowToken, 0)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (webView.visibility == View.VISIBLE && webView.canGoBack()) webView.goBack()
        else if (webView.visibility == View.VISIBLE) showHomeScreen()
        else super.onBackPressed()
    }
}
