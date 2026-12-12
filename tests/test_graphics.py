import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import Mock

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
import desktop
import graphics


class GraphicsTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tmp = tempfile.TemporaryDirectory()
        cls.addClassCleanup(cls.tmp.cleanup)
        subprocess.run(['javac', '-d', cls.tmp.name,
                        'app/src/main/java/com/zertax/rbxgraphics/GraphicsReport.java',
                        'app/src/main/java/com/zertax/rbxgraphics/DiagnosticLog.java',
                        'tests/GraphicsReportTest.java', 'tests/DiagnosticLogTest.java'], cwd=ROOT, check=True)

    def check_both(self, raw, *expected):
        java = subprocess.run(['java', '-cp', self.tmp.name,
                               'com.zertax.rbxgraphics.GraphicsReportTest'],
                              input=raw, text=True, capture_output=True, cwd=ROOT, check=True)
        report = graphics.report(raw)
        self.assertEqual(java.stdout.strip(), report)
        for value in expected:
            self.assertIn(value, report)
        return report

    def test_android_diagnostic(self):
        subprocess.run(['java', '-cp', self.tmp.name, 'com.zertax.rbxgraphics.DiagnosticLogTest'],
                       cwd=ROOT, check=True)

    def test_moto(self):
        raw = (ROOT / 'diagnostico.txt').read_text()
        report = self.check_both(raw, 'OpenGL ES 3.2', 'PowerVR B-Series BXM-8-256',
                                 '1.15@6133110', 'HQ shaders · Desactivado',
                                 'SuperHQ shaders · Desactivado', '2146 × 965', '79.9 %',
                                 '64.00 MiB', '1335', 'Renderizado a textura (GL)',
                                 'Nivel interno (1–21) · Desconocido', 'MSAA activo · Desconocido')
        device = desktop.Device()
        device.serial = 'test'
        device.adb = Mock(side_effect=['14644', raw])
        self.assertEqual(device.diagnostics(), report)
        device.adb.assert_called_with('shell', 'logcat', '-d', '-v', 'raw', '--pid=14644', '-s', 'Roblox')

    def test_vulkan_synthetic(self):
        self.check_both('''GL Renderer: Old
RenderView created[7]
Vulkan Device: GPU test
Vulkan Device: Vendor 123
Vulkan Device: Driver 456
HQ shaders enabled
SuperHQ shaders disabled
[FLog::FRM] Quality level changed from 1 to 21
Max MSAA samples: 8
MSAA samples: 2''', 'API · Vulkan', 'GPU · GPU test', 'Controlador · 456',
                        'HQ shaders · Activado', 'SuperHQ shaders · Desactivado',
                        '(1–21) · 21', '8x', '2x')

    def test_no_inference(self):
        raw = 'QualityLevel: 22\nFFlagDebugGraphicsPreferVulkan=True\nCompiled 642 shaders in 24 ms'
        for log in ('', raw, 'GL Renderer: Old\nRenderView destroyed[4]'):
            self.assertEqual(self.check_both(log).count('Desconocido'), 14)

    def test_rotation(self):
        self.check_both('Window size: 120x60\nSceneManager: resizing main targets to 100x50\n'
                        'Window size: 60x120\nFRMQualityLevel=1', '60 × 120',
                        'Resolución interna · Desconocido', 'superficie · Desconocido', '(1–21) · 1')


if __name__ == '__main__':
    unittest.main()
