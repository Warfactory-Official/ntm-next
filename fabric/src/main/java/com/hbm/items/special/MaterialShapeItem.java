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

package com.hbm.items.special;

import com.hbm.inventory.material.Material;
import com.hbm.inventory.material.MaterialShape;
import com.hbm.util.TooltipStyle;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

public class MaterialShapeItem extends Item {

    public final Material material;
    public final MaterialShape shape;

    public MaterialShapeItem(Properties properties, Material material, MaterialShape shape) {
        super(properties);
        this.material = material;
        this.shape = shape;
    }

    @Override
    public Component getName(ItemStack stack) {
        if ((material.isConfigured() || shape.isConfigured())
                && !stack.hasNonDefault(DataComponents.ITEM_NAME)) {
            String prefix =
                    shape.isConfigured()
                            ? shape.name()
                            : switch (shape.itemPrefix()) {
                                case "bolt" -> "boltntm";
                                case "shell" -> "shellntm";
                                case "pipe" -> "pipentm";
                                default -> shape.itemPrefix();
                            };
            return Component.translatable("item." + prefix + ".name", material.displayName());
        }
        return super.getName(stack);
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            Item.TooltipContext context,
            TooltipDisplay display,
            Consumer<Component> adder,
            TooltipFlag flag) {
        for (Component line :
                TooltipStyle.lines(
                        Component.translatableWithFallback(getDescriptionId() + ".desc", ""))) {
            adder.accept(line);
        }
    }
}
