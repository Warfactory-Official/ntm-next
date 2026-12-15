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

import com.hbm.blockentity.machine.BlockEntityLaunchpadLambda;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.main.ResourceManager;
import com.hbm.util.Facing;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.engine_room.flywheel.api.visualization.ConcurrentRenderStateExtraction;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class RenderLaunchpadLambda
        implements BlockEntityRenderer<BlockEntityLaunchpadLambda, RenderLaunchpadLambda.State>,
                ConcurrentRenderStateExtraction {

    private static final int[] PARTS = parts();
    private static final int ROCKET = ResourceManager.lambda_rocket.partId("Circle");

    private static int[] parts() {
        int[] parts = new int[LaunchpadLambdaPoses.PARTS.length];
        for (int i = 0; i < parts.length; i++) {
            parts[i] = ResourceManager.launchpad_lambda.partId(LaunchpadLambdaPoses.PARTS[i]);
        }
        return parts;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 256;
    }

    @Override
    public AABB getRenderBoundingBox(BlockEntityLaunchpadLambda pad) {
        var pos = pad.getBlockPos();
        return new AABB(
                pos.getX() - 7,
                pos.getY(),
                pos.getZ() - 7,
                pos.getX() + 8,
                pos.getY() + 30,
                pos.getZ() + 8);
    }

    @Override
    public void extractRenderState(
            BlockEntityLaunchpadLambda pad,
            State state,
            float partialTick,
            Vec3 camera,
            ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(
                pad, state, partialTick, camera, breakProgress);
        for (int i = 0; i < state.positions.length; i++)
            state.positions[i] = pad.getInterpPos(i, partialTick);
        state.fixed = pad.erected;
        state.rocket = pad.erected || pad.erecting;
        state.parts.update(
                Facing.yaw(pad.getBlockState().getValue(MultiblockCoreBlock.FACING), 90),
                state.positions,
                state.fixed);
        for (int i = 0; i < state.nativePlanes.length; i++) {
            var plane = state.parts.planes[i];
            float[] target = state.nativePlanes[i][0];
            target[0] = -plane.x();
            target[1] = -plane.y();
            target[2] = -plane.z();
            target[3] = -plane.w();
        }
    }

    @Override
    public void submit(
            State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.rocket && state.fixed) rocket(state, pose, collector);
        for (int i = 0; i < PARTS.length; i++) {
            pose.pushPose();
            pose.mulPose(state.parts.poses[i]);
            int part = PARTS[i];
            float[][] planes = state.nativePlanes[i];
            collector.submitCustomGeometry(
                    pose,
                    RenderTypes.entityCutoutCull(ResourceManager.launchpad_lambda_tex),
                    (p, buffer) ->
                            ResourceManager.launchpad_lambda.renderPartClipped(
                                    p, buffer, state.lightCoords, -1, part, planes));
            pose.popPose();
        }
        if (state.rocket && !state.fixed) rocket(state, pose, collector);
    }

    private static void rocket(State state, PoseStack pose, SubmitNodeCollector collector) {
        pose.pushPose();
        pose.mulPose(state.parts.poses[LaunchpadLambdaPoses.ROCKET]);
        collector.submitCustomGeometry(
                pose,
                RenderTypes.entityCutoutCull(ResourceManager.lambda_rocket_tex),
                (p, buffer) ->
                        ResourceManager.lambda_rocket.renderPartClipped(
                                p,
                                buffer,
                                state.lightCoords,
                                -1,
                                ROCKET,
                                state.nativePlanes[LaunchpadLambdaPoses.ROCKET]));
        pose.popPose();
    }

    public static final class State extends BlockEntityRenderState {
        final float[] positions = new float[5];
        final LaunchpadLambdaPoses parts = new LaunchpadLambdaPoses();
        final float[][][] nativePlanes = new float[LaunchpadLambdaPoses.PARTS.length + 1][1][4];
        boolean rocket;
        boolean fixed;
    }
}
