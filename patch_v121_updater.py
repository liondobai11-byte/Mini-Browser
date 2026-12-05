with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "r", encoding="utf-8") as f:
    kt = f.read()

# 1. Automatischen Update-Check beim App-Start einfügen (direkt nach setupUserProfile())
if "setupUserProfile()" in kt and "checkForAppUpdates(silent = true)" not in kt:
    kt = kt.replace("setupUserProfile()", "setupUserProfile()\n        checkForAppUpdates(silent = true)", 1)

# 2. Manuellen Menüpunkt "Nach Updates suchen" in showFullSettingsDialog() ergänzen
target_settings_end = """        scroll.addView(content)
        root.addView(scroll)"""

update_row_code = """        addCategoryHeader("App & Updates")
        val currentVer = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "1.2.1"
        } catch (e: Exception) { "1.2.1" }
        addSettingRow("Nach Updates suchen", "Installierte Version: v$currentVer • Auf neue Releases prüfen") {
            dialog.dismiss()
            checkForAppUpdates(silent = false)
        }

        scroll.addView(content)
        root.addView(scroll)"""

if target_settings_end in kt and "Nach Updates suchen" not in kt:
    kt = kt.replace(target_settings_end, update_row_code, 1)

# 3. GitHub-Release-Abfrage & DownloadManager-Logik am Ende der Klasse einfügen
updater_functions = """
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
"""

if "fun checkForAppUpdates" not in kt:
    last_brace = kt.rfind("}")
    kt = kt[:last_brace] + updater_functions + "\n}\n"

with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "w", encoding="utf-8") as f:
    f.write(kt)

print("V121_UPDATER_OK")
