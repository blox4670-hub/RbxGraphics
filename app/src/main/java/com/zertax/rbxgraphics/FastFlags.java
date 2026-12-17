package com.zertax.rbxgraphics;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Offline review of ClientAppSettings.json. The list does not establish whether a flag has an effect. */
final class FastFlags {
    static final String REVIEWED = "2026-12-15";
    static final String SOURCE = "https://devforum.roblox.com/t/allowlist-for-local-client-configuration-via-fast-flags/3966569/";
    static final int MAX_BYTES = 65_536;
    private static final Set<String> ALLOWED = names(
        "DFIntCSGLevelOfDetailSwitchingDistance", "DFIntCSGLevelOfDetailSwitchingDistanceL12",
        "DFIntCSGLevelOfDetailSwitchingDistanceL23", "DFIntCSGLevelOfDetailSwitchingDistanceL34",
        "FFlagHandleAltEnterFullscreenManually", "DFFlagTextureQualityOverrideEnabled",
        "DFIntTextureQualityOverride", "FIntDebugForceMSAASamples", "DFFlagDisableDPIScale",
        "FFlagDebugGraphicsPreferD3D11", "FFlagDebugSkyGray", "DFFlagDebugPauseVoxelizer",
        "DFIntDebugFRMQualityLevelOverride", "FIntFRMMaxGrassDistance", "FIntFRMMinGrassDistance",
        "FFlagDebugGraphicsPreferVulkan", "FFlagDebugGraphicsPreferOpenGL", "FIntGrassMovementReducedMotionFactor"
    );
    private static final Set<String> DESKTOP_ONLY = names(
        "FFlagHandleAltEnterFullscreenManually", "FFlagDebugGraphicsPreferD3D11"
    );
    private static final String VULKAN = "FFlagDebugGraphicsPreferVulkan";
    private static final String OPENGL = "FFlagDebugGraphicsPreferOpenGL";
    private static final String GRASS_MIN = "FIntFRMMinGrassDistance";
    private static final String GRASS_MAX = "FIntFRMMaxGrassDistance";
    private static final String TEXTURE_LEVEL = "DFIntTextureQualityOverride";
    private static final String TEXTURE_ENABLED = "DFFlagTextureQualityOverrideEnabled";
    private static final String CSG = "DFIntCSGLevelOfDetailSwitchingDistance";
    private static final Pattern INTEGER = Pattern.compile("[+-]?[0-9]{1,11}");

    private static Set<String> names(String... keys) {
        return Collections.unmodifiableSet(new LinkedHashSet<>(java.util.Arrays.asList(keys)));
    }

    enum Status { ACCEPTED, NOT_ALLOWED, INCOMPATIBLE, BAD_VALUE, CONFLICT }
    static final class Review {
        private final Map<String, String> accepted = new LinkedHashMap<>();
        private final Map<String, Status> flags = new LinkedHashMap<>();
        private final Set<String> duplicates = new LinkedHashSet<>();
        boolean invalidSyntax, tooLarge;
        int line, column;

        Map<String, Status> flags() { return Collections.unmodifiableMap(flags); }
        Set<String> duplicates() { return Collections.unmodifiableSet(duplicates); }

        boolean usable() {
            return !invalidSyntax && !tooLarge && duplicates.isEmpty()
                && (!accepted.isEmpty() || flags.isEmpty());
        }

        String json() {
            StringBuilder out = new StringBuilder("{");
            boolean first = true;
            for (Map.Entry<String, String> flag : accepted.entrySet()) {
                if (!first) out.append(',');
                out.append("\n  \"").append(flag.getKey()).append("\": \"").append(flag.getValue()).append('"');
                first = false;
            }
            if (!first) out.append('\n');
            return out.append('}').toString();
        }

        private void conflict(String name) {
            if (accepted.remove(name) != null) flags.put(name, Status.CONFLICT);
        }
    }

    static Review inspect(String text) {
        Review result = new Review();
        if (text.length() > MAX_BYTES || text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAX_BYTES) {
            result.tooLarge = true;
            return result;
        }

        Map<String, Object> values = new LinkedHashMap<>();
        Parser parser = new Parser(text, result.duplicates);
        try {
            parser.object(0, values);
            parser.space();
            if (!parser.atEnd()) throw new SyntaxError();
        } catch (SyntaxError e) {
            result.invalidSyntax = true;
            result.line = 1;
            result.column = 1;
            for (int i = 0; i < parser.index; i++) {
                if (text.charAt(i) == '\n') {
                    result.line++;
                    result.column = 1;
                } else result.column++;
            }
            return result;
        }

        for (Map.Entry<String, Object> entry : values.entrySet()) {
            String key = entry.getKey();
            if (!ALLOWED.contains(key)) {
                result.flags.put(key, Status.NOT_ALLOWED);
                continue;
            }
            String normalized = normalize(key, entry.getValue());
            if (normalized == null) result.flags.put(key, Status.BAD_VALUE);
            else if (DESKTOP_ONLY.contains(key)) result.flags.put(key, Status.INCOMPATIBLE);
            else {
                result.flags.put(key, Status.ACCEPTED);
                result.accepted.put(key, normalized);
            }
        }

        if ("True".equals(result.accepted.get(VULKAN)) && "True".equals(result.accepted.get(OPENGL))) {
            result.conflict(VULKAN);
            result.conflict(OPENGL);
        }
        if (descending(result, GRASS_MIN, GRASS_MAX)) {
            result.conflict(GRASS_MIN);
            result.conflict(GRASS_MAX);
        }
        if ("False".equals(result.accepted.get(TEXTURE_ENABLED))) result.conflict(TEXTURE_LEVEL);

        List<String> distances = new ArrayList<>();
        for (String suffix : new String[]{"", "L12", "L23", "L34"}) {
            String key = CSG + suffix;
            if (result.accepted.containsKey(key)) distances.add(key);
        }
        for (int i = 1; i < distances.size(); i++) {
            if (descending(result, distances.get(i - 1), distances.get(i))) {
                for (String key : distances) result.conflict(key);
                break;
            }
        }
        return result;
    }

