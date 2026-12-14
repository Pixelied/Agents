package com.donutsuite.core;

import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.sdl.SDLMouse;

/** Native 26.3 scancodes; -1 is unbound, -(SDL mouse button + 1) is a mouse bind. */
public final class InputBindings {
    private InputBindings() { }

    public static int mouse(int button) {
        if (button < 1 || button > 8) throw new IllegalArgumentException("Mouse button out of range");
        return -button - 1;
    }

    public static boolean isDown(int bind) {
        if (bind == -1) return false;
        if (bind >= 0) return InputConstants.isKeyDown(bind);
        int button = -bind - 1;
        return button >= 1 && button <= 8
                && (SDLMouse.nSDL_GetMouseState(0L, 0L) & (1 << (button - 1))) != 0;
    }

    public static String label(int bind) {
        if (bind == -1) return "Unbound";
        if (bind < -1) return switch (-bind - 1) {
            case 1 -> "Mouse left";
            case 2 -> "Mouse middle";
            case 3 -> "Mouse right";
            default -> "Mouse " + (-bind - 1);
        };
        return InputConstants.Type.KEYBOARD.getOrCreate(bind).getDisplayName().getString();
    }
}
