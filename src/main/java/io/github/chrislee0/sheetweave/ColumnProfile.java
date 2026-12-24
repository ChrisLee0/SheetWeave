package io.github.chrislee0.sheetweave;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

/** Eagerly validated UTF-8 column defaults. No file or per-export state is retained. */
public final class ColumnProfile {
    public enum Whitespace { COLLAPSE, REMOVE }
    private static final Pattern SPACE = Pattern.compile("[\\p{javaWhitespace}\\p{Z}]+");
    private final Whitespace mode;
    private final String fileName;
    private final Map<String,Map<String,Map<String,String>>> sections = new HashMap<>();

    public static ColumnProfile load(String file) throws IOException { return load(Paths.get(file)); }
    public static ColumnProfile load(Path file) throws IOException { return load(file, Whitespace.COLLAPSE); }
    public static ColumnProfile load(Path file, Whitespace mode) throws IOException {
        try (BufferedReader input = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return new ColumnProfile(input, file, mode);
        }
    }

    private ColumnProfile(BufferedReader input, Path file, Whitespace mode) throws IOException {
        this.mode = Objects.requireNonNull(mode);
        fileName = file.getFileName().toString();
        String scope = "global";
        int line = 0;
        try {
            for (String raw; (raw = input.readLine()) != null;) {
                if (++line == 1 && raw.startsWith("\uFEFF")) raw = raw.substring(1);
                String s = raw.trim();
                if (s.isEmpty() || s.startsWith(";") || s.startsWith("#")) continue;
                if (s.startsWith("[")) {
                    if (!s.endsWith("]")) throw bad("Malformed section");
                    scope = s.substring(1,s.length()-1).trim().toLowerCase(Locale.ROOT);
                    WorkbookWriter.validateSheetName(scope);
                    continue;
                }
                int sep = s.indexOf('=');
                if (sep <= 0) throw bad("Expected header = attributes");
                String key = normalize(s.substring(0,sep));
                if (key.isEmpty() || key.equals("@")) throw bad("Missing column name");
                Map<String,Map<String,String>> rules = sections.computeIfAbsent(scope, k -> new HashMap<>());
                if (rules.putIfAbsent(key, parse(s.substring(sep+1))) != null)
                    throw bad("Duplicate normalized column");
            }
        } catch (IllegalArgumentException ex) {
            throw new SheetWeaveException(file + ":" + line + ": " + ex.getMessage(), ex);
        }
    }

    private static IllegalArgumentException bad(String msg) { return new IllegalArgumentException(msg); }

    private String normalize(String title) {
        if (title.trim().startsWith("@")) return title.trim();
        return SPACE.matcher(title).replaceAll(mode == Whitespace.REMOVE ? "" : " ").trim().toLowerCase(Locale.ROOT);
    }

    void apply(String logical, String sheet, String title, String id, Map<String,String> result, Set<String> matched) {
        apply(logical,sheet,title,id,result,matched,null);
    }

    void unused(RenderTrace trace) {
        sections.forEach((section, rules) -> rules.forEach((key, rule) -> {
            if (!trace.used.contains(rule)) trace.sink.accept(Diagnostic.unused(fileName,section,key));
        }));
    }

    void apply(String logical, String sheet, String title, String id, Map<String,String> result,
               Set<String> matched, RenderTrace trace) {
        String key = normalize(title);
        boolean found = false;
        String logicalKey = logical.toLowerCase(Locale.ROOT);
        String[] scopes = logical.equals(sheet) ? new String[]{"global",logicalKey}
            : new String[]{"global",logicalKey,sheet.toLowerCase(Locale.ROOT)};
        for (String section : scopes) {
            Map<String,Map<String,String>> rules = sections.get(section);
            if (rules == null) continue;
            if (!key.startsWith("@") && rules.containsKey(key)) {
                result.putAll(rules.get(key));
                if (trace!=null) trace.used.add(rules.get(key));
                found = true;
            }
            if (id != null && rules.containsKey("@"+id)) {
                result.putAll(rules.get("@"+id));
                if (trace!=null) trace.used.add(rules.get("@"+id));
            }
        }
        if (found && !matched.add(key)) throw bad("Ambiguous profile match for " + key);
    }

