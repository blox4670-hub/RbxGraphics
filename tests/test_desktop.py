import sys, unittest, tempfile, json
from pathlib import Path
from unittest.mock import patch
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
import desktop as d
class FakeDevice(d.Device):
    def __init__(self,contents='{"old":true}',temp=35):
        super().__init__();self.serial='test-device';self.contents=contents;self.heat=temp;self.stops=0
    def adb(self,*args,input=None):
        if 'dumpsys' in args and 'battery' in args:return f'  temperature: {int(self.heat*10)}\n'
        if args[1].startswith('if [ -e'):return 'yes\n' if self.contents is not None else 'no\n'
        if args[1]=='cat':return self.contents
        if args[1].startswith('cat >'):self.contents=input;return ''
        if args[1]=='rm':self.contents=None;return ''
        if args[1]=='am':self.stops+=1;return ''
        raise AssertionError(args)
class Test(unittest.TestCase):
    def test_backup(self):
        with tempfile.TemporaryDirectory() as t,patch.object(d,'BACKUP_DIR',Path(t)):
            dev=FakeDevice();original=dev.contents
            dev.apply(d.make_config('vulkan',40,True));self.assertEqual(json.loads(dev.contents)['FIntFRMMaxGrassDistance'],'40')
            dev.apply(d.make_config('opengl',0));self.assertEqual(dev.stops,2)
            dev.restore();self.assertEqual(dev.contents,original);self.assertFalse(dev.backup.exists())
    def test_no_original(self):
        with tempfile.TemporaryDirectory() as t,patch.object(d,'BACKUP_DIR',Path(t)):
            dev=FakeDevice(None);dev.apply(d.make_config());dev.restore();self.assertIsNone(dev.contents)
    def test_hot(self):
        with tempfile.TemporaryDirectory() as t,patch.object(d,'BACKUP_DIR',Path(t)):
            dev=FakeDevice(temp=50);old=dev.contents
            with self.assertRaises(RuntimeError):dev.apply(d.make_config())
            self.assertEqual(dev.contents,old);self.assertEqual(dev.stops,0)
    def test_lod(self):
        prefix='DFIntCSGLevelOfDetailSwitchingDistance'
        self.assertFalse(any(k.startswith(prefix) for k in d.make_config()))
        for name,values in [('Reducción moderada',(125,250,375,500)),('Reducción alta',(50,100,150,200))]:
            config=d.make_config('vulkan',0,True,target_fps=60,lod=name)
            self.assertEqual(tuple(config[prefix+s] for s in ('','L12','L23','L34')),values)
            self.assertEqual(config['DFIntTaskSchedulerTargetFps'],60)
            self.assertEqual(config['FFlagDebugSkyGray'],'True')
        with self.assertRaises(ValueError):d.make_config(lod='inválido')
    def test_target_fps(self):
        key='DFIntTaskSchedulerTargetFps'
        self.assertNotIn(key,d.make_config())
        for fps in (60,90,120):
            config=d.make_config('vulkan',0,True,target_fps=fps)
            self.assertEqual(config[key],fps)
            self.assertEqual(config['FFlagDebugSkyGray'],'True')
            self.assertEqual(config['FIntFRMMaxGrassDistance'],'0')
        for invalid in (0,240,999,True,'120'):
            with self.assertRaises(ValueError):d.make_config(target_fps=invalid)
    def test_fps(self):
        raw='0 0 0\n1 2000000000 3\n1 2033333333 3\n1 2066666666 3\n1 2033333333 3\n1 9223372036854775807 3'
        self.assertAlmostEqual(d.frame_math(raw)[0],30,places=3)
        self.assertIsNone(d.frame_math('0 0 0'))
if __name__=='__main__':unittest.main()
