package com.donutsuite.render;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

/** Immutable, tick-thread snapshot of a target in world coordinates. */
public record VisualTarget(double x0,double y0,double z0,double x1,double y1,double z1,String label) {
    public static VisualTarget block(BlockPos p,String label) {
        return new VisualTarget(p.getX()+.025,p.getY()+.025,p.getZ()+.025,p.getX()+.975,p.getY()+.975,p.getZ()+.975,label);
    }
    public static VisualTarget entity(AABB b,String label) {
        return new VisualTarget(b.minX,b.minY,b.minZ,b.maxX,b.maxY,b.maxZ,label);
    }
    public double cx(){return (x0+x1)*.5;}
    public double cy(){return (y0+y1)*.5;}
    public double cz(){return (z0+z1)*.5;}
}
