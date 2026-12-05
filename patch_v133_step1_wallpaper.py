import re

with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "r", encoding="utf-8") as f:
    kt = f.read()

if "applySavedLockStarLayout()" in kt and "applySavedWallpaper()" not in kt:
    kt = kt.replace("applySavedLockStarLayout()", "applySavedLockStarLayout()\n        applySavedWallpaper()", 1)

if "pickWallpaperLauncher" not in kt:
    activity_class_match = re.search(r'(class MainActivity\s*:\s*AppCompatActivity\(\)\s*\{)', kt)
    if activity_class_match:
        launcher_code = '''
    private val pickWallpaperLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {}
            getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
                .edit()
                .putString("home_wallpaper_mode", "image")
                .putString("home_wallpaper_uri", uri.toString())
                .apply()
            applySavedWallpaper()
            android.widget.Toast.makeText(this, "Hintergrundbild gespeichert!", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
'''
        kt = kt[:activity_class_match.end()] + launcher_code + kt[activity_class_match.end():]

settings_hook = 'text = "🎨  Farben & Akzent-Theme"'
if settings_hook in kt and "Wallpaper & Hintergründe" not in kt:
    wallpaper_setting_btn = '''text = "🖼️  Wallpaper & Hintergründe"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.WHITE)
            isAllCaps = false
            setOnClickListener { showWallpaperStudioDialog() }
        })
        val _dummyBtn = android.widget.Button(this).apply {
            ''' + settings_hook
    kt = kt.replace(settings_hook, wallpaper_setting_btn, 1)

studio_style_hook = 'text = "Transparenz"'
if studio_style_hook in kt and 'text = "Hintergrund"' not in kt:
    studio_bg_btn = '''text = "Hintergrund"
            textSize = 11f
            isAllCaps = false
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.parseColor("#FFC107"))
            setOnClickListener { showWallpaperStudioDialog() }
        })
        styleRow.addView(android.widget.Button(this).apply {
            ''' + studio_style_hook
    kt = kt.replace(studio_style_hook, studio_bg_btn, 1)

wallpaper_methods = '''
    private fun applySavedWallpaper() {
        val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE)
        val mode = prefs.getString("home_wallpaper_mode", "default") ?: "default"
        val homeView = findViewById<View>(R.id.homeScrollView) ?: findViewById<View>(R.id.rootContainer) ?: return

        when (mode) {
            "gradient" -> {
                val c1 = prefs.getString("home_grad_c1", "#0B0E17") ?: "#0B0E17"
                val c2 = prefs.getString("home_grad_c2", "#1A2238") ?: "#1A2238"
                val gd = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(Color.parseColor(c1), Color.parseColor(c2))
                )
                homeView.background = gd
            }
            "image" -> {
                val uriStr = prefs.getString("home_wallpaper_uri", "") ?: ""
                if (uriStr.isNotEmpty()) {
                    try {
                        val uri = android.net.Uri.parse(uriStr)
                        contentResolver.openInputStream(uri)?.use { stream ->
                            val bmp = android.graphics.BitmapFactory.decodeStream(stream)
                            if (bmp != null) {
                                homeView.background = android.graphics.drawable.BitmapDrawable(resources, bmp)
                            }
                        }
                    } catch (_: Exception) {}
                }
            }
            else -> {
                homeView.setBackgroundColor(Color.parseColor("#0B0E17"))
            }
        }
    }

    private fun showWallpaperStudioDialog() {
        val options = arrayOf(
            "🖼️ Eigenes Bild aus Galerie wählen",
            "🌑 Standard (Dark Navy)",
            "⚫ OLED Pitch Black (Akku-Sparmodus)",
            "👑 Midnight Gold (Edler Verlauf)",
            "⚡ Cyber Neon (Blau-Violett)",
            "🌊 Deep Ocean (Tiefsee)",
            "🔥 Crimson Royal (Dunkelrot)"
        )
        android.app.AlertDialog.Builder(this)
            .setTitle("Startseiten-Hintergrund")
            .setItems(options) { _, which ->
                val prefs = getSharedPreferences("LionKingPrefs", MODE_PRIVATE).edit()
                when (which) {
                    0 -> pickWallpaperLauncher.launch(arrayOf("image/*"))
                    1 -> { prefs.putString("home_wallpaper_mode", "default").apply(); applySavedWallpaper() }
                    2 -> { prefs.putString("home_wallpaper_mode", "gradient").putString("home_grad_c1", "#000000").putString("home_grad_c2", "#050505").apply(); applySavedWallpaper() }
                    3 -> { prefs.putString("home_wallpaper_mode", "gradient").putString("home_grad_c1", "#1A1405").putString("home_grad_c2", "#0B0E17").apply(); applySavedWallpaper() }
                    4 -> { prefs.putString("home_wallpaper_mode", "gradient").putString("home_grad_c1", "#09192F").putString("home_grad_c2", "#1B0B2E").apply(); applySavedWallpaper() }
                    5 -> { prefs.putString("home_wallpaper_mode", "gradient").putString("home_grad_c1", "#041C2C").putString("home_grad_c2", "#090D16").apply(); applySavedWallpaper() }
                    6 -> { prefs.putString("home_wallpaper_mode", "gradient").putString("home_grad_c1", "#26080E").putString("home_grad_c2", "#0B0E17").apply(); applySavedWallpaper() }
                }
            }
            .setNegativeButton("Schließen", null)
            .show()
    }
'''

if "fun showWallpaperStudioDialog" not in kt:
    last_brace = kt.rfind("}")
    kt = kt[:last_brace] + wallpaper_methods + "\n}\n"

with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "w", encoding="utf-8") as f:
    f.write(kt)

print("STEP1_WALLPAPER_OK")
