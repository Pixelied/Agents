package com.donutsuite.ci;

import com.donutsuite.DonutSuiteClient;
import com.donutsuite.ui.DonutSuiteConfigScreen;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;

/** Exercises the real Controls entry, keyboard events and options file in a controlled world. */
public final class GuiShortcutClientTest {
    private static final String KEY_NAME = "key.donutsuite.open_menu";

    private GuiShortcutClientTest() {}

    /** The caller supplies an already-loaded world and leaves other automation disabled. */
    public static void runInWorld(ClientGameTestContext context) {
        OptionsSnapshot previous = context.computeOnClient(client -> {
            check(client.level != null && client.player != null, "Shortcut fixture requires a loaded world");
            KeyMapping key = mapping(client);
            check(key.getDefaultKey().equals(key(InputConstants.KEY_RSHIFT)), "Default shortcut is not Right Shift");
            check(key.getCategory().id().toString().equals("donutsuite:main"), "Controls category is missing");
            OptionsSnapshot snapshot = OptionsSnapshot.capture(client, key);
            key.setKey(key.getDefaultKey());
            KeyMapping.resetMapping();
            KeyMapping.releaseAll();
            client.gui.setScreen(null);
            checkLabel(key);
            return snapshot;
        });
        try {
            context.getInput().pressKey(InputConstants.KEY_RSHIFT);
            context.waitForScreen(DonutSuiteConfigScreen.class);
            Screen first = context.computeOnClient(client -> client.gui.screen());
            context.runOnClient(client -> {
                KeyMapping.click(key(InputConstants.KEY_RSHIFT));
                KeyMapping.click(key(InputConstants.KEY_RSHIFT));
                KeyMapping.click(key(InputConstants.KEY_RSHIFT));
            });
            context.waitTicks(3);
            context.runOnClient(client -> check(client.gui.screen() == first,
                    "Repeated shortcut presses stacked another Donut Suite screen"));
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
            context.waitFor(client -> client.gui.screen() == null);
            context.waitTicks(2);
            context.runOnClient(client -> check(client.gui.screen() == null, "A stale shortcut reopened the GUI"));

            context.runOnClient(client -> {
                DonutSuiteClient.openGuiShortcutControls(new DonutSuiteConfigScreen(null));
                ((KeyBindsScreen) client.gui.screen()).selectedKey = mapping(client);
            });
            context.getInput().pressKey(InputConstants.KEY_G);
            context.waitTicks(3);
            context.runOnClient(client -> {
                check(client.gui.screen() instanceof KeyBindsScreen, "Rebinding unexpectedly opened the GUI");
                check(((KeyBindsScreen) client.gui.screen()).selectedKey == null, "Native Controls did not finish capture");
                KeyMapping key = mapping(client);
                check(key.matches(key(InputConstants.KEY_G)), "Native Controls did not bind G");
                checkLabel(key);
                client.options.save();
                check(read(client.options.getFile().toPath()).contains("key_" + KEY_NAME + ":" + key.saveString()),
                        "Minecraft options did not persist the GUI shortcut");
                key.setKey(InputConstants.UNKNOWN);
                KeyMapping.resetMapping();
                client.options.load();
                KeyMapping.resetMapping();
                check(key.matches(key(InputConstants.KEY_G)), "Options reload lost the rebound GUI shortcut");
                checkLabel(key);
                client.gui.setScreen(null);
            });
            context.getInput().pressKey(InputConstants.KEY_RSHIFT);
            context.waitTicks(3);
            context.runOnClient(client -> check(client.gui.screen() == null, "The old shortcut remained active after rebinding"));
            context.getInput().pressKey(InputConstants.KEY_G);
            context.waitForScreen(DonutSuiteConfigScreen.class);
            context.waitTicks(3);
            context.takeScreenshot("donutsuite-rebound-gui-shortcut");

            TypingScreen typing = context.computeOnClient(client -> {
                TypingScreen screen = new TypingScreen();
                client.gui.setScreen(screen);
                return screen;
            });
            context.getInput().pressKey(InputConstants.KEY_G);
            context.getInput().typeChars("g");
            context.runOnClient(client -> KeyMapping.click(key(InputConstants.KEY_G)));
            context.waitTicks(3);
            context.runOnClient(client -> {
                check(client.gui.screen() == typing, "Typing the shortcut replaced the active text editor");
                check(typing.input.getValue().equals("g"), "The active text editor did not receive typed text");
            });

            context.runOnClient(client -> {
                DonutSuiteClient.openGuiShortcutControls(typing);
                ((KeyBindsScreen) client.gui.screen()).selectedKey = mapping(client);
                KeyMapping.click(key(InputConstants.KEY_G));
            });
            context.waitTicks(2);
            context.runOnClient(client -> check(client.gui.screen() instanceof KeyBindsScreen,
                    "A queued shortcut interrupted native Controls capture"));
            context.getInput().pressKey(InputConstants.KEY_ESCAPE);
            context.waitTicks(2);
            context.runOnClient(client -> {
                check(client.gui.screen() instanceof KeyBindsScreen, "Unbinding closed native Controls");
                check(mapping(client).isUnbound() && DonutSuiteClient.guiShortcutUnbound(), "Unbound state is not exposed");
                checkLabel(mapping(client));
                client.gui.setScreen(null);
            });
            context.getInput().pressKey(InputConstants.KEY_G);
            context.getInput().pressKey(InputConstants.KEY_RSHIFT);
            context.waitTicks(3);
            context.runOnClient(client -> check(client.gui.screen() == null, "An unbound shortcut still opened the GUI"));
            System.out.println("[HOST TEST] PASS GUI shortcut: native Controls entry, Right Shift, rebinding, options reload, live label, unbinding, typing/capture guards and repeated-press ownership");
        } finally {
            context.getInput().releaseKey(InputConstants.KEY_G);
            context.getInput().releaseKey(InputConstants.KEY_RSHIFT);
            context.getInput().releaseKey(InputConstants.KEY_ESCAPE);
            context.runOnClient(client -> {
                client.gui.setScreen(null);
                previous.restore(client, mapping(client));
            });
        }
    }

