package com.donutsuite.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public abstract class Setting<T> {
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
        @Override public JsonElement serialize() { return new JsonPrimitive(get()); }
        @Override public void deserialize(JsonElement element) {
            if (element != null && element.isJsonPrimitive()) value = element.getAsString();
        }
        @Override public String displayValue() {
            String text = get();
            return text.length() > 18 ? text.substring(0, 15) + "..." : text;
        }
    }
}
