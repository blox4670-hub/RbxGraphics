package com.zertax.rbxgraphics;

import java.io.*;
import java.util.*;
import java.util.regex.*;

final class GraphicsReport {
    private final Map<String, Pattern> rules = new LinkedHashMap<>();
    private final Map<String, String> data = new HashMap<>();
    private long surface, target;

    GraphicsReport(InputStream input) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, "UTF-8"))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int split = line.indexOf(' ');
                rules.put(line.substring(0, split),
                    Pattern.compile(line.substring(split + 1), Pattern.CASE_INSENSITIVE));
            }
        }
    }

    private void reset() {
        data.clear();
        surface = target = 0;
    }

    private void accept(String key, Matcher m) {
        switch (key) {
            case "reset":
                reset();
                break;
            case "surface":
            case "target":
                long width = Long.parseLong(m.group(1)), height = Long.parseLong(m.group(2));
                String size = width + " × " + height;
                if (key.equals("surface")) {
                    if (!size.equals(data.get(key))) {
                        target = 0;
                        data.remove("target");
                    }
                    surface = width * height;
                } else target = width * height;
                if (width * height > 0) data.put(key, size);
                else data.remove(key);
                break;
            case "gl":
            case "vk":
                String api = key.equals("gl") ? m.group(1) : "Vulkan";
                if (data.containsKey("api") && !api.equals(data.get("api"))) reset();
                data.put("api", api);
                if (key.equals("vk")) data.put("gpu", m.group(1));
                else if (m.group(2) != null) data.put("driver", m.group(2));
                break;
            case "on":
            case "off":
            case "state":
                boolean enabled = key.equals("on") ||
                    (key.equals("state") && "enabled".equalsIgnoreCase(m.group(2)));
                data.put(m.group(1).toUpperCase(Locale.ROOT), enabled ? "Activado" : "Desactivado");
                break;
            case "caps":
                data.put("ext", Boolean.parseBoolean(m.group(1)) ? "Admitido por el motor" : "No admitido por el motor");
                data.put("hqSupport", Boolean.parseBoolean(m.group(2)) ? "Sí" : "No");
                break;
            case "ext":
                data.put(key, "Renderizado a textura (GL)");
                break;
            case "memory":
                data.put(key, String.format(Locale.ROOT, "%.2f MiB", Long.parseLong(m.group(1))/1048576.0));
                break;
            case "max":
            case "active":
                data.put(key, m.group(1) + "x");
                break;
            default:
                data.put(key, m.group(1));
        }
    }

    private String field(String key, String label) {
        return label + " · " + data.getOrDefault(key, "Desconocido") + "\n";
    }

    static String compare(String before, String after) {
        if (before == null) return after;
        StringBuilder result = new StringBuilder(after);
        result.append("\n\nAntes → después · cambios observados");
        if (before.startsWith("Última vista cerrada")) result.append("\nAntes: vista cerrada");
        Map<String,String> fields = new HashMap<>();
        for (String line : before.split("\n")) {
            int split = line.indexOf(" · ");
            if (split > 0) fields.put(line.substring(0,split),line.substring(split+3));
        }
        int changes = 0;
        for (String line : after.split("\n")) {
            int split = line.indexOf(" · ");
            if (split < 0) continue;
            String key = line.substring(0,split), value = line.substring(split+3);
            String old = fields.get(key);
            if (old == null || old.equals(value)) continue;
            result.append("\n").append(key).append(" · ").append(old).append(" → ").append(value);
            changes++;
        }
        if (changes == 0) result.append("\nSin diferencias en los campos disponibles.");
        return result.toString();
    }

    String evidence(String key, String value) {
        String observed;
        String expected;
        if (key.equals("DFIntTextureQualityOverride")) {
            observed = data.get("texture");
            expected = value;
        } else if (key.equals("FIntDebugForceMSAASamples")) {
            observed = data.get("active");
            expected = value + "x";
        } else if ((key.equals("FFlagDebugGraphicsPreferVulkan") ||
                    key.equals("FFlagDebugGraphicsPreferOpenGL")) && value.equalsIgnoreCase("true")) {
            observed = data.get("api");
            expected = key.endsWith("Vulkan") ? "Vulkan" : "OpenGL";
        } else return "sin evidencia directa";
        if (observed == null) return "sin dato";
        return observed.startsWith(expected) ? "coincide" : "difiere";
    }

    String report(String log) { return parse(log, false); }

    String diagnostic(String log) {
        if (log == null || log.trim().isEmpty()) throw new IllegalStateException("Logcat vacío para Roblox.");
        return parse(log, true);
    }

    private String parse(String log, boolean keepClosed) {
        boolean closed = false;
        reset();
        for (String line : log.split("\\n")) {
            String msg = DiagnosticLog.message(line);
            if (keepClosed && msg.regionMatches(true,0,"RenderView destroyed",0,"RenderView destroyed".length())) {
                closed = true;
                continue;
            }
            if (closed && !msg.regionMatches(true,0,"RenderView created",0,"RenderView created".length())) continue;
            closed = false;
            for (Map.Entry<String, Pattern> rule : rules.entrySet()) {
                Matcher m = rule.getValue().matcher(msg);
                if (m.find()) {
                    accept(rule.getKey(), m);
                    break;
                }
            }
        }
        if (surface > 0 && target > 0)
            data.put("ratio", String.format(Locale.ROOT, "%.1f %%", 100.0*target/surface));
        if (keepClosed && data.isEmpty())
            throw new IllegalStateException("Error de análisis: hay registros gráficos, pero faltan valores reconocibles en la última vista.");
        String notice = closed ? "Última vista cerrada · Datos históricos de este proceso.\n" : "";
        return notice + (field("api","API") + field("gpu","GPU") + field("driver","Controlador")
            + field("HQ","HQ shaders") + field("SUPERHQ","SuperHQ shaders")
            + field("hqSupport","Soporte HQ del motor")
            + field("texture","Calidad de texturas") + field("atlas","Atlas del terreno")
            + field("surface","Superficie") + field("target","Resolución interna")
            + field("ratio","% de píxeles de la superficie") + field("memory","Memoria reportada")
            + field("level","Nivel interno (1–21)") + field("loaded","Shaders del último paquete")
            + field("ext","MSAA en textura") + field("max","MSAA máximo reportado")
            + field("active","MSAA activo")).trim();
    }
}