    private static Map<String,String> parse(String text) {
        Map<String,String> result = new HashMap<>();
        boolean quoted = false, inside = false;
        int start = 0;
        for (int i = 0; i <= text.length(); i++) {
            char c = i == text.length() ? ',' : text.charAt(i);
            if (quoted && c == '\\' && i+1 < text.length() && text.charAt(i+1) == '"') i++;
            else if (c == '"') quoted = !quoted;
            else if (!quoted && c == '(') {
                if (inside) throw bad("Nested width arguments");
                inside = true;
            } else if (!quoted && c == ')') {
                if (!inside) throw bad("Unexpected )");
                inside = false;
            } else if (!quoted && !inside && c == ',') {
                attribute(result, text.substring(start,i).trim());
                start = i+1;
            }
        }
        if (quoted || inside) throw bad("Unclosed quote or width arguments");
        return result;
    }

    private static void attribute(Map<String,String> result, String token) {
        int eq = token.startsWith("\"") ? -1 : token.indexOf('=');
        String value = token.substring(eq+1).trim();
        String key = eq < 0 ? "" : token.substring(0,eq).trim().toLowerCase(Locale.ROOT);
        String lower = value.toLowerCase(Locale.ROOT);
        if (eq < 0) {
            if (value.startsWith("\"")) key = "format";
            else if (lower.startsWith("auto")) key = "width";
            else if (lower.equals("hidden") || lower.equals("visible")) {
                key = "hidden";
                lower = Boolean.toString(lower.equals("hidden"));
            }
            else if (lower.matches("left|right|center")) key = "align";
            else if (lower.matches("wrap|nowrap|bold|normal")) {
                key = lower.matches("wrap|nowrap") ? "wrap" : "bold";
                lower = Boolean.toString(lower.equals("wrap") || lower.equals("bold"));
            } else if (lower.matches("[0-9.]+ *(ch|raw|pt|px|mm|cm|in|pc)?")) key = "width";
        }
        switch (key) {
            case "width":
                if (lower.startsWith("auto")) {
                    ColumnWidths.Sample.parse(lower);
                    value = lower;
                } else value = Double.toString(ColumnWidths.parse(value));
                break;
            case "visible": case "hidden":
                if (!lower.matches("true|false")) throw bad("Expected true or false");
                value = Boolean.toString(Boolean.parseBoolean(lower) == key.equals("hidden"));
                key = "hidden";
                break;
            case "font": case "font-family":
                key = "font-family"; value = Styles.family(value); break;
            case "font-size":
                value = Styles.fontSize(value) + "pt"; break;
            case "align":
                if (!lower.matches("left|right|center")) throw bad("Invalid horizontal alignment");
                key = "text-align"; value = lower; break;
            case "vertical":
                if (!lower.matches("top|middle|bottom")) throw bad("Invalid vertical alignment");
                key = "vertical-align"; value = lower; break;
            case "wrap": case "bold":
                if (!lower.matches("true|false")) throw bad("Expected true or false");
                if (key.equals("wrap")) { key = "-excel-wrap-text"; value = lower; }
                else { key = "font-weight"; value = lower.equals("true") ? "bold" : "normal"; }
                break;
            case "format":
                key = Styles.FORMAT;
                if (value.length() < 3 || !value.startsWith("\"") || !value.endsWith("\""))
                    throw bad("Quote the Excel number format");
                StringBuilder format = new StringBuilder();
                for (int j = 1; j < value.length()-1; j++) {
                    char c = value.charAt(j);
                    if ((c == '\\' || c == '"') && j+1 < value.length()-1 && value.charAt(j+1) == '"') {
                        j++; c = '"';
                    } else if (c == '"') throw bad("Unescaped quote");
                    format.append(c);
                }
                value = format.toString();
                if (value.trim().isEmpty()) throw bad("Empty format");
                break;
            default: throw bad("Unknown or empty attribute");
        }
        if (result.put(key, value) != null) throw bad("Duplicate attribute " + key);
    }
}
