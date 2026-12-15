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

package com.hbm.client;

import com.hbm.entity.missile.EntityRocketLambda;
import net.minecraft.client.Minecraft;

public final class LambdaRocketEffects {

    private LambdaRocketEffects() {}

    public static void tick(EntityRocketLambda rocket) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        var random = rocket.level().getRandom();
        if (player.distanceToSqr(rocket.getX(), rocket.getY() + 1D, rocket.getZ()) <= 350D * 350D) {
            ClientEffects.spawnRocketFlame(
                    rocket.level(),
                    rocket.getX(),
                    rocket.getY() + 1D,
                    rocket.getZ(),
                    1.5F,
                    0D,
                    -1D + random.nextDouble() * 0.25D,
                    0D,
                    300 + random.nextInt(50));
        }
        if (rocket.tickCount % 10 == 0) {
            double radians = (45D * random.nextInt(8) / 180D) * Math.PI;
            double x = Math.cos(radians);
            double z = -Math.sin(radians);
            double posX = rocket.getX() - x * 0.5D;
            double posZ = rocket.getZ() - z * 0.5D;
            int maxAge = 60 + random.nextInt(20);
            if (player.distanceToSqr(posX, rocket.getY(), posZ) <= 350D * 350D) {
                ClientEffects.spawnRocketFlame(
                        rocket.level(),
                        posX,
                        rocket.getY(),
                        posZ,
                        1F,
                        x,
                        rocket.getDeltaMovement().y - 0.5D,
                        z,
                        maxAge);
            }
        }
    }
}
