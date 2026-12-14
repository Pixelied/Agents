package com.donutsuite.render;

import com.donutsuite.core.Module;
import com.donutsuite.core.ModuleManager;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * RenderPearl backend-neutral 26.3 renderer. Glow is explicitly layered
 * geometry, not the legacy Corz framebuffer/shader compositor.
 */
public final class EspRenderer {
    private static final RenderPipeline THROUGH_WALLS=RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("donutsuite","pipeline/esp_through_walls"))
            .withDepthStencilState(Optional.empty()).build());
    private static final RenderType ESP_TYPE=RenderType.create("donutsuite:esp_through_walls",
        RenderSetup.builder(THROUGH_WALLS).createRenderSetup());

    private EspRenderer(){}
    public static void initialize(){LevelRenderEvents.COLLECT_SUBMITS.register(EspRenderer::collect);}
    private record Draw(VisualTarget t,VisualSettings.Style s,double dist){}
    private static void collect(LevelRenderContext c){
        if(c.levelState()==null||c.levelState().cameraRenderState==null||c.poseStack()==null||c.submitNodeCollector()==null)return;
        var camera=c.levelState().cameraRenderState;
        Vec3 pos=camera.pos;
        if(pos==null)return;
        ArrayList<Draw> all=new ArrayList<>();
        for(Module m:ModuleManager.all()){
            if(!m.enabled()||!(m instanceof VisualSource source))continue;
            var style=source.visualSettings().read();
            for(VisualTarget t:source.visualTargets()){
                double dx=t.cx()-pos.x(),dy=t.cy()-pos.y(),dz=t.cz()-pos.z();
                all.add(new Draw(t,style,Math.sqrt(dx*dx+dy*dy+dz*dz)));
            }
        }
        all.sort(Comparator.comparingDouble(Draw::dist));
        List<Draw> visible=all.subList(0,Math.min(256,all.size()));
        if(visible.isEmpty())return;
        double time=System.nanoTime()*1e-9;
        float yaw=(float)Math.toRadians(camera.yRot),pitch=(float)Math.toRadians(camera.xRot);
        float tx=(float)(-Math.sin(yaw)*Math.cos(pitch)*.35),ty=(float)(-Math.sin(pitch)*.35),tz=(float)(Math.cos(yaw)*Math.cos(pitch)*.35);
        PoseStack poses=c.poseStack();
        // Submit one draw, with immutable positions and settings for this frame.
        List<Draw> frame=List.copyOf(visible);
        c.submitNodeCollector().submitCustomGeometry(poses,ESP_TYPE,(pose,buffer)->{
            for(Draw d:frame){
                VisualTarget t=d.t();var s=d.s();
                float x0=(float)(t.x0()-pos.x()),y0=(float)(t.y0()-pos.y()),z0=(float)(t.z0()-pos.z());
                float x1=(float)(t.x1()-pos.x()),y1=(float)(t.y1()-pos.y()),z1=(float)(t.z1()-pos.z());
                float anim=s.pulse()?(float)(.45+.55*(.5+.5*Math.sin(time*s.speed()*2))):1f;
                int fill=rgba(s.rgb(),Math.round(s.alpha()*anim));
                int line=rgba(s.rgb(),Math.round(255*anim));
                switch(s.mode()){
                    case "Filled" -> box(pose,buffer,x0,y0,z0,x1,y1,z1,fill);
                    case "Corners" -> edges(pose,buffer,x0,y0,z0,x1,y1,z1,s.width(),line,true);
                    case "Outline" -> edges(pose,buffer,x0,y0,z0,x1,y1,z1,s.width(),line,false);
                    case "Glow" -> {
                        box(pose,buffer,x0,y0,z0,x1,y1,z1,fill);
                        for(int i=3;i>=1;i--)edges(pose,buffer,x0,y0,z0,x1,y1,z1,s.width()+s.glow()*i/3f,rgba(s.rgb(),Math.round(anim*(25+(3-i)*14))),false);
                        edges(pose,buffer,x0,y0,z0,x1,y1,z1,s.width(),line,false);
                    }
                    default -> {box(pose,buffer,x0,y0,z0,x1,y1,z1,fill);edges(pose,buffer,x0,y0,z0,x1,y1,z1,s.width(),line,false);}
                }
                if(s.tracers()) segment(pose,buffer,tx,ty,tz,(x0+x1)*.5f,(y0+y1)*.5f,(z0+z1)*.5f,Math.max(.008f,s.width()*.4f),line);
            }
        });
        int count=0;
        for(Draw d:visible){
            var s=d.s();var t=d.t();
            if(!s.labels()&&!s.distance())continue;
            if(count++>=64)break;
            String label=(s.labels()?t.label():"")+(s.distance()?(s.labels()?"  ":"")+String.format(Locale.ROOT,"%.1fm",d.dist()):"");
            // Use Minecraft's camera-facing, see-through name-tag render path.
            poses.pushPose();
            poses.translate(t.cx()-pos.x(),t.y1()-pos.y()+.14,t.cz()-pos.z());
            c.submitNodeCollector().submitNameTag(poses,Vec3.ZERO,0,Component.literal(label),true,0xF000F0,camera);
            poses.popPose();
        }
    }
    private static int rgba(int rgb,int alpha){return (Math.max(0,Math.min(255,alpha))<<24)|(rgb&0xffffff);}
    private static void edges(PoseStack.Pose p,VertexConsumer v,float x0,float y0,float z0,float x1,float y1,float z1,float width,int color,boolean corners){
        float[] x={x0,x1},y={y0,y1},z={z0,z1};
        for(int i=0;i<2;i++)for(int j=0;j<2;j++){
            edge(p,v,x0,y[i],z[j],x1,y[i],z[j],width,color,corners);
            edge(p,v,x[i],y0,z[j],x[i],y1,z[j],width,color,corners);
            edge(p,v,x[i],y[j],z0,x[i],y[j],z1,width,color,corners);
        }
    }
    private static void edge(PoseStack.Pose p,VertexConsumer v,float ax,float ay,float az,float bx,float by,float bz,float w,int color,boolean corners){
        if(corners){
            float dx=(bx-ax)*.23f,dy=(by-ay)*.23f,dz=(bz-az)*.23f;
            rod(p,v,ax,ay,az,ax+dx,ay+dy,az+dz,w,color);
            rod(p,v,bx-dx,by-dy,bz-dz,bx,by,bz,w,color);
        }else rod(p,v,ax,ay,az,bx,by,bz,w,color);
    }
    private static void rod(PoseStack.Pose p,VertexConsumer v,float ax,float ay,float az,float bx,float by,float bz,float w,int color){
        float h=w/2;
        box(p,v,Math.min(ax,bx)-h,Math.min(ay,by)-h,Math.min(az,bz)-h,Math.max(ax,bx)+h,Math.max(ay,by)+h,Math.max(az,bz)+h,color);
    }
    private static void segment(PoseStack.Pose p,VertexConsumer v,float ax,float ay,float az,float bx,float by,float bz,float w,int c){
        float dx=bx-ax,dy=by-ay,dz=bz-az;
        float len=(float)Math.sqrt(dx*dx+dy*dy+dz*dz);if(len<1e-5f)return;
        float ux=dz,uy=0,uz=-dx;
        float ul=(float)Math.sqrt(ux*ux+uz*uz);
        if(ul<1e-4){ux=1;uz=0;ul=1;}
        ux=ux/ul*w;uz=uz/ul*w;
        float vx=(dy*uz-dz*uy)/len,vy=(dz*ux-dx*uz)/len,vz=(dx*uy-dy*ux)/len;
        quad(p,v,ax-ux,ay-uy,az-uz,bx-ux,by-uy,bz-uz,bx+ux,by+uy,bz+uz,ax+ux,ay+uy,az+uz,c);
        quad(p,v,ax-vx,ay-vy,az-vz,bx-vx,by-vy,bz-vz,bx+vx,by+vy,bz+vz,ax+vx,ay+vy,az+vz,c);
    }
    private static void box(PoseStack.Pose p,VertexConsumer v,float x0,float y0,float z0,float x1,float y1,float z1,int c){
        if((c>>>24)==0)return;
        quad(p,v,x0,y0,z1,x1,y0,z1,x1,y1,z1,x0,y1,z1,c);
        quad(p,v,x1,y0,z0,x0,y0,z0,x0,y1,z0,x1,y1,z0,c);
        quad(p,v,x0,y0,z0,x0,y0,z1,x0,y1,z1,x0,y1,z0,c);
        quad(p,v,x1,y0,z1,x1,y0,z0,x1,y1,z0,x1,y1,z1,c);
        quad(p,v,x0,y1,z1,x1,y1,z1,x1,y1,z0,x0,y1,z0,c);
        quad(p,v,x0,y0,z0,x1,y0,z0,x1,y0,z1,x0,y0,z1,c);
    }
    private static void quad(PoseStack.Pose p,VertexConsumer v,float ax,float ay,float az,float bx,float by,float bz,float cx,float cy,float cz,float dx,float dy,float dz,int c){
        vert(p,v,ax,ay,az,c);vert(p,v,bx,by,bz,c);vert(p,v,cx,cy,cz,c);vert(p,v,dx,dy,dz,c);
    }
    private static void vert(PoseStack.Pose p,VertexConsumer v,float x,float y,float z,int c){
        v.addVertex(p,x,y,z).setColor(((c>>16)&255)/255f,((c>>8)&255)/255f,(c&255)/255f,((c>>>24)&255)/255f);
    }
}
