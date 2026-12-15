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

import com.hbm.blockentity.machine.BlockEntityLaunchpadLambda;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class LaunchpadLambdaPoses {

    public static final String[] PARTS = {
        "DoorLeft", "DoorRight", "Erector", "Rotor",
        "PivotUpper1", "ClampUpper1", "PivotLower1", "ClampLower1",
        "PivotUpper2", "ClampUpper2", "PivotLower2", "ClampLower2"
    };
    public static final int ROCKET = PARTS.length;
    public final Matrix4f[] poses = new Matrix4f[PARTS.length + 1];
    public final Vector4f[] planes = new Vector4f[poses.length];
    private final Matrix4f base = new Matrix4f();
    private final Matrix4f rotorPose = new Matrix4f();

    public LaunchpadLambdaPoses() {
        for (int i = 0; i < poses.length; i++) {
            poses[i] = new Matrix4f();
            planes[i] = new Vector4f();
        }
    }

    public void update(float yaw, float[] positions, boolean fixed) {
        float doors = positions[BlockEntityLaunchpadLambda.INDEX_DOORS];
        float erector = positions[BlockEntityLaunchpadLambda.INDEX_ERECTOR] - 25F;
        float rotor = positions[BlockEntityLaunchpadLambda.INDEX_ROTOR];
        float clamps = positions[BlockEntityLaunchpadLambda.INDEX_CLAMPS];
        float pistons = positions[BlockEntityLaunchpadLambda.INDEX_PISTONS];
        base.translation(0.5F, 0F, 0.5F).rotateY(yaw * Mth.DEG_TO_RAD);
        poses[0].set(base).translate(0F, 0F, doors);
        planes[0].set(0F, 0F, 1F, 6F - doors);
        poses[1].set(base).translate(0F, 0F, -doors);
        planes[1].set(0F, 0F, -1F, 6F - doors);
        poses[2].set(base).translate(0F, erector, 0F);
        rotorPose
                .set(poses[2])
                .translate(0F, 13.25F, 0F)
                .rotateX(rotor * Mth.DEG_TO_RAD)
                .translate(0F, -13.25F, 0F);
        poses[3].set(rotorPose);
        pivot(4, 3.5F, 19.75F, -clamps, pistons);
        pivot(6, 3.5F, 6.75F, clamps, pistons);
        pivot(8, -3.5F, 19.75F, clamps, -pistons);
        pivot(10, -3.5F, 6.75F, -clamps, -pistons);
        for (int i = 2; i < PARTS.length; i++) clip(planes[i], poses[i]);
        poses[ROCKET]
                .set(fixed ? base : rotorPose)
                .translate(0F, 2F, 0F)
                .rotateY(-yaw * Mth.DEG_TO_RAD);
        if (fixed) planes[ROCKET].zero();
        else clip(planes[ROCKET], poses[ROCKET]);
    }

    private void pivot(int index, float x, float y, float degrees, float slide) {
        poses[index]
                .set(rotorPose)
                .translate(x, y, 0F)
                .rotateZ(degrees * Mth.DEG_TO_RAD)
                .translate(-x, -y, 0F);
        poses[index + 1].set(poses[index]).translate(slide, 0F, 0F);
    }

    private static void clip(Vector4f plane, Matrix4f pose) {
        plane.set(-pose.m01(), -pose.m11(), -pose.m21(), pose.m31() - 0.25F);
    }
}
