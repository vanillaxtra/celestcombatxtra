package com.shyamstudio.celestcombatXtra.updates;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Merges user config values into a commented YAML template without stripping comments.
 * Walks template lines, tracks the current key path via indent, and patches matching values in place.
 */
final class ConfigTextMerger {
    private static final Pattern KEY_LINE = Pattern.compile("^(\\s*)([^:#\\s][^:]*)\\s*:(.*)$");

    private ConfigTextMerger() {
    }

    static List<String> merge(List<String> templateLines, Map<String, Object> userValues) {
        return merge(templateLines, userValues, path -> false);
    }

    /**
     * @param serverKeyed sections whose keys the server picks (limits, worlds...). The user's entries replace
     *                    the template's as a whole, otherwise entries missing from the template would be lost.
     */
    static List<String> merge(List<String> templateLines, Map<String, Object> userValues,
            Predicate<String> serverKeyed) {
        List<String> out = new ArrayList<>(templateLines.size());
        Deque<Frame> stack = new ArrayDeque<>();
        int i = 0;
        while (i < templateLines.size()) {
            String line = templateLines.get(i);
            String trimmed = line.trim();

            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                out.add(line);
                i++;
                continue;
            }

            Matcher m = KEY_LINE.matcher(line);
            if (!m.matches()) {
                out.add(line);
                i++;
                continue;
            }

            int indent = m.group(1).length();
            String key = m.group(2).trim();
            String rest = m.group(3);

            while (!stack.isEmpty() && stack.peek().indent >= indent) {
                stack.pop();
            }
            String path = stack.isEmpty() ? key : stack.peek().path + "." + key;
            stack.push(new Frame(indent, path));

            if (serverKeyed.test(path)) {
                Map<String, Object> entries = childrenOf(userValues, path);
                if (!entries.isEmpty()) {
                    out.add(m.group(1) + key + ":");
                    int end = skipValueBlock(templateLines, i, indent);
                    for (String skipped : templateLines.subList(i + 1, end)) {
                        if (skipped.trim().startsWith("#")) out.add(skipped);
                    }
                    emitTree(out, " ".repeat(indent + 2), entries);
                    i = end;
                    continue;
                }
            }

            if (!userValues.containsKey(path)) {
                out.add(line);
                i++;
                continue;
            }

            Object userValue = userValues.get(path);

            if (userValue instanceof Collection<?> list) {
                out.add(m.group(1) + key + ":");
                String itemIndent = " ".repeat(indent + 2);
                for (Object item : list) {
                    emitListItem(out, itemIndent, item);
                }
                i = skipValueBlock(templateLines, i, indent);
                continue;
            }

            if (userValue instanceof Map<?, ?> map) {
                out.add(m.group(1) + key + ":");
                String childIndent = " ".repeat(indent + 2);
                for (Map.Entry<?, ?> e : map.entrySet()) {
                    out.add(childIndent + String.valueOf(e.getKey()) + ": " + formatScalar(e.getValue()));
                }
                i = skipValueBlock(templateLines, i, indent);
                continue;
            }

            if (userValue instanceof String text && text.contains("\n")) {
                emitBlock(out, m.group(1), key, repairQuotedBlock(text));
                i = skipValueBlock(templateLines, i, indent);
                continue;
            }

            String scalarText = formatScalar(userValue);

            String inlineComment = extractInlineComment(rest);
            out.add(m.group(1) + key + ": " + scalarText + inlineComment);
            i++;
        }
        return out;
    }

    /** Block text is literal in YAML, so it must not be quoted or escaped. */
    private static void emitBlock(List<String> out, String keyIndent, String key, String text) {
        String indentHint = text.startsWith(" ") ? "2" : "";
        String chomp = text.endsWith("\n") ? "" : "-";
        out.add(keyIndent + key + ": |" + indentHint + chomp);
        for (String line : text.stripTrailing().split("\n", -1)) {
            out.add(line.isEmpty() ? "" : keyIndent + "  " + line);
        }
    }

    /** Up to 1.4.3 every update wrapped block text in another pair of literal quotes; this removes them. */
    private static String repairQuotedBlock(String text) {
        String s = text;
        while (s.startsWith("\"") && s.stripTrailing().endsWith("\n\"")) {
            s = s.stripTrailing();
            s = s.substring(1, s.length() - 1).replaceAll("\\\\([\"\\\\])", "$1");
        }
        return s;
    }

    /** Rebuilds the nested entries below {@code path} from the flattened values. */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> childrenOf(Map<String, Object> userValues, String path) {
        Map<String, Object> root = new LinkedHashMap<>();
        if (userValues.get(path) instanceof Map<?, ?> direct) {
            direct.forEach((k, v) -> root.put(String.valueOf(k), v));
        }
        String prefix = path + ".";
        for (Map.Entry<String, Object> e : userValues.entrySet()) {
            if (!e.getKey().startsWith(prefix)) continue;
            String[] parts = e.getKey().substring(prefix.length()).split("\\.");
            Map<String, Object> node = root;
            for (int p = 0; p < parts.length - 1; p++) {
                node = (Map<String, Object>) node.computeIfAbsent(parts[p], k -> new LinkedHashMap<String, Object>());
            }
            node.put(parts[parts.length - 1], e.getValue());
        }
        return root;
    }

    private static void emitTree(List<String> out, String indent, Map<?, ?> entries) {
        for (Map.Entry<?, ?> e : entries.entrySet()) {
            String key = indent + formatScalar(String.valueOf(e.getKey())) + ":";
            Object value = e.getValue();
            if (value instanceof Map<?, ?> map && !map.isEmpty()) {
                out.add(key);
                emitTree(out, indent + "  ", map);
            } else if (value instanceof Collection<?> list && !list.isEmpty()) {
                out.add(key);
                for (Object item : list) {
                    emitListItem(out, indent + "  ", item);
                }
            } else if (value instanceof Map<?, ?>) {
                out.add(key + " {}");
            } else if (value instanceof Collection<?>) {
                out.add(key + " []");
            } else {
                out.add(key + " " + formatScalar(value));
            }
        }
    }

    private static void emitListItem(List<String> out, String itemIndent, Object item) {
        if (item instanceof Map<?, ?> map) {
            boolean first = true;
            for (Map.Entry<?, ?> e : map.entrySet()) {
                String k = String.valueOf(e.getKey());
                String v = formatScalar(e.getValue());
                if (first) {
                    out.add(itemIndent + "- " + k + ": " + v);
                    first = false;
                } else {
                    out.add(itemIndent + "  " + k + ": " + v);
                }
            }
            if (first) {
                out.add(itemIndent + "- {}");
            }
            return;
        }
        out.add(itemIndent + "- " + formatScalar(item));
    }

    /**
     * Skip the current key's value block (list items / nested keys / folded scalar body).
     * Caller has already consumed the key line at index {@code keyLineIndex}.
     */
    private static int skipValueBlock(List<String> lines, int keyLineIndex, int keyIndent) {
        int i = keyLineIndex + 1;
        while (i < lines.size()) {
            String line = lines.get(i);
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                // stop if next real content is a sibling/parent key
                int j = i + 1;
                while (j < lines.size()) {
                    String peek = lines.get(j).trim();
                    if (!peek.isEmpty() && !peek.startsWith("#")) break;
                    j++;
                }
                if (j >= lines.size()) {
                    return lines.size();
                }
                int nextIndent = leadingSpaces(lines.get(j));
                if (nextIndent <= keyIndent && KEY_LINE.matcher(lines.get(j)).matches()) {
                    return i;
                }
                i++;
                continue;
            }
            int indent = leadingSpaces(line);
            if (indent <= keyIndent) {
                return i;
            }
            i++;
        }
        return i;
    }

    private static String extractInlineComment(String rest) {
        if (rest == null) return "";
        String s = rest.trim();
        if (s.isEmpty()) return "";
        // strip value, keep trailing comment
        boolean inSingle = false;
        boolean inDouble = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\'' && !inDouble) inSingle = !inSingle;
            else if (c == '"' && !inSingle) inDouble = !inDouble;
            else if (c == '#' && !inSingle && !inDouble) {
                return " " + s.substring(i);
            }
        }
        return "";
    }

    static String formatScalar(Object value) {
        if (value == null) return "null";
        if (value instanceof Boolean || value instanceof Number) {
            return value.toString();
        }
        String s = String.valueOf(value);
        if (s.isEmpty()) return "\"\"";
        if (needsQuotes(s)) {
            return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
        }
        return s;
    }

    private static boolean needsQuotes(String s) {
        if ("true".equalsIgnoreCase(s) || "false".equalsIgnoreCase(s)
                || "null".equalsIgnoreCase(s) || "yes".equalsIgnoreCase(s)
                || "no".equalsIgnoreCase(s)) {
            return true;
        }
        if (Character.isDigit(s.charAt(0)) || s.charAt(0) == '-' || s.charAt(0) == '+') {
            try {
                Double.parseDouble(s);
                return true;
            } catch (NumberFormatException ignored) {
                // not a number
            }
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == ':' || c == '#' || c == '{' || c == '}' || c == '[' || c == ']'
                    || c == ',' || c == '&' || c == '*' || c == '!' || c == '|' || c == '>'
                    || c == '\'' || c == '"' || c == '%' || c == '@' || c == '`') {
                return true;
            }
            if (Character.isWhitespace(c)) return true;
        }
        return false;
    }

    private static int leadingSpaces(String line) {
        int n = 0;
        while (n < line.length() && line.charAt(n) == ' ') n++;
        return n;
    }

    private record Frame(int indent, String path) {
    }

    // runnable check: java ...ConfigTextMerger
    public static void main(String[] args) {
        List<String> template = List.of(
                "# keep me",
                "combat:",
                "  duration: 30s  # seconds",
                "  blocked_commands:",
                "    - \"logout\"",
                "    - \"tpa\"",
                "  nametag:",
                "    enabled: false"
        );
        Map<String, Object> user = Map.of(
                "combat.duration", "45s",
                "combat.blocked_commands", List.of("home", "spawn"),
                "combat.nametag.enabled", true
        );
        List<String> merged = merge(template, user);
        String joined = String.join("\n", merged);
        assert joined.contains("# keep me") : "comments must survive";
        assert joined.matches("(?s).*duration: 45s\\s+# seconds.*") : "scalar + inline comment";
        assert joined.contains("- home") && joined.contains("- spawn") : "list replaced";
        assert !joined.contains("logout") : "old list items removed";
        assert joined.contains("enabled: true") : "nested scalar patched";

        List<String> limitsTemplate = List.of(
                "limiter:",
                "  worlds: {}",
                "  limits:",
                "    # ids",
                "    protection: 4",
                "    sharpness: 5",
                "",
                "# next",
                "next:",
                "  a: 1");
        Map<String, Object> limits = new LinkedHashMap<>();
        limits.put("limiter.worlds.world_nether", false);
        limits.put("limiter.limits.sharpness", 3);
        limits.put("limiter.limits.minecraft:unbreaking", 2);
        limits.put("next.a", 7);
        List<String> mergedLimits = merge(limitsTemplate, limits,
                p -> p.endsWith(".limits") || p.endsWith(".worlds"));
        assert mergedLimits.equals(List.of(
                "limiter:",
                "  worlds:",
                "    world_nether: false",
                "  limits:",
                "    # ids",
                "    sharpness: 3",
                "    \"minecraft:unbreaking\": 2",
                "",
                "# next",
                "next:",
                "  a: 7")) : "server-keyed entries survive: " + mergedLimits;

        List<String> blockTemplate = List.of("help:", "  message: |", "    &cDefault:", "", "next: 1");
        String text = "&cUsage: \"x\"\n\n  /ccx\n";
        String once = "\"&cUsage: \\\"x\\\"\n\n  /ccx\n\"\n";
        String twice = "\"\\\"&cUsage: \\\\\\\"x\\\\\\\"\n\n  /ccx\n\\\"\n\"\n";
        List<String> wanted = List.of("help:", "  message: |", "    &cUsage: \"x\"", "", "      /ccx", "", "next: 1");
        for (String stored : List.of(text, once, twice)) {
            List<String> block = merge(blockTemplate, Map.of("help.message", stored));
            assert block.equals(wanted) : "block text stays literal: " + block;
        }
        System.out.println("ConfigTextMerger self-check ok");
    }
}
