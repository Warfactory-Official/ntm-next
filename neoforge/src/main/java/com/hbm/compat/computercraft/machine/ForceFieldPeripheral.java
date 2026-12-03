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

package com.hbm.compat.computercraft.machine;

import com.hbm.blockentity.machine.RepulsionFieldBlockEntity;
import com.hbm.compat.computercraft.BlockEntityPeripheral;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;

public final class ForceFieldPeripheral extends BlockEntityPeripheral<RepulsionFieldBlockEntity> {

    public ForceFieldPeripheral(RepulsionFieldBlockEntity machine) {
        super(machine, "ntm_forcefield");
    }

    @LuaFunction
    public Object[] getEnergyInfo() throws LuaException {
        var machine = target();
        return new Object[] {machine.getPower(), machine.getMaxPower()};
    }

    @LuaFunction
    public Object[] getHealth() throws LuaException {
        var machine = target();
        return new Object[] {machine.shieldHealth, machine.shieldCapacity};
    }

    @LuaFunction
    public double getRadius() throws LuaException {
        return target().fieldRadius;
    }

    @LuaFunction
    public int getCooldown() throws LuaException {
        return target().recoveryTicks;
    }

    @LuaFunction
    public int getPowerConsumption() throws LuaException {
        return target().energyPerTick;
    }

    @LuaFunction
    public boolean isOn() throws LuaException {
        return target().requestedOn;
    }

    @LuaFunction
    public boolean isActive() throws LuaException {
        return target().isOperational();
    }

    @LuaFunction(mainThread = true)
    public void setOn(boolean on) throws LuaException {
        machine().setRequestedOn(on);
    }
}
