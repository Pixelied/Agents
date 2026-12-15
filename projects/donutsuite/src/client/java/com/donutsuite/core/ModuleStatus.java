package com.donutsuite.core;

import java.util.List;
import java.util.Objects;

/** Read-only observations supplied by the actual module; no inferred revenue or progress. */
public record ModuleStatus(Tone tone, String title, String detail, double progress, List<Metric> metrics) {
    public enum Tone { IDLE, RUNNING, PAUSED, COMPLETE, WARNING, ERROR }
    public record Metric(String label, String value) {
        public Metric { label = Objects.requireNonNullElse(label, ""); value = Objects.requireNonNullElse(value, ""); }
    }
    public ModuleStatus {
        tone = Objects.requireNonNullElse(tone, Tone.IDLE);
        title = Objects.requireNonNullElse(title, "");
        detail = Objects.requireNonNullElse(detail, "");
        progress = !Double.isFinite(progress) || progress < 0 ? -1 : Math.min(1, progress);
        metrics = metrics == null ? List.of() : List.copyOf(metrics);
    }
    public static ModuleStatus idle(String detail) { return new ModuleStatus(Tone.IDLE, "Ready", detail, -1, List.of()); }
    public static ModuleStatus running(String title, String detail) { return new ModuleStatus(Tone.RUNNING, title, detail, -1, List.of()); }
}
