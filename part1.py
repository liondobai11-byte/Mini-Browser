import os
base = os.path.expanduser("~/MiniBrowser")
def write(rel, content):
    p = os.path.join(base, rel)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    open(p, "w", encoding="utf-8").write(content.lstrip("\n"))

write("app/src/main/res/values/strings.xml", '<resources>\n    <string name="app_name">The Lion King</string>\n</resources>\n')

for name in ["ic_launcher.xml", "ic_launcher_round.xml"]:
    write(f"app/src/main/res/mipmap-anydpi-v26/{name}", '<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n    <background android:drawable="@android:color/black"/>\n    <foreground android:drawable="@drawable/lion_logo"/>\n</adaptive-icon>\n')

write("app/src/main/res/drawable/lion_fade_vertical.xml", '<?xml version="1.0" encoding="utf-8"?>\n<shape xmlns:android="http://schemas.android.com/apk/res/android">\n    <gradient android:angle="270" android:startColor="#FF0B0D12" android:centerColor="#180B0D12" android:endColor="#FF0B0D12" android:type="linear"/>\n</shape>\n')
write("app/src/main/res/drawable/lion_fade_horizontal.xml", '<?xml version="1.0" encoding="utf-8"?>\n<shape xmlns:android="http://schemas.android.com/apk/res/android">\n    <gradient android:angle="0" android:startColor="#FF0B0D12" android:centerColor="#000B0D12" android:endColor="#FF0B0D12" android:type="linear"/>\n</shape>\n')
write("app/src/main/res/drawable/card_bg.xml", '<?xml version="1.0" encoding="utf-8"?>\n<shape xmlns:android="http://schemas.android.com/apk/res/android">\n    <solid android:color="#141824"/>\n    <corners android:radius="20dp"/>\n    <stroke android:width="1dp" android:color="#242B3D"/>\n</shape>\n')
write("app/src/main/res/drawable/pill_bg.xml", '<?xml version="1.0" encoding="utf-8"?>\n<shape xmlns:android="http://schemas.android.com/apk/res/android">\n    <solid android:color="#1A2030"/>\n    <corners android:radius="24dp"/>\n    <stroke android:width="1dp" android:color="#2C354D"/>\n</shape>\n')

