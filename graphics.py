"""Read only explicit renderer observations from the latest Roblox view."""
import re
from pathlib import Path

RULES = {}
for line in (Path(__file__).resolve().parent / 'app/src/main/assets/graphics.rules').read_text().splitlines():
    key, pattern = line.split(' ', 1)
    RULES[key] = re.compile(pattern, re.I)


def report(log):
    values = {}
    surface = target = None
    for line in log.splitlines():
        msg = line.rsplit('] ', 1)[-1].strip() if 'Log::' in line else line.strip()
        for key, pattern in RULES.items():
            match = pattern.search(msg)
            if not match:
                continue
            if key == 'reset':
                values.clear()
                surface = target = None
            elif key in ('surface', 'target'):
                size = tuple(map(int, match.groups()))
                if key == 'surface' and surface != size:
                    surface, target = size, None
                elif key == 'target':
                    target = size
            elif key in ('gl', 'vk'):
                api = match[1] if key == 'gl' else 'Vulkan'
                if values.get('api', api) != api:
                    values.clear()
                    surface = target = None
                values['api'] = api
                if key == 'vk':
                    values['gpu'] = match[1]
                elif match[2]:
                    values['driver'] = match[2]
            elif key in ('off', 'on', 'state'):
                enabled = key == 'on' or (key == 'state' and match[2].lower() == 'enabled')
                values[match[1].upper()] = 'Activado' if enabled else 'Desactivado'
            elif key == 'caps':
                values['ext'] = 'Admitido por el motor' if match[1].lower() == 'true' else 'No admitido por el motor'
                values['hqSupport'] = 'Sí' if match[2].lower() == 'true' else 'No'
            elif key == 'ext':
                values['ext'] = 'Renderizado a textura (GL)'
            elif key == 'memory':
                values[key] = f'{int(match[1]) / 1048576:.2f} MiB'
            elif key in ('max', 'active'):
                values[key] = match[1] + 'x'
            else:
                values[key] = match[1]
            break
    for key, size in [('surface', surface), ('target', target)]:
        if size and min(size) > 0:
            values[key] = '%d × %d' % size
    if 'surface' in values and 'target' in values:
        values['ratio'] = '%.1f %%' % (100 * target[0] * target[1] / (surface[0] * surface[1]))
    return '\n'.join(label + ' · ' + values.get(key, 'Desconocido') for key, label in [
        ('api', 'API'), ('gpu', 'GPU'), ('driver', 'Controlador'), ('HQ', 'HQ shaders'),
        ('SUPERHQ', 'SuperHQ shaders'), ('hqSupport', 'Soporte HQ del motor'),
        ('texture', 'Calidad de texturas'), ('atlas', 'Atlas del terreno'), ('surface', 'Superficie'), ('target', 'Resolución interna'),
        ('ratio', '% de píxeles de la superficie'), ('memory', 'Memoria reportada'),
        ('level', 'Nivel interno (1–21)'), ('loaded', 'Shaders del último paquete'),
        ('ext', 'MSAA en textura'), ('max', 'MSAA máximo reportado'), ('active', 'MSAA activo')])
