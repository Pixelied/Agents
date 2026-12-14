package com.donutsuite.ui;
import com.donutsuite.core.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.List;
import java.util.Locale;

/** Searchable, responsive native screen with settings pagination. */
public final class DonutSuiteConfigScreen extends Screen {
    private final Screen parent;
    private ModuleCategory selected=ModuleCategory.SCANNERS;
    private int page;
    private String query="";
    public DonutSuiteConfigScreen(Screen parent){super(Component.literal("Donut Suite"));this.parent=parent;}
    @Override protected void init(){
        clearWidgets();
        int w=Math.min(636,Math.max(150,width-20)),left=(width-w)/2;
        int columns=width<430?3:6,tabWidth=(w-(columns-1)*4)/columns,tabY=18;
        var cats=ModuleCategory.values();
        for(int i=0;i<cats.length;i++){
            ModuleCategory cat=cats[i];
            String shortName=switch(cat){case SCANNERS->"Scanners";case ESP->"Visuals";case ECONOMY->"Economy";case MINING->"Mining";case AUTOMATION->"Bots";case UTILITY->"Utilities";};
            addRenderableWidget(Button.builder(Component.literal((selected==cat&&query.isEmpty()?"> ":"")+shortName),b->{selected=cat;query="";page=0;init();}).bounds(left+(i%columns)*(tabWidth+4),tabY+(i/columns)*23,tabWidth,20).build());
        }
        int searchY=tabY+((cats.length+columns-1)/columns)*23+3;
        EditBox search=new EditBox(font,left,searchY,w-76,20,Component.literal("Search all modules"));
        search.setMaxLength(80);search.setValue(query);
        addRenderableWidget(search);
        addRenderableWidget(Button.builder(Component.literal("Search"),b->{query=search.getValue().trim();page=0;init();}).bounds(left+w-72,searchY,72,20).build());
        List<com.donutsuite.core.Module> modules=query.isEmpty()?ModuleManager.byCategory(selected):ModuleManager.all().stream().filter(m->(m.name()+" "+m.description()).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT))).toList();
        int rowsY=searchY+27,per=Math.max(1,(height-34-rowsY)/25),pages=Math.max(1,(modules.size()+per-1)/per);
        page=Math.min(page,pages-1);
        for(int i=page*per;i<Math.min(modules.size(),(page+1)*per);i++){
            var m=modules.get(i);int y=rowsY+(i-page*per)*25,settings=Math.min(96,w/3);
            addRenderableWidget(Button.builder(toggleText(m),b->{m.toggle();b.setMessage(toggleText(m));ModuleManager.saveNow();}).bounds(left,y,w-settings-4,22).build());
            addRenderableWidget(Button.builder(Component.literal("Settings"),b->Minecraft.getInstance().gui.setScreen(new ModuleSettingsScreen(this,m))).bounds(left+w-settings,y,settings,22).build());
        }
        int bottom=height-28,seg=(w-12)/4;
        addRenderableWidget(Button.builder(Component.literal("Previous"),b->{if(page>0){page--;init();}}).bounds(left,bottom,seg,20).build()).active=page>0;
        addRenderableWidget(Button.builder(Component.literal((page+1)+"/"+pages),b->{}).bounds(left+seg+4,bottom,seg,20).build()).active=false;
        addRenderableWidget(Button.builder(Component.literal("Next"),b->{if(page+1<pages){page++;init();}}).bounds(left+(seg+4)*2,bottom,seg,20).build()).active=page+1<pages;
        addRenderableWidget(Button.builder(Component.literal("Save & Close"),b->onClose()).bounds(left+(seg+4)*3,bottom,seg,20).build());
    }
    private Component toggleText(com.donutsuite.core.Module m){return Component.literal((m.enabled()?"[ON] ":"[OFF] ")+m.name());}
    @Override public void onClose(){ModuleManager.saveNow();Minecraft.getInstance().gui.setScreen(parent);}
}
