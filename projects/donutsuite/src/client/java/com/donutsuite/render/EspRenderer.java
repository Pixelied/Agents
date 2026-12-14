package com.donutsuite.render;

import com.donutsuite.core.Module;
import com.donutsuite.core.ModuleManager;
import com.donutsuite.modules.BlockScannerModule;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** 26.3 submit-node renderer for scanner results. */
public final class EspRenderer {
    private static final RenderPipeline THROUGH_WALLS = RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("donutsuite", "pipeline/esp_through_walls"))
                    .withDepthStencilState(Optional.empty())
                    .build()
    );
    private static final RenderType ESP_TYPE = RenderType.create(
            "donutsuite:esp_through_walls",
            RenderSetup.builder(THROUGH_WALLS).createRenderSetup()
    );

    private EspRenderer() { }

    public static void initialize() {
        LevelRenderEvents.COLLECT_SUBMITS.register(EspRenderer::collect);
    }

    private static void collect(LevelRenderContext context) {
        if (context.levelState() == null || context.levelState().cameraRenderState == null) return;
        Vec3 camera = context.levelState().cameraRenderState.pos;
        Map<BlockPos, Integer> positions = new LinkedHashMap<>();
        for (Module module : ModuleManager.all()) {
            if (!module.enabled() || !(module instanceof BlockScannerModule scanner)) continue;
            int color = colorFor(module.id());
            for (BlockPos position : scanner.hits()) {
                positions.putIfAbsent(position, color);
                if (positions.size() >= 384) break;
            }
            if (positions.size() >= 384) break;
        }
        if (positions.isEmpty()) return;

        PoseStack poseStack = context.poseStack();
        if (poseStack == null || context.submitNodeCollector() == null) return;
        for (Map.Entry<BlockPos, Integer> entry : positions.entrySet()) {
            BlockPos block = entry.getKey();
            float x = (float) (block.getX() - camera.x());
            float y = (float) (block.getY() - camera.y());
            float z = (float) (block.getZ() - camera.z());
            int color = entry.getValue();
            context.submitNodeCollector().submitCustomGeometry(poseStack, ESP_TYPE,
                    (pose, buffer) -> drawFilledBox(pose, buffer, x, y, z, color));
        }
    }

    private static int colorFor(String id) {
        if (id.contains("ancient_debris")) return 0xBFFF8A32;
        if (id.contains("spawner")) return 0xBFFF55D8;
        if (id.contains("amethyst")) return 0xBF9B70FF;
        if (id.contains("anchor")) return 0xBFFF4C65;
        if (id.contains("storage") || id.contains("bloodhound")) return 0xBF55D6FF;
        if (id.contains("sus") || id.contains("suspicious")) return 0xBFFFCA55;
        return 0xBF70E08A;
    }

    private static void drawFilledBox(PoseStack.Pose pose, VertexConsumer buffer,
                                      float x, float y, float z, int argb) {
        float inset = 0.025F;
        float x0 = x + inset, y0 = y + inset, z0 = z + inset;
        float x1 = x + 1.0F - inset, y1 = y + 1.0F - inset, z1 = z + 1.0F - inset;

        vertex(buffer, pose, x0, y0, z1, argb); vertex(buffer, pose, x1, y0, z1, argb);
        vertex(buffer, pose, x1, y1, z1, argb); vertex(buffer, pose, x0, y1, z1, argb);
        vertex(buffer, pose, x1, y0, z0, argb); vertex(buffer, pose, x0, y0, z0, argb);
        vertex(buffer, pose, x0, y1, z0, argb); vertex(buffer, pose, x1, y1, z0, argb);
        vertex(buffer, pose, x0, y0, z0, argb); vertex(buffer, pose, x0, y0, z1, argb);
        vertex(buffer, pose, x0, y1, z1, argb); vertex(buffer, pose, x0, y1, z0, argb);
        vertex(buffer, pose, x1, y0, z1, argb); vertex(buffer, pose, x1, y0, z0, argb);
        vertex(buffer, pose, x1, y1, z0, argb); vertex(buffer, pose, x1, y1, z1, argb);
        vertex(buffer, pose, x0, y1, z1, argb); vertex(buffer, pose, x1, y1, z1, argb);
        vertex(buffer, pose, x1, y1, z0, argb); vertex(buffer, pose, x0, y1, z0, argb);
        vertex(buffer, pose, x0, y0, z0, argb); vertex(buffer, pose, x1, y0, z0, argb);
        vertex(buffer, pose, x1, y0, z1, argb); vertex(buffer, pose, x0, y0, z1, argb);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose,
                               float x, float y, float z, int argb) {
        float alpha = ((argb >>> 24) & 0xFF) / 255.0F;
        float red = ((argb >>> 16) & 0xFF) / 255.0F;
        float green = ((argb >>> 8) & 0xFF) / 255.0F;
        float blue = (argb & 0xFF) / 255.0F;
        buffer.addVertex(pose, x, y, z).setColor(red, green, blue, alpha);
    }
}
