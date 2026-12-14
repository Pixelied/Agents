package com.donutsuite.modules;
import com.donutsuite.core.*;
import com.donutsuite.render.*;
import com.donutsuite.work.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import java.nio.file.*;
import java.util.*;

/** Experimental schematic placement port; not the complete Corz AutoBuilder. */
public final class BuilderPort extends com.donutsuite.core.Module implements VisualSource {
    private final Setting.Text file,anchor;
    private final Setting.Int delay;
    private final Setting.Bool previewOnly,walk;
    private final VisualSettings style;
    private List<SchematicReader.Entry> entries=List.of();
    private BlockPos origin,pending;
    private int cursor,placed,wait,tries,oldSlot=-1;
    private Object world;
    private volatile List<VisualTarget> snapshot=List.of();
    public BuilderPort(){
        super("auto_builder","Schematic Builder (Experimental)","Load an NBT, Sponge or Litematica schematic and place reachable blocks in order.",ModuleCategory.AUTOMATION);
        file=add(new Setting.Text("file","Schematic file","File in donutsuite/schematics.",""));
        anchor=add(new Setting.Text("anchor","Anchor x,y,z","World coordinates of schematic origin.",""));
        previewOnly=add(new Setting.Bool("preview_only","Preview only","Show missing blocks without placing.",true));
        delay=add(new Setting.Int("delay","Place delay (ticks)","Wait for placement feedback.",5,2,40,1));
        walk=add(new Setting.Bool("walk","Walk to target","Use supported same-level walking.",true));
        style=new VisualSettings(this::add,0x77EE99,false,false);
    }
    @Override protected void onEnable(){world=null;origin=null;entries=List.of();cursor=placed=wait=tries=0;pending=null;oldSlot=-1;snapshot=List.of();}
    @Override protected void onDisable(){Minecraft c=Minecraft.getInstance();if(c.player!=null&&oldSlot>=0)c.player.getInventory().setSelectedSlot(oldSlot);WorkActions.stop(c);oldSlot=-1;snapshot=List.of();}
    private void end(Minecraft c,String reason){SellMenuAutomation.message(c,"Builder: "+reason);setEnabled(false);}
    private BlockPos pos(SchematicReader.Entry e){return origin.offset(e.pos().getX(),e.pos().getY(),e.pos().getZ());}
    private void preview(Minecraft c){
        List<VisualTarget> out=new ArrayList<>();
        for(int i=cursor;i<entries.size()&&i<cursor+2048&&out.size()<96;i++){
            var e=entries.get(i);BlockPos p=pos(e);
            if(c.level.hasChunkAt(p)&&!c.level.getBlockState(p).equals(e.state()))out.add(VisualTarget.block(p,e.state().getBlock().getName().getString()));
        }
        snapshot=List.copyOf(out);
    }
    private int material(Minecraft c,SchematicReader.Entry e){
        var item=e.state().getBlock().asItem();
        for(int i=0;i<9;i++){ItemStack s=c.player.getInventory().getItem(i);if(!s.isEmpty()&&s.is(item))return i;}
        return -1;
    }
    private BlockHitResult placement(Minecraft c,BlockPos target){
        Vec3 eye=c.player.getEyePosition();
        double reach=Math.min(4.5,c.player.blockInteractionRange());
        for(Direction face:Direction.values()){
            BlockPos support=target.relative(face.getOpposite());
            if(!c.level.hasChunkAt(support)||c.level.getBlockState(support).isAir()||!c.level.getFluidState(support).isEmpty())continue;
            Vec3 point=Vec3.atCenterOf(support).add(face.getStepX()*.499,face.getStepY()*.499,face.getStepZ()*.499);
            if(eye.distanceToSqr(point)>reach*reach)continue;
            BlockHitResult hit=c.level.clip(new ClipContext(eye,point,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,c.player));
            if(hit.getType()==HitResult.Type.BLOCK&&hit.getBlockPos().equals(support)&&hit.getDirection()==face)return hit;
        }
        return null;
    }
    @Override public void tick(Minecraft c){
        if(!WorkActions.valid(c)){if(world!=null)end(c,"World left.");return;}
        if(c.gui.screen()!=null){WorkActions.stop(c);return;}
        if(origin==null){
            origin=WorkRegion.parse(anchor.get());
            if(origin==null||file.get().isBlank()){end(c,"Set file and anchor in settings first.");return;}
            try{
                Path folder=FabricLoader.getInstance().getGameDir().resolve("donutsuite/schematics").toAbsolutePath().normalize();
                Files.createDirectories(folder);
                Path path=folder.resolve(file.get()).normalize();
                if(!path.startsWith(folder)||!Files.isRegularFile(path)||!path.toRealPath().startsWith(folder.toRealPath()))throw new java.io.IOException("File missing or outside schematic folder");
                entries=SchematicReader.load(path);
            }catch(Exception e){end(c,"Cannot load schematic: "+e.getMessage());return;}
            world=c.level;oldSlot=c.player.getInventory().getSelectedSlot();
            SellMenuAutomation.message(c,"Builder: loaded "+entries.size()+" blocks. Preview only: "+previewOnly.get());
        }
        if(world!=c.level){end(c,"World changed.");return;}
        preview(c);
        if(previewOnly.get()){WorkActions.stop(c);return;}
        if(c.player.getHealth()<=6f){end(c,"Low health.");return;}
        if(wait-->0)return;
        if(pending!=null){
            var expected=entries.get(cursor).state();var actual=c.level.getBlockState(pending);
            if(actual.equals(expected)){cursor++;placed++;pending=null;tries=0;}
            else if(!actual.isAir()&&!actual.canBeReplaced()){end(c,"Placed block state differs from schematic at "+pending.toShortString());return;}
            else{pending=null;if(++tries>=5){end(c,"Placement not confirmed; stopped.");return;}}
        }
        while(cursor<entries.size()){
            var e=entries.get(cursor);BlockPos p=pos(e);
            if(!c.level.hasChunkAt(p))break;
            if(c.level.getBlockState(p).equals(e.state())){cursor++;continue;}
            break;
        }
        if(cursor>=entries.size()){end(c,"Completed "+placed+" placements.");return;}
        var e=entries.get(cursor);BlockPos p=pos(e);
        if(!c.level.hasChunkAt(p)){end(c,"Target chunk not loaded.");return;}
        if(!c.level.getBlockState(p).canBeReplaced()){end(c,"Existing block conflicts at "+p.toShortString());return;}
        if(c.player.getBoundingBox().intersects(new AABB(p))){end(c,"Player occupies placement cell; reposition.");return;}
        int slot=material(c,e);
        if(slot<0){end(c,"Missing hotbar material: "+e.state().getBlock().getName().getString());return;}
        BlockHitResult hit=placement(c,p);
        if(hit==null){
            if(!walk.get()||!WorkActions.walk(c,WorkActions.nextWalkStep(c,p))){end(c,"No supported reachable placement face. Reposition.");}
            else if(++tries>100)end(c,"Could not reach placement target.");
            return;
        }
        tries=0;c.options.keyUp.setDown(false);
        c.player.getInventory().setSelectedSlot(slot);
        WorkActions.aim(c,hit.getLocation());
        c.gameMode.useItemOn(c.player,InteractionHand.MAIN_HAND,hit);
        c.player.swing(InteractionHand.MAIN_HAND);
        pending=p;wait=delay.get();
    }
    @Override public List<VisualTarget> visualTargets(){return snapshot;}
    @Override public VisualSettings visualSettings(){return style;}
}
