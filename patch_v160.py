import os, re, glob

# 1. Version in build.gradle(.kts) auf 1.6.0 & versionCode erhöhen
for gf in glob.glob("app/build.gradle*"):
    with open(gf, "r", encoding="utf-8") as f:
        g = f.read()
    g = re.sub(r'(versionCode\s*=?\s*)\d+', r'\g<1>16', g)
    g = re.sub(r'(versionName\s*=?\s*")[^"]+(")', r'\g<1>1.6.0\g<2>', g)
    with open(gf, "w", encoding="utf-8") as f:
        f.write(g)
    print("UPDATED_GRADLE:", gf)

# 2. MainActivity.kt patchen
kt_path = "app/src/main/java/com/example/minibrowser/MainActivity.kt"
with open(kt_path, "r", encoding="utf-8") as f:
    code = f.read()

# A) Username-Dialog um die 10 Entwickler-Codes erweitern
old_user_block = '''            .setPositiveButton("Speichern") { _, _ ->
                val entered = input.text.toString().trim()
                if (entered.isNotEmpty()) {
                    userName = entered
                    getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
                        .edit().putString("user_name", userName).apply()
                    updateGreetingText()
                }
            }'''

new_user_block = '''            .setPositiveButton("Speichern") { _, _ ->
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
            }'''

assert old_user_block in code, "USER_BLOCK_NOT_FOUND"
code = code.replace(old_user_block, new_user_block, 1)

# B) In showFullSettingsDialog die Design-Sektion aus root herausnehmen und sauber IN content (ScrollView) einfügen
design_start = code.index('        root.addView(TextView(this).apply {\n            text = "ANPASSUNG & DESIGN"')
design_end = code.index('        // Kopfzeile mit Zurück-Pfeil')
design_block = code[design_start:design_end]

# Aus root entfernen
code = code[:design_start] + code[design_end:]

# In content einfügen (direkt nach content = LinearLayout... und in content.addView(...) umwandeln)
design_in_content = design_block.replace("root.addView(", "content.addView(")
# Padding/Margins der Design-Buttons für die einheitliche Scroll-Liste angleichen
design_in_content = design_in_content.replace(
    'isAllCaps = false',
    'isAllCaps = false\n            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 0, 0, 14) }'
)

# Zielstelle in showFullSettingsDialog suchen (wo content erstellt wird)
content_anchor = re.search(r'(val content = LinearLayout\(this\)\.apply \{[\s\S]*?\n        \})', code)
assert content_anchor, "CONTENT_LAYOUT_NOT_FOUND"
insert_pos = content_anchor.end()

dev_section_code = '''

        // Profil & Entwickler-Code Zeile
        val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
        val isDev = prefs.getBoolean("is_developer", false)
        addCategoryHeader("Profil & Zugang")
        addSettingRow(
            if (isDev) "Benutzername & Entwickler-Code (Aktiv 🛠️)" else "Benutzername / Entwickler-Code eingeben",
            if (userName.isNotBlank()) "Aktuell: $userName • Tippen für Name oder Entwickler-Code" else "Namen festlegen oder geheimen Entwickler-Code eingeben"
        ) {
            showUsernameDialog(false)
        }

        if (isDev) {
            addCategoryHeader("🛠️ Entwickler-Optionen")
            val aiPreview = prefs.getBoolean("dev_ai_tools", false)
            addSettingRow(
                if (aiPreview) "🤖 KI-Tools Vorschau (Aktiviert)" else "🤖 KI-Tools Vorschau (Deaktiviert)",
                "Experimentelle KI-Assistenten & Seiten-Zusammenfassung vorbereiten"
            ) {
                val next = !prefs.getBoolean("dev_ai_tools", false)
                prefs.edit().putBoolean("dev_ai_tools", next).apply()
                android.widget.Toast.makeText(this, if (next) "KI-Tools Vorschau aktiviert" else "KI-Tools Vorschau deaktiviert", android.widget.Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                showFullSettingsDialog()
            }
            val debugInfo = prefs.getBoolean("dev_debug_logs", false)
            addSettingRow(
                if (debugInfo) "📊 WebView Debug- & Netzwerk-Logs (An)" else "📊 WebView Debug- & Netzwerk-Logs (Aus)",
                "Erweiterte Diagnose-Meldungen beim Laden von Seiten anzeigen"
            ) {
                val next = !prefs.getBoolean("dev_debug_logs", false)
                prefs.edit().putBoolean("dev_debug_logs", next).apply()
                android.widget.Toast.makeText(this, if (next) "Debug-Logs aktiviert" else "Debug-Logs deaktiviert", android.widget.Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                showFullSettingsDialog()
            }
            addSettingRow(
                "🔒 Entwickler-Modus wieder ausblenden",
                "Versteckt die Entwickler-Optionen bis zur erneuten Code-Eingabe"
            ) {
                prefs.edit().putBoolean("is_developer", false).apply()
                android.widget.Toast.makeText(this, "Entwickler-Modus deaktiviert", android.widget.Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                showFullSettingsDialog()
            }
        }
'''

code = code[:insert_pos] + "\n" + design_in_content + dev_section_code + code[insert_pos:]

with open(kt_path, "w", encoding="utf-8") as f:
    f.write(code)

print("PATCH_V160_SUCCESS")
