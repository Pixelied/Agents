package com.donutsuite.render;
import com.donutsuite.core.Setting;
import java.util.function.Consumer;

/** Per-module controls for the 26.3 geometry renderer. */
public final class VisualSettings {
    private final Setting.Choice mode;
    private final Setting.Int red,green,blue,alpha,lineWidth,glowWidth,pulseSpeed;
    private final Setting.Bool tracers,labels,distance,pulse;
    public VisualSettings(Consumer<Setting<?>> register,int rgb,boolean defaultTracers,boolean defaultLabels){
        mode=new Setting.Choice("esp_mode","Render mode","Filled, outline, both, corner or soft geometric glow.","Both","Filled","Outline","Both","Corners","Glow");
        red=new Setting.Int("esp_red","Red","Red color channel.",(rgb>>16)&255,0,255,5);
        green=new Setting.Int("esp_green","Green","Green color channel.",(rgb>>8)&255,0,255,5);
        blue=new Setting.Int("esp_blue","Blue","Blue color channel.",rgb&255,0,255,5);
        alpha=new Setting.Int("esp_alpha","Fill alpha","Fill opacity.",80,0,255,5);
        lineWidth=new Setting.Int("esp_line_width","Line width","Outline width in world hundredths.",2,1,10,1);
        glowWidth=new Setting.Int("esp_glow_width","Glow spread","Layered geometry glow width.",8,2,20,2);
        tracers=new Setting.Bool("esp_tracers","Tracers","Line from camera towards each visible target.",defaultTracers);
        labels=new Setting.Bool("esp_labels","Name tags","Show the target label.",defaultLabels);
        distance=new Setting.Bool("esp_distance","Distance labels","Append distance in blocks.",true);
        pulse=new Setting.Bool("esp_pulse","Animated pulse","Animate alpha smoothly.",false);
        pulseSpeed=new Setting.Int("esp_pulse_speed","Pulse speed","Animation speed.",2,1,10,1);
        for(Setting<?> s:new Setting<?>[]{mode,red,green,blue,alpha,lineWidth,glowWidth,tracers,labels,distance,pulse,pulseSpeed})register.accept(s);
    }
    public Style read(){
        return new Style(mode.get(),(red.get()<<16)|(green.get()<<8)|blue.get(),alpha.get(),lineWidth.get()*.01f,glowWidth.get()*.01f,tracers.get(),labels.get(),distance.get(),pulse.get(),pulseSpeed.get());
    }
    public record Style(String mode,int rgb,int alpha,float width,float glow,boolean tracers,boolean labels,boolean distance,boolean pulse,int speed){}
    public static int colorFor(String id){
        if(id.contains("ancient_debris"))return 0xFF8A32;
        if(id.contains("spawner"))return 0xFF55D8;
        if(id.contains("amethyst"))return 0x9B70FF;
        if(id.contains("anchor"))return 0xFF4C65;
        if(id.contains("storage")||id.contains("bloodhound"))return 0x55D6FF;
        if(id.contains("sus")||id.contains("suspicious"))return 0xFFCA55;
        return 0x70E08A;
    }
}
