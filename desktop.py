#!/usr/bin/env python3
"""RbxGraphics desktop companion. Python 3 + Tkinter + ADB, no extra packages."""
import json, re, shutil, subprocess, threading, queue, sys, time
from pathlib import Path
import tkinter as tk
import graphics
from tkinter import ttk, messagebox

PACKAGE = 'com.roblox.client'
CONFIG = '/data/local/tmp/ClientAppSettings.json'
BACKUP_DIR = Path.home()/'.config'/'rbxgraphics'
LAYER_RE = re.compile(r'SurfaceView\[com\.roblox\.client/[^\]]+\]\(BLAST\)(?:#\d+)?')

LOD_PRESETS={'Original':None,'Reducción moderada':(125,250,375,500),'Reducción alta':(50,100,150,200)}

def make_config(api='auto', grass=None, gray=False, msaa=None, texture=None, target_fps=None, lod='Original'):
    assert api in ('auto','vulkan','opengl')
    out = {}
    if api != 'auto':
        out.update(FFlagDebugGraphicsPreferVulkan=str(api=='vulkan'), FFlagDebugGraphicsPreferOpenGL=str(api=='opengl'))
    if grass is not None:
        assert 0 <= grass <= 300
        out.update(FIntFRMMinGrassDistance=str(grass//2), FIntFRMMaxGrassDistance=str(grass))
    if gray: out['FFlagDebugSkyGray']='True'
    if msaa is not None: out['FIntDebugForceMSAASamples']=str(msaa)
    if texture is not None: out.update(DFFlagTextureQualityOverrideEnabled='True',DFIntTextureQualityOverride=str(texture))
    if target_fps is not None:
        if type(target_fps) is not int or target_fps not in (60,90,120): raise ValueError('Objetivo FPS inválido')
        out['DFIntTaskSchedulerTargetFps']=target_fps
    if lod not in LOD_PRESETS: raise ValueError('LOD inválido')
    if LOD_PRESETS[lod] is not None:
        for suffix,distance in zip(('', 'L12', 'L23', 'L34'),LOD_PRESETS[lod]):
            out['DFIntCSGLevelOfDetailSwitchingDistance'+suffix]=distance
    return out

def frame_math(raw):
    stamps=set()
    for line in raw.splitlines():
        p=line.split()
        if len(p)!=3: continue
        try: t=int(p[1])
        except ValueError: continue
        if 0<t<9_000_000_000_000_000_000: stamps.add(t)
    t=sorted(stamps)[-25:]
    if len(t)<2: return None
    ms=(t[-1]-t[0])/1e6/(len(t)-1)
    return (1000/ms,ms,t[-1]) if ms>0 else None

class Device:
    def __init__(self): self.serial=None; self.layer=None
    def adb(self,*args,input=None):
        c=['adb'] + (['-s',self.serial] if self.serial else []) + list(args)
        p=subprocess.run(c,input=input,text=True,capture_output=True,timeout=10)
        if p.returncode: raise RuntimeError((p.stderr or p.stdout or 'ADB devolvió un error').strip())
        return p.stdout
    def connect(self):
        if not shutil.which('adb'): raise RuntimeError('Instala android-tools-adb o adb primero.')
        devices=[line.split()[0] for line in self.adb('devices').splitlines() if line.endswith('\tdevice')]
        if len(devices)!=1: raise RuntimeError('Conecta y autoriza exactamente un teléfono por ADB.')
        self.serial=devices[0];self.layer=None
        return 'Conectado · '+self.adb('shell','getprop','ro.product.model').strip()
    @property
    def backup(self):
        if not self.serial: raise RuntimeError('Conecta primero')
        return BACKUP_DIR/(re.sub(r'[^a-zA-Z0-9_-]','_',self.serial)+'.json')
    def apply(self, cfg):
        t=self.temp()
        if t is not None and t>=45: raise RuntimeError('Batería caliente; espera a que se enfríe.')
        if not self.backup.exists():
            exists=self.adb('shell',f'if [ -e {CONFIG} ]; then echo yes; else echo no; fi').strip()=='yes'
            original=self.adb('shell','cat',CONFIG) if exists else None
            self.backup.parent.mkdir(parents=True,exist_ok=True)
            self.backup.write_text(json.dumps({'exists':exists,'original':original}),encoding='utf-8')
        data=json.dumps(cfg,separators=(',',':'))
        self.adb('shell',f'cat > {CONFIG}',input=data)
        if self.adb('shell','cat',CONFIG)!=data: raise RuntimeError('No se pudo verificar el archivo.')
        self.adb('shell','am','force-stop',PACKAGE);self.layer=None
        return 'Ajustes escritos y verificados. Roblox cerrado.'
    def restore(self):
        if not self.backup.exists(): raise RuntimeError('No hay copia guardada.')
        original=json.loads(self.backup.read_text(encoding='utf-8'))
        if original['exists']:
            self.adb('shell',f'cat > {CONFIG}',input=original['original'])
            if self.adb('shell','cat',CONFIG)!=original['original']: raise RuntimeError('No se pudo verificar la restauración.')
        else: self.adb('shell','rm','-f',CONFIG)
        self.adb('shell','am','force-stop',PACKAGE);self.layer=None;self.backup.unlink()
        return 'Configuración original restaurada.'
    def temp(self):
        m=re.search(r'^\s*temperature:\s*(-?\d+)',self.adb('shell','dumpsys','battery'),re.M)
        return int(m.group(1))/10 if m else None
    def frames(self):
        if not self.layer:
            layers=LAYER_RE.findall(self.adb('shell','dumpsys','SurfaceFlinger','--list'))
            if not layers:return None
            self.layer=max(layers,key=lambda x:int(x.rsplit('#',1)[-1]) if '#' in x else 0)
        sample=frame_math(self.adb('shell',f'dumpsys SurfaceFlinger --latency "{self.layer}"'))
        if sample is None:self.layer=None
        return sample
    def diagnostics(self):
        if not self.serial:
            raise RuntimeError('Conecta ADB primero.')
        pid = self.adb('shell', 'pidof', '-s', PACKAGE).strip()
        if not pid.isdigit():
            raise RuntimeError('Roblox no está abierto.')
        raw = self.adb('shell', 'logcat', '-d', '-v', 'raw', '--pid='+pid, '-s', 'Roblox')
        tags = re.compile(r'\[(?:F|DF)Log::(?:Graphics|FRM|Render|Quality)[^\]]*\]')
        return graphics.report('\n'.join(line for line in raw.splitlines() if tags.search(line) or graphics.RULES["level"].search(line)))

    def renderer(self):
        pid=self.adb('shell','pidof','-s',PACKAGE).strip()
        if not pid.isdigit():return 'Roblox no está abierto'
        raw=self.adb('shell','logcat','-d','--pid='+pid,'-s','Roblox')
        vals=re.findall(r'(?:GL Version:|Vulkan Device:)\s*([^\n]+)',raw)
        vals=[x for x in vals if not x.startswith(('Vendor','Driver','API'))]
        return vals[-1].strip() if vals else 'API no identificada'

class App:
    def __init__(self,root):
        self.root=root;root.title('RbxGraphics · ADB companion');root.geometry('880x690');root.minsize(770,630);root.configure(bg='#10141e');self.device=Device();self.q=queue.Queue();self.busy=False;self.monitor=False;self.stop=threading.Event();self.last=0;self.samples=[];self.monitor_thread=None
        style=ttk.Style();style.theme_use('clam');style.configure('.',background='#1a2231',foreground='#ecf2fa',fieldbackground='#29364a',font=('Sans',10));style.configure('TButton',background='#29364a',foreground='#ecf2fa',padding=9);style.configure('Accent.TButton',background='#287d63',foreground='white');style.map('TButton',background=[('active','#3a4a60')]);style.configure('TCheckbutton',background='#1a2231');style.configure('TCombobox',fieldbackground='#29364a',background='#29364a',foreground='white');style.map('TCombobox',fieldbackground=[('readonly','#29364a')],foreground=[('readonly','white')]);style.configure('Horizontal.TScale',background='#1a2231',troughcolor='#29364a')
        outer=tk.Frame(root,bg='#10141e');outer.pack(fill='both',expand=True,padx=22,pady=17)
        self.label(outer,'ZERTAX / LABS    •    0.1.6 ALPHA',10,'#78e0b1','#10141e').pack(anchor='w');self.label(outer,'RbxGraphics',29,'#ecf2fa','#10141e').pack(anchor='w');self.label(outer,'Configuración gráfica · Monitor ADB · Linux',11,'#a3afc2','#10141e').pack(anchor='w',pady=(0,12))
        viewport=tk.Frame(outer,bg='#10141e');viewport.pack(fill='both',expand=True)
        scroller=tk.Canvas(viewport,bg='#10141e',highlightthickness=0);scrollbar=ttk.Scrollbar(viewport,orient='vertical',command=scroller.yview);scrollbar.pack(side='right',fill='y');scroller.pack(side='left',fill='both',expand=True);scroller.configure(yscrollcommand=scrollbar.set)
        cols=tk.Frame(scroller,bg='#10141e');window=scroller.create_window((0,0),window=cols,anchor='nw')
        cols.bind('<Configure>',lambda e:scroller.configure(scrollregion=scroller.bbox('all')))
        scroller.bind('<Configure>',lambda e:scroller.itemconfigure(window,width=e.width))
        cols.columnconfigure(0,weight=1);cols.columnconfigure(1,weight=1);left=tk.Frame(cols,bg='#10141e');right=tk.Frame(cols,bg='#10141e');left.grid(row=0,column=0,sticky='nsew',padx=(0,8));right.grid(row=0,column=1,sticky='nsew',padx=(8,0));
        c=self.card(left,'01  /  Conexión');self.status=tk.StringVar(value='Sin conectar');self.label(c,self.status,12,'#78e0b1').pack(anchor='w');ttk.Button(c,text='Conectar ADB',command=lambda:self.job(self.device.connect)).pack(fill='x',pady=6)
        c=self.card(left,'02  /  Perfiles');r=tk.Frame(c,bg='#1a2231');r.pack(fill='x');
        for label,mode in [('Rendimiento',0),('Equilibrado',1),('Original',2)]:ttk.Button(r,text=label,command=lambda m=mode:self.profile(m)).pack(side='left',fill='x',expand=True,padx=2)
        self.api=tk.StringVar(value='auto');self.grass_enabled=tk.BooleanVar(value=False);self.grass=tk.IntVar(value=40);self.gray=tk.BooleanVar(value=False);self.msaa=tk.StringVar(value='Original');self.texture=tk.StringVar(value='Original');self.target_fps=tk.StringVar(value='Original');self.lod=tk.StringVar(value='Original');
        c=self.card(left,'03  /  Motor y entorno');self.combo(c,'API gráfica',self.api,['auto','vulkan','opengl']);self.combo(c,'Objetivo FPS (experimental)',self.target_fps,['Original','60','90','120']);self.combo(c,'Calidad geométrica (CSG LOD)',self.lod,list(LOD_PRESETS));ttk.Checkbutton(c,text='Personalizar distancia del césped',variable=self.grass_enabled).pack(anchor='w',pady=4)
        self.grass_label=self.label(c,'40 studs',11,'#78e0b1');self.grass_label.pack(anchor='w');ttk.Scale(c,from_=0,to=300,variable=self.grass,command=lambda v:self.grass_label.config(text=f'{int(float(v))} studs')).pack(fill='x');ttk.Checkbutton(c,text='Cielo gris',variable=self.gray).pack(anchor='w',pady=4)
        c=self.card(left,'04  /  Experimental');self.combo(c,'MSAA solicitado (sin confirmar)',self.msaa,['Original','1','2','4','8']);self.combo(c,'Texturas solicitadas (sin confirmar)',self.texture,['Original','0','1','2','3'])
        c=self.card(right,'05  /  Monitor de rendimiento');self.fps=tk.StringVar(value='— FPS');self.ft=tk.StringVar(value='Frametime —');self.temp=tk.StringVar(value='Batería —');self.label(c,self.fps,31,'#78e0b1').pack(anchor='w');self.label(c,self.ft,11).pack(anchor='w');self.label(c,self.temp,12).pack(anchor='w',pady=8);self.stats=tk.StringVar(value='Media —  |  Mín —  |  Máx —');self.label(c,self.stats,11).pack(anchor='w');self.canvas=tk.Canvas(c,height=100,bg='#10141e',highlightthickness=0);self.canvas.pack(fill='x',pady=8);ttk.Button(c,text='Iniciar monitor',command=self.start_monitor).pack(fill='x');ttk.Button(c,text='Detener monitor',command=self.stop_monitor).pack(fill='x',pady=4);self.label(c,'Pausa automática del monitor a 45 °C de batería.',9,'#a3afc2').pack(anchor='w')
        c=self.card(left,'06  /  Diagnóstico gráfico avanzado')
        self.label(c,'Datos confirmados por Logcat en la última vista. El porcentaje se calcula por píxeles. Sin evidencia aparece «Desconocido».',10,'#a3afc2',wrap=310).pack(anchor='w')
        self.report=tk.StringVar(value='Abre Roblox y consulta el registro.')
        self.label(c,self.report,11,'#78e0b1',wrap=310).pack(anchor='w',pady=8)
        ttk.Button(c,text='Actualizar diagnóstico',command=lambda:self.job(self.device.diagnostics,True)).pack(fill='x')
        c=self.card(right,'07  /  Aplicar y restaurar');ttk.Button(c,text='Aplicar y cerrar Roblox',style='Accent.TButton',command=self.apply).pack(fill='x');ttk.Button(c,text='Abrir Roblox',command=lambda:self.job(lambda:self.device.adb('shell','monkey','-p',PACKAGE,'-c','android.intent.category.LAUNCHER','1'))).pack(fill='x',pady=4);ttk.Button(c,text='Consultar API real',command=lambda:self.job(self.device.renderer)).pack(fill='x');ttk.Button(c,text='Restaurar copia original',command=lambda:self.confirm_restore()).pack(fill='x',pady=4);self.feedback=tk.StringVar(value='Conecta el celular para empezar.');self.label(c,self.feedback,10,'#a3afc2',wrap=350).pack(anchor='w',pady=4)
        self.label(outer,'No modifica APK · Sin root · No afiliado a Roblox Corporation',9,'#a3afc2','#10141e').pack(anchor='w',pady=(6,0));root.after(100,self.poll);root.protocol('WM_DELETE_WINDOW',self.close)
    def label(self,parent,text,size=11,color='#ecf2fa',bg='#1a2231',wrap=0):return tk.Label(parent,textvariable=text if isinstance(text,tk.Variable) else None,text='' if isinstance(text,tk.Variable) else text,font=('Sans',size),fg=color,bg=bg,anchor='w',justify='left',wraplength=wrap)
    def card(self,parent,name):
        c=tk.Frame(parent,bg='#1a2231',padx=14,pady=9);c.pack(fill='x',pady=(0,8));self.label(c,name,13,'#ecf2fa').pack(anchor='w',pady=(0,6));return c
    def combo(self,c,title,var,values):self.label(c,title,10,'#a3afc2').pack(anchor='w');ttk.Combobox(c,textvariable=var,values=values,state='readonly').pack(fill='x',pady=(2,5))
    def profile(self,m):self.api.set('auto' if m==2 else 'vulkan');self.grass_enabled.set(m!=2);self.grass.set(0 if m==0 else 40);self.grass_label.config(text=f'{self.grass.get()} studs');self.gray.set(m==0);self.msaa.set('Original');self.texture.set('Original');self.target_fps.set('Original');self.lod.set('Original');self.feedback.set('Perfil seleccionado. Aplica para guardarlo.')
    def job(self,fn,diagnostic=False):
        if self.busy or self.monitor or (self.monitor_thread and self.monitor_thread.is_alive()):self.feedback.set('Detén el monitor y espera otras operaciones.');return
        if diagnostic:self.report.set('Leyendo Logcat…')
        kind='diagnostic' if diagnostic else 'job'
        self.busy=True;self.feedback.set('Trabajando…')
        def work():
            try:self.q.put((kind,fn(),False))
            except Exception as e:self.q.put((kind,str(e),True))
        threading.Thread(target=work,daemon=True).start()
    def apply(self):
        if not self.device.serial: self.feedback.set('Conecta ADB primero.');return
        if not messagebox.askyesno('Aplicar','Se guardará el JSON y se cerrará Roblox. ¿Continuar?'):return
        cfg=make_config(self.api.get(),self.grass.get() if self.grass_enabled.get() else None,self.gray.get(),None if self.msaa.get()=='Original' else int(self.msaa.get()),None if self.texture.get()=='Original' else int(self.texture.get()),None if self.target_fps.get()=='Original' else int(self.target_fps.get()),self.lod.get());self.job(lambda:self.device.apply(cfg))
    def confirm_restore(self):
        if messagebox.askyesno('Restaurar','¿Restaurar la copia y cerrar Roblox?'):self.job(self.device.restore)
    def start_monitor(self):
        if self.busy or self.monitor or (self.monitor_thread and self.monitor_thread.is_alive()):return
        if not self.device.serial:self.feedback.set('Conecta ADB primero.');return
        self.monitor=True;self.stop.clear();self.samples=[];self.last=0;self.feedback.set('Monitor activo.');self.device.layer=None
        def run():
            last=0
            while not self.stop.is_set():
                try:
                    t=self.device.temp()
                    if t is not None and t>=45:self.q.put(('heat',t));break
                    s=self.device.frames()
                    if s is not None and s[2]==last:self.device.layer=None;s=None
                    if s is not None:last=s[2]
                    self.q.put(('sample',s,t))
                except Exception as e:self.q.put(('monitor_error',str(e)));break
                self.stop.wait(2)
        self.monitor_thread=threading.Thread(target=run,daemon=True);self.monitor_thread.start()
    def stop_monitor(self):self.stop.set();self.monitor=False;self.feedback.set('Monitor detenido.');self.fps.set('— FPS')
    def poll(self):
        while not self.q.empty():
            ev=self.q.get();kind=ev[0]
            if kind=='diagnostic':
                self.busy=False
                self.report.set(('Error: ' if ev[2] else '')+str(ev[1]))
                self.feedback.set('Error de diagnóstico.' if ev[2] else 'Consulta finalizada.')
            elif kind=='job':
                self.busy=False;self.feedback.set(('Error: ' if ev[2] else '')+str(ev[1])[:300]);
                if not ev[2] and str(ev[1]).startswith('Conectado'):self.status.set(ev[1])
            elif kind=='heat':self.stop_monitor();self.temp.set(f'Batería {ev[1]:.1f} °C');messagebox.showwarning('Pausa térmica','Monitor detenido. Cierra Roblox y deja enfriar el teléfono.')
            elif kind=='monitor_error':self.stop_monitor();self.feedback.set('Error: '+ev[1])
            elif kind=='sample' and self.monitor:
                s,t=ev[1:];self.temp.set('Batería —' if t is None else f'Batería {t:.1f} °C')
                if s:
                    self.fps.set(f'{s[0]:.1f} FPS');self.ft.set(f'Frametime {s[1]:.1f} ms');self.samples.append(s[0]);self.stats.set(f'Media {sum(self.samples)/len(self.samples):.1f} | Mín {min(self.samples):.1f} | Máx {max(self.samples):.1f}');self.graph()
                else:self.fps.set('— FPS');self.ft.set('Sin fotogramas nuevos. Abre Roblox.')
        self.root.after(100,self.poll)
    def graph(self):
        self.canvas.delete('all');w=max(1,self.canvas.winfo_width());h=100;v=self.samples[-60:];top=max(60,max(v));
        for y in [0,30,60]:
            yy=h-y/top*h;self.canvas.create_line(0,yy,w,yy,fill='#29364a')
        if len(v)>1:
            coords=[]
            for i,n in enumerate(v):coords.extend([i*w/59,h-n/top*h]);
            self.canvas.create_line(*coords,fill='#78e0b1',width=2)
    def close(self):self.stop.set();self.root.destroy()

if __name__=='__main__':
    if '--self-test' in sys.argv:
        assert make_config('vulkan',0)=={'FFlagDebugGraphicsPreferVulkan':'True','FFlagDebugGraphicsPreferOpenGL':'False','FIntFRMMinGrassDistance':'0','FIntFRMMaxGrassDistance':'0'}
        assert make_config()=={}
        data='16666666\n1 1000000000 3\n1 1033333333 3\n1 1066666666 3\n0 0 0\n1 9223372036854775807 3'
        assert abs(frame_math(data)[0]-30)<.01
        assert frame_math('0 0 0') is None
        assert LAYER_RE.findall('RequestedLayerState{SurfaceView[com.roblox.client/com.roblox.client.ActivityNativeMain](BLAST)#47941 parentId=47940}')[0].endswith('#47941')
        print('Pruebas de configuración, nombres de capa y FPS: OK')
    else:
        root=tk.Tk();App(root);root.mainloop()
