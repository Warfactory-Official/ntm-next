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

import com.hbm.blockentity.machine.TurbineGasBlockEntity;
import com.hbm.compat.computercraft.BlockEntityPeripheral;
import com.hbm.inventory.fluid.NTMFluids;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;

public final class GasTurbineGeneratorPeripheral
        extends BlockEntityPeripheral<TurbineGasBlockEntity> {

    private static final int OFFLINE = 0;
    private static final int STARTING = -1;
    private static final int ONLINE = 1;
    private static final int SLIDER_STEPS = 60;

    public GasTurbineGeneratorPeripheral(TurbineGasBlockEntity machine) {
        super(machine, "ntm_gas_turbine");
    }

    private static Object[] tanks(TurbineGasBlockEntity machine, Object[] out, int at) {
        for (var i = 0; i < 4; i++) {
            out[at + 2 * i] = machine.tanks[i].getFill();
            out[at + 2 * i + 1] = machine.tanks[i].getMaxFill();
        }
        return out;
    }

    @LuaFunction
    public Object[] getFluid() throws LuaException {
        return tanks(target(), new Object[8], 0);
    }

    @LuaFunction("getType")
    public Object[] fuelName() throws LuaException {
        return new Object[] {NTMFluids.legacyName(target().tanks[0].getTankType())};
    }

    @LuaFunction
    public Object[] getPower() throws LuaException {
        return new Object[] {target().power};
    }

    @LuaFunction
    public Object[] getThrottle() throws LuaException {
        return new Object[] {target().throttle};
    }

    @LuaFunction
    public Object[] getState() throws LuaException {
        return new Object[] {target().state};
    }

    @LuaFunction
    public Object[] getAuto() throws LuaException {
        return new Object[] {target().autoMode};
    }

    @LuaFunction(mainThread = true)
    public Object[] setThrottle(int percent) throws LuaException {
        if (percent < 0 || percent > 100) return new Object[] {null, "Input out of range."};
        var slider = percent * SLIDER_STEPS / 100;
        var machine = machine();
        if (machine.powerSliderPos != slider) {
            machine.hbm$syncSet$TurbineGasBlockEntity$powerSliderPos(slider);
            machine.setChanged();
        }
        return new Object[] {true};
    }

    @LuaFunction(mainThread = true)
    public void setAuto(boolean on) throws LuaException {
        var machine = machine();
        if (machine.autoMode == on) return;
        machine.hbm$syncSet$TurbineGasBlockEntity$autoMode(on);
        machine.setChanged();
    }

    @LuaFunction(mainThread = true)
    public void start() throws LuaException {
        transition(OFFLINE, STARTING);
    }

    @LuaFunction(mainThread = true)
    public void stop() throws LuaException {
        transition(ONLINE, OFFLINE);
    }

    private void transition(int from, int to) throws LuaException {
        var machine = machine();
        if (machine.state != from) return;
        machine.hbm$syncSet$TurbineGasBlockEntity$state(to);
        machine.setChanged();
    }

    @LuaFunction
    public Object[] getInfo() throws LuaException {
        var machine = target();
        var out = new Object[10];
        out[0] = machine.throttle;
        out[1] = machine.state;
        return tanks(machine, out, 2);
    }
}
