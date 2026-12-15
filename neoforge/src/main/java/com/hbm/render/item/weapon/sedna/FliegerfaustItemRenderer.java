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

package com.hbm.render.item.weapon.sedna;

import com.hbm.main.ResourceManager;
import com.mojang.math.Axis;

public class FliegerfaustItemRenderer extends AnimatedGunItemRenderer {

    private static final int ROCKETS = 9;

    public FliegerfaustItemRenderer() {
        super(
                GunRenderDefinition.on(Rig.RIG)
                        .shift(0, 0, 0.875)
                        .aim(-2.75F * 0.8F, -2F * 0.8F, -1.5F * 0.8F, -0.9375, -7.75 / 8D, -2.5)
                        .body()
                        .size(1.25)
                        .mesh(ResourceManager.fliegerfaust)
                        .skin(ResourceManager.fliegerfaust_tex)
                        .spin(Axis.ZP, r -> -45 * r.aim())
                        .hinge(0, 0, 1, Axis.XP, Rig.DRAW)
                        .hinge(0, -6, -1, Axis.XP, Rig.LOAD)
                        .slideZ(Rig.KICK)
                        .part("Launcher")
                        .group(
                                drum -> {
                                    drum.shift(0, 0, 2)
                                            .move(Rig.DRUM)
                                            .hinge(0, 0, -8.5, Axis.XP, Rig.DRUM_TURN)
                                            .part("Drum");
                                    for (int i = 1; i <= ROCKETS; i++) {
                                        int rocket = i;
                                        drum.when(
                                                r -> rocket <= loadedRockets(r),
                                                loaded -> loaded.part("Rocket" + rocket));
                                    }
                                })
                        .group(
                                flash ->
                                        flash.shift(0, 0, 8)
                                                .turn(Axis.YP, 90)
                                                .roll(90)
                                                .size(0.75)
                                                .flash(MuzzleFlash.NORMAL, 75, 5))
                        .build());
    }

    private static int loadedRockets(GunRenderDefinition.Reading r) {
        return r.get(Rig.UNLOADING) > 0
                ? GunRenderDefinition.magazine(r).getAmount(r.stack(), null)
                : ROCKETS;
    }

    private static final class Rig {
        static final GunAnimationChannels RIG = new GunAnimationChannels();
        static final GunAnimationChannels.Scalar DRAW = RIG.x("EQUIP");
        static final GunAnimationChannels.Scalar LOAD = RIG.x("RELOAD");
        static final GunAnimationChannels.Vec3 DRUM = RIG.vec3("DRUM");
        static final GunAnimationChannels.Scalar DRUM_TURN = RIG.x("DRUMROT");
        static final GunAnimationChannels.Scalar KICK = RIG.z("RECOIL");
        static final GunAnimationChannels.Scalar UNLOADING = RIG.x("UNLOADING");

        static {
            RIG.carries("ROCKET");
        }
    }
}
