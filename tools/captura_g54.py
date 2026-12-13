"""Read-only Roblox telemetry. Only normalized graphic events leave the filter."""
import datetime as dt
import re, subprocess, sys, threading, time
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from desktop import Device
from graphics import RULES

device=Device()
device.connect()
folder=Path('capturas')
folder.mkdir(exist_ok=True)
path=folder/('g54-'+dt.datetime.now().strftime('%Y%m%d-%H%M%S')+'.log')
path.touch(exist_ok=False)
file=path.open('a',buffering=1)
lock=threading.Lock()
def emit(kind,value,stamp=None):
    with lock:
        print(stamp or dt.datetime.now().strftime('%m-%d %H:%M:%S.%f')[:-3],kind,value,sep=' | ',file=file)

def stream():
    args=['adb','-s',device.serial,'logcat','-b','main','-b','events','-v','threadtime','-T','2500','Roblox:V','wm_set_requested_orientation:I','*:S']
    previous={}
    with subprocess.Popen(args,stdout=subprocess.PIPE,text=True,errors='replace') as proc:
        for line in proc.stdout:
            stamp=line[:18]
            fields=line.split(None,5)
            if len(fields)<6:continue
            pid=fields[2]
            orient=re.search(r'wm_set_requested_orientation:\s*\[(\d+),com.roblox.client/.ActivityNativeMain\]',line)
            if orient:
                emit('orientación',orient[1],stamp)
                continue
            if not re.match(r'Roblox\s*:',fields[5]):continue
            msg=re.split(r'\[(?:D?F|S)?Log::[^\]]+\]\s*',fields[5])[-1].strip()
            def event(key,val):
                k=(pid,key)
                old=previous.get(k)
                if val!=old:
                    emit(key,('PID '+pid+' ')+(old+' → ' if old else '')+val,stamp)
                    previous[k]=val
            for key,label in [('level','qualityLevel'),('surface','superficie'),('target','resolución interna'),('gl','API'),('vk','API'),('texture','texturas'),('active','MSAA')]:
                m=RULES[key].search(msg)
                if m:
                    val='×'.join(m.groups()) if key in ('target','surface') else ('Vulkan' if key=='vk' else m[1])
                    event(label,val)
            for m in re.finditer(r'(?i)\b(savedQualityLevel|renderQualityLevel|graphicsQualityLevel|qualityLevel|graphicsMode|graphicsQuality|resolutionScale|renderScale)\b[" ]*[:=]\s*"?([0-9.]+|manual|automatic)\b',msg):
                event(m[1],m[2])
            if re.match('RenderView (created|destroyed)',msg):
                emit('vista',msg.split('[')[0][:20],stamp)
                previous.clear()
    emit('ERROR','Logcat finalizado')

emit('inicio','La hora del evento procede del móvil. Puede incluir historial anterior al inicio.')
reader=threading.Thread(target=stream,daemon=True)
reader.start()
last=None
n=0
while reader.is_alive() and not path.with_suffix('.stop').exists():
    try:
        if n%6==0:
            temp=device.temp()
            emit('batería °C',temp)
            if temp is not None and temp>=45:
                emit('fin','temperatura alta')
                break
        sample=device.frames()
        if sample and sample[2]!=last:
            last=sample[2]
            emit('FPS',f'{sample[0]:.2f} | {sample[1]:.2f} ms')
        else:
            device.layer=None
            emit('FPS','sin fotogramas nuevos')
    except Exception as e:
        emit('error ADB',type(e).__name__)
        device.layer=None
    n+=1
    time.sleep(1)
emit('fin','captura detenida')
