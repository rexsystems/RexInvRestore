package me.rexsystems.rexInvRestore.util;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Values for {key} placeholders. Plain values are escaped so names cannot inject formatting.
 * Formatted values are templates from the config and keep their colors.
 */
public final class Placeholders {

    private final Map<String, String> plain = new LinkedHashMap<>();
    private final Map<String, String> formatted = new LinkedHashMap<>();

    public static Placeholders of(String... pairs) {
        Placeholders placeholders = new Placeholders();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            placeholders.put(pairs[i], pairs[i + 1]);
        }
        return placeholders;
    }

    public Placeholders put(String key, Object value) {
        plain.put(key, value == null ? "" : String.valueOf(value));
        return this;
    }

    public Placeholders putFormatted(String key, String template) {
        formatted.put(key, template == null ? "" : template);
        return this;
    }

    public Placeholders copy() {
        Placeholders copy = new Placeholders();
        copy.plain.putAll(plain);
        copy.formatted.putAll(formatted);
        return copy;
    }

    public String get(String key) {
        String value = plain.get(key);
        return value != null ? value : formatted.get(key);
    }

    public String fill(String template) {
        if (template == null) {
            return "";
        }
        String value = template;
        for (Map.Entry<String, String> entry : formatted.entrySet()) {
            value = value.replace("{" + entry.getKey() + "}", entry.getValue());
        }
        return TextParser.apply(value, plain);
    }

    /**
     * A lore line is left out when it uses a placeholder whose value is empty.
     */
    public boolean hidesLine(String line) {
        if (line == null) {
            return true;
        }
        for (Map.Entry<String, String> entry : plain.entrySet()) {
            if (entry.getValue().isEmpty() && line.contains("{" + entry.getKey() + "}")) {
                return true;
            }
        }
        for (Map.Entry<String, String> entry : formatted.entrySet()) {
            if (entry.getValue().isEmpty() && line.contains("{" + entry.getKey() + "}")) {
                return true;
            }
        }
        return false;
    }
}
