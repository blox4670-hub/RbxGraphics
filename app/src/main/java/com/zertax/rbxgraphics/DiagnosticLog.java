package com.zertax.rbxgraphics;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.regex.*;

/** Fixed commands only. Never return unrelated application logs over Binder. */
final class DiagnosticLog {
    private static final Pattern TAG = Pattern.compile(
        "\\[(?:D?F|S)?Log::[^\\]]+\\]\\s*", Pattern.CASE_INSENSITIVE);
    private static final Pattern GRAPHICS = Pattern.compile(
        "::(?:Graphics|FRM|Render|Quality|Gfx|Vulkan|OpenGL)", Pattern.CASE_INSENSITIVE);
    private static final Pattern DIRECT = Pattern.compile(
        "^(?:RenderView |GL[ _](?:Renderer|Version)[:=]|Vulkan (?:Device|Driver)|Vulkan: |Terrain TextureAtlas |(?:Active |Effective )?Texture quality|.*PowerVR caps:|Window size:|"
        + "SceneManager: resizing|Video memory size:|Loaded \\d+ shaders|Excluded |"
        + "Ext: GL_|(?:Super)?HQ shaders|FRM|MSAA|Quality ?level|Graphics quality level)", Pattern.CASE_INSENSITIVE);
    private static final Pattern LEVEL = Pattern.compile(
        "(?<!texture)(?:^|[\\s,{;?&])\\\"?(?:FRM|graphics |internal )?quality ?level\\\"?\\s*[:=]\\s*\\\"?([1-9]|1\\d|2[01])\\\"?(?=$|[\\s,;}\\]&])",
        Pattern.CASE_INSENSITIVE);
    private static final Pattern DENIED = Pattern.compile(
        "permission denied|permission denial|not permitted|access denied|EACCES|EPERM|requires .*permission",
        Pattern.CASE_INSENSITIVE);

    static String message(String line) {
        Matcher tag = TAG.matcher(line);
        return (tag.find() ? line.substring(tag.end()) : line).trim();
    }

