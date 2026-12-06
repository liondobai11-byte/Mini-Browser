import re

# --- TEIL 1: MainActivity.kt (Verknüpfungs-Fix + Backup/Restore) ---
with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "r", encoding="utf-8") as f:
    kt = f.read()

# 1. shortcut_url Fix in onCreate() -> homeScrollView ausblenden & tabContainer einblenden!
old_shortcut = '''        intent?.getStringExtra("shortcut_url")?.let { scUrl ->
            if (scUrl.isNotBlank()) {
                currentTab().isHome = false; currentTab().webView.visibility = View.VISIBLE; currentTab().webView.loadUrl(scUrl)
            }
        }'''

new_shortcut = '''        handleIncomingShortcutIntent(intent)'''

if old_shortcut in kt:
    kt = kt.replace(old_shortcut, new_shortcut, 1)

# 2. Backup Export/Import Launcher in MainActivity registrieren
if "exportBackupLauncher" not in kt:
    class_match = re.search(r'(class MainActivity\s*:[^{]+\{)', kt)
    if class_match:
        backup_launchers = '''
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
                while (keys.hasNext()) {
                    val prefName = keys.next()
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
'''
        kt = kt[:class_match.end()] + backup_launchers + kt[class_match.end():]

# 3. Backup-Buttons in den Einstellungen ergänzen
reset_hook = 'text = "↺  Startseite & Design zurücksetzen"'
if reset_hook in kt and "Backup auf Handy-Speicher" not in kt:
    backup_buttons = '''text = "💾  Backup auf Handy-Speicher sichern"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.parseColor("#81C784"))
            isAllCaps = false
            setOnClickListener { exportBackupLauncher.launch("TheLionKing_Backup.json") }
        })
        root.addView(android.widget.Button(this).apply {
            text = "📂  Backup aus Datei wiederherstellen"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.parseColor("#64B5F6"))
            isAllCaps = false
            setOnClickListener { importBackupLauncher.launch(arrayOf("application/json", "*/*")) }
        })
        root.addView(android.widget.Button(this).apply {
            ''' + reset_hook
    kt = kt.replace(reset_hook, backup_buttons, 1)

# 4. onNewIntent + handleIncomingShortcutIntent am Ende der Klasse einfügen
shortcut_methods = '''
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
'''

if "fun handleIncomingShortcutIntent" not in kt:
    last_brace = kt.rfind("}")
    kt = kt[:last_brace] + shortcut_methods + "\n}\n"

with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "w", encoding="utf-8") as f:
    f.write(kt)

# --- TEIL 2: Feste App-Signatur in app/build.gradle.kts eintragen ---
gradle_path = "app/build.gradle.kts"
with open(gradle_path, "r", encoding="utf-8") as f:
    gr = f.read()

if "signingConfigs" not in gr:
    signing_block = '''    signingConfigs {
        create("lionking") {
            storeFile = file("lionking.jks")
            storePassword = "lionking123"
            keyAlias = "lionking"
            keyPassword = "lionking123"
        }
    }
    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("lionking")
        }'''
    gr = gr.replace("    buildTypes {", signing_block, 1)

gr = gr.replace("versionCode = 17", "versionCode = 18").replace('versionName = "1.3.4"', 'versionName = "1.3.5"')

with open(gradle_path, "w", encoding="utf-8") as f:
    f.write(gr)

print("V135_SHORTCUT_BACKUP_KEYSTORE_OK")
