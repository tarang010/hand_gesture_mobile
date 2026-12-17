import traceback

from kivy.app import App
from kivy.clock import Clock
from kivy.lang import Builder
from kivy.uix.label import Label
from kivy.uix.popup import Popup
from jnius import autoclass
from android import mActivity
from android.permissions import request_permissions, check_permission

Intent = autoclass('android.content.Intent')
Settings = autoclass('android.provider.Settings')
SettingsSystem = autoclass('android.provider.Settings$System')
SettingsSecure = autoclass('android.provider.Settings$Secure')
Uri = autoclass('android.net.Uri')
Context = autoclass('android.content.Context')
Log = autoclass('android.util.Log')
PKG = 'org.twiliom.gesture'
ACCESSIBILITY_SERVICE = PKG + '.GestureAccessibilityService'

KV = """
#:set GOLD (.83, .69, .22, 1)
<Label>:
    color: GOLD
    text_size: self.width, None
    halign: 'center'
<Button>:
    background_normal: ''
    background_color: GOLD
    color: 0,0,0,1
    bold: True
    size_hint_y: None
    height: '56dp'
FloatLayout:
    canvas.before:
        Color:
            rgba: 0,0,0,1
        Rectangle:
            size: self.size
    Label:
        text: 'Tarang'
        font_size: '42sp'
        bold: True
        color: .83,.69,.22,.10
        canvas.before:
            PushMatrix
            Rotate:
                angle: 40
                origin: self.center
        canvas.after:
            PopMatrix
    BoxLayout:
        orientation: 'vertical'
        padding: '28dp'
        spacing: '16dp'
        Label:
            text: 'Gesture Control'
            font_size: '30sp'
            bold: True
        Label:
            id: status
        Label:
            text: '1 finger: raise/lower to scroll\\n2 fingers: raise/lower for brightness\\n3 fingers: raise/lower for volume\\nOpen hand: play or pause\\nOK sign (hold ~1s): lock\\nThumbs up: screenshot'
            line_height: 1.4
        Button:
            text: 'Start tracking'
            on_release: app.start_tracking()
        Button:
            text: 'Close tracking'
            on_release: app.stop_tracking()
"""

def service_intent():
    return Intent().setClassName(PKG, PKG + '.GestureService')

class GestureApp(App):
    def build(self):
        Clock.schedule_interval(self.refresh, 1)
        return Builder.load_string(KV)

    def on_pause(self):
        return True

    def refresh(self, *_):
        manager = mActivity.getSystemService(Context.ACTIVITY_SERVICE)
        services = manager.getRunningServices(50)
        on = any(services.get(i).service.getClassName() == PKG + '.GestureService'
                 for i in range(services.size()))
        self.root.ids.status.text = 'Tracking is on' if on else 'Tracking is off'

    def open_settings(self, action):
        mActivity.startActivity(Intent(action, Uri.parse('package:' + PKG)))

    def accessibility_enabled(self):
        try:
            enabled = SettingsSecure.getString(mActivity.getContentResolver(),
                                               'enabled_accessibility_services') or ''
        except Exception:
            enabled = ''
        return PKG in enabled and 'GestureAccessibilityService' in enabled

    def start_tracking(self):
        # Any failure here is shown instead of crashing the app.
        try:
            self._start_tracking()
        except Exception:
            report = traceback.format_exc()
            Log.e('Twiliom', report)
            Popup(title='Could not start tracking',
                  content=Label(text=report),
                  size_hint=(0.95, 0.95)).open()

    def _start_tracking(self):
        # asks for one missing permission per tap
        if not check_permission('android.permission.CAMERA'):
            return request_permissions(['android.permission.CAMERA',
                                        'android.permission.POST_NOTIFICATIONS'])
        if not SettingsSystem.canWrite(mActivity):
            return self.open_settings(Settings.ACTION_MANAGE_WRITE_SETTINGS)
        if not self.accessibility_enabled():
            # Scroll, screenshot and lock need the accessibility service enabled.
            return mActivity.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        mActivity.startForegroundService(service_intent())

    def stop_tracking(self):
        mActivity.stopService(service_intent())

GestureApp().run()
