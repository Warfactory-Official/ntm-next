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

package com.hbm.compat.computercraft.rtty;

import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.api.turtle.AbstractTurtleUpgrade;
import dan200.computercraft.api.turtle.ITurtleAccess;
import dan200.computercraft.api.turtle.ITurtleUpgrade;
import dan200.computercraft.api.turtle.TurtleSide;
import dan200.computercraft.api.turtle.TurtleUpgradeType;
import dan200.computercraft.api.upgrades.MutableUpgradeHandle;
import dan200.computercraft.api.upgrades.UpgradeType;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.crafting.Ingredient;
import org.jspecify.annotations.Nullable;

public final class RttyTurtleUpgrade extends AbstractTurtleUpgrade {
    public RttyTurtleUpgrade(Ingredient card) {
        super(TurtleUpgradeType.PERIPHERAL, "item.hbm.rtty_card", card);
    }

    @Override
    public UpgradeType<? extends ITurtleUpgrade> getType() {
        return RttyUpgrades.TURTLE.get();
    }

    @Override
    public @Nullable IPeripheral createPeripheral(ITurtleAccess turtle, TurtleSide side) {
        if (!(turtle.getLevel() instanceof ServerLevel)) return null;
        MutableUpgradeHandle<ITurtleUpgrade> handle = turtle.getUpgrade(side);
        UUID address = RttyUpgradeData.state(handle).address();
        return new RttyCardPeripheral(
                new RttyHost() {
                    @Override
                    public @Nullable ServerLevel level() {
                        return !turtle.isRemoved() && turtle.getLevel() instanceof ServerLevel level
                                ? level
                                : null;
                    }

                    @Override
                    public List<String> bindings() {
                        return RttyUpgradeData.state(handle).bindings();
                    }

                    @Override
                    public void bindings(List<String> channels) {
                        RttyUpgradeData.bindings(handle, channels);
                    }
                },
                turtle,
                side,
                address);
    }

    @Override
    public void update(
            ITurtleAccess turtle, TurtleSide side, MutableUpgradeHandle<ITurtleUpgrade> handle) {
        if (turtle.getPeripheral(side) instanceof RttyCardPeripheral peripheral)
            peripheral.rttyAccess().tick();
    }
}