write("app/src/main/res/layout/activity_main.xml", """<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:orientation="vertical"
    android:background="#0B0D12">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="58dp"
        android:orientation="horizontal"
        android:gravity="center_vertical"
        android:paddingHorizontal="10dp"
        android:background="#0B0D12">

        <EditText
            android:id="@+id/etUrl"
            android:layout_width="0dp"
            android:layout_height="42dp"
            android:layout_weight="1"
            android:background="@drawable/pill_bg"
            android:hint="Suchen oder URL eingeben..."
            android:textColor="#FFFFFF"
            android:textColorHint="#7E89A6"
            android:textSize="14sp"
            android:paddingHorizontal="16dp"
            android:singleLine="true"
            android:imeOptions="actionGo"
            android:inputType="textUri"/>

        <ImageButton
            android:id="@+id/btnExtensions"
            android:layout_width="42dp"
            android:layout_height="42dp"
            android:layout_marginStart="6dp"
            android:background="@drawable/pill_bg"
            android:src="@android:drawable/ic_menu_manage"
            android:tint="#4DA6FF"/>

        <ImageButton
            android:id="@+id/btnPinPage"
            android:layout_width="42dp"
            android:layout_height="42dp"
            android:layout_marginStart="6dp"
            android:background="@drawable/pill_bg"
            android:src="@android:drawable/btn_star_big_off"
            android:tint="#FFD166"/>
    </LinearLayout>

    <FrameLayout
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_weight="1">

        <ScrollView
            android:id="@+id/homeScrollView"
            android:layout_width="match_parent"
            android:layout_height="match_parent"
            android:fillViewport="true">

            <LinearLayout
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:orientation="vertical"
                android:padding="16dp">

                <FrameLayout
                    android:layout_width="match_parent"
                    android:layout_height="210dp"
                    android:layout_marginBottom="16dp">

                    <ImageView
                        android:id="@+id/ivLionHero"
                        android:layout_width="match_parent"
                        android:layout_height="match_parent"
                        android:src="@drawable/lion_logo"
                        android:scaleType="centerCrop"/>

                    <View
                        android:layout_width="match_parent"
                        android:layout_height="match_parent"
                        android:background="@drawable/lion_fade_horizontal"/>

                    <View
                        android:layout_width="match_parent"
                        android:layout_height="match_parent"
                        android:background="@drawable/lion_fade_vertical"/>

                    <LinearLayout
                        android:layout_width="match_parent"
                        android:layout_height="wrap_content"
                        android:layout_gravity="bottom"
                        android:orientation="vertical"
                        android:padding="12dp">

                        <TextView
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:text="THE LION KING"
                            android:textColor="#4DA6FF"
                            android:textStyle="bold"
                            android:letterSpacing="0.12"
                            android:textSize="12sp"/>

                        <TextView
                            android:id="@+id/tvCardHeading"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:text="Schild aktiv • 0 blockiert"
                            android:textColor="#FFFFFF"
                            android:textStyle="bold"
                            android:textSize="18sp"
                            android:layout_marginTop="2dp"/>

                        <TextView
                            android:id="@+id/tvCardSubtext"
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:text="Filterlisten bereit • YouTube Shorts Schutz"
                            android:textColor="#9AA6C4"
                            android:textSize="13sp"
                            android:layout_marginTop="2dp"/>
                    </LinearLayout>
                </FrameLayout>

                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:orientation="horizontal"
                    android:gravity="center_vertical"
                    android:layout_marginBottom="8dp">

                    <TextView
                        android:layout_width="0dp"
                        android:layout_height="wrap_content"
                        android:layout_weight="1"
                        android:text="Angeheftete Seiten"
                        android:textColor="#FFFFFF"
                        android:textStyle="bold"
                        android:textSize="15sp"/>

                    <TextView
                        android:id="@+id/tvAddCustomPin"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="+ Seite hinzufügen"
                        android:textColor="#4DA6FF"
                        android:textSize="13sp"
                        android:padding="6dp"/>
                </LinearLayout>

                <LinearLayout
                    android:id="@+id/pinnedContainer"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:orientation="vertical"
                    android:layout_marginBottom="16dp"/>

                <LinearLayout
                    android:id="@+id/cardExtensionsQuick"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:orientation="vertical"
                    android:background="@drawable/card_bg"
                    android:padding="16dp">

                    <TextView
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="Erweiterungen &amp; Schutz"
                        android:textColor="#FFFFFF"
                        android:textStyle="bold"
                        android:textSize="15sp"/>

                    <TextView
                        android:id="@+id/tvExtensionSummary"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="Tippe hier für Adblocker, Filterlisten &amp; YouTube Shorts Blocker"
                        android:textColor="#9AA6C4"
                        android:textSize="13sp"
                        android:layout_marginTop="4dp"/>
                </LinearLayout>
            </LinearLayout>
        </ScrollView>

        <WebView
            android:id="@+id/webView"
            android:layout_width="match_parent"
            android:layout_height="match_parent"
            android:visibility="gone"/>

        <ProgressBar
            android:id="@+id/progressBar"
            style="?android:attr/progressBarStyleHorizontal"
            android:layout_width="match_parent"
            android:layout_height="3dp"
            android:max="100"
            android:visibility="gone"/>
    </FrameLayout>

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="54dp"
        android:orientation="horizontal"
        android:gravity="center"
        android:background="#0F131C"
        android:paddingHorizontal="8dp">

        <ImageButton
            android:id="@+id/btnNavBack"
            android:layout_width="0dp"
            android:layout_height="match_parent"
            android:layout_weight="1"
            android:background="?attr/selectableItemBackgroundBorderless"
            android:src="@android:drawable/ic_media_previous"
            android:tint="#FFFFFF"/>

        <ImageButton
            android:id="@+id/btnNavForward"
            android:layout_width="0dp"
            android:layout_height="match_parent"
            android:layout_weight="1"
            android:background="?attr/selectableItemBackgroundBorderless"
            android:src="@android:drawable/ic_media_next"
            android:tint="#FFFFFF"/>

        <ImageButton
            android:id="@+id/btnNavHome"
            android:layout_width="0dp"
            android:layout_height="match_parent"
            android:layout_weight="1"
            android:background="?attr/selectableItemBackgroundBorderless"
            android:src="@android:drawable/ic_menu_revert"
            android:tint="#4DA6FF"/>

        <FrameLayout
            android:id="@+id/btnTabs"
            android:layout_width="0dp"
            android:layout_height="match_parent"
            android:layout_weight="1"
            android:background="?attr/selectableItemBackgroundBorderless">

            <TextView
                android:id="@+id/tvTabCount"
                android:layout_width="28dp"
                android:layout_height="28dp"
                android:layout_gravity="center"
                android:background="@drawable/pill_bg"
                android:gravity="center"
                android:text="1"
                android:textColor="#FFFFFF"
                android:textStyle="bold"
                android:textSize="13sp"/>
        </FrameLayout>

        <ImageButton
            android:id="@+id/btnNavMenu"
            android:layout_width="0dp"
            android:layout_height="match_parent"
            android:layout_weight="1"
            android:background="?attr/selectableItemBackgroundBorderless"
            android:src="@android:drawable/ic_menu_more"
            android:tint="#FFFFFF"/>
    </LinearLayout>
</LinearLayout>""")
print("Teil 1 fertig!")
