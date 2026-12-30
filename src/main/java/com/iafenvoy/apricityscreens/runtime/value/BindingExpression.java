package com.iafenvoy.apricityscreens.runtime.value;

import com.google.gson.*;
import net.minecraft.network.chat.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.Locale;
import java.util.function.Function;

/**
 * Bounded JSON value expressions. A binding result is data and is never evaluated as code.
 */
final class BindingExpression {
    private static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();
    private static final int LIMIT = 4096;

    private BindingExpression() {
    }

    static JsonElement parse(String source) {
        if (source.length() > 8192) throw new IllegalArgumentException("Value too long");
        JsonElement value = JSON.fromJson(source, JsonElement.class);
        if (value == null) throw new IllegalArgumentException("Missing JSON value");
        check(value, 0);
        return value;
    }

    private static void check(JsonElement node, int depth) {
        if (depth > 12) throw new IllegalArgumentException("Value depth");
        if (node.isJsonObject()) node.getAsJsonObject().entrySet().forEach(e -> check(e.getValue(), depth + 1));
        if (node.isJsonArray()) node.getAsJsonArray().forEach(e -> check(e, depth + 1));
    }

    static String render(JsonElement root, Function<String, JsonElement> resolve) {
        return text(eval(root, resolve, new int[]{128}));
    }

    private static JsonElement eval(JsonElement node, Function<String, JsonElement> resolve, int[] budget) {
        if (--budget[0] < 0) throw new IllegalArgumentException("Expression too large");
        if (!node.isJsonObject()) return node;
        JsonObject object = node.getAsJsonObject();
        if (object.has("bind")) {
            String key = object.get("bind").getAsString();
            if (key.stripLeading().startsWith("{")) throw new IllegalArgumentException("Nested key");
            return resolve.apply(key);
        }
        JsonArray args = object.getAsJsonArray("args");
        if (args == null || args.isEmpty() || args.size() > 32) throw new IllegalArgumentException("Expression arity");
        JsonElement[] values = new JsonElement[args.size()];
        for (int i = 0; i < values.length; i++) values[i] = eval(args.get(i), resolve, budget);
        JsonElement first = values[0];
        String a = text(first);
        return switch (object.get("op").getAsString()) {
            case "default" -> first.isJsonNull() || first.isJsonPrimitive() && a.isEmpty() ? values[1] : first;
            case "get", "field" -> {
                if (first.isJsonObject()) {
                    JsonElement value = first.getAsJsonObject().get(text(values[1]));
                    yield value == null ? JsonNull.INSTANCE : value;
                }
                int i = integer(values[1]);
                yield first.isJsonArray() && i >= 0 && i < first.getAsJsonArray().size()
                        ? first.getAsJsonArray().get(i) : JsonNull.INSTANCE;
            }
            case "size" -> new JsonPrimitive(first.isJsonArray() ? first.getAsJsonArray().size()
                    : first.isJsonObject() ? first.getAsJsonObject().size() : a.codePointCount(0, a.length()));
            case "list_contains", "contains", "index_of" -> {
                String operation = object.get("op").getAsString();
                if (operation.equals("list_contains") && !first.isJsonArray()) yield new JsonPrimitive(false);
                String b = text(values[1]);
                boolean ignoreCase = values.length > 2 && Boolean.parseBoolean(text(values[2]));
                int index = first.isJsonArray() ? index(first.getAsJsonArray(), b, ignoreCase) : a.indexOf(b);
                if (index >= 0 && !first.isJsonArray()) index = a.codePointCount(0, index);
                yield !operation.equals("index_of") ? new JsonPrimitive(index >= 0) : new JsonPrimitive(index);
            }
            case "join" -> {
                JsonArray list = first.getAsJsonArray();
                if (list.size() > 256) throw new IllegalArgumentException("Join limit");
                yield join(list, text(values[1]));
            }
            case "concat" -> join(Arrays.asList(values), "");
            case "trim" -> new JsonPrimitive(a.strip());
            case "lower" -> new JsonPrimitive(a.toLowerCase(Locale.ROOT));
            case "upper" -> new JsonPrimitive(a.toUpperCase(Locale.ROOT));
            case "local" -> new JsonPrimitive(Component.translatable(a).getString());
            case "substring", "truncate" -> {
                int length = a.codePointCount(0, a.length());
                boolean truncate = object.get("op").getAsString().equals("truncate");
                int from = truncate ? 0 : integer(values[1]);
                int end = truncate ? integer(values[1]) : values.length > 2 ? integer(values[2]) : length;
                yield new JsonPrimitive(a.substring(a.offsetByCodePoints(0, from), a.offsetByCodePoints(0, Math.min(length, end))));
            }
            case "decimal" -> {
                int places = integer(values[1]);
                if (places < 0 || places > 10) throw new IllegalArgumentException("Decimal places");
                yield new JsonPrimitive(BigDecimal.valueOf(number(a)).setScale(places, RoundingMode.HALF_UP).toPlainString());
            }
            default ->
                    new JsonPrimitive(calculate(object.get("op").getAsString(), a, values.length > 1 ? text(values[1]) : ""));
        };
    }

    private static int integer(JsonElement value) {
        return Integer.parseInt(text(value));
    }

    private static String text(JsonElement value) {
        String result = value.isJsonPrimitive() ? value.getAsString() : "";
        if (result.length() > LIMIT) throw new IllegalArgumentException("Expression result too long");
        return result;
    }

    private static JsonPrimitive join(Iterable<JsonElement> values, String separator) {
        StringBuilder result = new StringBuilder();
        boolean start = true;
        for (JsonElement item : values) {
            if (!start) result.append(separator);
            result.append(text(item));
            if (result.length() > LIMIT) throw new IllegalArgumentException("Join length");
            start = false;
        }
        return new JsonPrimitive(result.toString());
    }

    private static int index(JsonArray array, String needle, boolean ignoreCase) {
        if (array.size() > 256) throw new IllegalArgumentException("Search limit");
        for (int i = 0; i < array.size(); i++) {
            if (!array.get(i).isJsonPrimitive()) continue;
            String item = text(array.get(i));
            if (ignoreCase ? item.equalsIgnoreCase(needle) : item.equals(needle)) return i;
        }
        return -1;
    }

    private static double number(String source) {
        double n = Double.parseDouble(source);
        if (!Double.isFinite(n) || Math.abs(n) > 1e12) throw new IllegalArgumentException("Number range");
        return n;
    }

    static String calculate(String operation, String a, String b) {
        double left = number(a);
        double right = operation.equals("round") ? 0 : number(b);
        double result = switch (operation) {
            case "add" -> left + right;
            case "subtract" -> left - right;
            case "multiply" -> left * right;
            case "divide" -> left / right;
            case "mod" -> left % right;
            case "min" -> Math.min(left, right);
            case "max" -> Math.max(left, right);
            case "round" -> Math.round(left);
            default -> throw new IllegalArgumentException("Unknown operation");
        };
        if (!Double.isFinite(result) || Math.abs(result) > 1e12) throw new IllegalArgumentException("Number range");
        return result == (long) result ? Long.toString((long) result) : Double.toString(result);
    }
}
