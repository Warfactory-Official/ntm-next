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

package com.hbm.client.render.sky;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.RandomSource;

public final class SkyEffects {

    private SkyEffects() {}

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel current = mc.level;
        if (current == null || mc.isPaused() || !current.tickRateManager().runsNormally()) return;
        List<SkyEffect> effects =
                ((com.hbm.interfaces.injected.ClientLevelExtension) (current)).hbm$skyEffects();
        effects.removeIf(SkyEffect::expired);
        for (SkyEffect effect : effects) effect.tick();
    }

    public static void submit(ClientLevel current, SubmitNodeCollector collector) {
        List<SkyEffect> effects =
                ((com.hbm.interfaces.injected.ClientLevelExtension) (current)).hbm$skyEffects();
        if (effects.isEmpty()) return;
        float interp = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        PoseStack pose = new PoseStack();
        for (SkyEffect effect : effects) effect.submit(pose, collector, interp);
    }

    public static void asat() {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null) return;
        List<SkyEffect> effects =
                ((com.hbm.interfaces.injected.ClientLevelExtension) (current)).hbm$skyEffects();
        RandomSource random = current.getRandom();
        double x = random.nextGaussian() * 100;
        double z = random.nextGaussian() * 100;
        int fragments = 5 + random.nextInt(10);
        float initAngle = random.nextFloat() * 360;
        for (int i = 0; i < fragments; i++) {
            SkyEffect debris = new SatelliteDebrisEffect(random).withPos(x, 250, z);
            effects.add(
                    debris.withAngleMotion(
                            initAngle + random.nextFloat() * 180,
                            15 + random.nextFloat() * 15,
                            0.1));
        }
        effects.add(new SatelliteExplosionEffect().withPos(x, 250, z));
    }
}
