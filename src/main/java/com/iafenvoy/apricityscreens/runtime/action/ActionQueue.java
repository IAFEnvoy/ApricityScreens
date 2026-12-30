package com.iafenvoy.apricityscreens.runtime.action;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sighs.apricityui.init.Element;

import java.util.*;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * The queue is owned and discarded by a single mounted document.
 */
public final class ActionQueue {
    private static final Pattern NAME = Pattern.compile("[a-z0-9_.:/-]{1,128}");
    private final Target owner;
    private final Predicate<Runnable> defer;
    private final Map<String, List<Step>> parsed = new HashMap<>();
    private final PriorityQueue<Deferred> pending = new PriorityQueue<>(Comparator.comparingLong(Deferred::due));
    private int generation;
    private boolean busy;
    private boolean cancelled;
    private int budget = 64;
    private long lastReset = System.nanoTime();
    private String last = "-";

    public ActionQueue(Target owner, Predicate<Runnable> defer) {
        this.defer = defer;
        this.owner = owner;
    }

    public String status() {
        return this.last + " queued=" + this.pending.size();
    }

    public void update(long now) {
        if (now - this.lastReset >= 50_000_000L) {
            this.lastReset = now;
            this.budget = 64;
        }
        while (this.budget > 0 && !this.pending.isEmpty() && this.pending.peek().due() <= now) {
            Deferred job = this.pending.remove();
            this.run(job.source(), job.steps(), job.index(), false, true);
        }
    }

    public void clear() {
        this.pending.clear();
        this.cancelled = true;
    }

    public void cancelPending() {
        this.generation++;
        this.pending.clear();
    }

    public boolean emit(Element source, String event, boolean trusted) {
        String raw = source.getAttribute("data-" + event);
        if (raw == null && event.equals("activate")) raw = source.getAttribute("data-click");
        if (raw == null || raw.isBlank()) return false;
        if (this.cancelled) return true;
        if (event.equals("close") || event.equals("suspend")) {
            // The final event has a separate, bounded budget even after a busy frame.
            this.budget = 32;
        } else if (this.busy) return true;
        try {
            this.run(source, this.parsed.computeIfAbsent(raw, ActionQueue::parse), 0, trusted, false);
        } catch (RuntimeException failure) {
            this.owner.error(source, event, failure.getMessage());
        }
        return true;
    }

    public void run(Element source, List<Step> steps, int start, boolean trusted, boolean resumed) {
        this.busy = true;
        try {
            for (int i = start; i < steps.size() && !this.cancelled; i++) {
                if (--this.budget < 0) {
                    this.owner.error(source, "action", "rate limit");
                    return;
                }
                Step step = steps.get(i);
                if (step.delayMs() > 0 && !(resumed && start == i)) {
                    if (this.pending.size() < 32)
                        this.pending.add(new Deferred(System.nanoTime() + step.delayMs() * 1_000_000L, source, steps, i));
                    else this.owner.error(source, step.action(), "queue full");
                    return;
                }
                if (!this.owner.allowed(step.condition())) continue;
                this.last = step.action();
                try {
                    if (trusted && switch (this.last) {
                        case "open_screen", "root", "back", "close", "refresh", "open_url" -> true;
                        default -> false;
                    }) {
                        int index = i;
                        int token = this.generation;
                        if (this.defer.test(() -> this.navigate(source, steps, index, token))) {
                            this.last += " queued";
                            return;
                        }
                        this.owner.error(source, this.last, "queue full");
                        if (!step.continueOnError()) return;
                        continue;
                    }
                    if (this.owner.perform(source, step, trusted)) continue;
                    this.owner.error(source, this.last, "rejected");
                } catch (RuntimeException failure) {
                    this.owner.error(source, this.last, failure.getMessage());
                }
                if (!step.continueOnError()) return;
            }
        } finally {
            this.busy = false;
        }
    }

    private void navigate(Element source, List<Step> steps, int index, int token) {
        if (this.cancelled || token != this.generation) return;
        Step step = steps.get(index);
        boolean accepted = false;
        try {
            accepted = this.owner.perform(source, step, true);
            if (!accepted) this.owner.error(source, step.action(), "rejected");
        } catch (RuntimeException failure) {
            this.owner.error(source, step.action(), failure.getMessage());
        }
        this.last = step.action() + (accepted ? " accepted" : " rejected");
        // A successful transition retires the source, including animated exits.
        if (!this.cancelled && token == this.generation && (accepted ? step.action().equals("refresh") : step.continueOnError()))
            this.run(source, steps, index + 1, true, false);
    }

    public static List<Step> parse(String raw) {
        String input = raw.strip();
        if (input.length() > 8192 || input.isEmpty()) throw new IllegalArgumentException("Action length");
        ArrayList<Step> steps = new ArrayList<>();
        if (input.startsWith("[") || input.startsWith("{")) {
            JsonElement json = JsonParser.parseString(input);
            if (json.isJsonArray()) {
                if (json.getAsJsonArray().isEmpty() || json.getAsJsonArray().size() > 32)
                    throw new IllegalArgumentException("Sequence length");
                for (JsonElement item : json.getAsJsonArray()) steps.add(step(item.getAsJsonObject()));
            } else steps.add(step(json.getAsJsonObject()));
        } else {
            int open = input.indexOf('(');
            if (open <= 0 || !input.endsWith(")")) throw new IllegalArgumentException("Expected action(value)");
            JsonObject object = new JsonObject();
            object.addProperty("action", input.substring(0, open));
            object.addProperty("value", input.substring(open + 1, input.length() - 1));
            steps.add(step(object));
        }
        return List.copyOf(steps);
    }

    private static Step step(JsonObject object) {
        String name = object.get("action").getAsString();
        if (!NAME.matcher(name).matches()) throw new IllegalArgumentException("Invalid action name");
        String value = object.has("value") ? object.get("value").getAsString() : "";
        if (value.length() > 2048) throw new IllegalArgumentException("Argument length");
        JsonElement condition = object.get("if");
        if (condition != null) checkDepth(condition, 0);
        int delay = object.has("delay_ms") ? Integer.parseInt(object.get("delay_ms").getAsString()) : 0;
        if (delay < 0 || delay > 60000) throw new IllegalArgumentException("delay_ms");
        return new Step(name, value, object, condition == null ? null : condition.isJsonPrimitive() ?
                condition.getAsString() : condition.toString(), delay,
                object.has("on_error") && "continue".equals(object.get("on_error").getAsString()));
    }

    private static void checkDepth(JsonElement element, int depth) {
        if (depth > 26) throw new IllegalArgumentException("Condition depth");
        if (element.isJsonArray()) element.getAsJsonArray().forEach(child -> checkDepth(child, depth + 1));
        if (element.isJsonObject())
            element.getAsJsonObject().entrySet().forEach(field -> checkDepth(field.getValue(), depth + 1));
    }

    public interface Target {
        boolean allowed(String condition);

        boolean perform(Element source, Step step, boolean trusted);

        void error(Element element, String field, String detail);
    }

    public record Step(String action, String value, JsonObject options, String condition, int delayMs,
                       boolean continueOnError) {
    }

    private record Deferred(long due, Element source, List<Step> steps, int index) {
    }
}
