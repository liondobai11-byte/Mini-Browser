package com.example.minibrowser

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.io.ByteArrayInputStream

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var homeScreen: ScrollView
    private lateinit var etTopUrl: EditText
    private lateinit var etCenterSearch: EditText
    private lateinit var tvTabTitle: TextView
    private lateinit var tvCardHeading: TextView
    private lateinit var tvCardSubtext: TextView
    private lateinit var btnAdblockToggle: TextView

    private val visitedHistory = mutableListOf<String>()
    private var adblockEnabled = true
    private var blockedAdsCount = 0

    private val adDomains = setOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "adservice.google.com", "adnxs.com", "adsafeprotected.com",
        "criteo.com", "outbrain.com", "taboola.com", "pubmatic.com",
        "rubiconproject.com", "openx.net", "moatads.com", "amazon-adsystem.com",
        "facebook.com/tr", "analytics.google.com", "scorecardresearch.com",
        "popads.net", "propellerads.com", "exoclick.com", "adsterra.com"
    )

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        webView = findViewById(R.id.webView)
        homeScreen = findViewById(R.id.homeScreenContainer)
        etTopUrl = findViewById(R.id.etTopUrl)
        etCenterSearch = findViewById(R.id.etCenterSearch)
        tvTabTitle = findViewById(R.id.tvTabTitle)
        tvCardHeading = findViewById(R.id.tvCardHeading)
        tvCardSubtext = findViewById(R.id.tvCardSubtext)
        btnAdblockToggle = findViewById(R.id.btnAdblockToggle)

        setupWebView()
        setupSearchInputs()
        setupQuickTiles()
        setupSectionTabs()
        setupBottomNavigation()
        setupAdblockAndVpn()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.visibility == View.VISIBLE && webView.canGoBack()) {
                    webView.goBack()
                } else if (webView.visibility == View.VISIBLE) {
                    showHomeScreen()
                } else {
                    finish()
                }
            }
        })
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            allowFileAccess = true
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                if (adblockEnabled && request != null) {
                    val host = request.url.host?.lowercase() ?: ""
                    val fullUrl = request.url.toString().lowercase()
                    if (adDomains.any { host.endsWith(it) || fullUrl.contains(it) }) {
                        blockedAdsCount++
                        runOnUiThread { updateStatusCard() }
                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    }
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                url?.let {
                    if (!it.startsWith("file:///android_asset/")) {
                        etTopUrl.setText(it)
                        if (!visitedHistory.contains(it)) {
                            visitedHistory.add(0, it)
                            updateStatusCard()
                        }
                    } else {
                        etTopUrl.setText("neon://runner")
                    }
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) {
                    tvTabTitle.text = title
                }
            }
        }
    }

    private fun setupAdblockAndVpn() {
        val green = ContextCompat.getColor(this, R.color.neon_green)
        val gray = ContextCompat.getColor(this, R.color.text_secondary)

        btnAdblockToggle.setOnClickListener {
            adblockEnabled = !adblockEnabled
            if (adblockEnabled) {
                btnAdblockToggle.text = "🛡 AN"
                btnAdblockToggle.setTextColor(green)
                Toast.makeText(this, "Adblocker aktiviert", Toast.LENGTH_SHORT).show()
            } else {
                btnAdblockToggle.text = "🛡 AUS"
                btnAdblockToggle.setTextColor(gray)
                Toast.makeText(this, "Adblocker pausiert", Toast.LENGTH_SHORT).show()
            }
            updateStatusCard()
            if (webView.visibility == View.VISIBLE) webView.reload()
        }

        findViewById<View>(R.id.btnVpnShortcut).setOnClickListener {
            openSystemVpnSettings()
        }
    }

    private fun openSystemVpnSettings() {
        try {
            startActivity(Intent(Settings.ACTION_VPN_SETTINGS))
        } catch (e: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
            } catch (ex: Exception) {
                Toast.makeText(this, "VPN-Einstellungen konnten nicht geöffnet werden", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun launchMiniGame() {
        homeScreen.visibility = View.GONE
        webView.visibility = View.VISIBLE
        tvTabTitle.text = "Neon Runner"
        webView.loadUrl("file:///android_asset/neon_runner.html")
    }

    private fun loadUrlOrSearch(rawInput: String) {
        val query = rawInput.trim()
        if (query.isEmpty()) return

        if (query.equals("neon://runner", ignoreCase = true) || query.equals("dino", ignoreCase = true)) {
            launchMiniGame()
            return
        }

        val finalUrl = when {
            query.startsWith("http://") || query.startsWith("https://") -> query
            query.contains(".") && !query.contains(" ") -> "https://$query"
            else -> "https://www.google.com/search?q=${Uri.encode(query)}"
        }

        homeScreen.visibility = View.GONE
        webView.visibility = View.VISIBLE
        webView.loadUrl(finalUrl)
    }

    private fun showHomeScreen() {
        webView.visibility = View.GONE
        homeScreen.visibility = View.VISIBLE
        etTopUrl.setText("")
        etCenterSearch.setText("")
        tvTabTitle.text = "Neuer Tab"
        updateStatusCard()
    }

    private fun setupSearchInputs() {
        etTopUrl.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                loadUrlOrSearch(etTopUrl.text.toString())
                true
            } else false
        }

        etCenterSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                loadUrlOrSearch(etCenterSearch.text.toString())
                true
            } else false
        }

        findViewById<TextView>(R.id.btnCenterSearchGo).setOnClickListener {
            loadUrlOrSearch(etCenterSearch.text.toString())
        }
    }

    private fun setupQuickTiles() {
        findViewById<View>(R.id.tileYoutube).setOnClickListener { loadUrlOrSearch("https://m.youtube.com") }
        findViewById<View>(R.id.tileTwitch).setOnClickListener { loadUrlOrSearch("https://m.twitch.tv") }
        findViewById<View>(R.id.tileReddit).setOnClickListener { loadUrlOrSearch("https://www.reddit.com") }
        findViewById<View>(R.id.tileDiscord).setOnClickListener { loadUrlOrSearch("https://discord.com/app") }
        findViewById<View>(R.id.tileMiniGame).setOnClickListener { launchMiniGame() }
        findViewById<View>(R.id.ivHomeLogo).setOnClickListener { launchMiniGame() }
    }

    private fun setupSectionTabs() {
        val tabTop = findViewById<TextView>(R.id.tabTopSites)
        val tabHist = findViewById<TextView>(R.id.tabHistory)
        val tabBook = findViewById<TextView>(R.id.tabBookmarks)

        val cyan = ContextCompat.getColor(this, R.color.neon_cyan)
        val gray = ContextCompat.getColor(this, R.color.text_secondary)

        tabTop.setOnClickListener {
            tabTop.setTextColor(cyan); tabHist.setTextColor(gray); tabBook.setTextColor(gray)
            updateStatusCard()
        }
        tabHist.setOnClickListener {
            tabTop.setTextColor(gray); tabHist.setTextColor(cyan); tabBook.setTextColor(gray)
            updateStatusCard()
        }
        tabBook.setOnClickListener {
            tabTop.setTextColor(gray); tabHist.setTextColor(gray); tabBook.setTextColor(cyan)
            tvCardHeading.text = "Keine Lesezeichen"
            tvCardSubtext.text = "Tippe oben rechts auf ☆, um Seiten zu speichern."
        }
    }

    private fun updateStatusCard() {
        val shieldStatus = if (adblockEnabled) "Adblocker aktiv ($blockedAdsCount blockiert)" else "Adblocker pausiert"
        if (visitedHistory.isEmpty()) {
            tvCardHeading.text = shieldStatus
            tvCardSubtext.text = "Besuche Websites oder starte den Neon Runner."
        } else {
            tvCardHeading.text = "$shieldStatus • ${visitedHistory.size} Seiten"
            tvCardSubtext.text = visitedHistory.take(3).joinToString("
")
        }
    }

    private fun setupBottomNavigation() {
        findViewById<View>(R.id.btnNavBack).setOnClickListener {
            if (webView.visibility == View.VISIBLE && webView.canGoBack()) {
                webView.goBack()
            } else {
                showHomeScreen()
            }
        }
        findViewById<View>(R.id.btnNavForward).setOnClickListener {
            if (webView.canGoForward()) webView.goForward()
        }
        findViewById<View>(R.id.btnNavHome).setOnClickListener { showHomeScreen() }
        findViewById<View>(R.id.btnCloseTab).setOnClickListener { showHomeScreen() }
        findViewById<View>(R.id.btnNewTab).setOnClickListener { showHomeScreen() }
        findViewById<View>(R.id.btnBookmark).setOnClickListener {
            Toast.makeText(this, "Lesezeichen gespeichert", Toast.LENGTH_SHORT).show()
        }
        findViewById<View>(R.id.btnNavMenu).setOnClickListener {
            val options = arrayOf(
                "🦖 Neon Runner spielen",
                "🔑 Android VPN-Einstellungen öffnen",
                if (adblockEnabled) "🛡 Adblocker ausschalten" else "🛡 Adblocker einschalten",
                "🌐 Eigene URL öffnen"
            )
            AlertDialog.Builder(this)
                .setTitle("MiniBrowser Menü")
                .setItems(options) { _, which ->
                    when (which) {
                        0 -> launchMiniGame()
                        1 -> openSystemVpnSettings()
                        2 -> btnAdblockToggle.performClick()
                        3 -> {
                            val input = EditText(this).apply { hint = "z. B. wikipedia.org" }
                            AlertDialog.Builder(this)
                                .setTitle("Website öffnen")
                                .setView(input)
                                .setPositiveButton("Öffnen") { _, _ -> loadUrlOrSearch(input.text.toString()) }
                                .setNegativeButton("Abbrechen", null)
                                .show()
                        }
                    }
                }
                .show()
        }
    }
}
