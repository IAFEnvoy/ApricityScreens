package com.iafenvoy.apricityscreens.runtime.value;

import com.google.gson.*;
import com.iafenvoy.apricityscreens.api.PageExtensions;
import net.minecraft.resources.Identifier;
import net.neoforged.fml.ModList;
import org.apache.maven.artifact.versioning.InvalidVersionSpecificationException;
import org.apache.maven.artifact.versioning.VersionRange;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Compiles inert comparisons and bounded logic trees once per mounted page.
 */
public final class Requirements {
    private static final Pattern ATOM = Pattern.compile("(!?)([a-zA-Z0-9_:./#*@-]+)\\s*(?:(==|!=|>=|<=|=|<|>)(.*))?");
    private final Map<String, BooleanSupplier> cache = new HashMap<>();
    private final Function<String, String> read;
    private final Supplier<PageExtensions.Context> context;

    public Requirements(Function<String, String> read, Supplier<PageExtensions.Context> context) {
        this.read = read;
        this.context = context;
    }

    public boolean allowed(String condition) {
        if (condition == null) return true;
        if (condition.isBlank() || condition.length() > 4096) return false;
        return this.cache.computeIfAbsent(condition, source -> {
            String raw = source.strip();
            return this.compile(raw.startsWith("{") ? JsonParser.parseString(raw) : new JsonPrimitive(raw), 0);
        }).getAsBoolean();
    }

    private BooleanSupplier compile(JsonElement node, int depth) {
        if (depth > 12) throw new IllegalArgumentException("Requirement depth");
        if (node.isJsonPrimitive()) {
            String value = node.getAsString();
            if (value.equals("true") || value.equals("false")) return () -> Boolean.parseBoolean(value);
            Matcher match = ATOM.matcher(value);
            if (!match.matches()) throw new IllegalArgumentException("Requirement syntax");
            String key = match.group(2);
            String op = match.group(3);
            String rhs = match.group(4) == null ? "" : match.group(4).trim();
            boolean negate = !match.group(1).isEmpty();
            return () -> negate != compare(this.read.apply(key), op == null ? "truthy" : op, rhs);
        }
        JsonObject object = node.getAsJsonObject();
        if (object.has("not")) {
            BooleanSupplier test = this.compile(object.get("not"), depth + 1);
            return () -> !test.getAsBoolean();
        }
        if (object.has("and") || object.has("or")) {
            boolean and = object.has("and");
            JsonArray items = object.getAsJsonArray(and ? "and" : "or");
            if (items.isEmpty() || items.size() > 32) throw new IllegalArgumentException("Requirement operands");
            BooleanSupplier[] tests = new BooleanSupplier[items.size()];
            for (int i = 0; i < tests.length; i++) tests[i] = this.compile(items.get(i), depth + 1);
            return () -> {
                for (BooleanSupplier test : tests) if (test.getAsBoolean() != and) return !and;
                return and;
            };
        }
        if (object.has("test")) {
            String value = field(object, "value", "");
            Identifier id = Identifier.parse(object.get("test").getAsString());
            return () -> PageExtensions.test(id, this.context.get(), value);
        }
        if (object.has("mod")) {
            String id = object.get("mod").getAsString();
            if (!object.has("range")) return () -> ModList.get().isLoaded(id);
            try {
                VersionRange range = VersionRange.createFromVersionSpec(object.get("range").getAsString());
                boolean result = ModList.get().getModContainerById(id)
                        .map(mod -> range.containsVersion(mod.getModInfo().getVersion())).orElse(false);
                return () -> result;
            } catch (InvalidVersionSpecificationException e) {
                throw new IllegalArgumentException("Invalid version range", e);
            }
        }
        JsonElement binding = object.get("bind");
        String key = binding.isJsonObject() ? binding.toString() : binding.getAsString();
        String fallback = field(object, "default", "");
        String op = field(object, "op", "=");
        String type = field(object, "type", "string");
        if (type.equals("list")) {
            if (!op.equals("contains") || !object.has("value")) throw new IllegalArgumentException("List comparison");
            JsonObject reference = new JsonObject();
            reference.addProperty("bind", key);
            JsonArray args = new JsonArray();
            args.add(binding.isJsonObject() ? binding : reference);
            args.add(object.get("value"));
            JsonObject expression = new JsonObject();
            expression.addProperty("op", "list_contains");
            expression.add("args", args);
            String query = expression.toString();
            return () -> "true".equals(this.read.apply(query));
        }
        String other = object.has("value_bind") ? object.get("value_bind").getAsString() : null;
        String value = field(object, "value", "");
        return () -> {
            String actual = this.read.apply(key);
            String left = actual.isEmpty() ? fallback : actual;
            String right = other == null ? value : this.read.apply(other);
            return switch (type) {
                case "number" -> numeric(left, op, right);
                case "boolean" -> isBoolean(left) && isBoolean(right)
                        && compare(left.toLowerCase(Locale.ROOT), op, right.toLowerCase(Locale.ROOT));
                case "string" -> compare(left, op, right);
                default -> false;
            };
        };
    }

    private static boolean isBoolean(String value) {
        return value.equalsIgnoreCase("true") || value.equalsIgnoreCase("false");
    }

    private static boolean numeric(String left, String op, String right) {
        try {
            double a = Double.parseDouble(left);
            double b = Double.parseDouble(right);
            return Double.isFinite(a) && Double.isFinite(b) && switch (op) {
                case "=", "==" -> a == b;
                case "!=" -> a != b;
                case "<" -> a < b;
                case "<=" -> a <= b;
                case ">" -> a > b;
                case ">=" -> a >= b;
                default -> false;
            };
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    private static String field(JsonObject obj, String name, String fallback) {
        return obj.has(name) ? obj.get(name).getAsString() : fallback;
    }

    public static boolean truth(String value) {
        return !value.isEmpty() && !"false".equalsIgnoreCase(value) && !"0".equals(value);
    }

    private static boolean compare(String left, String op, String right) {
        return switch (op) {
            case "truthy" -> truth(left);
            case "=", "==" -> left.equals(right);
            case "!=" -> !left.equals(right);
            case "contains" -> left.contains(right);
            case "starts_with" -> left.startsWith(right);
            case "ends_with" -> left.endsWith(right);
            case "<", "<=", ">", ">=" -> numeric(left, op, right);
            default -> throw new IllegalArgumentException("Unknown comparison " + op);
        };
    }
}
