package com.donutsuite.ui;

import com.donutsuite.core.Module;
import com.donutsuite.core.ModuleManager;
import com.donutsuite.core.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Responsive paged settings screen. Text settings are editable in-game. */
public final class ModuleSettingsScreen extends Screen {
    private final Screen parent;
    private final Module module;
    private int page;
    public ModuleSettingsScreen(Screen parent,Module module){super(Component.literal(module.name()+" Settings"));this.parent=parent;this.module=module;}
    @Override protected void init(){
        clearWidgets();
        int w=Math.min(420,Math.max(100,width-24)),left=(width-w)/2;
        int per=Math.max(1,(height-102)/26),pages=Math.max(1,(module.settings().size()+per-1)/per);
        page=Math.min(page,pages-1);
        int y=40;
        for(int i=page*per;i<Math.min(module.settings().size(),(page+1)*per);i++){
            Setting<?> s=module.settings().get(i);
            if(s instanceof Setting.Text text){
                int nameWidth=Math.min(w/2,125);
                addRenderableWidget(Button.builder(Component.literal(s.label()),b->{}).bounds(left,y,nameWidth,22).build()).active=false;
                EditBox field=new EditBox(font,left+nameWidth+4,y,w-nameWidth-4,22,Component.literal(s.label()));
                field.setMaxLength(1024);
                field.setValue(text.get());
                field.setResponder(text::set);
                addRenderableWidget(field);
            }else{
                addRenderableWidget(Button.builder(label(s),b->{s.cycle();b.setMessage(label(s));ModuleManager.saveNow();}).bounds(left,y,w,22).build());
            }
            y+=26;
        }
        int bottom=height-32,seg=Math.max(30,(w-12)/4);
        addRenderableWidget(Button.builder(Component.literal("Prev"),b->{if(page>0){page--;init();}}).bounds(left,bottom,seg,20).build()).active=page>0;
        addRenderableWidget(Button.builder(Component.literal((page+1)+"/"+pages),b->{}).bounds(left+seg+4,bottom,seg,20).build()).active=false;
        addRenderableWidget(Button.builder(Component.literal("Next"),b->{if(page+1<pages){page++;init();}}).bounds(left+(seg+4)*2,bottom,seg,20).build()).active=page+1<pages;
        addRenderableWidget(Button.builder(Component.literal("Back"),b->onClose()).bounds(left+(seg+4)*3,bottom,seg,20).build());
    }
    private Component label(Setting<?> s){return Component.literal(s.label()+": "+s.displayValue());}
    @Override public void onClose(){ModuleManager.saveNow();Minecraft.getInstance().gui.setScreen(parent);}
}
