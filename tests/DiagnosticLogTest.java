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
        String raw = Files.readString(Paths.get("diagnostico.txt"));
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
        System.out.println("DiagnosticLog: OK");
    }
}
