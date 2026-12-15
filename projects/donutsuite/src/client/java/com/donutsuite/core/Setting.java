package com.donutsuite.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonNull;
import java.util.List;
import java.util.function.Supplier;
import java.util.function.Function;

public abstract class Setting<T> {
    public enum Editor { BOOLEAN, NUMBER, CHOICE, TEXT, JSON, COLOR, KEYBIND, ACTION, ITEMS }
    private final String id;
    private final String label;
    private final String description;
    protected T value;

    protected Setting(String id, String label, String description, T defaultValue) {
        this.id = id;
        this.label = label;
        this.description = description;
        this.value = defaultValue;
    }

    public String id() { return id; }
    public String label() { return label; }
    public String description() { return description; }
    public Editor editor() { return Editor.JSON; }
    public double minimum() { return 0; }
    public double maximum() { return 1; }
    public double increment() { return 1; }
    public List<String> options() { return List.of(); }
    public String group() { return ""; }
    public boolean visible() { return true; }
    public T get() { return value; }

    public void set(T value) {
        this.value = value;
        ModuleManager.configChanged();
    }

    public abstract void cycle();
    public abstract JsonElement serialize();
    public abstract void deserialize(JsonElement element);

    public String displayValue() {
        return String.valueOf(value);
    }

    public static final class Bool extends Setting<Boolean> {
        public Bool(String id, String label, String description, boolean defaultValue) {
            super(id, label, description, defaultValue);
        }
        @Override public void cycle() { set(!get()); }
        @Override public Editor editor() { return Editor.BOOLEAN; }
        @Override public JsonElement serialize() { return new JsonPrimitive(get()); }
        @Override public void deserialize(JsonElement element) {
            if (element != null && element.isJsonPrimitive()) value = element.getAsBoolean();
        }
    }

    public static final class Int extends Setting<Integer> {
        private final int min;
        private final int max;
        private final int step;
        public Int(String id, String label, String description, int defaultValue, int min, int max, int step) {
            super(id, label, description, defaultValue);
            this.min = min;
            this.max = max;
            this.step = Math.max(1, step);
        }
        @Override public void cycle() { set(get() + step > max ? min : get() + step); }
        @Override public Editor editor() { return Editor.NUMBER; }
        @Override public double minimum() { return min; }
        @Override public double maximum() { return max; }
        @Override public double increment() { return step; }
        @Override public JsonElement serialize() { return new JsonPrimitive(get()); }
        @Override public void deserialize(JsonElement element) {
            if (element != null && element.isJsonPrimitive()) value = Math.max(min, Math.min(max, element.getAsInt()));
        }
        @Override public String displayValue() { return Integer.toString(get()); }
    }

    public static final class Choice extends Setting<String> {
        private final String[] choices;
        public Choice(String id, String label, String description, String defaultValue, String... choices) {
            super(id, label, description, defaultValue);
            this.choices = choices.clone();
        }
        @Override public void cycle() {
            int index = 0;
            for (int i = 0; i < choices.length; i++) if (choices[i].equals(get())) index = i;
            set(choices[(index + 1) % choices.length]);
        }
        @Override public JsonElement serialize() { return new JsonPrimitive(get()); }
        @Override public Editor editor() { return Editor.CHOICE; }
        @Override public List<String> options() { return List.of(choices); }
        @Override public void deserialize(JsonElement element) {
            if (element != null && element.isJsonPrimitive()) {
                String candidate = element.getAsString();
                for (String choice : choices) if (choice.equals(candidate)) { value = candidate; return; }
            }
        }
    }

    public static final class Text extends Setting<String> {
        public Text(String id, String label, String description, String defaultValue) {
            super(id, label, description, defaultValue);
        }
        @Override public void cycle() { }
        @Override public Editor editor() { return Editor.TEXT; }
        @Override public JsonElement serialize() { return new JsonPrimitive(get()); }
        @Override public void deserialize(JsonElement element) {
            if (element != null && element.isJsonPrimitive()) value = element.getAsString();
        }
        @Override public String displayValue() {
            String text = get();
            return text.length() > 18 ? text.substring(0, 15) + "..." : text;
        }
    }

    /** Live adapter: the source module remains the owner of its setting and validation. */
    public static final class Bound extends Setting<JsonElement> {
        private final Supplier<JsonElement> read;
        private final Function<JsonElement, Boolean> write;
        private final Runnable action;
        private final Supplier<Boolean> shown;
        private final Editor editor;
        private final String group;
        private final double min, max, step;
        private final List<String> choices;
        private Supplier<List<String>> liveChoices;

        public Bound(String id, String label, String description, Editor editor, String group,
                     double min, double max, double step, List<String> choices,
                     Supplier<JsonElement> read, Function<JsonElement, Boolean> write,
                     Supplier<Boolean> shown, Runnable action) {
            super(id, label, description, JsonNull.INSTANCE);
            this.read = read; this.write = write; this.shown = shown; this.action = action;
            this.editor = editor; this.group = group == null ? "" : group;
            this.min = min; this.max = max; this.step = step; this.choices = List.copyOf(choices);
        }
        @Override public Editor editor() { return editor; }
        @Override public String group() { return group; }
        @Override public double minimum() { return min; }
        @Override public double maximum() { return max; }
        @Override public double increment() { return step; }
        /** Choices that follow their source owner, including season-dependent presets. */
        public Bound withOptions(Supplier<List<String>> options) { this.liveChoices = options; return this; }
        @Override public List<String> options() { return liveChoices == null ? choices : List.copyOf(liveChoices.get()); }
        @Override public boolean visible() { return shown == null || shown.get(); }
        @Override public JsonElement get() {
            JsonElement json = read.get();
            return json == null ? JsonNull.INSTANCE : json;
        }
        @Override public void set(JsonElement value) {
            if (write == null || !write.apply(value.deepCopy())) throw new IllegalArgumentException("Setting rejected this value");
            ModuleManager.configChanged();
        }
        @Override public JsonElement serialize() { return get().deepCopy(); }
        @Override public void deserialize(JsonElement value) { if (editor != Editor.ACTION) set(value); }
        @Override public void cycle() {
            switch (editor) {
                case ACTION -> { if (action != null) action.run(); }
                case BOOLEAN -> set(new JsonPrimitive(!get().getAsBoolean()));
                case CHOICE -> {
                    List<String> choices = options();
                    if (!choices.isEmpty()) {
                        int index = choices.indexOf(get().getAsString());
                        set(new JsonPrimitive(choices.get((index + 1) % choices.size())));
                    }
                }
                case NUMBER -> {
                    double next = get().getAsDouble() + step;
                    set(new JsonPrimitive(next > max ? min : next));
                }
                default -> { }
            }
        }
        @Override public String displayValue() {
            JsonElement json = get();
            if (editor == Editor.ACTION) return "Run";
            if (json.isJsonPrimitive()) return json.getAsString();
            if (json.isJsonArray()) return json.getAsJsonArray().size() + " entries";
            if (json.isJsonObject()) return json.getAsJsonObject().size() + " values";
            return "";
        }
    }
}
