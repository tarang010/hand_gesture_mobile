from kivy.app import App
from kivy.clock import Clock
from kivy.lang import Builder
from jnius import autoclass
from android import mActivity
from android.permissions import request_permissions, check_permission

Intent = autoclass('android.content.Intent')
Settings = autoclass('android.provider.Settings')
SettingsSystem = autoclass('android.provider.Settings$System')
Uri = autoclass('android.net.Uri')
Context = autoclass('android.content.Context')
Component = autoclass('android.content.ComponentName')
PKG = 'org.twiliom.gesture'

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
        text: 'Twiliom Product'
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
            text: '1 finger up/down: volume\\n2 fingers up/down: brightness\\n5 fingers: play or pause\\nPinch once: lock\\nPinch twice: enter password to unlock'
            line_height: 1.4
        Button:
            text: 'Start tracking'
            on_release: app.start_tracking()
        Button:
            text: 'Close tracking'
            on_release: app.stop_tracking()
"""

def service_intent():
    return Intent().setClassName(mActivity, PKG + '.GestureService')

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

    def start_tracking(self):
        # asks for one missing permission per tap
        if not check_permission('android.permission.CAMERA'):
            return request_permissions(['android.permission.CAMERA',
                                        'android.permission.POST_NOTIFICATIONS'])
        if not SettingsSystem.canWrite(mActivity):
            return self.open_settings(Settings.ACTION_MANAGE_WRITE_SETTINGS)
        if not Settings.canDrawOverlays(mActivity):
            return self.open_settings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
        admin = Component(mActivity, PKG + '.AdminReceiver')
        policy = mActivity.getSystemService(Context.DEVICE_POLICY_SERVICE)
        if not policy.isAdminActive(admin):
            intent = Intent('android.app.action.ADD_DEVICE_ADMIN')
            intent.putExtra('android.app.extra.DEVICE_ADMIN', admin)
            return mActivity.startActivity(intent)
        mActivity.startForegroundService(service_intent())

    def stop_tracking(self):
        mActivity.stopService(service_intent())

GestureApp().run()
