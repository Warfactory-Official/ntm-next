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

import com.hbm.blockentity.door.BlastDoorBlockEntity;
import com.hbm.blocks.generic.GenericDoorBlock;
import com.hbm.blocks.machine.BlastDoorBlock;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.main.ResourceManager;
import com.hbm.render.loader.HFRWavefrontObject;
import dev.engine_room.flywheel.api.instance.Instance;
import dev.engine_room.flywheel.api.material.CardinalLightingMode;
import dev.engine_room.flywheel.api.material.Material;
import dev.engine_room.flywheel.api.visual.FarVisualState;
import dev.engine_room.flywheel.api.visual.ShaderLightVisual;
import dev.engine_room.flywheel.api.visualization.FarVisualModel;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.instance.InstanceTypes;
import dev.engine_room.flywheel.lib.instance.TransformedInstance;
import dev.engine_room.flywheel.lib.material.CutoutShaders;
import dev.engine_room.flywheel.lib.material.LightShaders;
import dev.engine_room.flywheel.lib.material.Materials;
import dev.engine_room.flywheel.lib.material.SimpleMaterial;
import dev.engine_room.flywheel.lib.visual.AbstractBoundedBlockEntityVisual;
import dev.engine_room.flywheel.lib.visual.CulledDynamicVisual;
import java.util.ArrayList;
import java.util.function.Consumer;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class BlastDoorVisual extends AbstractBoundedBlockEntityVisual<BlastDoorBlockEntity>
        implements ShaderLightVisual, CulledDynamicVisual {
    private static final int SLIDERS = 4;
    private static final float EXTEND = 5F;
    private static final Material MATERIAL =
            SimpleMaterial.builderOf(Materials.CUTOUT_NO_CULL)
                    .texture(ResourceManager.blast_door_tooth_tex)
                    .mipmap(false)
                    .cutout(CutoutShaders.ONE_TENTH)
                    .light(LightShaders.SMOOTH)
                    .ambientOcclusion(false)
                    .cardinalLightingMode(CardinalLightingMode.CHUNK)
                    .backfaceCulling(false)
                    .build();
    private static final Material SLIDER_MATERIAL =
            SimpleMaterial.builderOf(Materials.CUTOUT_NO_CULL)
                    .texture(ResourceManager.blast_door_slider_tex)
                    .mipmap(false)
                    .cutout(CutoutShaders.ONE_TENTH)
                    .light(LightShaders.SMOOTH)
                    .ambientOcclusion(false)
                    .cardinalLightingMode(CardinalLightingMode.CHUNK)
                    .backfaceCulling(false)
                    .build();
    private static final HFRWavefrontObject tooth = ResourceManager.blast_door_tooth;
    private static final HFRWavefrontObject slider = ResourceManager.blast_door_slider;
    private static final HFRWavefrontObject base = ResourceManager.blast_door_base;
    private static final HFRWavefrontObject block = ResourceManager.blast_door_block;
    private static final MeshPart TOOTH_PART =
            MeshPart.obj(tooth.groups[0], tooth.smoothing(), MATERIAL);
    private static final MeshPart SLIDER_PART =
            MeshPart.obj(slider.groups[0], slider.smoothing(), SLIDER_MATERIAL);
    private static final MeshPart FAR_TOOTH =
            TOOTH_PART.withMaterial(
                    SimpleMaterial.builderOf(MATERIAL).light(LightShaders.FLAT).build());
    private static final MeshPart FAR_SLIDER =
            SLIDER_PART.withMaterial(
                    SimpleMaterial.builderOf(SLIDER_MATERIAL).light(LightShaders.FLAT).build());
    private static final MeshPart[] MOVING_PARTS = {
        TOOTH_PART, SLIDER_PART, SLIDER_PART, SLIDER_PART, SLIDER_PART
    };
    private final TransformedInstance[] instances;
    private final AABB bodyBounds;
    private final Matrix4f basePose = new Matrix4f();
    private final Matrix4f[] local = {
        new Matrix4f(), new Matrix4f(), new Matrix4f(), new Matrix4f(), new Matrix4f()
    };
    private final Matrix4f world = new Matrix4f();
    private float lastRamp = Float.NaN;

    public BlastDoorVisual(
            VisualizationContext context, BlastDoorBlockEntity blockEntity, float partialTick) {
        super(context, blockEntity, partialTick);
        var bodyBase = basePose(blockEntity.getBlockState());
        basePose.set(bodyBase);
        Matrix4f blockLocal = new Matrix4f(bodyBase).translate(0F, 3F, 0F);
        bodyBounds =
                LightBounds.of(base.groups[0], bodyBase, pos)
                        .minmax(LightBounds.of(block.groups[0], blockLocal, pos));
        instances = new TransformedInstance[MOVING_PARTS.length];
        for (int i = 0; i < MOVING_PARTS.length; i++)
            instances[i] =
                    instancerProvider()
                            .instancer(InstanceTypes.TRANSFORMED, MOVING_PARTS[i].model())
                            .createInstance();
        updateMovingParts(partialTick);
    }

    public static void initModels() {}

    @Override
    public void frame(Context context) {
        updateMovingParts(context.partialTick());
    }

    public void updateMovingParts(float partialTick) {
        float ramp = ramp(partialTick);
        if (ramp == lastRamp) return;
        poseParts(basePose, ramp, local);
        write(0, local[0], true);
        for (int i = 0; i < SLIDERS; i++) write(i + 1, local[i + 1], ramp > i + 1);
        lastRamp = ramp;
    }

    private static Matrix4f basePose(BlockState state) {
        var pose = new Matrix4f().translation(.5F, 0F, .5F).rotateY(180F * Mth.DEG_TO_RAD);
        if (state.getValue(MultiblockCoreBlock.FACING).getAxis() == Direction.Axis.Z)
            pose.rotateY(90F * Mth.DEG_TO_RAD);
        return pose;
    }

    private static void poseParts(Matrix4fc base, float ramp, Matrix4f[] parts) {
        parts[0].set(base).translate(0F, EXTEND - ramp, 0F);
        for (int i = 0; i < SLIDERS; i++) parts[i + 1].set(parts[0]).translate(0F, i, 0F);
    }

    static FarVisualModel farModel(BlockState state) {
        float ramp = state.getValue(GenericDoorBlock.OPEN) ? 0F : EXTEND;
        var poses = new Matrix4f[MOVING_PARTS.length];
        for (int i = 0; i < poses.length; i++) poses[i] = new Matrix4f();
        poseParts(basePose(state), ramp, poses);
        var parts = new ArrayList<FarVisualState.Node>(MOVING_PARTS.length);
        parts.add(DoorFarVisuals.geometry(FAR_TOOTH.model(), poses[0]));
        for (int i = 0; i < SLIDERS; i++) {
            if (ramp > i + 1) parts.add(DoorFarVisuals.geometry(FAR_SLIDER.model(), poses[i + 1]));
        }
        return new FarVisualModel(parts);
    }

    private float ramp(float partialTick) {
        if (blockEntity.phase == BlastDoorBlockEntity.RETRACTED) return 0F;
        if (blockEntity.phase != BlastDoorBlockEntity.TRAVELLING) return EXTEND;
        float travelled =
                Mth.clamp(
                        (blockEntity.elapsedTicks + partialTick)
                                / BlastDoorBlockEntity.MOTION_TICKS,
                        0F,
                        1F);
        return EXTEND * (blockEntity.retracting ? 1F - travelled : travelled);
    }

    private void write(int index, Matrix4f pose, boolean visible) {
        TransformedInstance instance = instances[index];
        instance.setVisible(visible);
        if (!visible) return;
        world.translation(visualPos.getX(), visualPos.getY(), visualPos.getZ()).mul(pose);
        instance.setTransform(world).light(0).setChanged();
    }

    @Override
    protected AABB getRenderBoundingBox() {
        return bodyBounds.minmax(
                new AABB(
                                pos.getX(),
                                pos.getY(),
                                pos.getZ(),
                                pos.getX() + 1,
                                pos.getY() + BlastDoorBlock.LEAF_TOP + 2,
                                pos.getZ() + 1)
                        .inflate(1));
    }

    @Override
    public void collectCrumblingInstances(Consumer<Instance> consumer) {
        for (TransformedInstance instance : instances) consumer.accept(instance);
    }

    @Override
    protected void _delete() {
        for (TransformedInstance instance : instances) instance.delete();
    }
}
