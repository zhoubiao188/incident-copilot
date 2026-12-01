package com.incidentcopilot.agent.tool;

import java.util.Map;

public final class ToolArgs {

    private ToolArgs() {
    }

    public static String string(Map<String, Object> arguments, String key) {
        Object value = arguments.get(key);
        if (value == null || String.valueOf(value).isBlank()) {
            throw new IllegalArgumentException("missing required argument: " + key);
        }
        return String.valueOf(value);
    }

    public static String string(Map<String, Object> arguments, String key, String defaultValue) {
        Object value = arguments.get(key);
        return value == null ? defaultValue : String.valueOf(value);
    }

    public static int integer(Map<String, Object> arguments, String key, int defaultValue) {
        Object value = arguments.get(key);
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("argument " + key + " must be an integer");
        }
    }
}
