with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "r", encoding="utf-8") as f:
    kt = f.read()

old_block = '''        root.addView(android.widget.Button(this).apply {
            text = "⊞  LockStar UI-Studio (Layout & Raster)"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.WHITE)
            isAllCaps = false
            setOnClickListener { openLockStarStudio() }
        })
        root.addView(android.widget.Button(this).apply {
            text = "🖼️  Wallpaper & Hintergründe"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.WHITE)
            isAllCaps = false
            setOnClickListener { showWallpaperStudioDialog() }
        })
        val _dummyBtn = android.widget.Button(this).apply {
            text = "🎨  Farben & Akzent-Theme"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.WHITE)
            isAllCaps = false
            setOnClickListener {
                try {
                    val mColor = this@MainActivity.javaClass.getDeclaredMethod("showColorPickerDialog")
                    mColor.isAccessible = true
                    mColor.invoke(this@MainActivity)
                } catch (_: Exception) {
                    openLockStarStudio()
                }
            }
        })'''

new_block = '''        root.addView(android.widget.Button(this).apply {
            text = "⊞  LockStar UI-Studio (Layout & Raster)"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.WHITE)
            isAllCaps = false
            setOnClickListener { dialog.dismiss(); openLockStarStudio() }
        })
        root.addView(android.widget.Button(this).apply {
            text = "🖼️  Wallpaper & Hintergründe"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.WHITE)
            isAllCaps = false
            setOnClickListener { showWallpaperStudioDialog() }
        })
        root.addView(android.widget.Button(this).apply {
            text = "👑  Logo, Titel & Kachel-Design"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.WHITE)
            isAllCaps = false
            setOnClickListener { showBrandingStudioDialog() }
        })
        root.addView(android.widget.Button(this).apply {
            text = "🎨  Farben & Akzent-Theme"
            setBackgroundColor(Color.parseColor("#1E2436"))
            setTextColor(Color.WHITE)
            isAllCaps = false
            setOnClickListener {
                try {
                    val mColor = this@MainActivity.javaClass.getDeclaredMethod("showColorPickerDialog")
                    mColor.isAccessible = true
                    mColor.invoke(this@MainActivity)
                } catch (_: Exception) {
                    dialog.dismiss()
                    openLockStarStudio()
                }
            }
        })'''

assert old_block in kt, "OLD_BLOCK_NOT_FOUND"
kt = kt.replace(old_block, new_block, 1)

with open("app/src/main/java/com/example/minibrowser/MainActivity.kt", "w", encoding="utf-8") as f:
    f.write(kt)

print("FIX_DUMMY_BTN_OK")
