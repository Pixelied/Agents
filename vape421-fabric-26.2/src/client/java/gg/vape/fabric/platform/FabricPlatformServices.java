package gg.vape.fabric.platform;

import com.mojang.blaze3d.platform.InputConstants;
import gg.vape.fabric.input.FabricInputBridge;
import gg.vape.runtime.FileBackedPlatformServices;
import java.awt.Desktop;
import java.net.URI;
import java.nio.file.Path;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLMouse;
import org.slf4j.Logger;

public final class FabricPlatformServices extends FileBackedPlatformServices {
    private final Path dataDirectory;
    private final Logger logger;

    public FabricPlatformServices(Path configDirectory, Logger logger) {
        super(configDirectory);
        this.dataDirectory = configDirectory;
        this.logger = logger;
    }

    @Override
    public String accessToken() {
        String token = System.getProperty("vape.accessToken");
        if (token == null || token.isBlank()) token = System.getenv("VAPE_ACCESS_TOKEN");
        return token == null ? "" : token.trim();
    }

    @Override
    public boolean isKeyDown(int legacyVirtualKey) {
        int mouse = LegacyVirtualKeyMap.mouseButton(legacyVirtualKey);
        if (mouse >= 0) {
            int mask = 1 << (mouse - 1);
            return (SDLMouse.SDL_GetMouseState(null, null) & mask) != 0;
        }
        int scancode = LegacyVirtualKeyMap.key(legacyVirtualKey);
        return scancode != 0 && InputConstants.isKeyDown(scancode);
    }

    @Override
    public String keyName(long keyMetadata) {
        int scancode = (int)((keyMetadata >>> 16) & 0xffffL);
        return InputConstants.Type.KEYBOARD.getOrCreate(scancode).getDisplayName().getString();
    }

    @Override
    public void sendMouse(int mode, int message) {
        int button = switch (message) {
            case 513, 514 -> InputConstants.MOUSE_BUTTON_LEFT;
            case 516, 517 -> InputConstants.MOUSE_BUTTON_RIGHT;
            case 519, 520 -> InputConstants.MOUSE_BUTTON_MIDDLE;
            default -> -1;
        };
        if (button < 0) return;
        boolean pressed = message == 513 || message == 516 || message == 519;
        dispatchMouseButton(button, pressed);
    }

    @Override
    public boolean postLegacyInput(int message, long firstArgument, long secondArgument) {
        switch (message) {
            case 256, 260 -> { dispatchKeyboardKey((int) firstArgument, true); return true; }
            case 257, 261 -> { dispatchKeyboardKey((int) firstArgument, false); return true; }
            case 513, 514, 516, 517, 519, 520 -> { sendMouse(0, message); return true; }
            case 523, 524 -> {
                int xButton = (int)((firstArgument >>> 16) & 0xffffL);
                int sdlButton = xButton == 1 ? InputConstants.MOUSE_BUTTON_4
                        : xButton == 2 ? InputConstants.MOUSE_BUTTON_5 : -1;
                if (sdlButton >= 0) {
                    dispatchMouseButton(sdlButton, message == 523);
                    return true;
                }
            }
            default -> { return false; }
        }
        return false;
    }

    private void dispatchKeyboardKey(int legacyVirtualKey, boolean pressed) {
        int scancode = LegacyVirtualKeyMap.key(legacyVirtualKey);
        if (scancode == 0) return;
        int action = pressed ? InputConstants.PRESS : InputConstants.RELEASE;
        FabricInputBridge.onKey(scancode, 0, action, 0);
        InputConstants.Key key = InputConstants.Type.KEYBOARD.getOrCreate(scancode);
        KeyMapping.set(key, pressed);
        if (pressed) KeyMapping.click(key);
    }

    private void dispatchMouseButton(int sdlButton, boolean pressed) {
        int action = pressed ? InputConstants.PRESS : InputConstants.RELEASE;
        FabricInputBridge.onMouseButton(sdlButton, action, 0);
        InputConstants.Key key = InputConstants.Type.MOUSE.getOrCreate(sdlButton);
        KeyMapping.set(key, pressed);
        if (pressed) KeyMapping.click(key);
    }

    @Override
    public void copyToClipboard(String text) {
        Minecraft.getInstance().keyboardHandler.setClipboard(text == null ? "" : text);
    }

    @Override
    public void openUri(String uri) {
        try {
            if (Desktop.isDesktopSupported()) Desktop.getDesktop().browse(URI.create(uri));
        } catch (Exception e) {
            log("Unable to open URI " + uri + ": " + e.getMessage());
        }
    }

    @Override
    public Path dataPath(String relativePath) {
        return dataDirectory.resolve(relativePath).toAbsolutePath().normalize();
    }

    @Override
    public void log(String message) { logger.info("{}", message); }
}
