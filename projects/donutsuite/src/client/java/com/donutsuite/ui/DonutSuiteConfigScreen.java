package com.donutsuite.ui;

import com.donutsuite.DonutSuiteClient;
import com.donutsuite.core.ConfigManager;
import com.donutsuite.core.GuiPreferences;
import com.donutsuite.core.InputBindings;
import com.donutsuite.core.Module;
import com.donutsuite.core.ModuleCategory;
import com.donutsuite.core.ModuleManager;
import com.donutsuite.core.ModuleStatus;
import com.donutsuite.core.ModuleProvider.UiAction;
import com.donutsuite.core.Setting;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.InputQuirks;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Responsive workspace for the retained source modules and their original controls. */
public class DonutSuiteConfigScreen extends Screen implements ThemedScreen {
    protected final Screen parent;
    private enum Filter { ALL, FAVORITES, ACTIVE }
    private Module selectedModule, hoveredModule;
    private ModuleCategory selectedCategory;
    private Filter filter = Filter.ALL;
    private String query = "", settingQuery = "", status = "";
    private EditBox search, settingSearch;
    private SuiteUi.Rect frame, sidebarBounds, searchBounds, listBounds, detailBounds, settingBounds, settingSearchBounds, panelBounds;
    private final SuiteUi.Scroll moduleScroll = new SuiteUi.Scroll(), settingScroll = new SuiteUi.Scroll();
    private final List<Hit> hits = new ArrayList<>();
    private List<Module> shownModules = List.of();
    private List<SettingsRow> settingRows = List.of();
    private double settingsContent;
    private long lastFrame;
    private boolean narrowDetails, narrow, fullSidebar, hasPanelLayout, revealSelected = true;
    private Setting<?> draggedNumber;
    private SuiteUi.Rect draggedTrack;
    private ModulePanel activePanel;
    private static final int MODULE_ROW = 34;

    public DonutSuiteConfigScreen(Screen parent) { this(parent, null); }
    public DonutSuiteConfigScreen(Screen parent, Module selectedModule) {
        super(Component.literal("DonutSuite"));
        this.parent = parent;
        this.selectedModule = ModuleManager.displayModule(selectedModule);
        if (this.selectedModule != null) { selectedCategory = this.selectedModule.category(); narrowDetails = true; }
        else this.selectedModule = ModuleManager.displayModule(ModuleManager.find(GuiPreferences.selectedModule()));
    }

    /** Original settings can change their visibility or replace their source panel. */
    public void refresh() {
        if (search != null) query = search.getValue();
        if (settingSearch != null) settingQuery = settingSearch.getValue();
        if (width > 0 && height > 0) init();
    }

    @Override protected void init() {
        clearWidgets();
        int w = Math.max(180, Math.min(1080, width - 16)), h = Math.max(150, Math.min(700, height - 16));
        frame = new SuiteUi.Rect((width-w)/2, (height-h)/2, w, h);
        narrow = w < 370;
        fullSidebar = w >= 720;
        int rail = fullSidebar ? 114 : 34;
        sidebarBounds = new SuiteUi.Rect(frame.x()+8, frame.y()+51, rail, frame.h()-78);
        int bodyX = sidebarBounds.right()+12, top = frame.y()+52, bottom = frame.bottom()-28;
        int available = frame.right()-bodyX-12;
        int listW = narrow ? available : Math.min(218, Math.max(124, (available-12)/3));
        searchBounds = new SuiteUi.Rect(bodyX, top, listW, 24);
        listBounds = new SuiteUi.Rect(bodyX, top+52, listW, Math.max(30,bottom-top-52));
        int detailX = narrow ? bodyX : searchBounds.right()+14;
        detailBounds = new SuiteUi.Rect(detailX, top, narrow ? available : frame.right()-detailX-12, bottom-top);
        search = addRenderableWidget(SuiteUi.field(font, new SuiteUi.Rect(searchBounds.x()+13,searchBounds.y(),searchBounds.w()-13,searchBounds.h()), "Search modules", query));
        search.setResponder(value -> { query=value; moduleScroll.reset(); });
        int buttonY=frame.y()+13;
        addRenderableWidget(new SuiteUi.Button(new SuiteUi.Rect(frame.right()-51,buttonY,39,22),"Close",false,this::onClose));
        addRenderableWidget(new SuiteUi.Button(new SuiteUi.Rect(frame.right()-108,buttonY,51,22),"Presets",false,()->Minecraft.getInstance().gui.setScreen(new PresetsScreen(this))));
        addRenderableWidget(new SuiteUi.Button(new SuiteUi.Rect(frame.right()-160,buttonY,46,22),GuiPreferences.originalTheme()?"Corz":"Donut",false,()->{GuiPreferences.toggleAppearance();ModuleManager.saveNow();refresh();}));
        if(selectedModule==null&&!ModuleManager.all().isEmpty())selectedModule=ModuleManager.all().getFirst();
        layoutSettings();
        if(search.isVisible())setInitialFocus(search);else clearFocus();
    }

