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

import com.hbm.blockentity.machine.thermal.LeviathanTurbineBlockEntity;
import com.hbm.compat.computercraft.SteamTypes;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;

public final class ChungusPeripheral extends TurbinePeripheral<LeviathanTurbineBlockEntity> {

    public ChungusPeripheral(LeviathanTurbineBlockEntity machine) {
        super(machine);
    }

    @Override
    protected FluidTankNTM input(LeviathanTurbineBlockEntity machine) {
        return machine.tanks[0];
    }

    @Override
    protected FluidTankNTM output(LeviathanTurbineBlockEntity machine) {
        return machine.tanks[1];
    }

    @Override
    protected long power(LeviathanTurbineBlockEntity machine) {
        return machine.powerBuffer;
    }

    @LuaFunction(mainThread = true)
    public Object[] setType(int type) throws LuaException {
        LeviathanTurbineBlockEntity machine = machine();
        machine.tanks[0].setTankType(SteamTypes.fromInt(type));
        machine.markChanged();
        return new Object[] {};
    }

    @LuaFunction
    public Object[] getInfo() throws LuaException {
        var machine = target();
        return new Object[] {
            (int) input(machine).getFill(),
            (int) input(machine).getMaxFill(),
            (int) output(machine).getFill(),
            (int) output(machine).getMaxFill(),
            (int) SteamTypes.toInt(input(machine).getTankType()),
            (long) power(machine)
        };
    }
}
