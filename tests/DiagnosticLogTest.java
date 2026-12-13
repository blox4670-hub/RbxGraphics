package com.zertax.rbxgraphics;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Paths;

public class DiagnosticLogTest {
    interface Task { void run() throws Exception; }

    static void require(boolean condition) {
        if (!condition) throw new AssertionError();
    }

    static void fails(String expected, Task task) throws Exception {
        try { task.run(); }
        catch (SecurityException | IllegalStateException ex) {
            if (ex.getMessage().contains(expected)) return;
            throw ex;
        }
        throw new AssertionError("Falta error: " + expected);
    }

    static String filter(String raw) throws IOException {
        return DiagnosticLog.filter(new BufferedReader(new StringReader(raw)));
    }

    public static void main(String[] args) throws Exception {
        GraphicsReport parser = new GraphicsReport(new FileInputStream("app/src/main/assets/graphics.rules"));
        String raw = Files.readString(Paths.get("tests/fixtures/graphics-synthetic.txt"));
        DiagnosticLog.remember("11", filter("GL_VERSION=OpenGL ES 3.2\n[FLog::Graphics] unrelated secret"));
        String cached=DiagnosticLog.remember("11","qualityLevel=4\n");
        require(!cached.contains("secret") && parser.diagnostic(cached).contains("OpenGL ES 3.2"));
        require(!DiagnosticLog.remember("12","qualityLevel=4\n").contains("OpenGL"));
        String paused = raw.substring(0, raw.indexOf("RenderView created[7]"));
        String historical = parser.diagnostic(filter(paused));
        require(historical.contains("Datos históricos") && historical.contains("PowerVR")
                && historical.contains("965 × 2146"));
        String current = parser.diagnostic(filter(raw));
        require(!current.contains("históricos") && current.contains("2146 × 965"));
        String next = parser.diagnostic(filter(paused + "\n[FLog::Graphics] RenderView created[8]\n"
                + "[FLog::Other]Vulkan Device: GPU nueva"));
        require(next.contains("GPU nueva") && !next.contains("PowerVR") && !next.contains("965 ×"));
        require(DiagnosticLog.check(true,0,"14644","").equals("14644"));
        fails("cerrado", () -> DiagnosticLog.check(true,1,"",""));
        fails("PID", () -> DiagnosticLog.check(true,0,"123 456",""));
        fails("Permiso", () -> DiagnosticLog.check(true,1,"","Permission denied"));
        fails("Permiso", () -> DiagnosticLog.check(false,1,"","Operation not permitted"));
        fails("leer Logcat", () -> DiagnosticLog.check(false,2,"","invalid option"));
        fails("vacío", () -> filter("--------- beginning of main\n"));
        fails("ninguno gráfico", () -> filter("[FLog::Network] status"));
        fails("análisis", () -> parser.diagnostic(filter("[FLog::Graphics] Unknown capability 139264")));
        String stats = filter("[FLog::Other] stats {\"qualityLevel\": 19, \"private\": true}");
        require(!stats.contains("private") && parser.diagnostic(stats).contains("1–21) · 19"));
        String query = filter("[DFLog::HttpTraceError] example?fps=24&qualityLevel=17&other=hidden");
        require(query.trim().equals("qualityLevel=17"));
        require(parser.diagnostic(query).contains("1–21) · 17"));
        fails("ninguno gráfico", () -> filter("[DFLog::HttpTraceError] example?qualityLevel=22&other=value"));
        String before = parser.diagnostic("qualityLevel=1");
        String after = parser.diagnostic("GL Version: OpenGL ES 3.2\nqualityLevel=21\nActive MSAA: 4x");
        require(GraphicsReport.compare(before,after).contains("1 → 21"));
        require(GraphicsReport.compare(null,after).equals(after));
        require(GraphicsReport.compare(after,after).contains("Sin diferencias"));
        require(parser.evidence("FFlagDebugGraphicsPreferVulkan","True").equals("difiere"));
        require(parser.evidence("FIntDebugForceMSAASamples","4").equals("coincide"));
        require(parser.evidence("DFIntTaskSchedulerTargetFps","60").contains("sin evidencia"));
        System.out.println("DiagnosticLog: OK");
    }
}