    private void layoutSettings() {
        hasPanelLayout = selectedModule != null && selectedModule.panel()!=null;
        int panelWidth = hasPanelLayout && detailBounds.w()>=510 ? Math.min(250,detailBounds.w()/2) : 0;
        int formW=detailBounds.w()-(panelWidth==0?0:panelWidth+12);
        int headingHeight=detailBounds.h()<220?(narrow?64:70):108+(narrow?21:0);
        settingSearchBounds = new SuiteUi.Rect(detailBounds.x(),detailBounds.y()+headingHeight,formW,23);
        settingBounds = new SuiteUi.Rect(detailBounds.x(),settingSearchBounds.bottom()+7,formW,Math.max(24,detailBounds.bottom()-settingSearchBounds.bottom()-7));
        panelBounds = panelWidth==0?null:new SuiteUi.Rect(settingBounds.right()+12,detailBounds.y(),panelWidth,detailBounds.h());
        if(settingSearch!=null)removeWidget(settingSearch);
        settingSearch=addRenderableWidget(SuiteUi.field(font,settingSearchBounds,"Find a setting",settingQuery));
        settingSearch.setResponder(value->{settingQuery=value;settingScroll.reset();});
        settingSearch.setVisible(!narrow||narrowDetails);
        search.setVisible(!narrow||!narrowDetails);
    }

