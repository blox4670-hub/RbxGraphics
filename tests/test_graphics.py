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
                        'app/src/main/java/com/zertax/rbxgraphics/StartupDetector.java',
                        'app/src/main/java/com/zertax/rbxgraphics/FrameMath.java', 'tests/FrameMathTest.java',
                        'tests/StartupDetectorTest.java',
                        'app/src/main/java/com/zertax/rbxgraphics/GameAudio.java', 'tests/GameAudioTest.java',
                        'app/src/main/java/com/zertax/rbxgraphics/Benchmark.java', 'tests/BenchmarkTest.java',
                        'app/src/main/java/com/zertax/rbxgraphics/AudioClip.java', 'tests/AudioClipTest.java',
                        'app/src/main/java/com/zertax/rbxgraphics/FastFlags.java', 'tests/FastFlagsTest.java',
                        'app/src/main/java/com/zertax/rbxgraphics/EqualPower.java',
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

    def test_game_audio(self):
        subprocess.run(["java", "-cp", self.tmp.name, "com.zertax.rbxgraphics.GameAudioTest"], check=True)

    def test_audio_clip(self):
        subprocess.run(["java", "-cp", self.tmp.name, "com.zertax.rbxgraphics.AudioClipTest"], check=True)

    def test_fastflags(self):
        subprocess.run(["java", "-cp", self.tmp.name, "com.zertax.rbxgraphics.FastFlagsTest"], check=True)

    def test_startup(self):
        subprocess.run(["java", "-cp", self.tmp.name, "com.zertax.rbxgraphics.StartupDetectorTest"], check=True)

    def test_benchmark(self):
        subprocess.run(["java", "-cp", self.tmp.name, "com.zertax.rbxgraphics.BenchmarkTest"], check=True)

    def test_api_variants(self):
        self.check_both("GL_VERSION = OpenGL ES 3.1", "API · OpenGL ES 3.1")
        self.check_both("Vulkan Device Name: Test GPU", "API · Vulkan")
        self.check_both("Vulkan Device: API 1.2", "API · Desconocido")

    def test_frame_math(self):
        subprocess.run(['java', '-cp', self.tmp.name, 'com.zertax.rbxgraphics.FrameMathTest'], check=True)

    def test_quality_fields(self):
        for line in ('[FLog::Other] stats {"qualityLevel": "17", "fps": 60}',
                     'FRM: qualityLevel=17, render=on', 'qualityLevel changed from 2 to 17'):
            self.check_both(line, 'Nivel interno (1–21) · 17')
        self.check_both('[DFLog::HttpTraceError] sample?fps=20&qualityLevel=18&other=0',
                        'Nivel interno (1–21) · 18')
        self.check_both('qualityLevel=0\nqualityLevel=21.5\nqualityLevel=210\nDFIntDebugFRMQualityLevelOverride=3',
                        'Nivel interno (1–21) · Desconocido')

    def test_moto(self):
        raw = (ROOT / 'tests/fixtures/graphics-synthetic.txt').read_text()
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

    def test_g54_vulkan(self):
        self.check_both("""[FLog::Graphics] PowerVR caps: vendorId=4112 supportsTextureMSAA=false supportsHQShaders=false supportsDiscardWithAlphaToCoverage=true
Vulkan Device: PowerVR BXM-8-256
Vulkan: swapchain images 5 present mode 2 format 37 size 1080x2400
Terrain TextureAtlas 4096x2048, tileCount: 7x6, tileSize: 256x256, border: 32, mip: 4
SceneManager: resizing main targets to 965x2146""",
                        'Soporte HQ del motor · No', 'SuperHQ shaders · Desconocido',
                        'MSAA en textura · No admitido por el motor', 'MSAA activo · Desconocido',
                        '79.9 %', 'Atlas del terreno · 4096x2048', 'Calidad de texturas · Desconocido')

    def test_texture_level_is_not_frm(self):
        self.check_both('Texture quality level: 3', 'Calidad de texturas · 3', '(1–21) · Desconocido')
        self.check_both('DFIntTextureQualityOverride=3', 'Calidad de texturas · Desconocido')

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
            self.assertEqual(self.check_both(log).count('Desconocido'), 17)

    def test_rotation(self):
        self.check_both('Window size: 120x60\nSceneManager: resizing main targets to 100x50\n'
                        'Window size: 60x120\nFRMQualityLevel=1', '60 × 120',
                        'Resolución interna · Desconocido', 'superficie · Desconocido', '(1–21) · 1')


if __name__ == '__main__':
    unittest.main()
