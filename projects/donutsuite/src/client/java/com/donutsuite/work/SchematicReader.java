package com.donutsuite.work;

import net.minecraft.nbt.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import java.nio.file.*;
import java.io.IOException;
import java.util.*;

/** Bounded reader for modern structure NBT, Sponge and Litematica palettes. */
public final class SchematicReader {
    public static final int MAX_BLOCKS=250000;
    public record Entry(BlockPos pos,BlockState state){}
    private SchematicReader(){}
    public static List<Entry> load(Path path)throws IOException{
        CompoundTag root=NbtIo.readCompressed(path,NbtAccounter.create(64L*1024*1024));
        String name=path.getFileName().toString().toLowerCase(Locale.ROOT);
        ArrayList<Entry> out=new ArrayList<>();
        if(name.endsWith(".litematic"))litematic(root,out);
        else if(name.endsWith(".schem"))sponge(root,out);
        else if(name.endsWith(".nbt"))structure(root,out);
        else throw new IOException("Supported formats: .litematic, .schem and .nbt");
        if(out.isEmpty())throw new IOException("Schematic contains no usable non-air blocks");
        out.sort(Comparator.comparingInt((Entry e)->e.pos().getY()).thenComparingInt(e->e.pos().getZ()).thenComparingInt(e->e.pos().getX()));
        return List.copyOf(out);
    }
    private static int volume(int x,int y,int z)throws IOException{
        long n=(long)x*y*z;
        if(x<1||y<1||z<1||n<1||n>MAX_BLOCKS)throw new IOException("Invalid dimensions or schematic exceeds 250,000 blocks");
        return (int)n;
    }
    private static BlockState state(CompoundTag tag){
        CompoundTag n=tag.copy();
        if(!n.contains("id")&&n.contains("Name"))n.putString("id",n.getStringOr("Name","minecraft:air"));
        if(!n.contains("Name")&&n.contains("id"))n.putString("Name",n.getStringOr("id","minecraft:air"));
        if(n.contains("Properties")&&!n.contains("properties"))n.put("properties",n.getCompoundOrEmpty("Properties"));
        if(n.contains("properties")&&!n.contains("Properties"))n.put("Properties",n.getCompoundOrEmpty("properties"));
        return NbtUtils.readBlockState(BuiltInRegistries.BLOCK,n);
    }
    private static BlockState[] palette(ListTag list)throws IOException{
        if(list.isEmpty()||list.size()>65536)throw new IOException("Invalid palette");
        BlockState[] p=new BlockState[list.size()];for(int i=0;i<p.length;i++)p[i]=state(list.getCompoundOrEmpty(i));return p;
    }
    private static void add(List<Entry> out,int x,int y,int z,BlockState s)throws IOException{
        if(s==null||s.isAir())return;
        if(out.size()>=MAX_BLOCKS)throw new IOException("Schematic block count exceeds limit");
        out.add(new Entry(new BlockPos(x,y,z),s));
    }
    private static void structure(CompoundTag root,List<Entry> out)throws IOException{
        ListTag size=root.getListOrEmpty("size");
        volume(size.getIntOr(0,0),size.getIntOr(1,0),size.getIntOr(2,0));
        ListTag pal=root.getListOrEmpty("palette");
        if(pal.isEmpty())pal=root.getListOrEmpty("palettes").getListOrEmpty(0);
        BlockState[] p=palette(pal);
        ListTag blocks=root.getListOrEmpty("blocks");
        if(blocks.size()>MAX_BLOCKS)throw new IOException("Too many structure blocks");
        for(int i=0;i<blocks.size();i++){
            CompoundTag b=blocks.getCompoundOrEmpty(i);ListTag xyz=b.getListOrEmpty("pos");
            int index=b.getIntOr("state",-1);
            if(xyz.size()!=3||index<0||index>=p.length)throw new IOException("Malformed structure entry");
            add(out,xyz.getIntOr(0,0),xyz.getIntOr(1,0),xyz.getIntOr(2,0),p[index]);
        }
    }
    private static BlockState parseState(String value){
        CompoundTag tag=new CompoundTag();int br=value.indexOf('[');
        tag.putString("Name",br<0?value:value.substring(0,br));
        if(br>=0&&value.endsWith("]")){
            CompoundTag props=new CompoundTag();
            for(String kv:value.substring(br+1,value.length()-1).split(",")){
                int eq=kv.indexOf('=');if(eq>0)props.putString(kv.substring(0,eq).trim(),kv.substring(eq+1).trim());
            }
            tag.put("Properties",props);
        }
        return state(tag);
    }
    private static void sponge(CompoundTag root,List<Entry> out)throws IOException{
        CompoundTag r=root.contains("Schematic")?root.getCompoundOrEmpty("Schematic"):root;
        int x=r.getIntOr("Width",0)&65535,y=r.getIntOr("Height",0)&65535,z=r.getIntOr("Length",0)&65535;
        int count=volume(x,y,z);
        CompoundTag dataTag=r.contains("Blocks")?r.getCompoundOrEmpty("Blocks"):r;
        CompoundTag paletteTag=dataTag.getCompoundOrEmpty("Palette");
        byte[] data=dataTag.getByteArray(r.contains("Blocks")?"Data":"BlockData").orElseThrow(()->new IOException("Missing block data"));
        HashMap<Integer,BlockState> pal=new HashMap<>();
        for(String k:paletteTag.keySet())pal.put(paletteTag.getIntOr(k,-1),parseState(k));
        int cursor=0;
        for(int i=0;i<count;i++){
            int v=0,shift=0,b;
            do{if(cursor>=data.length||shift>28)throw new IOException("Invalid palette varint");b=data[cursor++]&255;v|=(b&127)<<shift;shift+=7;}while((b&128)!=0);
            if(!pal.containsKey(v))throw new IOException("Unknown palette index");
            add(out,i%x,i/(x*z),i/x%z,pal.get(v));
        }
    }
    private static int[] bounds(CompoundTag region){
        CompoundTag pos=region.getCompoundOrEmpty("Position"),size=region.getCompoundOrEmpty("Size");
        int px=pos.getIntOr("x",0),py=pos.getIntOr("y",0),pz=pos.getIntOr("z",0);
        int sx=size.getIntOr("x",0),sy=size.getIntOr("y",0),sz=size.getIntOr("z",0);
        return new int[]{sx<0?px+sx+1:px,sy<0?py+sy+1:py,sz<0?pz+sz+1:pz,Math.abs(sx),Math.abs(sy),Math.abs(sz)};
    }
    private static void litematic(CompoundTag root,List<Entry> out)throws IOException{
        CompoundTag regions=root.getCompoundOrEmpty("Regions");
        if(regions.isEmpty())throw new IOException("No Litematica regions");
        int mx=Integer.MAX_VALUE,my=Integer.MAX_VALUE,mz=Integer.MAX_VALUE;
        long total=0;
        for(String k:regions.keySet()){
            int[] b=bounds(regions.getCompoundOrEmpty(k));
            mx=Math.min(mx,b[0]);my=Math.min(my,b[1]);mz=Math.min(mz,b[2]);
            total+=volume(b[3],b[4],b[5]);if(total>MAX_BLOCKS)throw new IOException("Too many Litematica blocks");
        }
        for(String k:regions.keySet()){
            CompoundTag r=regions.getCompoundOrEmpty(k);int[] b=bounds(r);
            BlockState[] p=palette(r.getListOrEmpty("BlockStatePalette"));
            long[] data=r.getLongArray("BlockStates").orElseThrow(()->new IOException("Missing packed block states"));
            int bits=Math.max(2,32-Integer.numberOfLeadingZeros(p.length-1));long mask=(1L<<bits)-1;
            int count=volume(b[3],b[4],b[5]);
            for(int i=0;i<count;i++){
                long bit=(long)i*bits;int word=(int)(bit>>>6),off=(int)(bit&63);
                if(word>=data.length)throw new IOException("Truncated packed state array");
                long value=data[word]>>>off;
                if(off+bits>64){if(word+1>=data.length)throw new IOException("Truncated packed state array");value|=data[word+1]<<(64-off);}
                int idx=(int)(value&mask);if(idx>=p.length)throw new IOException("Invalid palette index");
                add(out,b[0]-mx+i%b[3],b[1]-my+i/(b[3]*b[5]),b[2]-mz+i/b[3]%b[5],p[idx]);
            }
        }
    }
}
