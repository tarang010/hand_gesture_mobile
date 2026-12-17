[app]
title = Tarang
package.name = gesture
package.domain = org.twiliom
source.dir = .
source.include_exts = py,png,jpg
source.exclude_patterns = hook.py
version = 1.0
requirements = python3,kivy==2.3.0,pyjnius,android
orientation = portrait
icon.filename = %(source.dir)s/data/logo.png
android.permissions = CAMERA,FOREGROUND_SERVICE,FOREGROUND_SERVICE_CAMERA,WAKE_LOCK,POST_NOTIFICATIONS,WRITE_SETTINGS,MODIFY_AUDIO_SETTINGS
android.api = 34
android.minapi = 28
android.archs = arm64-v8a
android.accept_sdk_license = True
android.enable_androidx = True
android.add_src = java
android.add_compile_options = "sourceCompatibility = 1.8", "targetCompatibility = 1.8"
android.gradle_dependencies = com.google.mediapipe:tasks-vision:0.10.14,androidx.camera:camera-camera2:1.3.4,androidx.camera:camera-lifecycle:1.3.4,androidx.lifecycle:lifecycle-service:2.7.0
p4a.branch = v2024.01.21
p4a.hook = hook.py
