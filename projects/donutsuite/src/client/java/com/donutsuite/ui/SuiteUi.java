package com.donutsuite.ui;

import com.donutsuite.core.ModuleManager;
import com.donutsuite.core.Setting;
import com.donutsuite.core.GuiPreferences;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Independently authored presentation utilities for the public DonutSuite host. */
final class SuiteUi {
    static int BACKDROP = 0xA3131014, SURFACE = 0xFF211C20, PANEL = 0xFF292328;
    static int HOVER = 0xFF352C32, SELECTED = 0xFF493039, BORDER = 0xFF44373E;
    static int TEXT = 0xFFF7EDE5, MUTED = 0xFFB3A1A7, ACCENT = 0xFFF29BAB, GOOD = 0xFF9DCCB1, ERROR = 0xFFEF9295;
    static int PRIMARY = 0xFFB85D77, PRIMARY_HOVER = 0xFFCE758E;
    static final int GOLD = 0xFFE4B983;
    static final float BODY = 9.0F;
    private static final GuiTheme FALLBACK = new GuiTheme() { public Palette palette() { return Palette.DEFAULT; } };
    private static final java.util.Map<Object, Double> togglePositions = new java.util.WeakHashMap<>();
    private static long previousFrame;
    private static double frameSeconds = 1.0 / 60;
    static boolean modernToggles = true;
    private SuiteUi() { }

