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
        for name in ['.MusicService', '.MonitorService']:
            self.assertEqual(services[name].attrib[ANDROID+'exported'], 'false')

    def test_assets(self):
        self.assertEqual([f.name for f in (MAIN / 'assets').iterdir()], ['graphics.rules'])
