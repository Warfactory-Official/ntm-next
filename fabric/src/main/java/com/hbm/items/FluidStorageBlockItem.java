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

package com.hbm.items;

import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

public class FluidStorageBlockItem extends PersistentInfoBlockItem {

    private final int capacity;
    private final int descLines;

    public FluidStorageBlockItem(Block block, Properties props, int capacity, int descLines) {
        super(block, props);
        this.capacity = capacity;
        this.descLines = descLines;
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            Item.TooltipContext context,
            TooltipDisplay display,
            Consumer<Component> adder,
            TooltipFlag flag) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(getBlock());
        String key = "desc." + id.getNamespace() + "." + id.getPath();
        adder.accept(
                Component.translatable(
                                key + ".capacity", String.format(Locale.ROOT, "%,d", capacity))
                        .withStyle(ChatFormatting.AQUA));
        for (int i = 1; i <= descLines; i++)
            adder.accept(Component.translatable(key + ".line" + i));
        super.appendHoverText(stack, context, display, adder, flag);
    }
}
