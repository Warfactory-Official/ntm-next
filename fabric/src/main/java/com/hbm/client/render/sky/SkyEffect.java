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
import net.minecraft.client.renderer.SubmitNodeCollector;

public abstract class SkyEffect {
    protected double posX;
    protected double posY;
    protected double posZ;
    protected double prevPosX;
    protected double prevPosY;
    protected double prevPosZ;
    private double motionX;
    private double motionY;
    private double motionZ;
    protected float yaw;
    protected float pitch;
    protected int ticksExisted;
    private boolean expired;

    public SkyEffect withPos(double x, double y, double z) {
        prevPosX = posX = x;
        prevPosY = posY = y;
        prevPosZ = posZ = z;
        return this;
    }

    public SkyEffect withAngleMotion(float yaw, float pitch, double speed) {
        this.yaw = yaw;
        this.pitch = pitch;
        double p = pitch / 180D * Math.PI;
        double y = yaw / 180D * Math.PI;
        double x = -speed * Math.sin(p);
        motionX = x * Math.cos(y);
        motionY = -speed * Math.cos(p);
        motionZ = -x * Math.sin(y);
        return this;
    }

    public void tick() {
        ticksExisted++;
        prevPosX = posX;
        prevPosY = posY;
        prevPosZ = posZ;
        posX += motionX;
        posY += motionY;
        posZ += motionZ;
    }

    public abstract void submit(PoseStack pose, SubmitNodeCollector collector, float interp);

    public final boolean expired() {
        return expired;
    }

    protected final void expire() {
        expired = true;
    }

    protected final double x(float interp) {
        return prevPosX + (posX - prevPosX) * interp;
    }

    protected final double y(float interp) {
        return prevPosY + (posY - prevPosY) * interp;
    }

    protected final double z(float interp) {
        return prevPosZ + (posZ - prevPosZ) * interp;
    }
}
