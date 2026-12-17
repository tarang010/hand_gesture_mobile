"""Adds the hand model and the two services (camera + accessibility) to the Android build."""
from pathlib import Path
from urllib.request import urlretrieve

MODEL = ("https://storage.googleapis.com/mediapipe-models/hand_landmarker/"
         "hand_landmarker/float16/1/hand_landmarker.task")
PARTS = """
<service android:name="org.twiliom.gesture.GestureService" android:exported="false"
    android:foregroundServiceType="camera" />
<service android:name="org.twiliom.gesture.GestureAccessibilityService" android:exported="false"
    android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE">
    <intent-filter>
        <action android:name="android.accessibilityservice.AccessibilityService" />
    </intent-filter>
    <meta-data android:name="android.accessibilityservice"
        android:resource="@xml/accessibility_service_config" />
</service>
"""

ACCESSIBILITY_CONFIG = (
    '<accessibility-service xmlns:android="http://schemas.android.com/apk/res/android"\n'
    '    android:accessibilityEventTypes="typeAllMask"\n'
    '    android:accessibilityFeedbackType="feedbackGeneric"\n'
    '    android:accessibilityFlags="flagDefault"\n'
    '    android:canPerformGestures="true"\n'
    '    android:canTakeScreenshot="true"\n'
    '    android:notificationTimeout="100"\n'
    '    android:description="@string/app_name" />')


def before_apk_assemble(toolchain):
    main = Path(toolchain._dist.dist_dir) / "src" / "main"
    (main / "assets").mkdir(parents=True, exist_ok=True)
    urlretrieve(MODEL, main / "assets" / "hand_landmarker.task")
    (main / "res" / "xml").mkdir(parents=True, exist_ok=True)
    (main / "res" / "xml" / "accessibility_service_config.xml").write_text(ACCESSIBILITY_CONFIG)
    manifest = main / "AndroidManifest.xml"
    text = manifest.read_text()
    if "GestureService" not in text:
        manifest.write_text(text.replace("</application>", PARTS + "</application>"))
