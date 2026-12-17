import struct
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MAIN = ROOT / 'app/src/main'
ANDROID = '{http://schemas.android.com/apk/res/android}'


class ReleaseTests(unittest.TestCase):
    def test_launcher_resources(self):
        app = ET.parse(MAIN / 'AndroidManifest.xml').find('application')
        for attr in ['icon', 'roundIcon']:
            name = app.attrib[ANDROID + attr].split('/')[1]
            xml = MAIN / 'res/mipmap-anydpi-v26' / (name + '.xml')
            icon = ET.parse(xml).getroot()
            self.assertEqual(icon.tag, 'adaptive-icon')
            self.assertEqual(icon.find('foreground').attrib[ANDROID+'drawable'],
                             '@mipmap/ic_launcher_foreground')
        for n, density in enumerate(['mdpi', 'hdpi', 'xhdpi', 'xxhdpi', 'xxxhdpi']):
            folder = MAIN / 'res' / ('mipmap-' + density)
            for name, size in [('ic_launcher', 48), ('ic_launcher_foreground', 108)]:
                side = int(size * [1, 1.5, 2, 3, 4][n])
                png = (folder / (name + '.png')).read_bytes()
                self.assertEqual(struct.unpack('>II', png[16:24]), (side, side))

    def test_services_private(self):
        app = ET.parse(MAIN / 'AndroidManifest.xml').find('application')
        services = {s.attrib[ANDROID+'name']: s for s in app.findall('service')}
        for name in ['.MusicService', '.MonitorService', '.RobloxOrientationService']:
            self.assertEqual(services[name].attrib[ANDROID+'exported'], 'false')

    def test_assets(self):
        self.assertEqual([f.name for f in (MAIN / 'assets').iterdir()], ['graphics.rules'])

    def test_android_languages(self):
        import re
        sources = MAIN / 'java/com/zertax/rbxgraphics'
        table = (sources/'Lang.java').read_text()
        entries = re.findall(r'add\("([^"]+)","([^"]+)","([^"]+)"\);', table)
        keys = {es for es, en, pt in entries}
        self.assertEqual(len(keys), len(entries))
        for es, en, pt in entries:
            for translation in [en, pt]:
                self.assertEqual(re.findall(r'%[.0-9]*[fs]', es),
                                 re.findall(r'%[.0-9]*[fs]', translation))
        for path in sources.glob('*.java'):
            for key in re.findall(r'Lang.t\("([^"]+)"\)', path.read_text()):
                self.assertIn(key, keys)

    def test_no_audio_capture_or_global_volume(self):
        manifest = ET.parse(MAIN / 'AndroidManifest.xml')
        permissions = {n.get(ANDROID+'name') for n in manifest.findall('uses-permission')}
        self.assertFalse({'android.permission.RECORD_AUDIO', 'android.permission.MODIFY_AUDIO_SETTINGS',
                          'android.permission.READ_PHONE_STATE'} & permissions)
        for file in (MAIN/'java').rglob('*.java'):
            self.assertNotRegex(file.read_text(), r'\b(AudioRecord|MediaRecorder|setStreamVolume|adjustStreamVolume|adjustVolume|setMicrophoneMute)\b')

    def test_custom_json_requires_explicit_confirmation(self):
        source = (MAIN / 'java/com/zertax/rbxgraphics/MainActivity.java').read_text()
        self.assertIn('setPositiveButton(Lang.t("Aplicar JSON"),(d,w)->confirmImportedFlags(json))', source)
        self.assertEqual(source.count('applyImportedFlags(json)'), 1)
        confirm = source.split('private void confirmImportedFlags(String json)', 1)[1].split('private boolean isTooHot()', 1)[0]
        self.assertIn('setNegativeButton(Lang.t("Cancelar"),null)', confirm)
        self.assertIn('setPositiveButton(Lang.t("Aceptar y aplicar"),(dialog,which)->applyImportedFlags(json))', confirm)
        self.assertIn('no garantiza su funcionamiento ni la ausencia de sanciones', confirm)
