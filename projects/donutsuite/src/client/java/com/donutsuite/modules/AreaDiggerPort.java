package com.donutsuite.modules;
import com.donutsuite.core.*;
import com.donutsuite.render.*;
import com.donutsuite.work.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.state.BlockState;
import java.util.List;
import java.util.BitSet;

/**
 * Experimental 26.3 native region mining implementation.
 * Implements the original three-column serpentine plan and top-down progress,
 * not Gooba's entire legacy DigEngine or AutoAreaDigger state machine.
 */
public final class AreaDiggerPort extends com.donutsuite.core.Module implements VisualSource{
    private final Setting.Text corner1,corner2;
    private final Setting.Choice direction;
    private final Setting.Int stripWidth,minDurability;
    private final Setting.Bool walk,show;
    private final VisualSettings style;
    private WorkRegion region;
    private List<BlockPos> plan=List.of();
    private BitSet done=new BitSet();
    private int cursor,finished,stall,oldSlot=-1;
    private BlockPos breaking;
    private Object world;
    private volatile List<VisualTarget> snapshot=List.of();
    public AreaDiggerPort(){
        super("area_digger","Area Digger (Experimental)","Top-down area mining with strip planning, visible block interactions and supported walking.",ModuleCategory.MINING);
        corner1=add(new Setting.Text("corner1","Corner 1","Enter x,y,z.",""));
        corner2=add(new Setting.Text("corner2","Corner 2","Enter x,y,z.",""));
        direction=add(new Setting.Choice("direction","Dig along","Longest axis, X or Z.","Longest","Longest","X","Z"));
        stripWidth=add(new Setting.Int("strip_width","Strip width","Width of planned lane.",3,1,6,1));
        minDurability=add(new Setting.Int("min_durability","Minimum durability","Stop before consuming remaining tool durability.",50,1,200,5));
        walk=add(new Setting.Bool("walk","Walk within area","Move through known supported clear cells.",true));
        show=add(new Setting.Bool("show","Show area","Show selected region and current target.",true));
        style=new VisualSettings(this::add,0x41CFFF,false,true);
    }
    @Override protected void onEnable(){region=null;world=null;plan=List.of();done=new BitSet();cursor=finished=stall=0;breaking=null;oldSlot=-1;snapshot=List.of();}
    @Override protected void onDisable(){Minecraft c=Minecraft.getInstance();if(oldSlot>=0&&c.player!=null)c.player.getInventory().setSelectedSlot(oldSlot);WorkActions.stop(c);oldSlot=-1;breaking=null;snapshot=List.of();}
    private void end(Minecraft c,String s){SellMenuAutomation.message(c,"Area Digger: "+s);setEnabled(false);}
    @Override public void tick(Minecraft c){
        if(!WorkActions.valid(c)){if(world!=null)end(c,"World left.");return;}
        if(c.gui.screen()!=null){WorkActions.stop(c);breaking=null;return;}
        if(region==null){
            BlockPos a=WorkRegion.parse(corner1.get()),b=WorkRegion.parse(corner2.get());
            if(a==null||b==null){end(c,"Set both corners in Settings first.");return;}
            region=WorkRegion.of(a,b);
            try{plan=region.plan(direction.get(),stripWidth.get());}catch(IllegalArgumentException e){end(c,e.getMessage());return;}
            world=c.level;oldSlot=c.player.getInventory().getSelectedSlot();
            SellMenuAutomation.message(c,"Area Digger: planned "+plan.size()+" blocks.");
        }
        if(world!=c.level){end(c,"World changed.");return;}
        if(c.player.getHealth()<=6f){end(c,"Low health; stopped.");return;}
        if(finished>=plan.size()){end(c,"Area cleared.");return;}
        BlockPos chosen=null;BlockHitResult hit=null;int selected=-1;BlockPos travelTarget=null;
        if(breaking!=null){
            int idx=cursor;
            if(c.level.hasChunkAt(breaking)&&c.level.getBlockState(breaking).isAir()){
                if(idx>=0&&!done.get(idx)){done.set(idx);finished++;}
                breaking=null;stall=0;
            }else{
                BlockHitResult h=WorkActions.visible(c,breaking);
                if(h!=null){chosen=breaking;hit=h;selected=idx;}
                else{c.gameMode.stopDestroyBlock();breaking=null;}
            }
        }
        if(chosen==null){
            int examined=0;
            // Select the earliest reachable block in the current top-down plan,
            // with a bounded lookahead to route around temporarily blocked cells.
            for(int k=done.nextClearBit(0);k<plan.size()&&examined<2048;k=done.nextClearBit(k+1),examined++){
                BlockPos p=plan.get(k);
                if(!c.level.hasChunkAt(p))continue;
                BlockState st=c.level.getBlockState(p);
                if(st.isAir()){done.set(k);finished++;continue;}
                if(st.getDestroySpeed(c.level,p)<0||!st.getFluidState().isEmpty())continue;
                if(p.equals(c.player.blockPosition().below())||p.equals(c.player.blockPosition()))continue;
                if(travelTarget==null)travelTarget=p;
                BlockHitResult h=WorkActions.visible(c,p);
                if(h!=null){chosen=p;hit=h;selected=k;break;}
            }
        }
        if(finished>=plan.size()){end(c,"Area cleared.");return;}
        if(show.get()){
            VisualTarget bounds=new VisualTarget(region.x0(),region.y0(),region.z0(),region.x1()+1,region.y1()+1,region.z1()+1,"Area "+finished+"/"+plan.size());
            snapshot=chosen==null?List.of(bounds):List.of(bounds,VisualTarget.block(chosen,"Mining target"));
        }else snapshot=List.of();
        if(chosen==null){
            if(walk.get()&&travelTarget!=null&&WorkActions.walk(c,WorkActions.nextWalkStep(c,travelTarget))){
                if(++stall>200)end(c,"No mining progress; reposition manually.");
            }else if(++stall>100)end(c,"No reachable safe blocks. Reposition or clear obstruction.");
            return;
        }
        c.options.keyUp.setDown(false);
        int tool=WorkActions.bestTool(c,c.level.getBlockState(chosen),minDurability.get());
        if(tool<0){end(c,"No usable hotbar tool above durability threshold.");return;}
        boolean first=!chosen.equals(breaking);
        if(first){cursor=selected;breaking=chosen;stall=0;}
        WorkActions.mine(c,hit,tool,first);
        if(++stall>400)end(c,"Block did not break; stopped.");
    }
    @Override public List<VisualTarget> visualTargets(){return snapshot;}
    @Override public VisualSettings visualSettings(){return style;}
}
