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

import com.hbm.blockentity.network.BlockEntityFlowControlPump;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.client.model.FlowControlPumpModel;
import com.hbm.main.ResourceManager;
import com.hbm.render.loader.HFRWavefrontObject;
import com.hbm.util.Facing;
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

public final class FlowControlPumpVisual
        extends AbstractBoundedBlockEntityVisual<BlockEntityFlowControlPump>
        implements ShaderLightVisual, CulledDynamicVisual {

    private static final HFRWavefrontObject MODEL = ResourceManager.flow_control_pump;
    private static final MeshPart ROTOR =
            MeshPart.obj(
                    MODEL.groups[MODEL.partId(FlowControlPumpModel.ROTOR)],
                    MODEL.smoothing(),
                    MeshPart.litCutout(ResourceManager.flow_control_pump_tex));

    private final TransformedInstance rotor;
    private final Matrix4f basePose = new Matrix4f();
    private final Matrix4f pose = new Matrix4f();
    private float lastRotor = Float.NaN;

    public FlowControlPumpVisual(
            VisualizationContext context, BlockEntityFlowControlPump pump, float partialTick) {
        super(context, pump, partialTick);
        basePose.translation(visualPos.getX(), visualPos.getY(), visualPos.getZ())
                .translate(0.5F, 0F, 0.5F)
                .rotateY(
                        Facing.yaw(MultiblockCoreBlock.coreFacing(blockState), 90)
                                * Mth.DEG_TO_RAD);
        rotor =
                instancerProvider()
                        .instancer(InstanceTypes.TRANSFORMED, ROTOR.model())
                        .createInstance();
        updateRotor(partialTick);
    }

    public static void initModels() {}

    @Override
    public void frame(Context context) {
        updateRotor(context.partialTick());
    }

    private void updateRotor(float partialTick) {
        float angle = Mth.lerp(partialTick, blockEntity.prevRotor, blockEntity.rotor);
        if (angle == lastRotor) return;
        pose.set(basePose)
                .translate(0F, 0.5F, 0F)
                .rotateZ(-angle * Mth.DEG_TO_RAD)
                .translate(0F, -0.5F, 0F);
        rotor.setTransform(pose).light(0).setChanged();
        lastRotor = angle;
    }

    @Override
    protected AABB getRenderBoundingBox() {
        return new AABB(
                pos.getX() - 1,
                pos.getY(),
                pos.getZ() - 1,
                pos.getX() + 2,
                pos.getY() + 1,
                pos.getZ() + 2);
    }

    @Override
    public void collectCrumblingInstances(Consumer<Instance> consumer) {
        consumer.accept(rotor);
    }

    @Override
    protected void _delete() {
        rotor.delete();
    }
}
