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

import dan200.computercraft.api.upgrades.UpgradeBase;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;

public interface RttyCardUpgrade extends UpgradeBase {

    @Override
    default DataComponentPatch getUpgradeData(ItemStackTemplate stack) {
        return RttyUpgradeData.ensure(stack.components());
    }

    @Override
    default ItemStackTemplate getUpgradeItem(DataComponentPatch data) {
        return new ItemStackTemplate(getCraftingItem().item(), 1, data);
    }

    @Override
    default boolean isItemSuitable(ItemStack stack) {
        return stack.is(getCraftingItem().item());
    }
}
