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
import dan200.computercraft.api.pocket.AbstractPocketUpgrade;
import dan200.computercraft.api.pocket.IPocketAccess;
import dan200.computercraft.api.pocket.IPocketUpgrade;
import dan200.computercraft.api.upgrades.UpgradeType;
import java.util.List;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStackTemplate;
import org.jspecify.annotations.Nullable;

public final class RttyPocketUpgrade extends AbstractPocketUpgrade implements RttyCardUpgrade {
    public RttyPocketUpgrade(ItemStackTemplate stack) {
        super("item.hbm.rtty_card", stack);
    }

    @Override
    public UpgradeType<? extends IPocketUpgrade> getType() {
        return RttyUpgrades.POCKET.get();
    }

    @Override
    public IPeripheral createPeripheral(IPocketAccess access) {
        ensureData(access);
        return new RttyCardPeripheral(
                new RttyHost() {
                    @Override
                    public @Nullable ServerLevel level() {
                        return access.isActive() ? access.getLevel() : null;
                    }

                    @Override
                    public List<String> bindings() {
                        return RttyUpgradeData.state(access.getUpgradeData()).bindings();
                    }

                    @Override
                    public void bindings(List<String> channels) {
                        DataComponentPatch current = access.getUpgradeData();
                        access.setUpgradeData(
                                RttyUpgradeData.withState(
                                        current,
                                        RttyUpgradeData.state(current).withBindings(channels)));
                    }
                },
                access);
    }

    @Override
    public void update(IPocketAccess access, @Nullable IPeripheral peripheral) {
        if (peripheral instanceof RttyCardPeripheral card) {
            ensureData(access);
            card.rttyAccess().tick();
        }
    }

    private static void ensureData(IPocketAccess access) {
        if (!access.isActive()) return;
        DataComponentPatch old = access.getUpgradeData();
        DataComponentPatch data = RttyUpgradeData.ensure(old);
        if (data != old) access.setUpgradeData(data);
    }
}
