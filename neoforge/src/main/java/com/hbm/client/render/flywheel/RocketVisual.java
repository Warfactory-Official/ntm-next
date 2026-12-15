/*
 * SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
 * SPDX-License-Identifier: Apache-2.0
 *
 * Copyright (C) 2026 movblock. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * You may not use this file under the Apache License except in
 * compliance with that License. You may obtain a copy at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the Apache License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the Apache License for the specific language governing permissions
 * and limitations under the License.
 */

package com.hbm.client.render.flywheel;

import com.hbm.client.particle.FogQuadMesh;
import com.hbm.client.render.RocketFlares;
import com.hbm.entity.missile.EntityRocketBase;
import com.hbm.items.weapon.sedna.factory.LegoClient;
import com.hbm.util.RegistryUtil;
import dev.engine_room.flywheel.api.material.CardinalLightingMode;
import dev.engine_room.flywheel.api.material.Transparency;
import dev.engine_room.flywheel.api.material.WriteMask;
import dev.engine_room.flywheel.api.model.Model;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.instance.BillboardInstance;
import dev.engine_room.flywheel.lib.instance.InstanceTypes;
import dev.engine_room.flywheel.lib.material.CutoutShaders;
import dev.engine_room.flywheel.lib.material.FogShaders;
import dev.engine_room.flywheel.lib.material.SimpleMaterial;
import dev.engine_room.flywheel.lib.model.SingleMeshModel;
import dev.engine_room.flywheel.lib.util.OverlayTexture;
import java.util.function.Function;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import org.joml.FrustumIntersection;

public final class RocketVisual<T extends EntityRocketBase> extends HbmDynamicEntityVisual<T> {

    private static final Model FLARE =
            new SingleMeshModel(
                    FogQuadMesh.INSTANCE,
                    SimpleMaterial.builder()
                            .texture(RegistryUtil.id("textures/particle/flare.png"))
                            .mipmap(false)
                            .transparency(Transparency.ORDER_INDEPENDENT_ADDITIVE)
                            .writeMask(WriteMask.COLOR)
                            .cardinalLightingMode(CardinalLightingMode.OFF)
                            .useLight(false)
                            .useOverlay(false)
                            .backfaceCulling(false)
                            .cutout(CutoutShaders.OFF)
                            .fog(FogShaders.NONE)
                            .build());
    private final CraftVisual<T> body;
    private final BillboardInstance[] flares;
    private final float cameraOffset;
    private final float flareScale;

    public RocketVisual(
            VisualizationContext context,
            T entity,
            float partialTick,
            Function<T, CraftVisual.Rig<T>> rig,
            float cameraOffset,
            float flareScale,
            int nozzles) {
        super(context, entity, partialTick);
        body = new CraftVisual<>(context, entity, partialTick, rig);
        this.cameraOffset = cameraOffset;
        this.flareScale = flareScale;
        flares = new BillboardInstance[nozzles * 2];
        var instancer = instancerProvider().instancer(InstanceTypes.BILLBOARD, FLARE);
        for (int i = 0; i < flares.length; i++) {
            flares[i] = instancer.createInstance();
            flares[i].setVisible(false);
        }
    }

    @Override
    public boolean isVisible(FrustumIntersection frustum) {
        return !isFirstPersonCameraEntity();
    }

    @Override
    protected void frame(Context context) {
        body.frame(context);
        if (entity.tickCount < 2) {
            for (BillboardInstance flare : flares) flare.setVisible(false);
            return;
        }
        float partialTick = context.partialTick();
        var origin = renderOrigin();
        var camera = context.camera().position();
        double worldX = Mth.lerp(partialTick, entity.xOld, entity.getX());
        double worldY = Mth.lerp(partialTick, entity.yOld, entity.getY());
        double worldZ = Mth.lerp(partialTick, entity.zOld, entity.getZ());
        double dx = worldX - camera.x;
        double dy = worldY - camera.y;
        double dz = worldZ - camera.z;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        float x =
                (float)
                        (worldX
                                - origin.getX()
                                + (length < 1.0E-4D ? 0D : dx / length) * -cameraOffset);
        float y =
                (float)
                        (worldY
                                - origin.getY()
                                + (length < 1.0E-4D ? 0D : dy / length) * -cameraOffset);
        float z =
                (float)
                        (worldZ
                                - origin.getZ()
                                + (length < 1.0E-4D ? 0D : dz / length) * -cameraOffset);
        for (int i = 0; i < flares.length / 2; i++) {
            float size =
                    LegoClient.flareScale(entity.tickCount + partialTick, Math.random())
                            * flareScale;
            float px = x + RocketFlares.NOZZLES[i][0];
            float pz = z + RocketFlares.NOZZLES[i][1];
            write(flares[i * 2], px, y, pz, size * 2F, 0x7FFFBF7F);
            write(flares[i * 2 + 1], px, y, pz, size, 0xBFFFFFFF);
        }
    }

    private static void write(
            BillboardInstance flare, float x, float y, float z, float size, int color) {
        flare.setVisible(true);
        flare.uvRegion(1F, 0F, -1F, 1F)
                .overlay(OverlayTexture.NO_OVERLAY)
                .light(LightCoordsUtil.FULL_BRIGHT)
                .colorArgb(color);
        flare.position(x, y, z).size(size).setChanged();
    }

    @Override
    protected void _delete() {
        body.delete();
        for (BillboardInstance flare : flares) flare.delete();
    }
}
