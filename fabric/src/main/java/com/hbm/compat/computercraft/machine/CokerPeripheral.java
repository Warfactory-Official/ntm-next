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

import com.hbm.blockentity.machine.oil.CokerBlockEntity;
import com.hbm.compat.computercraft.BlockEntityPeripheral;
import com.hbm.inventory.fluid.NTMFluids;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;

public final class CokerPeripheral extends BlockEntityPeripheral<CokerBlockEntity> {

    public CokerPeripheral(CokerBlockEntity machine) {
        super(machine, "ntm_coker");
    }

    @LuaFunction
    public Object[] getTypeStored() throws LuaException {
        var machine = target();
        return new Object[] {
            NTMFluids.legacyName(machine.tanks[0].getTankType()),
            NTMFluids.legacyName(machine.tanks[1].getTankType())
        };
    }

    @LuaFunction
    public Object[] getFluidStored() throws LuaException {
        var machine = target();
        return new Object[] {(int) machine.tanks[0].getFill(), (int) machine.tanks[1].getFill()};
    }

    @LuaFunction
    public Object[] getHeat() throws LuaException {
        return new Object[] {(int) target().heat};
    }

    @LuaFunction
    public Object[] getInfo() throws LuaException {
        var machine = target();
        return new Object[] {
            NTMFluids.legacyName(machine.tanks[0].getTankType()),
            NTMFluids.legacyName(machine.tanks[1].getTankType()),
            (int) machine.tanks[0].getFill(),
            (int) machine.tanks[1].getFill(),
            (int) machine.heat
        };
    }
}
