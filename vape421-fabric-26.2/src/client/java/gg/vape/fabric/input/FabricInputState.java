package gg.vape.fabric.input;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Arrays;

public final class FabricInputState {
    private static final int KEY_CAPACITY = 512;
    private static final int MOUSE_CAPACITY = 16;
    private final boolean[] keys = new boolean[KEY_CAPACITY];
    private final boolean[] mouseButtons = new boolean[MOUSE_CAPACITY];
    private volatile double scrollX;
    private volatile double scrollY;
    private volatile double cursorX;
    private volatile double cursorY;
    private volatile int modifiers;

    public void onKey(int scancode, int action, int sdlModifiers) {
        if (scancode >= 0 && scancode < keys.length) keys[scancode] = action != InputConstants.RELEASE;
        modifiers = toLegacyModifiers(sdlModifiers);
    }

    public void onMouseButton(int sdlButton, int action, int sdlModifiers) {
        if (sdlButton >= 0 && sdlButton < mouseButtons.length) mouseButtons[sdlButton] = action != InputConstants.RELEASE;
        modifiers = toLegacyModifiers(sdlModifiers);
    }

    private static int toLegacyModifiers(int sdl) {
        int result = 0;
        if ((sdl & InputConstants.MOD_SHIFT) != 0) result |= 1;
        if ((sdl & InputConstants.MOD_CONTROL) != 0) result |= 2;
        if ((sdl & InputConstants.MOD_ALT) != 0) result |= 4;
        if ((sdl & InputConstants.MOD_SUPER) != 0) result |= 8;
        return result;
    }

    public void onScroll(double xOffset, double yOffset) { scrollX += xOffset; scrollY += yOffset; }
    public void onMouseMove(double x, double y) { cursorX = x; cursorY = y; }
    public boolean isKeyDown(int scancode) { return scancode >= 0 && scancode < keys.length && keys[scancode]; }
    public boolean isMouseButtonDown(int sdlButton) { return sdlButton >= 0 && sdlButton < mouseButtons.length && mouseButtons[sdlButton]; }
    public int modifiers() { return modifiers; }
    public double cursorX() { return cursorX; }
    public double cursorY() { return cursorY; }
    public double consumeScrollX() { double value = scrollX; scrollX = 0.0; return value; }
    public double consumeScrollY() { double value = scrollY; scrollY = 0.0; return value; }

    public void clear() {
        Arrays.fill(keys, false);
        Arrays.fill(mouseButtons, false);
        scrollX = 0.0;
        scrollY = 0.0;
        modifiers = 0;
    }
}
