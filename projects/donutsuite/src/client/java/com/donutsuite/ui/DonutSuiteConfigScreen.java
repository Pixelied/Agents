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
    private SuiteUi.Rect frame, sidebarBounds, searchBounds, listBounds, detailBounds, settingBounds, settingSearchBounds, panelBounds, statusBounds;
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
    private static final int MODULE_ROW = 24;
    private SuiteUi.Rect themeButton, presetsButton, closeButton;

    public DonutSuiteConfigScreen(Screen parent) { this(parent, null); }
    public DonutSuiteConfigScreen(Screen parent, Module selectedModule) {
        super(Component.literal("DonutSuite"));
        this.parent = parent;
        this.selectedModule = ModuleManager.displayModule(selectedModule);
        if (this.selectedModule != null) { selectedCategory = this.selectedModule.category(); narrowDetails = true; }
        else {
            this.selectedModule = ModuleManager.displayModule(ModuleManager.find(GuiPreferences.selectedModule()));
            narrowDetails = this.selectedModule != null;
        }
    }

    /** Original settings can change their visibility or replace their source panel. */
    public void refresh() {
        if (search != null) query = search.getValue();
        if (settingSearch != null) settingQuery = settingSearch.getValue();
        if (width > 0 && height > 0) init();
    }

    @Override protected void init() {
        clearWidgets();
        int marginX = width < 500 ? 12 : 22, marginY = height < 340 ? 12 : 20;
        int w = Math.max(180, Math.min(890, width - marginX*2)), h = Math.max(150, Math.min(540, height - marginY*2));
        frame = new SuiteUi.Rect((width-w)/2, (height-h)/2, w, h);
        narrow = w < 500;
        fullSidebar = w >= 400;
        int rail = w >= 720 ? 116 : w >= 560 ? 106 : w >= 400 ? 94 : 32;
        sidebarBounds = new SuiteUi.Rect(frame.x()+8, frame.y()+36, rail, frame.h()-56);
        int bodyX = sidebarBounds.right()+12, top = frame.y()+36, bottom = frame.bottom()-20;
        int available = frame.right()-bodyX-12;
        int listW = narrow ? available : Math.min(220, Math.max(146, (int)((available-16)*.36)));
        searchBounds = new SuiteUi.Rect(bodyX, top, listW, 20);
        listBounds = new SuiteUi.Rect(bodyX, top+44, listW, Math.max(30,bottom-top-44));
        int detailX = narrow ? bodyX : searchBounds.right()+16;
        detailBounds = new SuiteUi.Rect(detailX, top, narrow ? available : frame.right()-detailX-12, bottom-top);
        search = addRenderableWidget(SuiteUi.field(font, searchBounds, "Search modules", query, 25));
        search.setResponder(value -> { query=value; moduleScroll.reset(); });
        int buttonY = frame.y()+4;
        int closeX = frame.right()-30;
        closeButton = new SuiteUi.Rect(closeX,buttonY,22,20);
        boolean iconHeader = frame.w()<440;
        int actionWidth = iconHeader?24:66;
        presetsButton = new SuiteUi.Rect(closeX-actionWidth-4,buttonY,actionWidth,20);
        themeButton = new SuiteUi.Rect(presetsButton.x()-actionWidth-4,buttonY,actionWidth,20);
        addRenderableWidget(new SuiteUi.Button(closeButton,"Close",false,this::onClose,SuiteIcons.Glyph.X,true));
        addRenderableWidget(new SuiteUi.Button(presetsButton,"Presets",false,
                ()->Minecraft.getInstance().gui.setScreen(new PresetsScreen(this)),SuiteIcons.Glyph.LAYERS,iconHeader));
        addRenderableWidget(new SuiteUi.Button(themeButton,GuiPreferences.originalTheme()?"Corz":"Donut",false,
                ()->{GuiPreferences.toggleAppearance();ModuleManager.saveNow();refresh();},SuiteIcons.Glyph.SLIDERS,iconHeader));
        if(selectedModule==null&&!ModuleManager.all().isEmpty())selectedModule=ModuleManager.all().getFirst();
        layoutSettings();
        if(search.isVisible())setInitialFocus(search);else clearFocus();
    }

    private void layoutSettings() {
        hasPanelLayout = selectedModule != null && selectedModule.panel()!=null;
        int panelWidth = hasPanelLayout && detailBounds.w()>=510 ? Math.min(250,detailBounds.w()/2) : 0;
        int formW=detailBounds.w()-(panelWidth==0?0:panelWidth+12);
        boolean compact=narrow||detailBounds.h()<220;
        int headingHeight=compact?44:62;
        statusBounds=new SuiteUi.Rect(detailBounds.x(),detailBounds.y()+(compact?22:36),formW,compact?16:18);
        settingSearchBounds = new SuiteUi.Rect(detailBounds.x(),detailBounds.y()+headingHeight,formW,20);
        settingBounds = new SuiteUi.Rect(detailBounds.x(),settingSearchBounds.bottom()+6,formW,Math.max(24,detailBounds.bottom()-settingSearchBounds.bottom()-6));
        panelBounds = panelWidth==0?null:new SuiteUi.Rect(settingBounds.right()+12,detailBounds.y(),panelWidth,detailBounds.h());
        if(settingSearch!=null)removeWidget(settingSearch);
        settingSearch=addRenderableWidget(SuiteUi.field(font,settingSearchBounds,"Find a setting",settingQuery,25));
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
        try(SuiteUi.ThemeFrame theme=SuiteUi.beginTheme(g,frame,mouseX,mouseY,partialTick); SuiteIcons.Frame icons=SuiteIcons.begin(g)) {
            theme.background();
            drawHeader(g,mouseX,mouseY);
            drawCategories(g,mouseX,mouseY);
            shownModules=ModuleManager.all().stream().filter(this::matches).toList();
            if(!narrow||!narrowDetails) {
                fieldSurface(g,searchBounds,search.isFocused());
                SuiteIcons.draw(g,SuiteIcons.Glyph.SEARCH,searchBounds.x()+7,searchBounds.y()+4,12,SuiteIcons.Tone.SUBTLE);
                drawFilters(g,mouseX,mouseY);
                drawModules(g,mouseX,mouseY);
            }
            if(!narrow)line(g,detailBounds.x()-8,frame.y()+36,1,frame.h()-56,SuiteUi.mix(SuiteUi.SURFACE,SuiteUi.BORDER,.55));
            if(!narrow||narrowDetails)drawSettings(g,mouseX,mouseY,partialTick);
            search.setVisible(!narrow||!narrowDetails);settingSearch.setVisible(!narrow||narrowDetails);
            drawFooter(g,mouseX,mouseY);
            theme.flush();
            super.extractRenderState(g,mouseX,mouseY,partialTick);
            theme.flush();
            icons.flush();
            theme.foreground();
        }
    }
    private void drawHeader(GuiGraphicsExtractor g,int mx,int my) {
        SuiteIcons.draw(g,SuiteIcons.Glyph.DONUT,frame.x()+11,frame.y()+7,15,SuiteIcons.Tone.ACCENT);
        SuiteUi.text(g,SuiteUi.fit("DonutSuite",themeButton.x()-frame.x()-38,10.5F),frame.x()+32,frame.y()+7,10.5F,SuiteUi.TEXT);
        if(frame.w()>530)SuiteUi.text(g,"/ 26.3",frame.x()+109,frame.y()+10,6.8F,SuiteUi.MUTED);
        line(g,frame.x()+10,frame.y()+28,frame.w()-20,1,SuiteUi.mix(SuiteUi.SURFACE,SuiteUi.BORDER,.55));
        if(themeButton.contains(mx,my))tooltip(g,GuiPreferences.originalTheme()?"Switch to the Donut theme":"Switch to the original Corz theme",mx,my);
        if(presetsButton.contains(mx,my))tooltip(g,"Save and load presets",mx,my);
        if(closeButton.contains(mx,my))tooltip(g,"Close DonutSuite",mx,my);
    }
    private void drawFooter(GuiGraphicsExtractor g,int mx,int my) {
        line(g,frame.x()+10,frame.bottom()-17,frame.w()-20,1,SuiteUi.mix(SuiteUi.SURFACE,SuiteUi.BORDER,.6));
        String error=ConfigManager.lastError()!=null?ConfigManager.lastError():status;
        if(!error.isEmpty()) { SuiteUi.text(g,SuiteUi.fit(error,frame.w()-24,7),frame.x()+12,frame.bottom()-12,7,SuiteUi.ERROR);return; }
        long enabled=ModuleManager.all().stream().filter(m->!m.settingsOnly()&&m.enabled()).count();
        SuiteUi.text(g,enabled+" active",frame.x()+12,frame.bottom()-12,6.8F,SuiteUi.MUTED);
        String binding=DonutSuiteClient.guiShortcutLabel().getString();
        String label=SuiteUi.fit(binding+"  ·  Esc to close",Math.max(60,frame.w()-104),6.8F);
        float w=SuiteUi.width(label,6.8F);
        SuiteUi.Rect keyRect=new SuiteUi.Rect(frame.right()-(int)w-16,frame.bottom()-18,(int)w+8,18);
        if(frame.w()>=480)SuiteIcons.draw(g,SuiteIcons.Glyph.KEYBOARD,keyRect.x()-12,frame.bottom()-15,11,SuiteIcons.Tone.SUBTLE);
        SuiteUi.text(g,label,keyRect.x()+4,frame.bottom()-12,6.8F,DonutSuiteClient.guiShortcutUnbound()?SuiteUi.ERROR:SuiteUi.MUTED);
        hits.add(new Hit("gui-shortcut",keyRect,()->DonutSuiteClient.openGuiShortcutControls(this),null));
        if(keyRect.contains(mx,my))tooltip(g,"Change the GUI shortcut in Minecraft Controls",mx,my);
    }
    private void drawCategories(GuiGraphicsExtractor g,int mx,int my) {
        int step=Math.max(10,Math.min(25,sidebarBounds.h()/(ModuleCategory.values().length+1)));
        int rowHeight=step-2;
        categoryRow(g,fullSidebar?"All modules":"All",null,new SuiteUi.Rect(sidebarBounds.x(),sidebarBounds.y(),sidebarBounds.w(),rowHeight),mx,my);
        int y=sidebarBounds.y()+step;
        for(ModuleCategory category:ModuleCategory.values()) {
            String title=!fullSidebar&&category==ModuleCategory.ESP?"ESP":category.title();
            categoryRow(g,title,category,new SuiteUi.Rect(sidebarBounds.x(),y,sidebarBounds.w(),rowHeight),mx,my);y+=step;
        }
        line(g,sidebarBounds.right()+5,frame.y()+36,1,frame.h()-56,SuiteUi.mix(SuiteUi.SURFACE,SuiteUi.BORDER,.55));
    }
    private void categoryRow(GuiGraphicsExtractor g,String title,ModuleCategory category,SuiteUi.Rect r,int mx,int my) {
        boolean chosen=query.isBlank()&&selectedCategory==category;
        if(chosen||r.contains(mx,my))SuiteUi.rounded(g,r.x(),r.y(),r.w(),r.h(),chosen?SuiteUi.PANEL:SuiteUi.HOVER);
        if(chosen)line(g,r.x(),r.y()+5,1,Math.max(4,r.h()-10),SuiteUi.ACCENT);
        int color=chosen?SuiteUi.TEXT:SuiteUi.MUTED;
        SuiteIcons.Glyph glyph = glyphForCategory(category);
        int iconSize = Math.min(13,Math.max(10,r.h()-7));
        SuiteIcons.draw(g,glyph,fullSidebar?r.x()+7:r.x()+(r.w()-iconSize)/2,r.y()+(r.h()-iconSize)/2,iconSize,chosen?SuiteIcons.Tone.ACCENT:SuiteIcons.Tone.MUTED);
        if(fullSidebar) {
            int labelX=r.x()+iconSize+13;
            SuiteUi.text(g,SuiteUi.fit(title,Math.max(8,r.right()-labelX-3),7.7F),labelX,r.y()+(r.h()-SuiteUi.lineHeight(7.7F))/2,7.7F,color);
        }
        if(r.contains(mx,my))tooltip(g,category==null?"All modules":category.title(),mx,my);
        hits.add(new Hit("category:"+(category==null?"all":category.name()),r,()->category(category),null));
    }
    private static SuiteIcons.Glyph glyphForCategory(ModuleCategory category) {
        if(category==null)return SuiteIcons.Glyph.GRID;
        return switch(category) {
            case SCANNERS -> SuiteIcons.Glyph.RADAR;
            case ESP -> SuiteIcons.Glyph.EYE;
            case ECONOMY -> SuiteIcons.Glyph.COINS;
            case MINING -> SuiteIcons.Glyph.PICKAXE;
            case AUTOMATION -> SuiteIcons.Glyph.ROBOT;
            case UTILITY -> SuiteIcons.Glyph.WRENCH;
        };
    }
    private void drawFilters(GuiGraphicsExtractor g,int mx,int my) {
        int w=searchBounds.w(),third=(w-4)/3,y=searchBounds.bottom()+3;
        filterButton(g,"All",Filter.ALL,new SuiteUi.Rect(searchBounds.x(),y,third,18),mx,my);
        filterButton(g,"Starred",Filter.FAVORITES,new SuiteUi.Rect(searchBounds.x()+third+2,y,third,18),mx,my);
        filterButton(g,"Active",Filter.ACTIVE,new SuiteUi.Rect(searchBounds.x()+2*third+4,y,w-2*third-4,18),mx,my);
    }
    private void filterButton(GuiGraphicsExtractor g,String title,Filter value,SuiteUi.Rect r,int mx,int my) {
        boolean active=filter==value&&query.isBlank();
        if(r.contains(mx,my))SuiteUi.rounded(g,r.x(),r.y(),r.w(),r.h(),SuiteUi.HOVER);
        SuiteIcons.Glyph glyph = value==Filter.ALL?SuiteIcons.Glyph.GRID:
                value==Filter.FAVORITES?SuiteIcons.Glyph.STAR:SuiteIcons.Glyph.BOLT;
        int iconSize = 10;
        int textWidth = (int)SuiteUi.width(title,7.3F);
        int groupWidth = iconSize + 4 + textWidth;
        boolean showText=groupWidth+4<=r.w();
        int left = r.x() + Math.max(2, (r.w()-(showText?groupWidth:iconSize))/2);
        SuiteIcons.draw(g,glyph,left,r.y()+4,iconSize,active?SuiteIcons.Tone.ACCENT:SuiteIcons.Tone.MUTED);
        if(showText)SuiteUi.text(g,title,left+14,r.y()+(r.h()-SuiteUi.lineHeight(7.3F))/2,7.3F,active?SuiteUi.TEXT:SuiteUi.MUTED);
        if(r.contains(mx,my))tooltip(g,title,mx,my);
        if(active)line(g,r.x()+5,r.bottom()-1,Math.max(2,r.w()-10),1,SuiteUi.ACCENT);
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
        SuiteUi.flush(g);
        g.enableScissor(listBounds.x(),listBounds.y(),listBounds.right(),listBounds.bottom());
        SuiteIcons.clip(listBounds);
        if(shownModules.isEmpty()) {
            SuiteUi.text(g,query.isBlank()&&filter==Filter.FAVORITES?"No starred modules":"Nothing here yet",listBounds.x()+6,listBounds.y()+16,9,SuiteUi.TEXT);
            String note=filter==Filter.FAVORITES?"Star modules to add them.":filter==Filter.ACTIVE?"Enabled modules appear here.":"Try another search or category.";
            SuiteUi.text(g,SuiteUi.fit(note,listBounds.w()-12,7.5F),listBounds.x()+6,listBounds.y()+33,7.5F,SuiteUi.MUTED);
        }
        for(int i=0;i<shownModules.size();i++) {
            Module module=shownModules.get(i);
            SuiteUi.Rect r=new SuiteUi.Rect(listBounds.x(),listBounds.y()+i*MODULE_ROW-(int)moduleScroll.current,listBounds.w()-5,MODULE_ROW-2);
            if(r.bottom()<=listBounds.y()||r.y()>=listBounds.bottom())continue;
            boolean over=r.contains(mx,my)&&listBounds.contains(mx,my);
            if(over)hovered=module;
            if(module==selectedModule||over)SuiteUi.rounded(g,r.x(),r.y(),r.w(),r.h(),module==selectedModule?SuiteUi.SELECTED:SuiteUi.HOVER);
            if(module==selectedModule)line(g,r.x(),r.y()+5,1,12,SuiteUi.ACCENT);
            int trailing=module.settingsOnly()?24:50;
            float baseline=r.y()+(r.h()-SuiteUi.lineHeight(8.2F))/2;
            int nameWidth=Math.max(8,r.w()-trailing-12);
            SuiteUi.text(g,SuiteUi.fit(module.name(),nameWidth,8.2F),r.x()+8,baseline,8.2F,module==selectedModule?SuiteUi.TEXT:SuiteUi.mix(SuiteUi.TEXT,SuiteUi.MUTED,.12));
            SuiteUi.Rect star=new SuiteUi.Rect(r.right()-trailing,r.y(),22,r.h());
            boolean pinned=GuiPreferences.favorite(module.id());
            SuiteIcons.Glyph starIcon=pinned?SuiteIcons.Glyph.STAR_FILLED:SuiteIcons.Glyph.STAR;
            SuiteIcons.draw(g,starIcon,star.x()+5,star.y()+(star.h()-12)/2,12,pinned?SuiteIcons.Tone.ACCENT:over?SuiteIcons.Tone.TEXT:SuiteIcons.Tone.MUTED);
            hits.add(new Hit("favorite:"+module.id(),clipped(star,listBounds),()->GuiPreferences.toggleFavorite(module.id()),null));
            if(star.contains(mx,my)&&over)tooltip(g,pinned?"Remove "+module.name()+" from starred":"Star "+module.name(),mx,my);
            if(!module.settingsOnly()) {
                SuiteUi.Rect toggle=new SuiteUi.Rect(r.right()-26,r.y()+(r.h()-10)/2,22,10);
                SuiteUi.toggle(g,toggle,module.enabled(),over,module);
                hits.add(new Hit("toggle:"+module.id(),clipped(new SuiteUi.Rect(toggle.x()-2,r.y()+1,26,20),listBounds),()->toggleModule(module),null));
            }
            hits.add(new Hit("module:"+module.id(),clipped(r,listBounds),()->select(module),module.settingsOnly()?null:()->toggleModule(module)));
            if(over&&!star.contains(mx,my)&&SuiteUi.width(module.name(),8.2F)>nameWidth)tooltip(g,module.name(),mx,my);
        }
        SuiteUi.flush(g);
        g.disableScissor();
        SuiteIcons.clip(null);
        if(hovered!=hoveredModule){hoveredModule=hovered;if(hovered!=null)ModuleManager.uiAction(UiAction.HOVER,hovered);}
        SuiteUi.scrollbar(g,listBounds,moduleScroll.current,content);
    }
    private void drawSettings(GuiGraphicsExtractor g,int mx,int my,float partialTick) {
        if(selectedModule==null){SuiteUi.text(g,"Choose a module",detailBounds.x()+8,detailBounds.y()+12,SuiteUi.MUTED);return;}
        Module module=selectedModule;int w=settingBounds.w(),x=detailBounds.x(),y=detailBounds.y();
        boolean compact=narrow||detailBounds.h()<220;
        int titleX=x;
        if(narrow) {
            SuiteUi.Rect back=new SuiteUi.Rect(x,y-2,20,20);
            if(back.contains(mx,my))SuiteUi.rounded(g,back.x(),back.y(),back.w(),back.h(),SuiteUi.HOVER);
            SuiteIcons.draw(g,SuiteIcons.Glyph.ARROW_LEFT,x+3,y+2,12,SuiteIcons.Tone.MUTED);
            if(back.contains(mx,my))tooltip(g,"Back to modules",mx,my);
            hits.add(new Hit("back",back,()->{narrowDetails=false;layoutSettings();},null));titleX+=24;
        }
        int controlsX=x+w;
        if(!module.settingsOnly()) {
            SuiteUi.Rect toggle=new SuiteUi.Rect(x+w-24,y+3,22,10);
            SuiteUi.toggle(g,toggle,module.enabled(),toggle.contains(mx,my),module);
            hits.add(new Hit("toggle-selected",new SuiteUi.Rect(toggle.x()-2,y-2,26,20),()->toggleModule(module),null));
            String binding=module.keybind()==-1?"Bind":(module.holdKeybind()?"Hold ":"")+InputBindings.label(module.keybind());
            int bw=Math.min(compact?42:62,Math.max(26,(int)SuiteUi.width(binding,7)+10));
            SuiteUi.Rect bind=new SuiteUi.Rect(toggle.x()-bw-5,y-2,bw,20);
            if(bind.contains(mx,my))SuiteUi.rounded(g,bind.x(),bind.y(),bind.w(),bind.h(),SuiteUi.HOVER);
            SuiteUi.centered(g,binding,bind,7,SuiteUi.MUTED);
            hits.add(new Hit("module-bind",bind,()->openBind(module),null));
            if(bind.contains(mx,my))tooltip(g,"Module shortcut: "+InputBindings.label(module.keybind()),mx,my);
            controlsX=bind.x()-6;
        }
        float titleSize=10.7F;
        if(!narrow) {
            SuiteIcons.draw(g,glyphForCategory(module.category()),titleX,y+1,15,SuiteIcons.Tone.ACCENT);
            titleX+=20;
        }
        SuiteUi.text(g,SuiteUi.fit(module.name(),Math.max(22,controlsX-titleX),titleSize),titleX,y,titleSize,SuiteUi.TEXT);
        if(!compact)SuiteUi.text(g,SuiteUi.fit(module.description(),w,7.2F),x,y+18,7.2F,SuiteUi.MUTED);
        SuiteUi.Rect descriptionBox=new SuiteUi.Rect(titleX,y,Math.max(1,controlsX-titleX),compact?18:30);
        if(descriptionBox.contains(mx,my))tooltip(g,module.description(),mx,my);
        SuiteUi.Rect statusArea=statusBounds;
        if(module.panel()!=null&&panelBounds==null) {
            SuiteUi.Rect preview=new SuiteUi.Rect(x+w-48,statusBounds.y()-2,48,20);
            rowButton(g,"preview",preview,"Preview",false,mx,my,()->Minecraft.getInstance().gui.setScreen(new ModulePanelScreen(this,module)));
            statusArea=new SuiteUi.Rect(statusBounds.x(),statusBounds.y(),Math.max(0,w-56),statusBounds.h());
        }
        drawStatus(g,module.settingsOnly()?new ModuleStatus(ModuleStatus.Tone.IDLE,"Preferences","Changes are saved with your configuration.",-1,List.of()):module.displayStatus(),statusArea,mx,my);
        fieldSurface(g,settingSearchBounds,settingSearch.isFocused());
        SuiteIcons.draw(g,SuiteIcons.Glyph.SEARCH,settingSearchBounds.x()+7,settingSearchBounds.y()+4,12,SuiteIcons.Tone.SUBTLE);
        buildSettingRows(module);
        settingScroll.clamp(Math.max(0,settingsContent-settingBounds.h()));
        SuiteUi.flush(g);
        g.enableScissor(settingBounds.x(),settingBounds.y(),settingBounds.right(),settingBounds.bottom());
        SuiteIcons.clip(settingBounds);
        if(settingRows.isEmpty())SuiteUi.text(g,settingQuery.isBlank()?"No settings for this selection":"No matching settings",settingBounds.x()+6,settingBounds.y()+12,8,SuiteUi.MUTED);
        int rowY=settingBounds.y()-(int)settingScroll.current;
        for(SettingsRow row:settingRows) {
            SuiteUi.Rect r=new SuiteUi.Rect(settingBounds.x(),rowY,settingBounds.w()-5,row.height());rowY+=row.height();
            if(r.bottom()<=settingBounds.y()||r.y()>=settingBounds.bottom())continue;
            if(row.setting()==null)drawGroup(g,module,row,r,mx,my);else drawSetting(g,row.setting(),r,mx,my);
        }
        SuiteUi.flush(g);
        g.disableScissor();
        SuiteIcons.clip(null);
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
        SuiteIcons.Glyph stateIcon=switch(state.tone()) {
            case RUNNING -> SuiteIcons.Glyph.ACTIVITY;
            case COMPLETE -> SuiteIcons.Glyph.CHECK;
            case WARNING, ERROR -> SuiteIcons.Glyph.ALERT;
            case PAUSED -> SuiteIcons.Glyph.PAUSE;
            default -> SuiteIcons.Glyph.ACTIVITY;
        };
        SuiteIcons.draw(g,stateIcon,r.x(),r.y()-2,11,state.tone()==ModuleStatus.Tone.IDLE?SuiteIcons.Tone.MUTED:SuiteIcons.Tone.TEXT);
        String heading=needsAttention&&!state.detail().isBlank()?state.title()+": "+state.detail():state.title();
        if(!needsAttention&&state.tone()!=ModuleStatus.Tone.IDLE&&!state.metrics().isEmpty())
            heading+="  ·  "+state.metrics().stream().limit(2).map(m->m.label()+" "+m.value()).collect(java.util.stream.Collectors.joining("  ·  "));
        SuiteUi.text(g,SuiteUi.fit(heading,r.w()-18,7.2F),r.x()+16,r.y(),7.2F,color);
        if(state.progress()>=0) {
            line(g,r.x(),r.bottom()-2,r.w(),1,SuiteUi.BORDER);
            line(g,r.x(),r.bottom()-2,(int)Math.round(r.w()*state.progress()),1,color);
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
            rows.add(new SettingsRow(entry.getKey(),null,22,entry.getValue().size()));total+=22;
            if(query.isEmpty()&&GuiPreferences.collapsed(module.id()+"/"+entry.getKey()))continue;
            for(Setting<?> setting:entry.getValue()) {
                int h=setting.editor()==Setting.Editor.NUMBER?32:24;
                rows.add(new SettingsRow(entry.getKey(),setting,h,0));total+=h;
            }
        }
        settingRows=List.copyOf(rows);settingsContent=total;
    }
    private void drawGroup(GuiGraphicsExtractor g,Module module,SettingsRow row,SuiteUi.Rect r,int mx,int my) {
        boolean closed=settingQuery.isBlank()&&GuiPreferences.collapsed(module.id()+"/"+row.group());
        boolean hovered=r.contains(mx,my)&&settingBounds.contains(mx,my);
        if(hovered)SuiteUi.rounded(g,r.x(),r.y()+2,r.w(),r.h()-3,SuiteUi.HOVER);
        SuiteIcons.draw(g,closed?SuiteIcons.Glyph.CHEVRON_RIGHT:SuiteIcons.Glyph.CHEVRON_DOWN,
                r.x()+3,r.y()+6,11,SuiteIcons.Tone.SUBTLE);
        SuiteUi.text(g,SuiteUi.fit(row.group(),r.w()-39,7.1F),r.x()+18,r.y()+7,7.1F,SuiteUi.MUTED);
        if(closed)SuiteUi.text(g,String.valueOf(row.count()),r.right()-16,r.y()+7,7.1F,SuiteUi.MUTED);
        hits.add(new Hit("group:"+row.group(),clipped(r,settingBounds),()->GuiPreferences.toggleGroup(module.id()+"/"+row.group()),null));
    }
    private void drawSetting(GuiGraphicsExtractor g,Setting<?> setting,SuiteUi.Rect r,int mx,int my) {
        boolean hovered=r.contains(mx,my)&&settingBounds.contains(mx,my);
        if(hovered)SuiteUi.rounded(g,r.x(),r.y()+1,r.w(),r.h()-2,SuiteUi.HOVER);
        String value=SuiteUi.value(setting);
        String summary=setting.editor()==Setting.Editor.KEYBIND?InputBindings.label(setting.serialize().getAsInt())
                :setting.editor()==Setting.Editor.ITEMS&&setting.serialize().isJsonArray()?setting.serialize().getAsJsonArray().size()+" selected":value.isBlank()?"Choose…":value;
        int valueColumn=Math.min(156,Math.max(50,(int)(r.w()*.43)));
        int labelW=switch(setting.editor()){
            case BOOLEAN->r.w()-42;
            case ACTION->r.w()-22;
            case NUMBER->r.w()-68;
            default->r.w()-valueColumn-20;
        };
        float textY=r.y()+(24-SuiteUi.lineHeight(8))/2;
        SuiteUi.text(g,SuiteUi.fit(setting.label(),Math.max(20,labelW),8),r.x()+6,textY,8,SuiteUi.TEXT);
        if(hovered) {
            String hint=setting.description();
            if(SuiteUi.width(setting.label(),8)>labelW||SuiteUi.width(summary,7.5F)>valueColumn-8)
                hint=setting.label()+": "+summary+(hint.isBlank()?"":"\n"+hint);
            if(!hint.isBlank())tooltip(g,hint,mx,my);
        }
        switch(setting.editor()) {
            case BOOLEAN -> {
                SuiteUi.Rect toggle=new SuiteUi.Rect(r.right()-28,r.y()+7,22,10);
                SuiteUi.toggle(g,toggle,setting.serialize().getAsBoolean(),hovered,setting);
                hits.add(new Hit("setting:"+setting.id(),clipped(r,settingBounds),()->invoke(()->SuiteUi.write(setting,new JsonPrimitive(!setting.serialize().getAsBoolean()))),null));
            }
            case NUMBER -> {
                SuiteUi.Rect track=new SuiteUi.Rect(r.x()+7,r.y()+25,Math.max(20,r.w()-14),2);
                double min=setting.minimum(),max=setting.maximum(),fraction=max<=min?0:Math.max(0,Math.min(1,(setting.serialize().getAsDouble()-min)/(max-min)));
                SuiteUi.rounded(g,track.x(),track.y(),track.w(),track.h(),SuiteUi.BORDER);
                SuiteUi.rounded(g,track.x(),track.y(),(int)Math.round(fraction*track.w()),track.h(),SuiteUi.PRIMARY);
                SuiteUi.dot(g,track.x()+(float)fraction*track.w()-1.5F,track.y()-.5F,3,SuiteUi.ACCENT);
                String number=SuiteUi.fit(value,58,7.5F);
                SuiteUi.text(g,number,r.right()-6-SuiteUi.width(number,7.5F),textY,7.5F,SuiteUi.MUTED);
                SuiteUi.Rect dragHit=new SuiteUi.Rect(track.x(),r.y()+18,track.w(),14);
                hits.add(new Hit("slider:"+setting.id(),clipped(dragHit,settingBounds),()->{draggedNumber=setting;draggedTrack=track;setDragged(mx);},null));
                hits.add(new Hit("setting:"+setting.id(),clipped(r,settingBounds),()->openEditor(setting),null));
            }
            case ACTION -> {
                SuiteIcons.draw(g,SuiteIcons.Glyph.CHEVRON_RIGHT,r.right()-17,r.y()+6,12,SuiteIcons.Tone.SUBTLE);
                hits.add(new Hit("setting:"+setting.id(),clipped(r,settingBounds),()->invoke(setting::cycle),null));
            }
            case KEYBIND -> {
                String shown=SuiteUi.fit(summary,valueColumn-8,7.5F);
                SuiteUi.text(g,shown,r.right()-8-SuiteUi.width(shown,7.5F),textY,7.5F,SuiteUi.MUTED);
                hits.add(new Hit("setting:"+setting.id(),clipped(r,settingBounds),()->Minecraft.getInstance().gui.setScreen(new KeybindCaptureScreen(this,setting.label(),setting.serialize().getAsInt(),bind->SuiteUi.write(setting,new JsonPrimitive(bind)))),null));
            }
            default -> {
                boolean color=setting.editor()==Setting.Editor.COLOR;
                if(color)try{SuiteUi.rounded(g,r.right()-20,r.y()+8,12,8,2,SuiteUi.color(setting.serialize()));}catch(RuntimeException ignored){}
                String shown=SuiteUi.fit(summary,valueColumn-(color?28:16),7.5F);
                int right=r.right()-(color?28:18);
                SuiteUi.text(g,shown,right-SuiteUi.width(shown,7.5F),textY,7.5F,SuiteUi.MUTED);
                if(!color)SuiteIcons.draw(g,SuiteIcons.Glyph.CHEVRON_RIGHT,r.right()-15,r.y()+6,12,SuiteIcons.Tone.SUBTLE);
                hits.add(new Hit("setting:"+setting.id(),clipped(r,settingBounds),()->openEditor(setting),null));
            }
        }
    }
    private void rowButton(GuiGraphicsExtractor g,String id,SuiteUi.Rect r,String title,boolean active,int mx,int my,Runnable action) {
        if(active||r.contains(mx,my))SuiteUi.rounded(g,r.x(),r.y(),r.w(),r.h(),active?SuiteUi.SELECTED:SuiteUi.HOVER);
        SuiteUi.centered(g,title,r,7.7F,active?SuiteUi.ACCENT:SuiteUi.MUTED);hits.add(new Hit(id,r,action,null));
    }
    private void fieldSurface(GuiGraphicsExtractor g,SuiteUi.Rect r,boolean focused){SuiteUi.bordered(g,r,SuiteUi.PANEL,focused?SuiteUi.PRIMARY:SuiteUi.BORDER);}
    private static void line(GuiGraphicsExtractor g,int x,int y,int w,int h,int color){SuiteUi.rounded(g,x,y,w,h,0,color);}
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
