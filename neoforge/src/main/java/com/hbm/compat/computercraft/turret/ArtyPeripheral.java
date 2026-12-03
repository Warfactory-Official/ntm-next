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

package com.hbm.compat.computercraft.turret;

import com.hbm.blockentity.turret.TurretArtyBlockEntity;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import net.minecraft.world.phys.Vec3;

public final class ArtyPeripheral extends ArtilleryPeripheral<TurretArtyBlockEntity> {

    public ArtyPeripheral(TurretArtyBlockEntity machine) {
        super(machine);
    }

    @LuaFunction(mainThread = true)
    public Object[] addCoords(double x, double y, double z) throws LuaException {
        TurretArtyBlockEntity machine = machine();
        machine.hbm$syncSet$TurretArtyBlockEntity$mode(TurretArtyBlockEntity.MODE_MANUAL);
        machine.markChanged();
        if (distance(machine.getBlockPos(), x, y, z) >= machine.getDetectorRange())
            return new Object[] {false};
        machine.addQueuedTarget(new Vec3(x, y, z));
        return new Object[] {true};
    }
}
