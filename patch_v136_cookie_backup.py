with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "r", encoding="utf-8") as f:
    kt = f.read()

old_export = '''                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(allPrefs.toString(2).toByteArray(Charsets.UTF_8))
                }'''

new_export = '''                // Aktive YouTube- & Google-Login-Cookies mitsichern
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
                }'''

old_import = '''                while (keys.hasNext()) {
                    val prefName = keys.next()
                    val obj = rootObj.optJSONObject(prefName) ?: continue'''

new_import = '''                // Gesicherte Login-Cookies wiederherstellen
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
                    val obj = rootObj.optJSONObject(prefName) ?: continue'''

assert old_export in kt, "OLD_EXPORT_NOT_FOUND"
assert old_import in kt, "OLD_IMPORT_NOT_FOUND"

kt = kt.replace(old_export, new_export, 1).replace(old_import, new_import, 1)

with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "w", encoding="utf-8") as f:
    f.write(kt)

print("COOKIE_BACKUP_PATCH_OK")