    private boolean matches(Module module) {
        String term=query.strip().toLowerCase(Locale.ROOT);
        if(!term.isEmpty())return (module.searchText()+" "+module.category().title()).toLowerCase(Locale.ROOT).contains(term)
                ||module.settings().stream().anyMatch(s->(s.label()+" "+s.group()+" "+s.description()).toLowerCase(Locale.ROOT).contains(term));
        return (selectedCategory==null||module.category()==selectedCategory)
                &&(filter!=Filter.FAVORITES||GuiPreferences.favorite(module.id()))
                &&(filter!=Filter.ACTIVE||module.enabled()&&!module.settingsOnly());
    }
    private void select(Module module) {
        if(module!=selectedModule||(narrow&&!narrowDetails))ModuleManager.uiAction(UiAction.MODULE_OPEN,module);
        selectedModule=module;GuiPreferences.selectModule(module.id());settingQuery="";settingScroll.reset();narrowDetails=true;layoutSettings();
    }
    private void category(ModuleCategory category) {
        if(selectedCategory!=category)ModuleManager.uiAction(UiAction.CATEGORY,null);
        selectedCategory=category;query="";search.setValue("");moduleScroll.reset();narrowDetails=false;layoutSettings();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mouseX,int mouseY,float partialTick) {
        long now=System.nanoTime();double dt=lastFrame==0?1.0/60:Math.min(.1,(now-lastFrame)/1.0E9);lastFrame=now;
        moduleScroll.update(dt);settingScroll.update(dt);
        if((selectedModule!=null&&selectedModule.panel()!=null)!=hasPanelLayout)layoutSettings();
        hits.clear();activePanel=null;
        try(SuiteUi.ThemeFrame theme=SuiteUi.beginTheme(g,frame,mouseX,mouseY,partialTick)) {
            theme.background();
            drawHeader(g,mouseX,mouseY);
            drawCategories(g,mouseX,mouseY);
            shownModules=ModuleManager.all().stream().filter(this::matches).toList();
            if(!narrow||!narrowDetails) {
                fieldSurface(g,searchBounds,search.isFocused());
                searchIcon(g,searchBounds.x()+7,searchBounds.y()+7,SuiteUi.MUTED);
                drawFilters(g,mouseX,mouseY);
                drawModules(g,mouseX,mouseY);
            }
            if(!narrow||narrowDetails)drawSettings(g,mouseX,mouseY,partialTick);
            search.setVisible(!narrow||!narrowDetails);settingSearch.setVisible(!narrow||narrowDetails);
            drawFooter(g,mouseX,mouseY);
            theme.flush();
            super.extractRenderState(g,mouseX,mouseY,partialTick);
            theme.foreground();
        }
    }
    private void drawHeader(GuiGraphicsExtractor g,int mx,int my) {
        SuiteUi.donut(g,frame.x()+13,frame.y()+12,24);
        float titleSize=frame.w()<370?13:16;
        SuiteUi.text(g,"DonutSuite",frame.x()+45,frame.y()+9,titleSize,SuiteUi.TEXT);
        SuiteUi.text(g,"DonutSMP utilities",frame.x()+45,frame.y()+28,7.3F,SuiteUi.MUTED);
        line(g,frame.x()+12,frame.y()+43,frame.w()-24,1,SuiteUi.BORDER);
        SuiteUi.Rect theme=new SuiteUi.Rect(frame.right()-160,frame.y()+13,46,22);
        if(theme.contains(mx,my))tooltip(g,GuiPreferences.originalTheme()?"Switch to the Donut theme":"Switch to the original Corz theme",mx,my);
    }
    private void drawFooter(GuiGraphicsExtractor g,int mx,int my) {
        line(g,frame.x()+12,frame.bottom()-23,frame.w()-24,1,SuiteUi.BORDER);
        String error=ConfigManager.lastError()!=null?ConfigManager.lastError():status;
        if(!error.isEmpty()) { SuiteUi.text(g,SuiteUi.fit(error,frame.w()-28,8),frame.x()+14,frame.bottom()-17,8,SuiteUi.ERROR);return; }
        long enabled=ModuleManager.all().stream().filter(m->!m.settingsOnly()&&m.enabled()).count();
        SuiteUi.dot(g,frame.x()+14,frame.bottom()-14,4,enabled>0?SuiteUi.GOOD:SuiteUi.MUTED);
        SuiteUi.text(g,enabled+" active",frame.x()+23,frame.bottom()-17,7.5F,SuiteUi.MUTED);
        String binding=DonutSuiteClient.guiShortcutLabel().getString();
        String label=SuiteUi.fit(binding+"  /  Esc to close",Math.max(60,frame.w()-104),7.5F);
        float w=SuiteUi.width(label,7.5F);
        SuiteUi.Rect keyRect=new SuiteUi.Rect(frame.right()-(int)w-18,frame.bottom()-21,(int)w+8,19);
        SuiteUi.text(g,label,keyRect.x()+4,frame.bottom()-17,7.5F,DonutSuiteClient.guiShortcutUnbound()?SuiteUi.ERROR:SuiteUi.MUTED);
        hits.add(new Hit("gui-shortcut",keyRect,()->DonutSuiteClient.openGuiShortcutControls(this),null));
        if(keyRect.contains(mx,my))tooltip(g,"Change the GUI shortcut in Minecraft Controls",mx,my);
    }
    private void drawCategories(GuiGraphicsExtractor g,int mx,int my) {
        int step=Math.max(15,Math.min(31,sidebarBounds.h()/(ModuleCategory.values().length+1)));
        int rowHeight=step-4;
        categoryRow(g,"All modules",null,new SuiteUi.Rect(sidebarBounds.x(),sidebarBounds.y(),sidebarBounds.w(),rowHeight),mx,my);
        int y=sidebarBounds.y()+step;
        for(ModuleCategory category:ModuleCategory.values()) {
            categoryRow(g,category.title(),category,new SuiteUi.Rect(sidebarBounds.x(),y,sidebarBounds.w(),rowHeight),mx,my);y+=step;
        }
        line(g,sidebarBounds.right()+6,frame.y()+52,1,frame.h()-80,SuiteUi.BORDER);
    }
    private void categoryRow(GuiGraphicsExtractor g,String title,ModuleCategory category,SuiteUi.Rect r,int mx,int my) {
        boolean chosen=query.isBlank()&&selectedCategory==category;
        if(chosen||r.contains(mx,my))SuiteUi.rounded(g,r.x(),r.y(),r.w(),r.h(),chosen?SuiteUi.SELECTED:SuiteUi.HOVER);
        int color=chosen?SuiteUi.ACCENT:SuiteUi.MUTED;
        categoryIcon(g,category,r.x()+(fullSidebar?9:10),r.y()+(r.h()-12)/2,color);
        if(fullSidebar)SuiteUi.text(g,SuiteUi.fit(title,r.w()-34,8.5F),r.x()+30,r.y()+(r.h()-SuiteUi.lineHeight(8.5F))/2,8.5F,color);
        if(!fullSidebar&&r.contains(mx,my))tooltip(g,title,mx,my);
        hits.add(new Hit("category:"+(category==null?"all":category.name()),r,()->category(category),null));
    }
    private void drawFilters(GuiGraphicsExtractor g,int mx,int my) {
        int w=searchBounds.w(),third=(w-4)/3,y=searchBounds.bottom()+5;
        filterButton(g,"All",Filter.ALL,new SuiteUi.Rect(searchBounds.x(),y,third,20),mx,my);
        filterButton(g,"Pinned",Filter.FAVORITES,new SuiteUi.Rect(searchBounds.x()+third+2,y,third,20),mx,my);
        filterButton(g,"Active",Filter.ACTIVE,new SuiteUi.Rect(searchBounds.x()+2*third+4,y,w-2*third-4,20),mx,my);
    }
    private void filterButton(GuiGraphicsExtractor g,String title,Filter value,SuiteUi.Rect r,int mx,int my) {
        boolean active=filter==value&&query.isBlank();
        if(active||r.contains(mx,my))SuiteUi.rounded(g,r.x(),r.y(),r.w(),r.h(),active?SuiteUi.SELECTED:SuiteUi.HOVER);
        SuiteUi.centered(g,title,r,7.8F,active?SuiteUi.ACCENT:SuiteUi.MUTED);
        hits.add(new Hit("filter:"+value.name().toLowerCase(Locale.ROOT),r,()->{filter=value;query="";search.setValue("");moduleScroll.reset();},null));
    }
    private void drawModules(GuiGraphicsExtractor g,int mx,int my) {
        Module hovered=null;double content=shownModules.size()*MODULE_ROW;
        if(revealSelected) {
            int selectedIndex=shownModules.indexOf(selectedModule);
            if(selectedIndex>=0)moduleScroll.current=moduleScroll.target=Math.max(0,selectedIndex*MODULE_ROW-listBounds.h()+MODULE_ROW);
            revealSelected=false;
        }
        moduleScroll.clamp(Math.max(0,content-listBounds.h()));
        g.enableScissor(listBounds.x(),listBounds.y(),listBounds.right(),listBounds.bottom());
        if(shownModules.isEmpty()) {
            SuiteUi.text(g,query.isBlank()&&filter==Filter.FAVORITES?"Pin your regulars":"Nothing here yet",listBounds.x()+6,listBounds.y()+16,9,SuiteUi.TEXT);
            String note=filter==Filter.FAVORITES?"Use the star beside a module.":filter==Filter.ACTIVE?"Enabled modules appear here.":"Try another search or category.";
            SuiteUi.text(g,SuiteUi.fit(note,listBounds.w()-12,7.5F),listBounds.x()+6,listBounds.y()+33,7.5F,SuiteUi.MUTED);
        }
        for(int i=0;i<shownModules.size();i++) {
            Module module=shownModules.get(i);
            SuiteUi.Rect r=new SuiteUi.Rect(listBounds.x(),listBounds.y()+i*MODULE_ROW-(int)moduleScroll.current,listBounds.w()-5,MODULE_ROW-2);
            if(r.bottom()<=listBounds.y()||r.y()>=listBounds.bottom())continue;
            boolean over=r.contains(mx,my)&&listBounds.contains(mx,my);
            if(over)hovered=module;
            if(module==selectedModule||over)SuiteUi.rounded(g,r.x(),r.y(),r.w(),r.h(),module==selectedModule?SuiteUi.SELECTED:SuiteUi.HOVER);
            if(module==selectedModule)SuiteUi.rounded(g,r.x(),r.y()+8,2,16,SuiteUi.ACCENT);
            int trailing=module.settingsOnly()?21:52;
            SuiteUi.text(g,SuiteUi.fit(module.name(),r.w()-trailing-10,9.4F),r.x()+8,r.y()+5,9.4F,module==selectedModule?SuiteUi.TEXT:SuiteUi.TEXT);
            SuiteUi.text(g,SuiteUi.fit(module.category().title(),r.w()-trailing-10,7.2F),r.x()+8,r.y()+20,7.2F,SuiteUi.MUTED);
            SuiteUi.Rect star=new SuiteUi.Rect(r.right()-trailing,r.y()+6,17,20);
            boolean pinned=GuiPreferences.favorite(module.id());
            SuiteUi.centered(g,"★",star,10,pinned?SuiteUi.GOLD:over?SuiteUi.MUTED:SuiteUi.BORDER);
            hits.add(new Hit("favorite:"+module.id(),clipped(star,listBounds),()->GuiPreferences.toggleFavorite(module.id()),null));
            if(star.contains(mx,my)&&over)tooltip(g,pinned?"Unpin "+module.name():"Pin "+module.name(),mx,my);
            if(!module.settingsOnly()) {
                SuiteUi.Rect toggle=new SuiteUi.Rect(r.right()-29,r.y()+10,25,13);
                SuiteUi.toggle(g,toggle,module.enabled(),over,module);
                hits.add(new Hit("toggle:"+module.id(),clipped(toggle,listBounds),()->toggleModule(module),null));
            }
            hits.add(new Hit("module:"+module.id(),clipped(r,listBounds),()->select(module),module.settingsOnly()?null:()->toggleModule(module)));
            if(over&&!star.contains(mx,my)&&SuiteUi.width(module.name(),9.4F)>r.w()-trailing-10)tooltip(g,module.name(),mx,my);
        }
        g.disableScissor();
        if(hovered!=hoveredModule){hoveredModule=hovered;if(hovered!=null)ModuleManager.uiAction(UiAction.HOVER,hovered);}
        SuiteUi.scrollbar(g,listBounds,moduleScroll.current,content);
    }
    private void drawSettings(GuiGraphicsExtractor g,int mx,int my,float partialTick) {
        if(selectedModule==null){SuiteUi.text(g,"Choose a module",detailBounds.x()+8,detailBounds.y()+12,SuiteUi.MUTED);return;}
        Module module=selectedModule;int w=settingBounds.w(),x=detailBounds.x(),y=detailBounds.y();
        boolean compact=detailBounds.h()<220;
        if(narrow) {
            SuiteUi.Rect back=new SuiteUi.Rect(x,y-2,46,17);
            SuiteUi.text(g,"‹ Modules",x,y-1,8,SuiteUi.ACCENT);
            hits.add(new Hit("back",back,()->{narrowDetails=false;layoutSettings();},null));y+=compact?20:21;
        }
        int nameW=w-(module.settingsOnly()?8:47);
        float titleSize=compact?12:14;
        SuiteUi.text(g,SuiteUi.fit(module.name(),nameW,titleSize),x,y,titleSize,SuiteUi.TEXT);
        if(!module.settingsOnly()) {
            SuiteUi.Rect toggle=new SuiteUi.Rect(x+w-35,y+3,33,17);
            SuiteUi.toggle(g,toggle,module.enabled(),toggle.contains(mx,my),module);
            hits.add(new Hit("toggle-selected",toggle,()->toggleModule(module),null));
        }
        if(!compact)SuiteUi.text(g,SuiteUi.fit(module.description(),w,8),x,y+22,8,SuiteUi.MUTED);
        SuiteUi.Rect descriptionBox=new SuiteUi.Rect(x,compact?y:y+20,w,compact?20:15);
        if(descriptionBox.contains(mx,my))tooltip(g,module.description(),mx,my);
        int infoY=compact?(narrow?detailBounds.y()-2:y+24):y+39;
        if(!module.settingsOnly()) {
            String binding=(module.holdKeybind()?"Hold ":"Bind ")+InputBindings.label(module.keybind());
            int bindOffset=compact&&narrow?53:0;
            int bw=Math.min(w-bindOffset-(module.panel()!=null&&panelBounds==null?64:4),Math.max(54,(int)SuiteUi.width(binding,7.5F)+14));
            SuiteUi.Rect bind=new SuiteUi.Rect(x+bindOffset,infoY,bw,18);
            SuiteUi.rounded(g,bind.x(),bind.y(),bind.w(),bind.h(),bind.contains(mx,my)?SuiteUi.HOVER:SuiteUi.PANEL);
            SuiteUi.centered(g,binding,bind,7.5F,SuiteUi.MUTED);
            hits.add(new Hit("module-bind",bind,()->openBind(module),null));
        }
        if(module.panel()!=null&&panelBounds==null) {
            SuiteUi.Rect preview=new SuiteUi.Rect(x+w-58,infoY,58,18);
            rowButton(g,"preview",preview,"Preview",false,mx,my,()->Minecraft.getInstance().gui.setScreen(new ModulePanelScreen(this,module)));
        }
        int statusY=compact&&narrow?y+24:infoY+23;
        int statusH=settingSearchBounds.y()-statusY-5;
        if(statusH>=14)drawStatus(g,module.settingsOnly()?new ModuleStatus(ModuleStatus.Tone.IDLE,"Preferences","Changes are saved with your configuration.",-1,List.of()):module.displayStatus(),new SuiteUi.Rect(x,statusY,w,statusH),mx,my);
        fieldSurface(g,settingSearchBounds,settingSearch.isFocused());
        buildSettingRows(module);
        settingScroll.clamp(Math.max(0,settingsContent-settingBounds.h()));
        g.enableScissor(settingBounds.x(),settingBounds.y(),settingBounds.right(),settingBounds.bottom());
        if(settingRows.isEmpty())SuiteUi.text(g,settingQuery.isBlank()?"No settings for this selection":"No matching settings",settingBounds.x()+6,settingBounds.y()+12,8,SuiteUi.MUTED);
        int rowY=settingBounds.y()-(int)settingScroll.current;
        for(SettingsRow row:settingRows) {
            SuiteUi.Rect r=new SuiteUi.Rect(settingBounds.x(),rowY,settingBounds.w()-5,row.height());rowY+=row.height();
            if(r.bottom()<=settingBounds.y()||r.y()>=settingBounds.bottom())continue;
            if(row.setting()==null)drawGroup(g,module,row,r,mx,my);else drawSetting(g,row.setting(),r,mx,my);
        }
        g.disableScissor();
        SuiteUi.scrollbar(g,settingBounds,settingScroll.current,settingsContent);
        if(panelBounds!=null&&module.panel()!=null) {
            SuiteUi.flush(g);activePanel=module.panel();
            g.enableScissor(panelBounds.x(),panelBounds.y(),panelBounds.right(),panelBounds.bottom());
            activePanel.extract(g,panelBounds.x(),panelBounds.y(),panelBounds.w(),panelBounds.h(),mx,my,partialTick);
            g.disableScissor();SuiteUi.flush(g);
        }
    }
    private void drawStatus(GuiGraphicsExtractor g,ModuleStatus state,SuiteUi.Rect r,int mx,int my) {
        int color=switch(state.tone()){case RUNNING,COMPLETE->SuiteUi.GOOD;case WARNING,PAUSED->SuiteUi.GOLD;case ERROR->SuiteUi.ERROR;default->SuiteUi.MUTED;};
        boolean needsAttention=state.tone()==ModuleStatus.Tone.WARNING||state.tone()==ModuleStatus.Tone.ERROR||state.tone()==ModuleStatus.Tone.PAUSED;
        SuiteUi.dot(g,r.x(),r.y()+4,4,color);
        String heading=r.h()<32&&needsAttention&&!state.detail().isBlank()?state.detail():state.title();
        SuiteUi.text(g,SuiteUi.fit(heading,r.w()-10,8),r.x()+10,r.y(),8,color);
        if(r.h()>=32) {
            String summary=state.detail();
            if(!needsAttention&&!state.metrics().isEmpty())summary=state.metrics().stream().map(m->m.label()+" "+m.value()).collect(java.util.stream.Collectors.joining("   ·   "));
            SuiteUi.text(g,SuiteUi.fit(summary,r.w(),7.3F),r.x(),r.y()+15,7.3F,SuiteUi.MUTED);
        }
        if(state.progress()>=0&&r.h()>=34) {
            line(g,r.x(),r.bottom()-3,r.w(),2,SuiteUi.BORDER);
            line(g,r.x(),r.bottom()-3,(int)Math.round(r.w()*state.progress()),2,color);
        }
        if(r.contains(mx,my)&&(!state.detail().isBlank()||!state.metrics().isEmpty())) {
            String detail=state.title()+(state.detail().isBlank()?"":"\n"+state.detail());
            for(var metric:state.metrics())detail+="\n"+metric.label()+": "+metric.value();
            tooltip(g,detail,mx,my);
        }
    }
    private void buildSettingRows(Module module) {
        LinkedHashMap<String,List<Setting<?>>> groups=new LinkedHashMap<>();
        String query=settingQuery.strip().toLowerCase(Locale.ROOT);
        for(Setting<?> setting:module.settings())if(setting.visible()&&(query.isEmpty()||(setting.label()+" "+setting.group()+" "+setting.description()).toLowerCase(Locale.ROOT).contains(query)))
            groups.computeIfAbsent(setting.group().isBlank()?"General":setting.group(),ignored->new ArrayList<>()).add(setting);
        List<SettingsRow> rows=new ArrayList<>();int total=0;
        for(var entry:groups.entrySet()) {
            rows.add(new SettingsRow(entry.getKey(),null,23,entry.getValue().size()));total+=23;
            if(query.isEmpty()&&GuiPreferences.collapsed(module.id()+"/"+entry.getKey()))continue;
            for(Setting<?> setting:entry.getValue()) {
                int h=switch(setting.editor()){case BOOLEAN,ACTION->29;case NUMBER->40;default->37;};
                rows.add(new SettingsRow(entry.getKey(),setting,h,0));total+=h;
            }
        }
        settingRows=List.copyOf(rows);settingsContent=total;
    }
    private void drawGroup(GuiGraphicsExtractor g,Module module,SettingsRow row,SuiteUi.Rect r,int mx,int my) {
        boolean closed=settingQuery.isBlank()&&GuiPreferences.collapsed(module.id()+"/"+row.group());
        boolean hovered=r.contains(mx,my)&&settingBounds.contains(mx,my);
        if(hovered)SuiteUi.rounded(g,r.x(),r.y()+1,r.w(),r.h()-2,SuiteUi.HOVER);
        String label=(closed?"› ":"▼ ")+row.group();
        SuiteUi.text(g,SuiteUi.fit(label,r.w()-28,7.7F),r.x()+4,r.y()+7,7.7F,SuiteUi.ACCENT);
        SuiteUi.text(g,String.valueOf(row.count()),r.right()-18,r.y()+7,7.7F,SuiteUi.MUTED);
        hits.add(new Hit("group:"+row.group(),clipped(r,settingBounds),()->GuiPreferences.toggleGroup(module.id()+"/"+row.group()),null));
    }
    private void drawSetting(GuiGraphicsExtractor g,Setting<?> setting,SuiteUi.Rect r,int mx,int my) {
        boolean hovered=r.contains(mx,my)&&settingBounds.contains(mx,my);
        if(hovered)SuiteUi.rounded(g,r.x(),r.y()+1,r.w(),r.h()-2,SuiteUi.HOVER);
        if(hovered&&!setting.description().isBlank())tooltip(g,setting.description(),mx,my);
        int labelW=r.w()-(setting.editor()==Setting.Editor.BOOLEAN?45:14);
        SuiteUi.text(g,SuiteUi.fit(setting.label(),labelW,8.7F),r.x()+6,r.y()+6,8.7F,SuiteUi.TEXT);
        String value=SuiteUi.value(setting);
        switch(setting.editor()) {
            case BOOLEAN -> {
                SuiteUi.Rect toggle=new SuiteUi.Rect(r.right()-31,r.y()+7,25,13);
                SuiteUi.toggle(g,toggle,setting.serialize().getAsBoolean(),hovered,setting);
                hits.add(new Hit("setting:"+setting.id(),clipped(r,settingBounds),()->invoke(()->SuiteUi.write(setting,new JsonPrimitive(!setting.serialize().getAsBoolean()))),null));
            }
            case NUMBER -> {
                SuiteUi.Rect track=new SuiteUi.Rect(r.x()+7,r.y()+28,Math.max(20,r.w()-76),3);
                double min=setting.minimum(),max=setting.maximum(),fraction=max<=min?0:Math.max(0,Math.min(1,(setting.serialize().getAsDouble()-min)/(max-min)));
                SuiteUi.rounded(g,track.x(),track.y(),track.w(),track.h(),SuiteUi.BORDER);
                SuiteUi.rounded(g,track.x(),track.y(),(int)Math.round(fraction*track.w()),track.h(),SuiteUi.ACCENT);
                SuiteUi.dot(g,track.x()+(float)fraction*track.w()-2,track.y()-1,5,SuiteUi.ACCENT);
                SuiteUi.text(g,SuiteUi.fit(value,57,7.7F),track.right()+8,r.y()+23,7.7F,SuiteUi.ACCENT);
                SuiteUi.Rect dragHit=new SuiteUi.Rect(track.x(),r.y()+20,track.w(),16);
                hits.add(new Hit("slider:"+setting.id(),clipped(dragHit,settingBounds),()->{draggedNumber=setting;draggedTrack=track;setDragged(mx);},null));
                hits.add(new Hit("setting:"+setting.id(),clipped(r,settingBounds),()->openEditor(setting),null));
            }
            case ACTION -> {
                SuiteUi.text(g,"›",r.right()-15,r.y()+5,12,SuiteUi.ACCENT);
                hits.add(new Hit("setting:"+setting.id(),clipped(r,settingBounds),()->invoke(setting::cycle),null));
            }
            case KEYBIND -> {
                SuiteUi.text(g,SuiteUi.fit(InputBindings.label(setting.serialize().getAsInt()),r.w()-22,7.8F),r.x()+6,r.y()+22,7.8F,SuiteUi.ACCENT);
                hits.add(new Hit("setting:"+setting.id(),clipped(r,settingBounds),()->Minecraft.getInstance().gui.setScreen(new KeybindCaptureScreen(this,setting.label(),setting.serialize().getAsInt(),bind->SuiteUi.write(setting,new JsonPrimitive(bind)))),null));
            }
            default -> {
                if(setting.editor()==Setting.Editor.COLOR)try{SuiteUi.rounded(g,r.right()-25,r.y()+20,16,10,SuiteUi.color(setting.serialize()));}catch(RuntimeException ignored){}
                String summary=setting.editor()==Setting.Editor.ITEMS&&setting.serialize().isJsonArray()?setting.serialize().getAsJsonArray().size()+" selected items":value.isBlank()?"Choose…":value;
                SuiteUi.text(g,SuiteUi.fit(summary,r.w()-34,7.8F),r.x()+6,r.y()+22,7.8F,setting.editor()==Setting.Editor.CHOICE?SuiteUi.ACCENT:SuiteUi.MUTED);
                if(setting.editor()!=Setting.Editor.COLOR)SuiteUi.text(g,"›",r.right()-15,r.y()+19,12,SuiteUi.MUTED);
                hits.add(new Hit("setting:"+setting.id(),clipped(r,settingBounds),()->openEditor(setting),null));
            }
        }
    }
    private void rowButton(GuiGraphicsExtractor g,String id,SuiteUi.Rect r,String title,boolean active,int mx,int my,Runnable action) {
        SuiteUi.rounded(g,r.x(),r.y(),r.w(),r.h(),active?SuiteUi.SELECTED:r.contains(mx,my)?SuiteUi.HOVER:SuiteUi.PANEL);
        SuiteUi.centered(g,title,r,7.7F,active?SuiteUi.ACCENT:SuiteUi.MUTED);hits.add(new Hit(id,r,action,null));
    }
    private void fieldSurface(GuiGraphicsExtractor g,SuiteUi.Rect r,boolean focused){SuiteUi.bordered(g,r,SuiteUi.PANEL,focused?SuiteUi.PRIMARY:SuiteUi.BORDER);}
    private static void line(GuiGraphicsExtractor g,int x,int y,int w,int h,int color){SuiteUi.rounded(g,x,y,w,h,0,color);}
    private static void searchIcon(GuiGraphicsExtractor g,int x,int y,int color){SuiteUi.dot(g,x,y,7,color);SuiteUi.dot(g,x+1,y+1,5,SuiteUi.PANEL);SuiteUi.rounded(g,x+6,y+6,3,2,1,color);}
    private static void categoryIcon(GuiGraphicsExtractor g,ModuleCategory category,int x,int y,int color) {
        if(category==null){for(int a=0;a<2;a++)for(int b=0;b<2;b++)SuiteUi.rounded(g,x+a*6,y+b*6,4,4,1,color);return;}
        switch(category) {
            case ECONOMY->{SuiteUi.dot(g,x,y,12,color);SuiteUi.dot(g,x+1,y+1,10,SuiteUi.SURFACE);line(g,x+5,y+3,2,6,color);}
            case SCANNERS->{SuiteUi.dot(g,x+1,y+1,10,color);SuiteUi.dot(g,x+3,y+3,6,SuiteUi.SURFACE);line(g,x+5,y-1,2,14,color);line(g,x-1,y+5,14,2,color);}
            case ESP->{SuiteUi.rounded(g,x-1,y+2,14,8,4,color);SuiteUi.rounded(g,x+1,y+3,10,6,3,SuiteUi.SURFACE);SuiteUi.dot(g,x+4,y+4,4,color);}
            case MINING->{line(g,x+1,y+1,10,2,color);line(g,x+2,y,6,2,color);line(g,x+5,y+3,2,9,color);}
            case AUTOMATION->{SuiteUi.rounded(g,x+2,y+2,8,8,2,color);SuiteUi.dot(g,x+4,y+4,4,SuiteUi.SURFACE);line(g,x+5,y,2,2,color);line(g,x+5,y+10,2,2,color);line(g,x,y+5,2,2,color);line(g,x+10,y+5,2,2,color);}
            case UTILITY->{line(g,x,y+3,12,1,color);line(g,x,y+9,12,1,color);SuiteUi.dot(g,x+2,y+1,5,color);SuiteUi.dot(g,x+7,y+7,5,color);}
        }
    }
    private static void tooltip(GuiGraphicsExtractor g,String text,int mx,int my){g.setTooltipForNextFrame(Component.literal(text),mx,my);}
    private void openBind(Module module){Minecraft.getInstance().gui.setScreen(new KeybindCaptureScreen(this,module.name(),module.keybind(),module::setKeybind));}
    private void toggleModule(Module module){invoke(()->{module.toggle();ModuleManager.uiAction(UiAction.TOGGLE,module);});}
    private void openEditor(Setting<?> setting){Minecraft.getInstance().gui.setScreen(setting.editor()==Setting.Editor.ITEMS?new ItemSelectionScreen(this,setting):new SettingEditorScreen(this,setting));}
    private void invoke(Runnable action){try{action.run();status="";}catch(RuntimeException error){status=error.getMessage()==null?error.getClass().getSimpleName():error.getMessage();}}
    private void setDragged(double mouseX){if(draggedNumber==null||draggedTrack==null)return;double fraction=Math.max(0,Math.min(1,(mouseX-draggedTrack.x())/draggedTrack.w()));invoke(()->SuiteUi.number(draggedNumber,draggedNumber.minimum()+fraction*(draggedNumber.maximum()-draggedNumber.minimum())));}
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean twice) {
        if(super.mouseClicked(event,twice))return true;
        if(activePanel!=null&&panelBounds.contains(event.x(),event.y())&&activePanel.mouseClicked(event,twice))return true;
        for(Hit hit:hits)if(hit.rect.contains(event.x(),event.y())) {
            if(event.button()==1){clearFocus();hit.left.run();return true;}
            if(event.button()==3&&hit.right!=null){clearFocus();hit.right.run();return true;}
        }
        return false;
    }
    @Override public boolean mouseDragged(MouseButtonEvent event,double dx,double dy){if(draggedNumber!=null){setDragged(event.x());return true;}if(activePanel!=null&&activePanel.mouseDragged(event,dx,dy))return true;return super.mouseDragged(event,dx,dy);}
    @Override public boolean mouseReleased(MouseButtonEvent event){if(draggedNumber!=null){draggedNumber=null;draggedTrack=null;ModuleManager.saveNow();return true;}if(activePanel!=null&&activePanel.mouseReleased(event))return true;return super.mouseReleased(event);}
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if(activePanel!=null&&panelBounds.contains(x,y)&&activePanel.mouseScrolled(x,y,horizontal,vertical))return true;
        if((!narrow||narrowDetails)&&settingBounds.contains(x,y)){settingScroll.wheel(vertical,Math.max(0,settingsContent-settingBounds.h()));return true;}
        if((!narrow||!narrowDetails)&&listBounds.contains(x,y)){moduleScroll.wheel(vertical,Math.max(0,shownModules.size()*MODULE_ROW-listBounds.h()));return true;}
        return super.mouseScrolled(x,y,horizontal,vertical);
    }
    @Override public boolean keyPressed(KeyEvent event) {
        if((event.modifiers()&InputQuirks.EDIT_SHORTCUT_KEY_MODIFIER)!=0&&event.key()==InputConstants.KEY_F){if(narrow&&narrowDetails){narrowDetails=false;layoutSettings();}setFocused(search);search.setFocused(true);return true;}
        if(!(getFocused() instanceof EditBox)) {
            if(event.key()==InputConstants.KEY_RETURN&&selectedModule!=null&&!selectedModule.settingsOnly()){toggleModule(selectedModule);return true;}
            if((event.key()==InputConstants.KEY_UP||event.key()==InputConstants.KEY_DOWN)&&!shownModules.isEmpty()) {
                int at=shownModules.indexOf(selectedModule);at=Math.max(0,Math.min(shownModules.size()-1,at+(event.key()==InputConstants.KEY_UP?-1:1)));select(shownModules.get(at));
                moduleScroll.target=Math.max(0,Math.min(at*MODULE_ROW,shownModules.size()*MODULE_ROW-listBounds.h()));return true;
            }
            if(event.key()==InputConstants.KEY_ESCAPE&&narrow&&narrowDetails){narrowDetails=false;layoutSettings();return true;}
        }
        return super.keyPressed(event);
    }
    @Override public void removed(){SuiteUi.removed();super.removed();}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void onClose(){ModuleManager.saveNow();Minecraft.getInstance().gui.setScreen(parent);}
    private static SuiteUi.Rect clipped(SuiteUi.Rect r,SuiteUi.Rect v){int left=Math.max(r.x(),v.x()),top=Math.max(r.y(),v.y());return new SuiteUi.Rect(left,top,Math.max(0,Math.min(r.right(),v.right())-left),Math.max(0,Math.min(r.bottom(),v.bottom())-top));}
    private record Hit(String id,SuiteUi.Rect rect,Runnable left,Runnable right){}
    private record SettingsRow(String group,Setting<?> setting,int height,int count){}
}
