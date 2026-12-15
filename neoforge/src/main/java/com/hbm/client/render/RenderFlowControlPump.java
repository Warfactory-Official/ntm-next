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

package com.hbm.client.render;

import com.hbm.blockentity.network.BlockEntityFlowControlPump;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.client.model.FlowControlPumpModel;
import com.hbm.main.ResourceManager;
import com.hbm.render.loader.HFRWavefrontObject;
import com.hbm.util.Facing;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.engine_room.flywheel.api.visualization.ConcurrentRenderStateExtraction;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionfc;
import org.jspecify.annotations.Nullable;

public final class RenderFlowControlPump
        implements BlockEntityRenderer<BlockEntityFlowControlPump, RenderFlowControlPump.State>,
                ConcurrentRenderStateExtraction {

    private static final HFRWavefrontObject MODEL = ResourceManager.flow_control_pump;
    private static final int ROTOR = MODEL.partId(FlowControlPumpModel.ROTOR);
    private final RenderType renderType =
            RenderTypes.entityCutoutCull(ResourceManager.flow_control_pump_tex);

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @Override
    public AABB getRenderBoundingBox(BlockEntityFlowControlPump pump) {
        BlockPos pos = pump.getBlockPos();
        return new AABB(
                pos.getX() - 1,
                pos.getY(),
                pos.getZ() - 1,
                pos.getX() + 2,
                pos.getY() + 1,
                pos.getZ() + 2);
    }

    @Override
    public int getViewDistance() {
        return 256;
    }

    @Override
    public void extractRenderState(
            BlockEntityFlowControlPump pump,
            State state,
            float partialTick,
            Vec3 cameraPosition,
            ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(
                pump, state, partialTick, cameraPosition, breakProgress);
        state.yaw = Facing.yaw(MultiblockCoreBlock.coreFacing(pump.getBlockState()), 90);
        state.rotor = Mth.lerp(partialTick, pump.prevRotor, pump.rotor);
    }

    @Override
    public void submit(
            State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        pose.pushPose();
        pose.translate(0.5D, 0D, 0.5D);
        pose.mulPose((Quaternionfc) Axis.YP.rotationDegrees(state.yaw));
        pose.translate(0D, 0.5D, 0D);
        pose.mulPose((Quaternionfc) Axis.ZN.rotationDegrees(state.rotor));
        pose.translate(0D, -0.5D, 0D);
        collector.submitCustomGeometry(
                pose,
                renderType,
                (partPose, vertices) ->
                        MODEL.renderPart(partPose, vertices, state.lightCoords, -1, ROTOR));
        pose.popPose();
    }

    public static final class State extends BlockEntityRenderState {
        public float yaw;
        public float rotor;
    }
}
