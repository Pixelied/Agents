package com.donutsuite.modules;

import com.donutsuite.core.Module;
import com.donutsuite.core.ModuleCategory;
import com.donutsuite.core.Setting;
import com.donutsuite.render.VisualSettings;
import com.donutsuite.render.VisualSource;
import com.donutsuite.render.VisualTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.ArrayList;
import java.util.UUID;
import java.util.function.Predicate;

/** Tick-side entity snapshots: never access mutable world objects from rendering. */
public final class EntityVisualModule extends Module implements VisualSource {
    private final Predicate<Entity> match;
    private final Setting.Int range;
    private final Setting.Bool notify;
    private final VisualSettings style;
    private volatile List<VisualTarget> snapshot=List.of();
    private final Set<UUID> seen=new HashSet<>();
    private Object world;
    public EntityVisualModule(String id,String name,String description,ModuleCategory category,Predicate<Entity> match,int rgb,boolean alerts){
        super(id,name,description,category);
        this.match=match;
        range=add(new Setting.Int("range","Range","Maximum distance in blocks.",96,16,256,16));
        notify=add(new Setting.Bool("notify","Chat alerts","Notify when a new tracked entity appears.",alerts));
        style=new VisualSettings(this::add,rgb,false,true);
    }
    @Override protected void onEnable(){seen.clear();snapshot=List.of();}
    @Override protected void onDisable(){seen.clear();snapshot=List.of();}
    @Override public void tick(Minecraft client){
        if(client.level==null||client.player==null){seen.clear();snapshot=List.of();world=null;return;}
        if(world!=client.level){world=client.level;seen.clear();}
        var nearby=client.level.getEntitiesOfClass(Entity.class,client.player.getBoundingBox().inflate(range.get()));
        ArrayList<VisualTarget> out=new ArrayList<>();
        HashSet<UUID> visible=new HashSet<>();
        for(Entity e:nearby){
            if(e==client.player||!e.isAlive()||!match.test(e)||e.distanceToSqr(client.player)>range.get()*(double)range.get())continue;
            visible.add(e.getUUID());
            if(out.size()<128)out.add(VisualTarget.entity(e.getBoundingBox(),e.getName().getString()));
            if(notify.get()&&seen.add(e.getUUID()))client.player.sendSystemMessage(Component.literal("[Donut Suite] "+name()+": "+e.getName().getString()+" at "+e.blockPosition().toShortString()));
        }
        seen.retainAll(visible);
        snapshot=List.copyOf(out);
    }
    @Override public List<VisualTarget> visualTargets(){return snapshot;}
    @Override public VisualSettings visualSettings(){return style;}
}
