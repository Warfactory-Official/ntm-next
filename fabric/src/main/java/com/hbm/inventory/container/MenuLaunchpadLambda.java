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

import com.hbm.api.energymk2.EnergyItem;
import com.hbm.blockentity.machine.BlockEntityLaunchpadLambda;
import com.hbm.inventory.slot.SlotFiltered;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class MenuLaunchpadLambda extends BlockEntityMenu<BlockEntityLaunchpadLambda> {

    public MenuLaunchpadLambda(
            int containerId, Inventory inventory, BlockEntityLaunchpadLambda pad) {
        super(ModMenus.LAUNCHPAD_LAMBDA.get(), containerId, pad);
        checkContainerSize(pad, BlockEntityLaunchpadLambda.SLOT_COUNT);
        addSlot(new SlotFiltered(pad, 0, 35, 17, stack -> pad.canPlaceItem(0, stack)));
        addSlot(new SlotFiltered(pad, 1, 53, 17, stack -> pad.canPlaceItem(1, stack)));
        addSlot(new SlotFiltered(pad, 2, 107, 80, stack -> pad.canPlaceItem(2, stack)));
        addSlot(new SlotFiltered(pad, 3, 107, 98, SlotFiltered.NONE));
        addSlot(new SlotFiltered(pad, 4, 125, 80, stack -> pad.canPlaceItem(4, stack)));
        addSlot(new SlotFiltered(pad, 5, 125, 98, SlotFiltered.NONE));
        addSlot(new SlotFiltered(pad, 6, 89, 80, EnergyItem::matches));
        addStandardInventorySlots(inventory, 8, 144);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return quickMoveUnsorted(player, index, BlockEntityLaunchpadLambda.SLOT_COUNT);
    }
}
