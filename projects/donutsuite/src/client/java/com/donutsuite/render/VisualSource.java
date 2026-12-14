package com.donutsuite.render;
import java.util.List;
public interface VisualSource {
    List<VisualTarget> visualTargets();
    VisualSettings visualSettings();
}
