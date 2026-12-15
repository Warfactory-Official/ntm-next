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

import com.hbm.items.weapon.sedna.factory.LegoClient;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Quaternionfc;

public final class RocketFlares {

    public static final float[][] NOZZLES = {
        {0F, 0F}, {2.5F, 0F}, {-2.5F, 0F}, {0F, 2.5F}, {0F, -2.5F}
    };

    private RocketFlares() {}

    public static void submit(
            EntityRenderState state,
            PoseStack pose,
            SubmitNodeCollector collector,
            CameraRenderState camera,
            float cameraOffset,
            float scale,
            int nozzles) {
        if (state.ageInTicks < 2F) return;
        double dx = state.x - camera.pos.x;
        double dy = state.y - camera.pos.y;
        double dz = state.z - camera.pos.z;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        pose.pushPose();
        pose.translate(
                (length < 1.0E-4D ? 0D : dx / length) * -cameraOffset,
                (length < 1.0E-4D ? 0D : dy / length) * -cameraOffset,
                (length < 1.0E-4D ? 0D : dz / length) * -cameraOffset);
        for (int i = 0; i < nozzles; i++) {
            pose.pushPose();
            pose.translate(NOZZLES[i][0], 0D, NOZZLES[i][1]);
            pose.scale(scale, scale, scale);
            pose.mulPose((Quaternionfc) camera.orientation);
            LegoClient.renderFlare(
                    pose,
                    collector,
                    LegoClient.flareScale(state.ageInTicks, Math.random()),
                    1F,
                    0.75F,
                    0.5F);
            pose.popPose();
        }
        pose.popPose();
    }
}
