/*
 * SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
 * SPDX-FileCopyrightText: HbmMods (The Bobcat)
 * SPDX-License-Identifier: LGPL-3.0-only
 *
 * Copyright (C) 2026 movblock. All rights reserved.
 * Copyright (C) HbmMods (The Bobcat). All rights reserved.
 * DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS FILE HEADER.
 *
 * This code is free software; you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License version 3 only,
 * as published by the Free Software Foundation.
 * This code is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU Lesser General Public
 * License for more details.
 * 
 * You should have received a copy of the GNU Lesser General Public License
 * along with this code. If not, see <https://www.gnu.org/licenses/>.
 *
 * Under GPLv3 §7(c) and §7(e), these additional terms apply to LGPL-covered
 * material authored by movblock:
 *
 * - the license grants no rights to the name "NTM NEXT";
 * - a modified version must not be named NTM NEXT or presented as the
 *   official release, and must be marked as different from it.
 *
 * Accurately identifying a work as derived from NTM NEXT does not violate
 * these additional terms, provided it is clearly distinguished from the
 * official release and does not imply endorsement. Ports are encouraged to
 * acknowledge NTM NEXT as their upstream project and provide a link to it.
 */

package com.hbm.client.render;

import com.hbm.entity.mob.MassEntity.FragmentType;
import com.hbm.entity.mob.MassEntity;
import com.hbm.main.ResourceManager;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.engine_room.flywheel.api.visualization.ConcurrentRenderStateExtraction;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import org.joml.Quaternionfc;

public class MassRenderer extends EntityRenderer<MassEntity, MassRenderer.State>
        implements ConcurrentRenderStateExtraction {

    public static final float FRAGMENT_SCALE = 0.75F;
    public static final float CENTRE = 1.5F;

    private static final RenderType BODY =
            WorldRenderPipeline.oneSidedCutout(ResourceManager.mass_tex);
    private static final int[] PARTS = new int[FragmentType.VALUES.length];

    static {
        for (FragmentType type : FragmentType.VALUES)
            PARTS[type.ordinal()] = ResourceManager.mass.partId(type.part);
    }

    public MassRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(MassEntity entity, State state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        MassEntity.Fragment[] fragments = entity.fragments();
        if (state.part.length != fragments.length) state.allocate(fragments.length);
        for (int i = 0; i < fragments.length; i++) {
            MassEntity.Fragment fragment = fragments[i];
            int at = i * 6;
            state.part[i] = PARTS[fragment.type.ordinal()];
            state.pose[at] = (float) Mth.lerp(partialTicks, fragment.prevX, fragment.x);
            state.pose[at + 1] = (float) Mth.lerp(partialTicks, fragment.prevY, fragment.y);
            state.pose[at + 2] = (float) Mth.lerp(partialTicks, fragment.prevZ, fragment.z);
            state.pose[at + 3] = (float) Mth.lerp(partialTicks, fragment.prevPitch, fragment.pitch);
            state.pose[at + 4] = (float) Mth.lerp(partialTicks, fragment.prevYaw, fragment.yaw);
            state.pose[at + 5] = (float) Mth.lerp(partialTicks, fragment.prevRoll, fragment.roll);
        }
    }

    @Override
    public void submit(
            State state,
            PoseStack poseStack,
            SubmitNodeCollector collector,
            CameraRenderState camera) {
        int light = state.lightCoords;
        poseStack.pushPose();
        poseStack.translate(0F, CENTRE, 0F);
        for (int i = 0; i < state.part.length; i++) {
            int at = i * 6;
            int part = state.part[i];
            poseStack.pushPose();
            poseStack.translate(state.pose[at], state.pose[at + 1], state.pose[at + 2]);
            poseStack.mulPose((Quaternionfc) Axis.ZP.rotationDegrees(state.pose[at + 3]));
            poseStack.mulPose((Quaternionfc) Axis.YP.rotationDegrees(state.pose[at + 4]));
            poseStack.mulPose((Quaternionfc) Axis.XP.rotationDegrees(state.pose[at + 5]));
            poseStack.scale(FRAGMENT_SCALE, FRAGMENT_SCALE, FRAGMENT_SCALE);
            collector.submitCustomGeometry(
                    poseStack,
                    BODY,
                    (pose, buffer) ->
                            ResourceManager.mass.renderPart(pose, buffer, light, -1, part));
            poseStack.popPose();
        }
        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }

    public static final class State extends EntityRenderState {
        int[] part = new int[0];
        float[] pose = new float[0];

        void allocate(int count) {
            part = new int[count];
            pose = new float[count * 6];
        }
    }
}
