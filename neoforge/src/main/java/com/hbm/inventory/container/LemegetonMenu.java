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

package com.hbm.inventory.container;

import com.hbm.inventory.recipes.LemegetonRecipes;
import com.hbm.inventory.slot.SlotRecipeOutput;
import com.hbm.items.ModItems;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;

public final class LemegetonMenu extends NtmContainerMenu {

    private final Player player;
    private final TransientCraftingContainer input = new TransientCraftingContainer(this, 1, 1);
    private final Container output = new SimpleContainer(1);

    public LemegetonMenu(int id, Inventory inventory) {
        super(ModMenus.LEMEGETON.get(), id, null);
        player = inventory.player;
        addSlot(
                new SlotRecipeOutput(player, output, 0, 107, 35) {
                    @Override
                    public void onTake(Player owner, ItemStack stack) {
                        super.onTake(owner, stack);
                        ItemStack remainder =
                                CraftingRecipe.defaultCraftingReminder(
                                                input.asPositionedCraftInput().input())
                                        .getFirst();
                        input.removeItem(0, 1);
                        if (!remainder.isEmpty()) {
                            ItemStack remaining = input.getItem(0);
                            if (remaining.isEmpty()) input.setItem(0, remainder);
                            else if (ItemStack.isSameItemSameComponents(remaining, remainder)) {
                                remainder.grow(remaining.getCount());
                                input.setItem(0, remainder);
                            } else
                                owner.getInventory()
                                        .placeItemBackInInventory(remainder, Prediction.PREDICTED);
                        }
                    }
                });
        addSlot(new Slot(input, 0, 49, 35));
        addStandardInventorySlots(inventory, 8, 84);
        slotsChanged(input);
    }

    @Override
    public void slotsChanged(Container container) {
        if (!(player instanceof ServerPlayer server)) return;
        ItemStack result = LemegetonRecipes.INSTANCE.getRecipe(input.getItem(0));
        output.setItem(0, result);
        setRemoteSlot(0, result);
        server.connection.send(
                new ClientboundContainerSetSlotPacket(containerId, incrementStateId(), 0, result));
    }

    public boolean hasResult() {
        return !output.getItem(0).isEmpty();
    }

    @Override
    protected boolean usableBy(Player player) {
        return player.getInventory().contains(stack -> stack.is(ModItems.BOOK_LEMEGETON.get()))
                || player.getOffhandItem().is(ModItems.BOOK_LEMEGETON.get());
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (player instanceof ServerPlayer) clearContainer(player, input);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return quickMove(
                player,
                index,
                index == 0,
                stack ->
                        index < 2
                                ? moveItemStackTo(stack, 2, slots.size(), true)
                                : moveItemStackTo(stack, 1, 2, false));
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.container != output && super.canTakeItemForPickAll(stack, slot);
    }
}
