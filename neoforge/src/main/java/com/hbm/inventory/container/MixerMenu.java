/*
 * SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
 * SPDX-FileCopyrightText: Contributors to Hbm's Nuclear Tech Mod
 * SPDX-License-Identifier: LGPL-3.0-only
 *
 * Copyright (C) 2026 movblock. All rights reserved.
 * Copyright (C) Contributors to Hbm's Nuclear Tech Mod. All rights reserved.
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

package com.hbm.inventory.container;

import com.hbm.blockentity.processing.FluidMixerBlockEntity;
import com.hbm.inventory.slot.SlotFiltered;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public class MixerMenu extends BlockEntityMenu<FluidMixerBlockEntity> {

    private final SyncedData data;

    public MixerMenu(int containerId, Inventory playerInv, FluidMixerBlockEntity be) {
        this(
                containerId,
                playerInv,
                be,
                playerInv.player.level().isClientSide()
                        ? SyncedData.client(FluidMixerBlockEntity.class)
                        : SyncedData.of(be),
                be);
    }

    private MixerMenu(
            int containerId,
            Inventory playerInv,
            Container container,
            SyncedData data,
            FluidMixerBlockEntity be) {
        super(ModMenus.MACHINE_MIXER.get(), containerId, be, container);
        checkContainerSize(container, FluidMixerBlockEntity.SLOT_COUNT);
        this.data = data;

        addSlot(SlotFiltered.gated(container, FluidMixerBlockEntity.SLOT_BATTERY, 12, 72));
        addSlot(SlotFiltered.gated(container, FluidMixerBlockEntity.SLOT_ITEM_INPUT, 52, 72));
        addSlot(SlotFiltered.gated(container, FluidMixerBlockEntity.SLOT_FLUID_ID, 126, 72));
        addSlot(SlotFiltered.gated(container, FluidMixerBlockEntity.SLOT_UPGRADE_START, 148, 18));
        addSlot(SlotFiltered.gated(container, FluidMixerBlockEntity.SLOT_UPGRADE_END, 148, 36));

        addStandardInventorySlots(playerInv, 8, 122);
        addDataSlots(data);
    }

    public long getPower() {
        return data.get("power");
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return quickMoveFilteredUnsorted(player, index, FluidMixerBlockEntity.SLOT_COUNT);
    }
}
