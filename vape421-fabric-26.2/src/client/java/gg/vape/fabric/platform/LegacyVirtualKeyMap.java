package gg.vape.fabric.platform;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Arrays;

/** Converts the recovered client's Win32 virtual-key values to Minecraft 26.3 SDL scancodes. */
public final class LegacyVirtualKeyMap {
    private static final int[] SCANCODE_TO_VIRTUAL_KEY = new int[512];

    private LegacyVirtualKeyMap() { }

    public static int mouseButton(int virtualKey) {
        return switch (virtualKey) {
            case 1 -> InputConstants.MOUSE_BUTTON_LEFT;
            case 2 -> InputConstants.MOUSE_BUTTON_RIGHT;
            case 4 -> InputConstants.MOUSE_BUTTON_MIDDLE;
            case 5 -> InputConstants.MOUSE_BUTTON_4;
            case 6 -> InputConstants.MOUSE_BUTTON_5;
            default -> -1;
        };
    }

    public static int virtualMouseButton(int sdlButton) {
        return switch (sdlButton) {
            case InputConstants.MOUSE_BUTTON_LEFT -> 0;
            case InputConstants.MOUSE_BUTTON_RIGHT -> 1;
            case InputConstants.MOUSE_BUTTON_MIDDLE -> 2;
            case InputConstants.MOUSE_BUTTON_4 -> 3;
            case InputConstants.MOUSE_BUTTON_5 -> 4;
            default -> -1;
        };
    }

    public static int key(int vk) {
        if (vk >= 'A' && vk <= 'Z') return InputConstants.KEY_A + (vk - 'A');
        if (vk >= '1' && vk <= '9') return InputConstants.KEY_1 + (vk - '1');
        if (vk == '0') return InputConstants.KEY_0;
        if (vk >= 112 && vk <= 123) return InputConstants.KEY_F1 + (vk - 112);
        if (vk >= 124 && vk <= 135) return 104 + (vk - 124); // SDL F13-F24
        if (vk >= 96 && vk <= 105) {
            return switch (vk - 96) {
                case 0 -> InputConstants.KEY_NUMPAD0;
                case 1 -> InputConstants.KEY_NUMPAD1;
                case 2 -> InputConstants.KEY_NUMPAD2;
                case 3 -> InputConstants.KEY_NUMPAD3;
                case 4 -> InputConstants.KEY_NUMPAD4;
                case 5 -> InputConstants.KEY_NUMPAD5;
                case 6 -> InputConstants.KEY_NUMPAD6;
                case 7 -> InputConstants.KEY_NUMPAD7;
                case 8 -> InputConstants.KEY_NUMPAD8;
                default -> InputConstants.KEY_NUMPAD9;
            };
        }
        return switch (vk) {
            case 8 -> InputConstants.KEY_BACKSPACE;
            case 9 -> InputConstants.KEY_TAB;
            case 12 -> InputConstants.KEY_NUMPAD5;
            case 13 -> InputConstants.KEY_RETURN;
            case 16, 160 -> InputConstants.KEY_LSHIFT;
            case 161 -> InputConstants.KEY_RSHIFT;
            case 17, 162 -> InputConstants.KEY_LCONTROL;
            case 163 -> InputConstants.KEY_RCONTROL;
            case 18, 164 -> InputConstants.KEY_LALT;
            case 165 -> InputConstants.KEY_RALT;
            case 19 -> InputConstants.KEY_PAUSE;
            case 20 -> InputConstants.KEY_CAPSLOCK;
            case 27 -> InputConstants.KEY_ESCAPE;
            case 32 -> InputConstants.KEY_SPACE;
            case 33 -> InputConstants.KEY_PAGEUP;
            case 34 -> InputConstants.KEY_PAGEDOWN;
            case 35 -> InputConstants.KEY_END;
            case 36 -> InputConstants.KEY_HOME;
            case 37 -> InputConstants.KEY_LEFT;
            case 38 -> InputConstants.KEY_UP;
            case 39 -> InputConstants.KEY_RIGHT;
            case 40 -> InputConstants.KEY_DOWN;
            case 44 -> InputConstants.KEY_PRINTSCREEN;
            case 45 -> InputConstants.KEY_INSERT;
            case 46 -> InputConstants.KEY_DELETE;
            case 91 -> InputConstants.KEY_LGUI;
            case 92 -> InputConstants.KEY_RGUI;
            case 93 -> 101; // SDL APPLICATION
            case 106 -> InputConstants.KEY_MULTIPLY;
            case 107 -> InputConstants.KEY_ADD;
            case 109 -> 86; // SDL keypad subtract
            case 110 -> 99; // SDL keypad decimal
            case 111 -> 84; // SDL keypad divide
            case 144 -> InputConstants.KEY_NUMLOCK;
            case 145 -> InputConstants.KEY_SCROLLLOCK;
            case 186 -> InputConstants.KEY_SEMICOLON;
            case 187 -> InputConstants.KEY_EQUALS;
            case 188 -> InputConstants.KEY_COMMA;
            case 189 -> InputConstants.KEY_MINUS;
            case 190 -> InputConstants.KEY_PERIOD;
            case 191 -> InputConstants.KEY_SLASH;
            case 192 -> InputConstants.KEY_GRAVE;
            case 219 -> InputConstants.KEY_LBRACKET;
            case 220 -> InputConstants.KEY_BACKSLASH;
            case 221 -> InputConstants.KEY_RBRACKET;
            case 222 -> InputConstants.KEY_APOSTROPHE;
            case 226 -> 100; // SDL WORLD_1
            default -> 0;
        };
    }

    public static int virtualKey(int scancode) {
        if (scancode < 0 || scancode >= SCANCODE_TO_VIRTUAL_KEY.length) return 0;
        return SCANCODE_TO_VIRTUAL_KEY[scancode];
    }

    static {
        Arrays.fill(SCANCODE_TO_VIRTUAL_KEY, 0);
        for (int vk = 1; vk <= 255; vk++) {
            int scancode = key(vk);
            if (scancode > 0 && scancode < SCANCODE_TO_VIRTUAL_KEY.length) SCANCODE_TO_VIRTUAL_KEY[scancode] = vk;
        }
        // Preserve distinct Win32 left/right modifier codes.
        SCANCODE_TO_VIRTUAL_KEY[InputConstants.KEY_LSHIFT] = 160;
        SCANCODE_TO_VIRTUAL_KEY[InputConstants.KEY_RSHIFT] = 161;
        SCANCODE_TO_VIRTUAL_KEY[InputConstants.KEY_LCONTROL] = 162;
        SCANCODE_TO_VIRTUAL_KEY[InputConstants.KEY_RCONTROL] = 163;
        SCANCODE_TO_VIRTUAL_KEY[InputConstants.KEY_LALT] = 164;
        SCANCODE_TO_VIRTUAL_KEY[InputConstants.KEY_RALT] = 165;
    }
}