    private static boolean descending(Review result, String first, String second) {
        String a = result.accepted.get(first), b = result.accepted.get(second);
        return a != null && b != null && Integer.parseInt(a) > Integer.parseInt(b);
    }

    private static String normalize(String key, Object value) {
        if (key.startsWith("FFlag") || key.startsWith("DFFlag")) {
            if (Boolean.TRUE.equals(value) || (value instanceof String && "true".equalsIgnoreCase((String) value))) return "True";
            if (Boolean.FALSE.equals(value) || (value instanceof String && "false".equalsIgnoreCase((String) value))) return "False";
            return null;
        }
        String raw = value instanceof NumberToken ? ((NumberToken) value).text
            : value instanceof String ? (String) value : "";
        if (!INTEGER.matcher(raw).matches()) return null;
        int number;
        try { number = Integer.parseInt(raw); }
        catch (NumberFormatException e) { return null; }
        if (key.equals(TEXTURE_LEVEL) && (number < 0 || number > 3)) return null;
        if (key.equals("FIntDebugForceMSAASamples") && number != 0 && number != 1 && number != 2 && number != 4 && number != 8) return null;
        if ((key.equals(GRASS_MIN) || key.equals(GRASS_MAX) || key.startsWith(CSG)) && number < 0) return null;
        return Integer.toString(number);
    }

    private static final class NumberToken {
        final String text;
        NumberToken(String text) { this.text = text; }
    }

    private static final class SyntaxError extends Exception {}

    /** Parses JSON strictly, including nested invalid flag values, before any filtering. */
    private static final class Parser {
        private static final Pattern NUMBER = Pattern.compile("-?(?:0|[1-9][0-9]*)(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?");
        private static final Object COMPOSITE = new Object();
        private final String input;
        private final Set<String> duplicates;
        int index;

        Parser(String input, Set<String> duplicates) {
            this.input = input;
            this.duplicates = duplicates;
            if (input.startsWith("\ufeff")) index = 1;
        }

        boolean atEnd() { return index >= input.length(); }
        private char peek() { return atEnd() ? '\0' : input.charAt(index); }
        void space() {
            while (peek() == ' ' || peek() == '\n' || peek() == '\r' || peek() == '\t') index++;
        }
        private boolean take(char expected) {
            if (peek() != expected) return false;
            index++;
            return true;
        }
        private void require(char expected) throws SyntaxError {
            if (!take(expected)) throw new SyntaxError();
        }

        void object(int depth, Map<String, Object> output) throws SyntaxError {
            space();
            require('{');
            space();
            if (take('}')) return;
            Set<String> keys = new LinkedHashSet<>();
            do {
                space();
                String key = string();
                if (!keys.add(key)) duplicates.add(key);
                space();
                require(':');
                Object val = value(depth + 1);
                if (output != null) output.put(key, val);
                space();
            } while (take(','));
            require('}');
        }

        private Object value(int depth) throws SyntaxError {
            if (depth > 32) throw new SyntaxError();
            space();
            switch (peek()) {
                case '"': return string();
                case '{': object(depth, null); return COMPOSITE;
                case '[':
                    index++;
                    space();
                    if (!take(']')) {
                        do { value(depth + 1); space(); } while (take(','));
                        require(']');
                    }
                    return COMPOSITE;
                case 't': literal("true"); return Boolean.TRUE;
                case 'f': literal("false"); return Boolean.FALSE;
                case 'n': literal("null"); return null;
                default:
                    java.util.regex.Matcher number = NUMBER.matcher(input).region(index, input.length());
                    if (!number.lookingAt()) throw new SyntaxError();
                    index = number.end();
                    return new NumberToken(number.group());
            }
        }

        private void literal(String word) throws SyntaxError {
            if (!input.startsWith(word, index)) throw new SyntaxError();
            index += word.length();
        }

        private String string() throws SyntaxError {
            require('"');
            StringBuilder result = new StringBuilder();
            while (!atEnd()) {
                char c = input.charAt(index++);
                if (c == '"') return result.toString();
                if (c < ' ') throw new SyntaxError();
                if (c != '\\') {
                    result.append(c);
                    continue;
                }
                if (atEnd()) throw new SyntaxError();
                c = input.charAt(index++);
                switch (c) {
                    case '"': case '\\': case '/': result.append(c); break;
                    case 'b': result.append('\b'); break;
                    case 'f': result.append('\f'); break;
                    case 'n': result.append('\n'); break;
                    case 'r': result.append('\r'); break;
                    case 't': result.append('\t'); break;
                    case 'u':
                        int code = 0;
                        for (int digit = 0; digit < 4; digit++) {
                            char h = peek();
                            if (!((h >= '0' && h <= '9') || (h >= 'a' && h <= 'f') || (h >= 'A' && h <= 'F'))) throw new SyntaxError();
                            index++;
                            code = code * 16 + Character.digit(h, 16);
                        }
                        result.append((char) code);
                        break;
                    default: throw new SyntaxError();
                }
            }
            throw new SyntaxError();
        }
    }
}
