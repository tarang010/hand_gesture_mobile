"""Adds the model, service, admin receiver and unlock screen to the Android build."""
from pathlib import Path
from urllib.request import urlretrieve

MODEL = ("https://storage.googleapis.com/mediapipe-models/hand_landmarker/"
         "hand_landmarker/float16/1/hand_landmarker.task")
PARTS = """
<service android:name="org.twiliom.gesture.GestureService" android:exported="false"
    android:process=":tracker" android:foregroundServiceType="camera" />
<activity android:name="org.twiliom.gesture.UnlockActivity" android:exported="false"
    android:excludeFromRecents="true" android:taskAffinity=""
    android:theme="@android:style/Theme.Translucent.NoTitleBar" />
<receiver android:name="org.twiliom.gesture.AdminReceiver" android:exported="true"
    android:permission="android.permission.BIND_DEVICE_ADMIN">
    <meta-data android:name="android.app.device_admin" android:resource="@xml/device_admin" />
    <intent-filter><action android:name="android.app.action.DEVICE_ADMIN_ENABLED" /></intent-filter>
</receiver>
"""

def before_apk_assemble(toolchain):
    main = Path(toolchain._dist.dist_dir) / "src" / "main"
    (main / "assets").mkdir(parents=True, exist_ok=True)
    urlretrieve(MODEL, main / "assets" / "hand_landmarker.task")
    (main / "res" / "xml").mkdir(parents=True, exist_ok=True)
    (main / "res" / "xml" / "device_admin.xml").write_text(
        '<device-admin xmlns:android="http://schemas.android.com/apk/res/android">'
        '<uses-policies><force-lock /></uses-policies></device-admin>')
    manifest = main / "AndroidManifest.xml"
    text = manifest.read_text()
    if "GestureService" not in text:
        manifest.write_text(text.replace("</application>", PARTS + "</application>"))
