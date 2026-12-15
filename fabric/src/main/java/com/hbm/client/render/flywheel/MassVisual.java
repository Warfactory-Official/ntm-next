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

import com.hbm.client.VanishedEntities;
import com.hbm.client.render.MassRenderer;
import com.hbm.entity.mob.MassEntity.FragmentType;
import com.hbm.entity.mob.MassEntity;
import com.hbm.main.ResourceManager;
import dev.engine_room.flywheel.api.material.CardinalLightingMode;
import dev.engine_room.flywheel.api.material.Material;
import dev.engine_room.flywheel.api.model.Model;
import dev.engine_room.flywheel.api.visual.DynamicVisual;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.instance.InstanceTypes;
import dev.engine_room.flywheel.lib.instance.TransformedInstance;
import dev.engine_room.flywheel.lib.material.CutoutShaders;
import dev.engine_room.flywheel.lib.material.Materials;
import dev.engine_room.flywheel.lib.material.SimpleMaterial;
import dev.engine_room.flywheel.lib.model.SingleMeshModel;
import dev.engine_room.flywheel.lib.visual.component.NameTagComponent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class MassVisual extends HbmDynamicEntityVisual<MassEntity> {
    private static final float DEG = Mth.DEG_TO_RAD;
    private static final Model[] MODELS = models();
    private final Vector3f interpolatedPosition = new Vector3f();
    private final TransformedInstance[] instances;
    private final NameTagComponent nameTag;
    private final Matrix4f centre = new Matrix4f();
    private final Matrix4f pose = new Matrix4f();
    private boolean visible = true;

    public MassVisual(VisualizationContext context, MassEntity entity, float partialTick) {
        super(context, entity, partialTick);
        MassEntity.Fragment[] fragments = entity.fragments();
        instances = new TransformedInstance[fragments.length];
        for (int i = 0; i < fragments.length; i++) {
            instances[i] =
                    instancerProvider()
                            .instancer(
                                    InstanceTypes.TRANSFORMED, MODELS[fragments[i].type.ordinal()])
                            .createInstance();
        }
        nameTag =
                new NameTagComponent(context, entity)
                        .shouldShow(
                                () ->
                                        !VanishedEntities.isVanished(entity)
                                                && (entity.shouldShowName()
                                                        || entity.hasCustomName()
                                                                && entity
                                                                        == Minecraft.getInstance()
                                                                                .getEntityRenderDispatcher()
                                                                                .crosshairPickEntity));
        writeFrame(partialTick);
    }

    public static void initModels() {}

    private static Model[] models() {
        Material material =
                SimpleMaterial.builderOf(Materials.CUTOUT)
                        .texture(ResourceManager.mass_tex)
                        .mipmap(false)
                        .cutout(CutoutShaders.ONE_TENTH)
                        .cardinalLightingMode(CardinalLightingMode.ENTITY)
                        .backfaceCulling(false)
                        .build();
        Model[] models = new Model[FragmentType.VALUES.length];
        for (FragmentType type : FragmentType.VALUES) {
            models[type.ordinal()] =
                    new SingleMeshModel(
                            PackedQuadMesh.of(
                                    ResourceManager.mass, ResourceManager.mass.partId(type.part)),
                            material);
        }
        return models;
    }

    @Override
    protected void frame(DynamicVisual.Context context) {
        writeFrame(context.partialTick());
        nameTag.beginFrame(context);
    }

    private void writeFrame(float partialTick) {
        boolean drawn = !VanishedEntities.isVanished(entity);
        if (drawn != visible) {
            for (TransformedInstance instance : instances) instance.setVisible(drawn);
            visible = drawn;
        }
        if (!drawn) return;

        int light = computePackedLight(partialTick);
        Vector3f origin = getVisualPosition(partialTick, interpolatedPosition);
        centre.translation(origin.x, origin.y + MassRenderer.CENTRE, origin.z);
        MassEntity.Fragment[] fragments = entity.fragments();
        for (int i = 0; i < fragments.length; i++) {
            MassEntity.Fragment fragment = fragments[i];
            pose.set(centre)
                    .translate(
                            (float) Mth.lerp(partialTick, fragment.prevX, fragment.x),
                            (float) Mth.lerp(partialTick, fragment.prevY, fragment.y),
                            (float) Mth.lerp(partialTick, fragment.prevZ, fragment.z))
                    .rotateZ(
                            (float) Mth.lerp(partialTick, fragment.prevPitch, fragment.pitch) * DEG)
                    .rotateY((float) Mth.lerp(partialTick, fragment.prevYaw, fragment.yaw) * DEG)
                    .rotateX((float) Mth.lerp(partialTick, fragment.prevRoll, fragment.roll) * DEG)
                    .scale(MassRenderer.FRAGMENT_SCALE);
            instances[i]
                    .setTransform(pose)
                    .overlay(OverlayTexture.NO_OVERLAY)
                    .light(light)
                    .setChanged();
        }
    }

    @Override
    protected void _delete() {
        for (TransformedInstance instance : instances) instance.delete();
        nameTag.delete();
    }
}
