package com.donutsuite.work;
import net.minecraft.core.BlockPos;
import java.util.ArrayList;
import java.util.List;

/** Three-dimensional inclusive region; deterministic top-down strip ordering. */
public record WorkRegion(int x0,int y0,int z0,int x1,int y1,int z1) {
    public static BlockPos parse(String text){
        try{String[] a=text.trim().split("[, ]+");if(a.length!=3)return null;return new BlockPos(Integer.parseInt(a[0]),Integer.parseInt(a[1]),Integer.parseInt(a[2]));}catch(Exception e){return null;}
    }
    public static WorkRegion of(BlockPos a,BlockPos b){return new WorkRegion(Math.min(a.getX(),b.getX()),Math.min(a.getY(),b.getY()),Math.min(a.getZ(),b.getZ()),Math.max(a.getX(),b.getX()),Math.max(a.getY(),b.getY()),Math.max(a.getZ(),b.getZ()));}
    public int sx(){return x1-x0+1;}
    public int sy(){return y1-y0+1;}
    public int sz(){return z1-z0+1;}
    public long volume(){return (long)sx()*sy()*sz();}
    public boolean contains(BlockPos p){return p.getX()>=x0&&p.getX()<=x1&&p.getY()>=y0&&p.getY()<=y1&&p.getZ()>=z0&&p.getZ()<=z1;}
    public List<BlockPos> plan(String axis,int width){
        if(volume()<1||volume()>250_000)throw new IllegalArgumentException("Area must contain 1 to 250,000 blocks");
        boolean x=axis.equals("X")||(axis.equals("Longest")&&sx()>=sz());
        int a0=x?x0:z0,a1=x?x1:z1,b0=x?z0:x0,b1=x?z1:x1;
        List<BlockPos> out=new ArrayList<>((int)volume());
        for(int y=y1;y>=y0;y--){
            boolean forward=true;
            for(int b=b0;b<=b1;b+=width){
                for(int a=forward?a0:a1;forward?a<=a1:a>=a0;a+=forward?1:-1){
                    for(int j=b;j<=Math.min(b+width-1,b1);j++)out.add(new BlockPos(x?a:j,y,x?j:a));
                }
                forward=!forward;
            }
        }
        return List.copyOf(out);
    }
}
