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

import com.hbm.blockentity.machine.reactor.ResearchReactorBlockEntity;
import com.hbm.main.ResourceManager;
import com.hbm.render.loader.GroupObject;
import dev.engine_room.flywheel.api.instance.Instance;
import dev.engine_room.flywheel.api.material.CardinalLightingMode;
import dev.engine_room.flywheel.api.material.Material;
import dev.engine_room.flywheel.api.visual.ShaderLightVisual;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.instance.InstanceTypes;
import dev.engine_room.flywheel.lib.instance.TransformedInstance;
import dev.engine_room.flywheel.lib.material.CutoutShaders;
import dev.engine_room.flywheel.lib.material.LightShaders;
import dev.engine_room.flywheel.lib.material.Materials;
import dev.engine_room.flywheel.lib.material.SimpleMaterial;
import dev.engine_room.flywheel.lib.visual.AbstractBoundedBlockEntityVisual;
import dev.engine_room.flywheel.lib.visual.CulledDynamicVisual;
import java.util.function.Consumer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

public final class SmallReactorVisual
        extends AbstractBoundedBlockEntityVisual<ResearchReactorBlockEntity>
        implements ShaderLightVisual, CulledDynamicVisual {
    private static final float BODY_YAW = 180F;
    private static final MeshPart[] ROD_PARTS = buildRods();
    private final TransformedInstance[] rods;
    private final Matrix4f basePose = new Matrix4f();
    private final Matrix4f rodPose = new Matrix4f();
    private final Matrix4f instancePose = new Matrix4f();
    private final double[] lightBounds = new double[6];
    private final AABB rawBodyBounds;
    private @Nullable AABB lastLightBounds;
    private double lastRodPosition = Double.NaN;

    public SmallReactorVisual(
            VisualizationContext context,
            ResearchReactorBlockEntity blockEntity,
            float partialTick) {
        super(context, blockEntity, partialTick);
        var rawBodyLocal =
                new Matrix4f().translation(.5F, 0F, .5F).rotateY(BODY_YAW * Mth.DEG_TO_RAD);
        var rawBodyExtent = new AABB(pos);
        for (GroupObject group : ResourceManager.reactor_small_base.groups)
            rawBodyExtent = rawBodyExtent.minmax(LightBounds.of(group, rawBodyLocal, pos));
        rawBodyBounds = rawBodyExtent;
        basePose.set(rawBodyLocal);
        rods = new TransformedInstance[ROD_PARTS.length];
        for (int i = 0; i < ROD_PARTS.length; i++)
            rods[i] =
                    instancerProvider()
                            .instancer(InstanceTypes.TRANSFORMED, ROD_PARTS[i].model())
                            .createInstance();
        writeFrame();
    }

    public static void initModels() {}

    private static MeshPart[] buildRods() {
        Material rodMaterial =
                SimpleMaterial.builderOf(Materials.CUTOUT_NO_CULL)
                        .texture(ResourceManager.reactor_small_rods_tex)
                        .mipmap(false)
                        .cutout(CutoutShaders.ONE_TENTH)
                        .light(LightShaders.SMOOTH)
                        .ambientOcclusion(false)
                        .cardinalLightingMode(CardinalLightingMode.CHUNK)
                        .build();
        return MeshPart.objParts(ResourceManager.reactor_small_rods, rodMaterial);
    }

    @Override
    public void frame(Context context) {
        writeFrame();
    }

    private void writeFrame() {
        double rodPosition = blockEntity.rodPosition;
        if (Double.doubleToRawLongBits(rodPosition) == Double.doubleToRawLongBits(lastRodPosition))
            return;
        rodPose.set(basePose).translate(0F, (float) rodPosition, 0F);
        instancePose.translation(visualPos.getX(), visualPos.getY(), visualPos.getZ()).mul(rodPose);
        for (TransformedInstance rod : rods) rod.setTransform(instancePose).light(0).setChanged();
        LightBounds.resetBounds(lightBounds, rawBodyBounds);
        for (MeshPart rod : ROD_PARTS)
            LightBounds.includeLightBounds(lightBounds, rod.model(), rodPose, pos);
        lastLightBounds = LightBounds.sections(lightSections, lightBounds, lastLightBounds);
        lastRodPosition = rodPosition;
    }

    @Override
    protected AABB getRenderBoundingBox() {
        return rawBodyBounds.minmax(
                new AABB(
                                pos.getX() - 1,
                                pos.getY(),
                                pos.getZ() - 1,
                                pos.getX() + 2,
                                pos.getY() + 5,
                                pos.getZ() + 2)
                        .inflate(1));
    }

    @Override
    public void collectCrumblingInstances(Consumer<Instance> consumer) {
        for (var rod : rods) consumer.accept(rod);
    }

    @Override
    protected void _delete() {
        for (var rod : rods) rod.delete();
    }
}
