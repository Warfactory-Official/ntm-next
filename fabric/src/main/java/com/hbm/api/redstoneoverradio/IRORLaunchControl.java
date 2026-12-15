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

package com.hbm.api.redstoneoverradio;

import com.hbm.api.block.RadarCommandHandler;
import com.hbm.api.energymk2.EnergyHandler;
import com.hbm.interfaces.TriggerResult;
import com.hbm.inventory.fluid.tank.FluidTankAccess;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import static com.hbm.api.redstoneoverradio.RadioCommandParser.*;

public interface IRORLaunchControl
        extends RadioControlHandler,
                RadioValueProvider,
                RadarCommandHandler,
                EnergyHandler,
                FluidTankAccess {
    Level getLevel();

    boolean launchReady();

    TriggerResult launchDesignated();

    String radioStatusKey();

    String radioStatusValue();

    default boolean parseRadioWhenUnready() {
        return false;
    }

    @Override
    default String[] getFunctionInfo() {
        boolean state = "state".equals(radioStatusKey());
        return new String[] {
            VAL + (state ? "state" : "power"),
            VAL + (state ? "power" : "solid"),
            VAL + "fuel",
            VAL + "oxidizer",
            VAL + "canlaunch",
            FUN + "launch",
            FUN + "launch" + NAME_SEP + "entity",
            FUN + "launch" + NAME_SEP + "x" + PARAM_SEP + "z"
        };
    }

    @Override
    default @Nullable String getRadioValue(String key) {
        if ((VAL + radioStatusKey()).equals(key)) return radioStatusValue();
        return switch (key) {
            case VAL + "power" -> Long.toString(getPower());
            case VAL + "fuel" -> Integer.toString(tank(0).getFill());
            case VAL + "oxidizer" -> Integer.toString(tank(1).getFill());
            case VAL + "canlaunch" -> launchReady() ? "1" : "0";
            default -> null;
        };
    }

    @Override
    default void runRadioFunction(String key, String[] params) {
        if (!(FUN + "launch").equals(key) || !parseRadioWhenUnready() && !launchReady()) return;
        switch (params.length) {
            case 0 -> launchDesignated();
            case 1 -> {
                var entity = getLevel().getEntity(intParam(params[0]));
                if (entity != null && entity.isAlive()) strike(entity);
            }
            case 2 -> strikeAt(intParam(params[0]), 0, intParam(params[1]));
        }
    }
}
