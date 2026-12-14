package com.donutsuite.modules;

import com.donutsuite.core.Module;
import com.donutsuite.core.ModuleCategory;
import com.donutsuite.core.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.Locale;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/** Inventory-aware sell workflow, adapted from the original Corz AutoSell sequence. */
public final class SellMenuAutomation extends Module {
    private final Setting.Choice mode;
    private final Setting.Text items;
    private final Setting.Int delay;
    private final Setting.Bool notify;
    private int wait,transfers,stalled,lastSlot=-1,lastCount;
    private Object connection;
    public SellMenuAutomation(){
        super("auto_sell","Auto Sell","Open /sell, move configured inventory items into its grid and confirm only recognized sell menus.",ModuleCategory.ECONOMY);
        mode=add(new Setting.Choice("mode","Item filter","Whitelist or blacklist.","Whitelist","Whitelist","Blacklist"));
        items=add(new Setting.Text("items","Items","Comma-separated item IDs; e.g. basalt,sea_pickle.","sea_pickle"));
        delay=add(new Setting.Int("delay","Click delay (ticks)","Delay between actual menu clicks.",2,1,20,1));
        notify=add(new Setting.Bool("notifications","Notifications","Show the number of transferred stacks on confirmation.",true));
    }
    static boolean donut(Minecraft c){
        return c.getCurrentServer()!=null&&c.getCurrentServer().ip.toLowerCase(Locale.ROOT).contains("donutsmp");
    }
    static String title(Minecraft c){
        return c.gui.screen()==null?"":c.gui.screen().getTitle().getString().toLowerCase(Locale.ROOT);
    }
    static int grid(ChestMenu m){return Math.min(m.getRowCount()*9,m.slots.size());}
    static boolean itemIs(ItemStack stack,String id){return !stack.isEmpty()&&BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals("minecraft:"+id);}
    static int sellButton(ChestMenu m){
        int green=-1;
        for(int i=0;i<grid(m);i++){
            ItemStack s=m.getSlot(i).getItem();
            if(s.isEmpty())continue;
            if(s.getHoverName().getString().toLowerCase(Locale.ROOT).contains("sell"))return i;
            if(itemIs(s,"lime_stained_glass_pane")||itemIs(s,"green_stained_glass_pane"))green=i;
        }
        return green;
    }
    static boolean sellMenu(Minecraft c,ChestMenu m){return title(c).contains("sell")&&sellButton(m)>=0;}
    static boolean room(ChestMenu m,int btn){
        for(int i=0;i<grid(m);i++)if(i!=btn&&m.getSlot(i).getItem().isEmpty())return true;
        return false;
    }
    static void click(Minecraft c,ChestMenu m,int slot,ContainerInput kind){
        c.gameMode.handleContainerInput(m.containerId,slot,0,kind,c.player);
    }
    static void message(Minecraft c,String msg){if(c.player!=null)c.player.sendSystemMessage(Component.literal("[Donut Suite] "+msg));}
    private Set<String> filter(){return Arrays.stream(items.get().split(",")).map(String::trim).map(s->s.toLowerCase(Locale.ROOT)).filter(s->!s.isBlank()).map(s->s.contains(":")?s:"minecraft:"+s).collect(Collectors.toSet());}
    private boolean allowed(ItemStack s,Set<String> list){
        if(s.isEmpty()||list.isEmpty())return false;
        boolean has=list.contains(BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
        return mode.get().equals("Whitelist")?has:!has;
    }
    private void reset(){wait=20;transfers=0;stalled=0;lastSlot=-1;}
    @Override protected void onEnable(){reset();connection=null;}
    @Override protected void onDisable(){reset();connection=null;}
    @Override public void tick(Minecraft c){
        if(c.player==null||c.gameMode==null||c.getConnection()==null||!donut(c)){connection=null;reset();return;}
        if(connection!=c.getConnection()){connection=c.getConnection();reset();}
        if(wait-->0)return;
        Set<String> list=filter();
        if(list.isEmpty())return;
        if(!(c.player.containerMenu instanceof ChestMenu menu)){
            if(c.gui.screen()!=null)return;
            boolean any=false;
            for(int i=0;i<36;i++)if(allowed(c.player.getInventory().getItem(i),list)){any=true;break;}
            if(any){c.getConnection().sendCommand("sell");wait=20;}
            return;
        }
        if(!sellMenu(c,menu)||!menu.getCarried().isEmpty())return;
        int limit=grid(menu),button=sellButton(menu);
        if(lastSlot>=limit&&lastSlot<menu.slots.size()){
            int now=menu.getSlot(lastSlot).getItem().getCount();
            if(now<lastCount){transfers++;stalled=0;}else stalled++;
            lastSlot=-1;
        }
        if(stalled>=4){message(c,"Sell menu rejected transfers; stopped.");setEnabled(false);return;}
        if(room(menu,button)){
            for(int i=limit;i<menu.slots.size();i++){
                ItemStack stack=menu.getSlot(i).getItem();
                if(!allowed(stack,list))continue;
                lastCount=stack.getCount();lastSlot=i;
                click(c,menu,i,ContainerInput.QUICK_MOVE);wait=delay.get();return;
            }
        }
        if(transfers>0&&button>=0){
            click(c,menu,button,ContainerInput.PICKUP);
            if(notify.get())message(c,"Sell confirmation clicked for "+transfers+" transferred stack(s).");
            transfers=0;wait=Math.max(12,delay.get());return;
        }
        wait=10;
    }
}
