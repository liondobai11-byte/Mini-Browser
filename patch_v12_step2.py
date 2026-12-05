with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "r", encoding="utf-8") as f:
    kt = f.read()

# 1. Kachel "Einstellungen" oben im Schnellmenü hinzufügen
old_tile = 'MenuTile("+", "Neuer Tab") { dialog.dismiss(); createNewTab(switchTo = true) },'
new_tile = old_tile + '\n            MenuTile("⚙", "Einstellungen") { dialog.dismiss(); showFullSettingsDialog() },'
if old_tile in kt and "showFullSettingsDialog" not in kt:
    kt = kt.replace(old_tile, new_tile, 1)

# 2. Vollbild-Einstellungsdialog vor der letzten Klassenklammer einfügen
settings_code = """
    private fun showFullSettingsDialog() {
        val dialog = android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0D12"))
        }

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
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 24, 32, 48)
        }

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

        // Profil-Karte ganz oben
        val displayName = if (userName.isNotBlank()) userName else "Gast-Nutzer"
        addCategoryHeader("Profil")
        addSettingRow(displayName, "Tippen, um deinen Benutzernamen zu ändern") {
            dialog.dismiss()
            showUsernameDialog(isFirstSetup = false)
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

        scroll.addView(content)
        root.addView(scroll)
        dialog.setContentView(root)
        dialog.show()
    }
"""

if "fun showFullSettingsDialog" not in kt:
    last_brace = kt.rfind("}")
    kt = kt[:last_brace] + settings_code + "\n}\n"

with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "w", encoding="utf-8") as f:
    f.write(kt)

print("STEP2_V12_OK")
