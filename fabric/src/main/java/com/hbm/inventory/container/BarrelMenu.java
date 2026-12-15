/*
 * SPDX-FileCopyrightText: 2026 movblock <admin@movblock.mov>
 * SPDX-FileCopyrightText: HbmMods (The Bobcat)
 * SPDX-License-Identifier: LGPL-3.0-only
 *
 * Copyright (C) 2026 movblock. All rights reserved.
 * Copyright (C) HbmMods (The Bobcat). All rights reserved.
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

import com.hbm.blockentity.machine.storage.FluidBarrelBlockEntity;
import com.hbm.inventory.slot.SlotFiltered;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public class BarrelMenu extends BlockEntityMenu<FluidBarrelBlockEntity> {

    public BarrelMenu(int containerId, Inventory playerInv, FluidBarrelBlockEntity barrel) {
        this(containerId, playerInv, barrel, barrel);
    }

    private BarrelMenu(
            int containerId,
            Inventory playerInv,
            Container container,
            FluidBarrelBlockEntity barrel) {
        super(ModMenus.BARREL.get(), containerId, barrel, container);
        checkContainerSize(container, FluidBarrelBlockEntity.SLOT_COUNT);

        addSlot(SlotFiltered.gated(container, FluidBarrelBlockEntity.SLOT_IDENTIFIER, 8, 17));
        addSlot(
                new SlotFiltered(
                        container,
                        FluidBarrelBlockEntity.SLOT_IDENTIFIER_OUT,
                        8,
                        53,
                        SlotFiltered.NONE));
        addSlot(SlotFiltered.gated(container, FluidBarrelBlockEntity.SLOT_LOAD, 35, 17));
        addSlot(
                new SlotFiltered(
                        container,
                        FluidBarrelBlockEntity.SLOT_LOAD_OUT,
                        35,
                        53,
                        SlotFiltered.NONE));
        addSlot(SlotFiltered.gated(container, FluidBarrelBlockEntity.SLOT_UNLOAD, 125, 17));
        addSlot(
                new SlotFiltered(
                        container,
                        FluidBarrelBlockEntity.SLOT_UNLOAD_OUT,
                        125,
                        53,
                        SlotFiltered.NONE));

        addStandardInventorySlots(playerInv, 8, 84);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return quickMoveFilteredUnsorted(player, index, FluidBarrelBlockEntity.SLOT_COUNT);
    }
}
