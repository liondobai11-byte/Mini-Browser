import os

# 1. Sauberes Vektor-Icon (Krone) & Firefox-Tab-Kästchen erstellen
os.makedirs("app/src/main/res/drawable", exist_ok=True)

with open("app/src/main/res/drawable/ic_lion_crown.xml", "w", encoding="utf-8") as f:
    f.write('''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="64dp"
    android:height="64dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFD166"
        android:pathData="M5,16L3,5L8.5,10L12,4L15.5,10L21,5L19,16H5M19,19C19,19.6 18.6,20 18,20H6C5.4,20 5,19.6 5,19V18H19V19Z"/>
</vector>''')

with open("app/src/main/res/drawable/tab_box_bg.xml", "w", encoding="utf-8") as f:
    f.write('''<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <solid android:color="#161B26"/>
    <stroke android:width="1.8dp" android:color="#FFD166"/>
    <corners android:radius="7dp"/>
</shape>''')

# 2. activity_main.xml bereinigen (Emojis raus, Vektor-Krone + Begrüßungs-Text + Firefox Tab-Kästchen)
with open("app/src/main/res/layout/activity_main.xml", "r", encoding="utf-8") as f:
    xml = f.read()

xml = xml.replace('android:text="🎮 Gaming: AUS"', 'android:text="Gaming: AUS"')
xml = xml.replace('android:text="🔵 Bluetooth"', 'android:text="Bluetooth"')
xml = xml.replace('android:text="🛡️ 0 Ads &amp; Tracker blockiert"', 'android:text="0 Ads &amp; Tracker blockiert"')
xml = xml.replace('android:background="@drawable/pill_bg"\n                    android:gravity="center"\n                    android:text="1"',
                  'android:background="@drawable/tab_box_bg"\n                    android:gravity="center"\n                    android:text="1"')

old_lion_block = '''                    <TextView
                        android:id="@+id/tvLionEmoji"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="🦁"
                        android:textSize="62sp"/>

                    <TextView
                        android:id="@+id/tvBrandTitle"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="THE LION KING"
                        android:textColor="#FFD166"
                        android:textStyle="bold"
                        android:letterSpacing="0.14"
                        android:textSize="18sp"
                        android:layout_marginTop="6dp"/>'''

new_lion_block = '''                    <ImageView
                        android:id="@+id/tvLionEmoji"
                        android:layout_width="58dp"
                        android:layout_height="58dp"
                        android:src="@drawable/ic_lion_crown"
                        android:contentDescription="Logo"/>

                    <TextView
                        android:id="@+id/tvBrandTitle"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="THE LION KING"
                        android:textColor="#FFD166"
                        android:textStyle="bold"
                        android:letterSpacing="0.14"
                        android:textSize="18sp"
                        android:layout_marginTop="8dp"/>

                    <TextView
                        android:id="@+id/tvUserGreeting"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="Willkommen zurück"
                        android:textColor="#9AA6C4"
                        android:textSize="13sp"
                        android:layout_marginTop="4dp"/>'''

if old_lion_block in xml:
    xml = xml.replace(old_lion_block, new_lion_block, 1)

with open("app/src/main/res/layout/activity_main.xml", "w", encoding="utf-8") as f:
    f.write(xml)

# 3. MainActivity.kt anpassen (Benutzername-Onboarding + Vektor-Icons im Schnellmenü)
with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "r", encoding="utf-8") as f:
    kt = f.read()

# Variable für userName hinzufügen
if "private var userName" not in kt:
    kt = kt.replace('private var selectedSearchEngine = "DuckDuckGo"',
                    'private var selectedSearchEngine = "DuckDuckGo"\n    private var userName = ""', 1)

# Initialisierung & Onboarding-Check in onCreate ergänzen
target_oncreate = 'selectedSearchEngine = getSharedPreferences("LionKingPrefs", MODE_PRIVATE).getString("search_engine", "DuckDuckGo") ?: "DuckDuckGo"'
if target_oncreate in kt and "setupUserProfile()" not in kt:
    kt = kt.replace(target_oncreate, target_oncreate + '\n        userName = getSharedPreferences("LionKingPrefs", MODE_PRIVATE).getString("user_name", "") ?: ""', 1)

target_anim = 'playEntranceAnimation()'
if target_anim in kt and "setupUserProfile()" not in kt:
    kt = kt.replace(target_anim, 'setupUserProfile()\n        ' + target_anim, 1)

# Emojis in Badges bereinigen
kt = kt.replace('"🎮 Gaming: AN"', '"Gaming: AN"').replace('"🎮 Gaming: AUS"', '"Gaming: AUS"')
kt = kt.replace('"🛡️ $blockedCount Ads & Tracker blockiert"', '"$blockedCount Ads & Tracker blockiert"')
kt = kt.replace('text = "🦁 The Lion King • Schnellmenü"', 'text = "The Lion King • Schnellmenü"')

# Emojis in MenuTile-Labels durch saubere Symbole/Vektor-Codes ersetzen
replacements = [
    ('MenuTile("➕", "Neuer Tab")', 'MenuTile("+", "Neuer Tab")'),
    ('MenuTile("🖥️", if (isFullscreenMode) "Vollbild AN" else "Vollbild AUS")', 'MenuTile("[ ]", if (isFullscreenMode) "Vollbild AN" else "Vollbild AUS")'),
    ('MenuTile("🔍", "Suche: $selectedSearchEngine")', 'MenuTile("?", "Suche: $selectedSearchEngine")'),
    ('MenuTile("🎨", "Farben")', 'MenuTile("#", "Farben")'),
    ('MenuTile("🎮", if (gamingModeEnabled) "Gaming AN" else "Gaming AUS")', 'MenuTile("G", if (gamingModeEnabled) "Gaming AN" else "Gaming AUS")'),
    ('MenuTile("🛡️", "Adblocker")', 'MenuTile("S", "Adblocker")'),
    ('MenuTile("🔵", "Bluetooth")', 'MenuTile("B", "Bluetooth")'),
    ('MenuTile("🖥️", if (desktopModeEnabled) "Mobil-Seite" else "Desktop-Seite")', 'MenuTile("PC", if (desktopModeEnabled) "Mobil-Seite" else "Desktop-Seite")'),
    ('MenuTile("🔄", "Neu laden")', 'MenuTile("↻", "Neu laden")'),
    ('MenuTile("⭐", "Startseite Reset")', 'MenuTile("★", "Startseite Reset")'),
    ('MenuTile("🧹", "Cache leeren")', 'MenuTile("×", "Cache leeren")'),
]
for old_m, new_m in replacements:
    kt = kt.replace(old_m, new_m)

# Hilfsfunktionen für Benutzername-Einrichtung anhängen
user_helpers = """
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
                if (entered.isNotEmpty()) {
                    userName = entered
                    getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
                        .edit().putString("user_name", userName).apply()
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
"""

if "fun setupUserProfile" not in kt:
    last_brace = kt.rfind("}")
    kt = kt[:last_brace] + user_helpers + "\n}\n"

with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "w", encoding="utf-8") as f:
    f.write(kt)

print("STEP1_V12_OK")
