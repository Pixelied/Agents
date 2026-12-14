package com.donutsuite.modules;

import com.donutsuite.core.Module;
import com.donutsuite.core.ModuleCategory;
import com.donutsuite.core.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;

/** Gooba-style spawner GUI cycle: open, gold ingot, first lime pane, second lime pane, close. */
public final class SpawnerSellAutomation extends Module {
    private enum Phase{WAIT,OPEN,WAIT_FIRST,GOLD,WAIT_SECOND,LIME_1,LIME_2,CLOSE}
    private final Setting.Int interval,delay;
    private final Setting.Bool notify;
    private Phase phase=Phase.WAIT;
    private int ticks,wait,cycles,firstId;
    private String firstTitle="";
    private Object connection;
    private BlockPos target;
    public SpawnerSellAutomation(){
        super("auto_spawner_sell","Auto Spawner Sell","Run the Gooba spawner sale menu sequence on a spawner you're looking at.",ModuleCategory.ECONOMY);
        interval=add(new Setting.Int("interval","Interval (minutes)","Minutes between cycles.",5,1,60,1));
        delay=add(new Setting.Int("click_delay","Click delay (ticks)","Delay between menu actions.",5,1,40,1));
        notify=add(new Setting.Bool("notifications","Notifications","Announce cycle status.",true));
    }
    @Override protected void onEnable(){reset();cycles=0;connection=null;}
    @Override protected void onDisable(){reset();connection=null;}
    private void reset(){phase=Phase.WAIT;ticks=0;wait=0;target=null;}
    private void go(Phase p){phase=p;ticks=0;wait=delay.get();}
    private void info(Minecraft c,String s){if(notify.get())SellMenuAutomation.message(c,"Spawner Sell: "+s);}
    private void abort(Minecraft c,String s){info(c,s);reset();}
    private int find(ChestMenu m,String item){
        for(int i=0;i<SellMenuAutomation.grid(m);i++)if(SellMenuAutomation.itemIs(m.getSlot(i).getItem(),item))return i;
        return -1;
    }
    @Override public void tick(Minecraft c){
        if(c.player==null||c.gameMode==null||c.level==null||c.getConnection()==null||!SellMenuAutomation.donut(c)){reset();connection=null;return;}
        if(connection!=c.getConnection()){connection=c.getConnection();reset();}
        ticks++;
        if(wait-->0)return;
        ChestMenu menu=c.player.containerMenu instanceof ChestMenu m?m:null;
        switch(phase){
            case WAIT->{if(ticks>=interval.get()*1200)go(Phase.OPEN);}
            case OPEN->{
                if(c.gui.screen()!=null){abort(c,"Close the current screen before the next cycle.");return;}
                if(!(c.hitResult instanceof BlockHitResult hit)||!c.level.getBlockState(hit.getBlockPos()).is(Blocks.SPAWNER)){abort(c,"No spawner in crosshair.");return;}
                target=hit.getBlockPos();
                c.gameMode.useItemOn(c.player,InteractionHand.MAIN_HAND,hit);
                go(Phase.WAIT_FIRST);
            }
            case WAIT_FIRST->{
                if(menu!=null&&find(menu,"gold_ingot")>=0){firstId=menu.containerId;firstTitle=SellMenuAutomation.title(c);go(Phase.GOLD);}
                else if(ticks>80)abort(c,"Spawner menu did not open.");
            }
            case GOLD->{
                if(menu==null||menu.containerId!=firstId){abort(c,"Unexpected menu.");return;}
                int i=find(menu,"gold_ingot");
                if(i<0){abort(c,"Gold ingot not found.");return;}
                SellMenuAutomation.click(c,menu,i,ContainerInput.PICKUP);
                go(Phase.WAIT_SECOND);
            }
            case WAIT_SECOND->{
                if(menu!=null&&(menu.containerId!=firstId||!SellMenuAutomation.title(c).equals(firstTitle)||ticks>6)&&find(menu,"lime_stained_glass_pane")>=0)go(Phase.LIME_1);
                else if(ticks>80)abort(c,"Confirmation menu did not open.");
            }
            case LIME_1,LIME_2->{
                if(menu==null){abort(c,"Confirmation screen closed.");return;}
                int i=find(menu,"lime_stained_glass_pane");
                if(i<0){abort(c,"Lime confirmation button not found.");return;}
                SellMenuAutomation.click(c,menu,i,ContainerInput.PICKUP);
                go(phase==Phase.LIME_1?Phase.LIME_2:Phase.CLOSE);
            }
            case CLOSE->{
                if(menu!=null)c.player.closeContainer();
                info(c,"Cycle "+(++cycles)+" completed.");reset();
            }
        }
    }
}
