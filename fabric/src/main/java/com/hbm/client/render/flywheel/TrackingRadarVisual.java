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

import com.hbm.blockentity.machine.TrackingRadarBlockEntity;
import com.hbm.main.ResourceManager;
import dev.engine_room.flywheel.api.instance.Instance;
import dev.engine_room.flywheel.api.visual.ShaderLightVisual;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.instance.InstanceTypes;
import dev.engine_room.flywheel.lib.instance.TransformedInstance;
import dev.engine_room.flywheel.lib.visual.AbstractBoundedBlockEntityVisual;
import dev.engine_room.flywheel.lib.visual.CulledDynamicVisual;
import java.util.function.Consumer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

public final class TrackingRadarVisual
        extends AbstractBoundedBlockEntityVisual<TrackingRadarBlockEntity>
        implements ShaderLightVisual, CulledDynamicVisual {

    private static final MeshPart MOUNT =
            MeshPart.obj(
                    ResourceManager.tracking_radar
                            .groups[ResourceManager.tracking_radar.partId("Mount")],
                    ResourceManager.tracking_radar.smoothing(),
                    MeshPart.litCutout(ResourceManager.tracking_radar_tex));
    private static final MeshPart DISH =
            MeshPart.obj(
                    ResourceManager.tracking_radar
                            .groups[ResourceManager.tracking_radar.partId("Dish")],
                    ResourceManager.tracking_radar.smoothing(),
                    MeshPart.litCutout(ResourceManager.tracking_radar_tex));

    private final TransformedInstance mount;
    private final TransformedInstance dish;
    private final Matrix4f basePose =
            new Matrix4f().translation(.5F, 0F, .5F).rotateY(90F * Mth.DEG_TO_RAD);
    private final Matrix4f mountPose = new Matrix4f();
    private final Matrix4f dishPose = new Matrix4f();
    private final Matrix4f worldPose = new Matrix4f();
    private final double[] lightBoundsAccumulator = new double[6];
    private final AABB originBounds;
    private @Nullable AABB lastLightBounds;
    private float lastRotation = Float.NaN;
    private float lastLift = Float.NaN;

    public TrackingRadarVisual(
            VisualizationContext context, TrackingRadarBlockEntity blockEntity, float partialTick) {
        super(context, blockEntity, partialTick);
        originBounds =
                new AABB(pos.getX(), pos.getY(), pos.getZ(), pos.getX(), pos.getY(), pos.getZ());
        mount =
                instancerProvider()
                        .instancer(InstanceTypes.TRANSFORMED, MOUNT.model())
                        .createInstance();
        dish =
                instancerProvider()
                        .instancer(InstanceTypes.TRANSFORMED, DISH.model())
                        .createInstance();
        updateMovingParts(partialTick);
    }

    @Override
    public void frame(Context context) {
        updateMovingParts(context.partialTick());
    }

    private void updateMovingParts(float partialTick) {
        var rotation = blockEntity.rotation(partialTick);
        var lift = blockEntity.lift(partialTick);
        if (rotation == lastRotation && lift == lastLift && lastLightBounds != null) return;
        lastRotation = rotation;
        lastLift = lift;

        mountPose.set(basePose).rotateY(rotation * Mth.DEG_TO_RAD);
        dishPose.set(mountPose)
                .translate(0F, 9.375F, 0F)
                .rotateX((lift + 90F) * Mth.DEG_TO_RAD)
                .translate(0F, -9.375F, 0F);
        worldPose.translation(visualPos.getX(), visualPos.getY(), visualPos.getZ()).mul(mountPose);
        mount.setTransform(worldPose).light(0).setChanged();
        worldPose.translation(visualPos.getX(), visualPos.getY(), visualPos.getZ()).mul(dishPose);
        dish.setTransform(worldPose).light(0).setChanged();

        LightBounds.resetBounds(lightBoundsAccumulator, originBounds);
        LightBounds.includeLightBounds(lightBoundsAccumulator, MOUNT.model(), mountPose, pos);
        LightBounds.includeLightBounds(lightBoundsAccumulator, DISH.model(), dishPose, pos);
        lastLightBounds =
                LightBounds.sections(lightSections, lightBoundsAccumulator, lastLightBounds);
    }

    @Override
    protected AABB getRenderBoundingBox() {
        return new AABB(
                pos.getX() - 5,
                pos.getY(),
                pos.getZ() - 5,
                pos.getX() + 6,
                pos.getY() + 16,
                pos.getZ() + 6);
    }

    @Override
    public void collectCrumblingInstances(Consumer<Instance> consumer) {
        consumer.accept(mount);
        consumer.accept(dish);
    }

    @Override
    protected void _delete() {
        mount.delete();
        dish.delete();
    }
}