    static String filter(BufferedReader reader) throws IOException {
        StringBuilder tail = new StringBuilder();
        boolean any = false;
        String line;
        while ((line = reader.readLine()) != null) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("---------")) continue;
            any = true;
            Matcher tag = TAG.matcher(line);
            boolean tagged = tag.find();
            String msg = tagged ? line.substring(tag.end()).trim() : line;
            boolean telemetry = msg.contains("://") || msg.contains("&") ||
                    (tagged && !GRAPHICS.matcher(tag.group()).find() && !DIRECT.matcher(msg).find());
            if (telemetry || (!tagged && !DIRECT.matcher(msg).find())) {
                // Keep only the numeric observation from unrelated telemetry.
                Matcher level = LEVEL.matcher(msg);
                if (!level.find()) continue;
                msg = "qualityLevel=" + level.group(1);
            }
            // Repeated allocation and compilation warnings can evict the initialization.
            if (msg.isEmpty() || msg.startsWith("Allocating UBO ") || msg.startsWith("Error: shader ")
                    || msg.contains("has a non-empty infolog")) continue;
            tail.append(msg).append('\n');
            if (tail.length() > 180000) tail.delete(0, tail.indexOf("\n", 40000)+1);
        }
        if (!any) throw new IllegalStateException("Logcat vacío para Roblox. Abre una experiencia y vuelve a consultar.");
        if (tail.length()==0) throw new IllegalStateException("Logcat contiene mensajes, pero ninguno gráfico reconocible.");
        return tail.toString();
    }

    static String check(boolean pid, int status, String output, String error) {
        if (DENIED.matcher(error).find())
            throw new SecurityException("Permiso denegado al consultar " + (pid ? "el PID" : "Logcat"));
        if (pid && (status==1 || status==0) && output.isEmpty() && error.isEmpty())
            throw new IllegalStateException("Roblox cerrado o sin proceso principal visible.");
        if (status!=0 || (pid && !output.matches("[1-9][0-9]*")))
            throw new IllegalStateException((pid ? "Error al obtener el PID" : "Error al leer Logcat")
                + " (" + status + ") " + error.substring(0, Math.min(160,error.length())));
        return output;
    }

    private static String text(InputStream input) throws IOException {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            StringBuilder result = new StringBuilder();
            String line;
            while ((line=r.readLine())!=null) if (result.length()<1024) result.append(line).append(' ');
            return result.toString().trim();
        }
    }

    private static String query(String pid) throws IOException, InterruptedException, TimeoutException {
        boolean lookup = pid==null;
        ProcessBuilder command = lookup
            ? new ProcessBuilder("/system/bin/pidof","-s","com.roblox.client")
            : new ProcessBuilder("/system/bin/logcat","-d","-v","raw","--pid="+pid,"*:V");
        Process p = command.start();
        FutureTask<String> stderr = new FutureTask<>(() -> text(p.getErrorStream()));
        FutureTask<String> stdout = new FutureTask<>(() -> {
            if (lookup) return text(p.getInputStream());
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(),StandardCharsets.UTF_8))) {
                return filter(r);
            }
        });
        new Thread(stderr).start();
        new Thread(stdout).start();
        try {
            if (!p.waitFor(10,TimeUnit.SECONDS)) throw new TimeoutException();
            String error = stderr.get(2,TimeUnit.SECONDS);
            if (p.exitValue()!=0 || DENIED.matcher(error).find())
                return check(lookup,p.exitValue(),"",error);
            return check(lookup,0,stdout.get(2,TimeUnit.SECONDS),error);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof IllegalStateException) throw (IllegalStateException)e.getCause();
            throw new IOException("Error al leer la salida del proceso",e);
        } finally { p.destroyForcibly(); }
    }

    // Keep only bounded graphics observations in service memory, never raw Logcat.
    private static String owner="", saved="";
    private static final Pattern KEEP=Pattern.compile(
        "^(RenderView (?:created|destroyed)|GL[ _](?:Version|Renderer)|Vulkan Device|Vulkan Driver|"
        +"Window size|Vulkan: (?:swapchain images|resizing window|creating framebuffer)|SceneManager: resizing|"
        +"Terrain TextureAtlas|Video memory size|Loaded [0-9]+ shaders|Active MSAA|MSAA samples|"
        +"(?:Active |Effective )?Texture quality|qualityLevel|(?:Super)?HQ shaders|PowerVR caps:)",
        Pattern.CASE_INSENSITIVE);

    static synchronized String remember(String pid,String fresh) {
        if (!pid.equals(owner)) { saved=""; owner=pid; }
        String merged=saved+fresh;
        java.util.Map<String,String> last=new java.util.LinkedHashMap<>();
        for(String line:merged.split("\n")){
            Matcher m=KEEP.matcher(line);
            if(!m.find() || line.length()>300 || line.contains("://") || line.contains("&"))continue;
            String key=m.group(1).toLowerCase(java.util.Locale.ROOT);
            if(key.equals("renderview created"))last.clear();
            if(key.startsWith("loaded "))key="loaded";
            if(key.equals("vulkan device") && line.matches("(?i)Vulkan Device:\\s*(?:Vendor|Driver|API)\\b.*"))continue;
            last.remove(key);
            last.put(key,line);
        }
        String prior=saved;
        saved=last.isEmpty()?"":String.join("\n",last.values())+"\n";
        return prior+fresh;
    }

    static synchronized String read() {
        try {
            String pid = query(null);
            String result;
            try { result = query(pid); }
            catch (IllegalStateException e) {
                if (!owner.equals(pid) || saved.isEmpty() ||
                        !(e.getMessage().startsWith("Logcat vacío") || e.getMessage().startsWith("Logcat contiene"))) throw e;
                result="";
            }
            if (!pid.equals(query(null))) throw new IllegalStateException("Roblox se reinició. Actualiza otra vez.");
            return remember(pid,result);
        } catch (TimeoutException e) {
            throw new IllegalStateException("Tiempo agotado al consultar PID o Logcat.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Consulta interrumpida.");
        } catch (IOException e) {
            if (DENIED.matcher(e.toString()).find()) throw new SecurityException("Permiso denegado al ejecutar el diagnóstico.");
            throw new IllegalStateException("Error de lectura del diagnóstico: "+e.getMessage());
        }
    }
}
