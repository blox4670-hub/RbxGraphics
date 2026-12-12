package com.zertax.rbxgraphics;

import java.io.FileInputStream;
import java.nio.file.*;

public class GraphicsReportTest {
    public static void main(String[] args) throws Exception {
        GraphicsReport parser = new GraphicsReport(new FileInputStream("app/src/main/assets/graphics.rules"));
        String input = args.length == 0 ? new String(System.in.readAllBytes(), "UTF-8")
                : Files.readString(Paths.get(args[0]));
        System.out.println(parser.report(input));
    }
}