    record Rect(int x, int y, int w, int h) {
        int right() { return x + w; }
        int bottom() { return y + h; }
        boolean contains(double px, double py) { return px >= x && py >= y && px < right() && py < bottom(); }
    }
    static ThemeFrame beginTheme(GuiGraphicsExtractor g, Rect box, int mx, int my, float partial) {
        long now = System.nanoTime();
        frameSeconds = previousFrame == 0 ? 1.0 / 60 : Math.min(0.1, (now - previousFrame) / 1.0E9);
        previousFrame = now;
        GuiTheme theme = ModuleManager.guiTheme();
        GuiTheme.Palette p = theme == null ? GuiTheme.Palette.DEFAULT : theme.palette();
        BACKDROP=p.backdrop();SURFACE=p.surface();PANEL=p.panel();HOVER=p.hover();SELECTED=p.selected();BORDER=p.border();
        TEXT=p.text();MUTED=p.muted();ACCENT=p.accent();GOOD=p.good();ERROR=p.error();PRIMARY=p.primary();PRIMARY_HOVER=p.primaryHover();modernToggles=p.modernToggles();
        GuiTheme.Frame frame=new GuiTheme.Frame(g.guiWidth(),g.guiHeight(),box.x,box.y,box.w,box.h,mx,my,partial);
        if(theme!=null)theme.begin(g,frame);
        return new ThemeFrame(theme,g,frame);
    }
    static final class ThemeFrame implements AutoCloseable {
        private final GuiTheme theme;private final GuiGraphicsExtractor graphics;private final GuiTheme.Frame frame;
        private ThemeFrame(GuiTheme theme,GuiGraphicsExtractor graphics,GuiTheme.Frame frame){this.theme=theme;this.graphics=graphics;this.frame=frame;}
        void background(){
            if(theme!=null&&theme.background(graphics,frame))return;
            graphics.fill(0,0,frame.screenWidth(),frame.screenHeight(),BACKDROP);
            rounded(graphics,frame.x(),frame.y()+4,frame.width(),frame.height(),0x45000000);
            rounded(graphics,frame.x(),frame.y(),frame.width(),frame.height(),SURFACE);
            if(theme!=null)theme.flush(graphics);
        }
        void flush(){if(theme!=null)theme.flush(graphics);}
        void foreground(){if(theme!=null){theme.flush(graphics);theme.foreground(graphics,frame);}}
        @Override public void close(){if(theme!=null)theme.end();}
    }
    static void removed(){GuiTheme theme=ModuleManager.guiTheme();if(theme!=null)theme.removed();}
    private static GuiTheme drawing() { GuiTheme theme = ModuleManager.guiTheme(); return theme == null ? FALLBACK : theme; }
    static void flush(GuiGraphicsExtractor graphics) { drawing().flush(graphics); }
    static void rounded(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        rounded(g, (float)x, y, w, h, Math.min(5, Math.min(w, h) / 2.0F), color);
    }
    static void rounded(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius, int color) {
        if (w > 0 && h > 0) drawing().rounded(g, x, y, w, h, radius, color);
    }
    static void bordered(GuiGraphicsExtractor g, Rect r, int color, int border) {
        rounded(g,r.x,r.y,r.w,r.h,6,border);
        rounded(g,r.x+1,r.y+1,r.w-2,r.h-2,5,color);
    }
    static void text(GuiGraphicsExtractor g, String text, int x, int y, int color) {
        text(g, text, x, y, BODY, color);
    }
    static void text(GuiGraphicsExtractor g, String text, float x, float y, float size, int color) {
        if (text != null && !text.isEmpty()) drawing().text(g, text, x, y, size, color);
    }
    static float width(String text) { return width(text, BODY); }
    static float width(String text, float size) { return drawing().textWidth(text, size); }
    static float lineHeight(float size) { return drawing().lineHeight(size); }
    static String fit(Font font, String text, int width) {
        return fit(text, width, BODY);
    }
    static String fit(String text, float width, float size) {
        if (width <= 0 || text == null) return "";
        if (width(text, size) <= width) return text;
        if (width("…",size) > width) return "";
        int[] points = text.codePoints().toArray();
        int lo=0, hi=points.length;
        while(lo<hi) {
            int mid=(lo+hi+1)/2;
            if(width(new String(points,0,mid)+"…",size)<=width)lo=mid;else hi=mid-1;
        }
        return new String(points,0,lo)+"…";
    }
    static void label(GuiGraphicsExtractor g, String text, Rect rect, int color) {
        text(g, fit(text, rect.w - 14, BODY), rect.x + 7, rect.y + (rect.h - lineHeight(BODY)) / 2, BODY, color);
    }
    static void centered(GuiGraphicsExtractor g, String text, Rect rect, float size, int color) {
        String value=fit(text,rect.w-8,size);
        text(g,value,rect.x+(rect.w-width(value,size))/2,rect.y+(rect.h-lineHeight(size))/2,size,color);
    }
    static EditBox field(Font font, Rect r, String hint, String value) {
        EditBox box = new Input(font, r.x + 8, r.y + Math.max(3,(r.h-9)/2), Math.max(20, r.w - 16), Math.max(12, r.h - 8), hint);
        box.setBordered(false);
        box.setTextShadow(false);
        box.setTextColor(TEXT);
        box.setHint(Component.empty());
        box.setMaxLength(32767);
        box.setValue(value);
        return box;
    }
    private static final class Input extends EditBox {
        private final String placeholder;
        Input(Font font,int x,int y,int w,int h,String placeholder) { super(font,x,y,w,h,Component.literal(placeholder)); this.placeholder=placeholder; }
        @Override public void extractWidgetRenderState(GuiGraphicsExtractor g,int mx,int my,float partial) {
            if (!isVisible()) return;
            if(getValue().isEmpty())text(g,fit(placeholder,getWidth(),BODY),getX(),getY(),BODY,MUTED);
            if(!getValue().isEmpty()&&!isFocused())text(g,fit(getValue(),getWidth(),BODY),getX(),getY(),BODY,TEXT);
            if(isFocused()) { flush(g);setTextColor(TEXT);super.extractWidgetRenderState(g,mx,my,partial); }
        }
    }
    static int mix(int first,int second,double amount) {
        double t=Math.max(0,Math.min(1,amount));int result=0;
        for(int shift=0;shift<=24;shift+=8)result|=(int)Math.round(((first>>>shift)&255)*(1-t)+((second>>>shift)&255)*t)<<shift;
        return result;
    }
    static void toggle(GuiGraphicsExtractor g,Rect r,boolean on,boolean hovered,Object key) {
        double old=togglePositions.getOrDefault(key,on?1.0:0.0),next=old+((on?1:0)-old)*(1-Math.exp(-frameSeconds*22));
        togglePositions.put(key,next);
        if(!modernToggles) {
            bordered(g,new Rect(r.right()-r.h,r.y,r.h,r.h),on?PRIMARY:PANEL,on?ACCENT:BORDER);
            if(on)rounded(g,r.right()-r.h+4,r.y+4,r.h-8,r.h-8,ACCENT);
            return;
        }
        rounded(g,r.x,r.y,r.w,r.h,r.h/2.0F,mix(hovered?HOVER:BORDER,PRIMARY,next));
        float diameter=r.h-4;
        rounded(g,r.x+2+(float)next*(r.w-diameter-4),r.y+2,diameter,diameter,diameter/2,mix(MUTED,TEXT,next));
    }
    /** Small geometric brand mark; no downloaded or generated image asset. */
    static void donut(GuiGraphicsExtractor g,float x,float y,float size) {
        rounded(g,x,y+1,size,size,size/2,GOLD);
        rounded(g,x+1,y,size-2,size-2,(size-2)/2,ACCENT);
        rounded(g,x+size*.34F,y+size*.32F,size*.33F,size*.33F,size*.18F,SURFACE);
        rounded(g,x+size*.18F,y+size*.28F,size*.16F,size*.055F,1,TEXT);
        rounded(g,x+size*.60F,y+size*.18F,size*.055F,size*.14F,1,GOLD);
        rounded(g,x+size*.67F,y+size*.60F,size*.14F,size*.055F,1,TEXT);
        rounded(g,x+size*.30F,y+size*.73F,size*.055F,size*.13F,1,GOLD);
    }
    static void dot(GuiGraphicsExtractor g,float x,float y,float diameter,int color) { rounded(g,x,y,diameter,diameter,diameter/2,color); }
    static void write(Setting<?> setting, JsonElement value) {
        setting.deserialize(value);
        ModuleManager.configChanged();
    }
    static void number(Setting<?> setting, double value) {
        if (!Double.isFinite(value)) throw new IllegalArgumentException("Enter a finite number.");
        double min = setting.minimum(), max = setting.maximum(), step = setting.increment();
        value = Math.max(min, Math.min(max, value));
        if (step > 0 && Double.isFinite(step)) value = min + Math.round((value - min) / step) * step;
        value = Math.max(min, Math.min(max, value));
        write(setting, new JsonPrimitive(value));
    }
    static String numberText(double n) {
        if (n == Math.rint(n) && Math.abs(n) < 1.0E15) return String.format(Locale.ROOT, "%.0f", n);
        return String.format(Locale.ROOT, "%.6g", n);
    }
    static String value(Setting<?> setting) {
        JsonElement value = setting.serialize();
        if (value == null || value.isJsonNull()) return "Empty";
        if (value.isJsonPrimitive()) {
            if (setting.editor() == Setting.Editor.NUMBER) return numberText(value.getAsDouble());
            if (setting.editor() == Setting.Editor.COLOR) return String.format(Locale.ROOT,"#%08X",color(value));
            return value.getAsString();
        }
        return value.isJsonArray() ? value.getAsJsonArray().size() + " entries" : value.getAsJsonObject().size() + " fields";
    }
    static int color(JsonElement value) {
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) return value.getAsInt();
        String hex = value.getAsString().strip().replace("#", "").replace("0x", "");
        if (hex.length() == 6) hex = "FF" + hex;
        if (!hex.matches("[0-9a-fA-F]{8}")) throw new IllegalArgumentException("Use #RRGGBB or #AARRGGBB.");
        return (int)Long.parseUnsignedLong(hex, 16);
    }
    static final class Scroll {
        double current, target;
        void reset() { current = target = 0; }
        void clamp(double max) { target = Math.max(0, Math.min(max, target)); current = Math.max(0, Math.min(max, current)); }
        void update(double seconds) { current += (target - current) * (1 - Math.exp(-seconds * 18)); }
        void wheel(double amount, double max) { target -= amount * 34; clamp(max); }
    }
    static void scrollbar(GuiGraphicsExtractor g, Rect view, double scroll, double content) {
        if (content <= view.h) return;
        int thumb = Math.max(16, (int)(view.h * view.h / content));
        int y = view.y + (int)((view.h - thumb) * scroll / Math.max(1, content - view.h));
        rounded(g, view.right() - 3, y, 2, thumb, mix(BORDER,MUTED,0.4));
    }
    static final class Button extends AbstractWidget {
        private final Runnable action;
        private final boolean primary;
        private double hover;
        private long lastRender;
        Button(Rect rect, String title, boolean primary, Runnable action) {
            super(rect.x, rect.y, rect.w, rect.h, Component.literal(title)); this.action = action; this.primary = primary;
        }
        @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
            long now=System.nanoTime();double seconds=lastRender==0?1.0/60:Math.min(.1,(now-lastRender)/1.0E9);lastRender=now;
            hover+=((isHoveredOrFocused()?1:0)-hover)*(1-Math.exp(-seconds*22));
            int background = primary ? mix(PRIMARY,PRIMARY_HOVER,hover) : mix(PANEL,HOVER,hover);
            rounded(g, getX(), getY(), getWidth(), getHeight(), active ? background : SURFACE);
            if (isFocused()) bordered(g,new Rect(getX(),getY(),getWidth(),getHeight()),background,ACCENT);
            centered(g,getMessage().getString(),new Rect(getX(),getY(),getWidth(),getHeight()),BODY,active?TEXT:MUTED);
        }
        @Override public void onClick(MouseButtonEvent event, boolean twice) { if (active) action.run(); }
        @Override public boolean keyPressed(KeyEvent event) {
            if (active && isFocused() && (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_SPACE)) {
                action.run(); return true;
            }
            return super.keyPressed(event);
        }
        @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
    }
}
