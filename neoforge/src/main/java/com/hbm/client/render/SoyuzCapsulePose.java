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

import net.minecraft.util.Mth;
import org.joml.Matrix4f;

public final class SoyuzCapsulePose {

    private SoyuzCapsulePose() {}

    public static double phase(long worldTime, float partialTick) {
        return (worldTime * 0.05D) % (Math.PI * 2D) + partialTick * 0.05D;
    }

    public static void apply(Matrix4f pose, long worldTime, float partialTick) {
        double time = phase(worldTime, partialTick);
        pose.translate(0F, 7F, 0F);
        pose.rotateZ((float) (Math.sin(time) * 5D) * Mth.DEG_TO_RAD);
        pose.rotateX((float) (Math.sin(time + Math.PI * 0.5D) * 5D) * Mth.DEG_TO_RAD);
        pose.translate(0F, -7F, 0F);
    }
}