    private static KeyMapping mapping(Minecraft client) {
        var matches = Arrays.stream(client.options.keyMappings).filter(key -> key.getName().equals(KEY_NAME)).toList();
        check(matches.size() == 1, "Expected exactly one GUI shortcut in Minecraft Controls, got " + matches.size());
        return matches.getFirst();
    }

    private static InputConstants.Key key(int code) {
        return InputConstants.Type.KEYBOARD.getOrCreate(code);
    }

    private static void checkLabel(KeyMapping key) {
        check(DonutSuiteClient.guiShortcutLabel().getString().equals(key.getTranslatedKeyMessage().getString()),
                "GUI shortcut label is stale or hardcoded");
        check(DonutSuiteClient.guiShortcutUnbound() == key.isUnbound(), "GUI shortcut unbound state is stale");
    }

    private static String read(Path path) {
        try { return Files.readString(path); }
        catch (IOException error) { throw new UncheckedIOException(error); }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private record OptionsSnapshot(InputConstants.Key key, Path file, byte[] contents) {
        private static OptionsSnapshot capture(Minecraft client, KeyMapping mapping) {
            Path file = client.options.getFile().toPath();
            try {
                return new OptionsSnapshot(InputConstants.getKey(mapping.saveString()), file,
                        Files.exists(file) ? Files.readAllBytes(file) : null);
            } catch (IOException error) { throw new UncheckedIOException(error); }
        }

        private void restore(Minecraft client, KeyMapping mapping) {
            mapping.setKey(key);
            KeyMapping.resetMapping();
            KeyMapping.releaseAll();
            try {
                if (contents == null) Files.deleteIfExists(file);
                else Files.write(file, contents);
            } catch (IOException error) { throw new UncheckedIOException(error); }
        }
    }

    private static final class TypingScreen extends Screen {
        private EditBox input;

        private TypingScreen() { super(Component.literal("GUI shortcut typing test")); }

        @Override protected void init() {
            input = addRenderableWidget(new EditBox(font, width / 2 - 110, height / 2 - 10, 220, 20,
                    Component.literal("Type while the GUI shortcut is bound")));
            setInitialFocus(input);
        }
    }
}
