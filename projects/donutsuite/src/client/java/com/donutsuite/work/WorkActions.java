package com.donutsuite.work;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionHand;
import java.util.ArrayDeque;
import java.util.HashMap;

/** Native vanilla interaction helpers; never send raw block-break packets. */
public final class WorkActions {
    private WorkActions(){}
    public static boolean valid(Minecraft c){return c.player!=null&&c.level!=null&&c.gameMode!=null;}
    public static void aim(Minecraft c,Vec3 point){
        Vec3 eye=c.player.getEyePosition();double dx=point.x()-eye.x(),dy=point.y()-eye.y(),dz=point.z()-eye.z();
        c.player.setYRot((float)Math.toDegrees(Math.atan2(-dx,dz)));
        c.player.setXRot((float)-Math.toDegrees(Math.atan2(dy,Math.hypot(dx,dz))));
    }
    public static BlockHitResult visible(Minecraft c,BlockPos target){
        if(!c.level.hasChunkAt(target))return null;
        Vec3 eye=c.player.getEyePosition(),center=Vec3.atCenterOf(target);
        double reach=Math.min(4.5,c.player.blockInteractionRange());
        for(Direction d:Direction.values()){
            Vec3 p=center.add(d.getStepX()*.499,d.getStepY()*.499,d.getStepZ()*.499);
            if(eye.distanceToSqr(p)>reach*reach)continue;
            BlockHitResult hit=c.level.clip(new ClipContext(eye,p,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,c.player));
            if(hit.getType()==HitResult.Type.BLOCK&&hit.getBlockPos().equals(target))return hit;
        }
        return null;
    }
    public static boolean clear(Minecraft c,BlockPos p){return c.level.hasChunkAt(p)&&c.level.getBlockState(p).isAir()&&c.level.getFluidState(p).isEmpty();}
    public static boolean standable(Minecraft c,BlockPos p){
        if(!clear(c,p)||!clear(c,p.above()))return false;
        BlockState support=c.level.getBlockState(p.below());
        return !support.isAir()&&support.getFluidState().isEmpty()&&support.isFaceSturdy(c.level,p.below(),Direction.UP);
    }
    public static int bestTool(Minecraft c,BlockState block,int minimum){
        int slot=-1;float score=0;
        for(int i=0;i<9;i++){
            ItemStack s=c.player.getInventory().getItem(i);
            if(s.isEmpty()||(s.isDamageableItem()&&s.getMaxDamage()-s.getDamageValue()<=minimum))continue;
            float f=s.getDestroySpeed(block);if(f>score){score=f;slot=i;}
        }
        return slot;
    }
    public static void stop(Minecraft c){
        if(c.options!=null)c.options.keyUp.setDown(false);
        if(c.gameMode!=null)c.gameMode.stopDestroyBlock();
    }
    public static boolean mine(Minecraft c,BlockHitResult hit,int slot,boolean first){
        if(slot<0)return false;
        c.player.getInventory().setSelectedSlot(slot);
        aim(c,hit.getLocation());
        boolean ok=first?c.gameMode.startDestroyBlock(hit.getBlockPos(),hit.getDirection()):c.gameMode.continueDestroyBlock(hit.getBlockPos(),hit.getDirection());
        if(ok)c.player.swing(InteractionHand.MAIN_HAND);
        return ok;
    }
    /** Walk only along confirmed clear, supported, same-height cells. */
    public static BlockPos nextWalkStep(Minecraft c,BlockPos target){
        BlockPos start=c.player.blockPosition();
        if(!standable(c,start))return null;
        ArrayDeque<BlockPos> q=new ArrayDeque<>();HashMap<BlockPos,BlockPos> previous=new HashMap<>();
        q.add(start);previous.put(start,start);
        BlockPos best=start;double bestScore=start.distToCenterSqr(target.getX()+.5,target.getY()+.5,target.getZ()+.5);
        while(!q.isEmpty()&&previous.size()<384){
            BlockPos p=q.removeFirst();
            double score=p.distToCenterSqr(target.getX()+.5,target.getY()+.5,target.getZ()+.5);
            if(score<bestScore){bestScore=score;best=p;}
            for(Direction d:new Direction[]{Direction.NORTH,Direction.SOUTH,Direction.EAST,Direction.WEST}){
                BlockPos n=p.relative(d);
                if(Math.abs(n.getX()-start.getX())>12||Math.abs(n.getZ()-start.getZ())>12||previous.containsKey(n)||!standable(c,n))continue;
                previous.put(n,p);q.addLast(n);
            }
        }
        if(best.equals(start))return null;
        while(!previous.get(best).equals(start))best=previous.get(best);
        return best;
    }
    public static boolean walk(Minecraft c,BlockPos step){
        if(step==null||!standable(c,step)){c.options.keyUp.setDown(false);return false;}
        Vec3 eye=c.player.getEyePosition(),dest=new Vec3(step.getX()+.5,eye.y(),step.getZ()+.5);
        aim(c,dest);c.options.keyUp.setDown(true);return true;
    }
}
