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

package com.hbm.inventory;

import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

public interface SlotCapacity {
    int slotCapacity(int slot, ItemStack stack);

    static int room(Container container, int slot, ItemStack stack) {
        if (!(container instanceof SlotCapacity capacity)) return Integer.MAX_VALUE;
        return Math.max(0, capacity.slotCapacity(slot, stack) - container.getItem(slot).getCount());
    }
}
