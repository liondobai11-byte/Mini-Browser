import re
import xml.etree.ElementTree as ET

p = "app/src/main/AndroidManifest.xml"
with open(p, "r", encoding="utf-8") as f:
    s = f.read()

# Alle fehlerhaften oder doppelten configChanges/supportsPictureInPicture-Einträge bereinigen
s = re.sub(r'\s*android:configChanges=[^\s>]+', '', s)
s = re.sub(r'\s*android:supportsPictureInPicture=[^\s>]+', '', s)

# Sauber genau einmal im MainActivity-Tag eintragen
s = s.replace(
    'android:name=".MainActivity"',
    'android:name=".MainActivity"\n            android:supportsPictureInPicture="true"\n            android:configChanges="orientation|screenSize|smallestScreenSize|screenLayout|keyboardHidden"',
    1
)

# XML-Syntax direkt lokal prüfen
ET.fromstring(s)

with open(p, "w", encoding="utf-8") as f:
    f.write(s)

print("XML_VALID_AND_FIXED_OK")
