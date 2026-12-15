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
import dan200.computercraft.api.upgrades.UpgradeType;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStackTemplate;
import org.jspecify.annotations.Nullable;

public final class RttyTurtleUpgrade extends AbstractTurtleUpgrade implements RttyCardUpgrade {
    public RttyTurtleUpgrade(ItemStackTemplate stack) {
        super(TurtleUpgradeType.PERIPHERAL, "item.hbm.rtty_card", stack);
    }

    @Override
    public UpgradeType<? extends ITurtleUpgrade> getType() {
        return RttyUpgrades.TURTLE.get();
    }

    @Override
    public @Nullable IPeripheral createPeripheral(ITurtleAccess turtle, TurtleSide side) {
        if (!(turtle.getLevel() instanceof ServerLevel)) return null;
        DataComponentPatch old = turtle.getUpgradeData(side);
        DataComponentPatch data = RttyUpgradeData.ensure(old);
        if (data != old) turtle.setUpgradeData(side, data);
        UUID address = RttyUpgradeData.state(data).address();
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
                        return RttyUpgradeData.state(turtle.getUpgradeData(side)).bindings();
                    }

                    @Override
                    public void bindings(List<String> channels) {
                        DataComponentPatch current = turtle.getUpgradeData(side);
                        turtle.setUpgradeData(
                                side,
                                RttyUpgradeData.withState(
                                        current,
                                        RttyUpgradeData.state(current).withBindings(channels)));
                    }
                },
                turtle,
                side,
                address);
    }

    @Override
    public void update(ITurtleAccess turtle, TurtleSide side) {
        if (turtle.getPeripheral(side) instanceof RttyCardPeripheral peripheral)
            peripheral.rttyAccess().tick();
    }
}
