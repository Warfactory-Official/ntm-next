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

import com.hbm.blockentity.machine.BlockEntityLaunchpadLambda;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.client.render.LaunchpadLambdaPoses;
import com.hbm.main.ResourceManager;
import com.hbm.util.Facing;
import dev.engine_room.flywheel.api.instance.Instance;
import dev.engine_room.flywheel.api.material.CardinalLightingMode;
import dev.engine_room.flywheel.api.material.Material;
import dev.engine_room.flywheel.api.visual.ShaderLightVisual;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.instance.ClipTransformedInstance;
import dev.engine_room.flywheel.lib.instance.InstanceTypes;
import dev.engine_room.flywheel.lib.material.LightShaders;
import dev.engine_room.flywheel.lib.material.Materials;
import dev.engine_room.flywheel.lib.material.SimpleMaterial;
import dev.engine_room.flywheel.lib.visual.AbstractBoundedBlockEntityVisual;
import dev.engine_room.flywheel.lib.visual.CulledDynamicVisual;
import java.util.function.Consumer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

public final class LaunchpadLambdaVisual
        extends AbstractBoundedBlockEntityVisual<BlockEntityLaunchpadLambda>
        implements ShaderLightVisual, CulledDynamicVisual {

    private static final MeshPart[] PARTS = parts();
    private final ClipTransformedInstance[] instances = new ClipTransformedInstance[PARTS.length];
    private final LaunchpadLambdaPoses poses = new LaunchpadLambdaPoses();
    private final float[] positions = new float[5];
    private final Matrix4f worldPose = new Matrix4f();
    private final double[] lightBounds = new double[6];
    private AABB lastLightBounds;
    private boolean initialized;
    private boolean rocket;
    private boolean fixed;

    public LaunchpadLambdaVisual(
            VisualizationContext context, BlockEntityLaunchpadLambda pad, float partialTick) {
        super(context, pad, partialTick);
        for (int i = 0; i < instances.length; i++) {
            instances[i] =
                    instancerProvider()
                            .instancer(InstanceTypes.CLIP_TRANSFORMED, PARTS[i].model())
                            .createInstance();
        }
        updateParts(partialTick);
    }

    public static void initModels() {}

    private static Material material(Identifier texture) {
        return SimpleMaterial.builderOf(Materials.CUTOUT_CLIP_HALFSPACE)
                .texture(texture)
                .mipmap(false)
                .backfaceCulling(true)
                .light(LightShaders.SMOOTH)
                .ambientOcclusion(false)
                .cardinalLightingMode(CardinalLightingMode.CHUNK)
                .build();
    }

    private static MeshPart[] parts() {
        MeshPart[] parts = new MeshPart[LaunchpadLambdaPoses.PARTS.length + 1];
        Material padMaterial = material(ResourceManager.launchpad_lambda_tex);
        for (int i = 0; i < LaunchpadLambdaPoses.PARTS.length; i++) {
            parts[i] =
                    MeshPart.obj(
                            ResourceManager.launchpad_lambda
                                    .groups[
                                    ResourceManager.launchpad_lambda.partId(
                                            LaunchpadLambdaPoses.PARTS[i])],
                            ResourceManager.launchpad_lambda.smoothing(),
                            padMaterial);
        }
        parts[LaunchpadLambdaPoses.ROCKET] =
                MeshPart.obj(
                        ResourceManager.lambda_rocket
                                .groups[ResourceManager.lambda_rocket.partId("Circle")],
                        ResourceManager.lambda_rocket.smoothing(),
                        material(ResourceManager.lambda_rocket_tex));
        return parts;
    }

    @Override
    public void frame(Context context) {
        updateParts(context.partialTick());
    }

    private void updateParts(float partialTick) {
        boolean nextRocket = blockEntity.erected || blockEntity.erecting;
        boolean changed = !initialized || nextRocket != rocket || blockEntity.erected != fixed;
        for (int i = 0; i < positions.length; i++) {
            float value = blockEntity.getInterpPos(i, partialTick);
            if (Float.compare(value, positions[i]) != 0) changed = true;
            positions[i] = value;
        }
        if (!changed) return;
        initialized = true;
        rocket = nextRocket;
        fixed = blockEntity.erected;
        poses.update(
                Facing.yaw(blockEntity.getBlockState().getValue(MultiblockCoreBlock.FACING), 90),
                positions,
                fixed);
        for (int i = 0; i < 3; i++) lightBounds[i] = Double.POSITIVE_INFINITY;
        for (int i = 3; i < 6; i++) lightBounds[i] = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < instances.length; i++) {
            boolean visible = i != LaunchpadLambdaPoses.ROCKET || rocket;
            instances[i].setVisible(visible);
            if (!visible) continue;
            var plane = poses.planes[i];
            worldPose
                    .translation(visualPos.getX(), visualPos.getY(), visualPos.getZ())
                    .mul(poses.poses[i]);
            instances[i].setTransform(worldPose).light(0);
            instances[i].setSlide(0F, 0F, 0F).setPlane(plane.x(), plane.y(), plane.z(), plane.w());
            instances[i].setChanged();
            LightBounds.includeLightBounds(lightBounds, PARTS[i].model(), poses.poses[i], pos);
        }
        lastLightBounds = LightBounds.sections(lightSections, lightBounds, lastLightBounds);
    }

    @Override
    protected AABB getRenderBoundingBox() {
        return new AABB(
                pos.getX() - 7,
                pos.getY(),
                pos.getZ() - 7,
                pos.getX() + 8,
                pos.getY() + 30,
                pos.getZ() + 8);
    }

    @Override
    public void collectCrumblingInstances(Consumer<Instance> consumer) {
        for (int i = 0; i < instances.length; i++) {
            if (i != LaunchpadLambdaPoses.ROCKET || rocket) consumer.accept(instances[i]);
        }
    }

    @Override
    protected void _delete() {
        for (ClipTransformedInstance instance : instances) instance.delete();
    }
}
