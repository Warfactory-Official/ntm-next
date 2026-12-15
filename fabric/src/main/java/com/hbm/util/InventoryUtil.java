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

package com.hbm.util;

import com.hbm.capability.NtmCapabilities;
import com.hbm.capability.NtmContracts;
import com.hbm.inventory.recipes.anvil.AnvilConstructionRecipe.AnvilOutput;
import com.hbm.inventory.recipes.ingredient.CountIngredient;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

public final class InventoryUtil {

    private InventoryUtil() {}

    public static @Nullable Container containerAt(Level level, BlockPos pos) {
        return whole(level, pos, anchorAt(level, pos));
    }

    public static @Nullable Container anchorAt(Level level, BlockPos pos) {
        Container declared = NtmContracts.INVENTORY.at(level, pos);
        if (declared != null) return declared;

        var chunk = ChunkUtil.chunkIfLoaded(level, pos);
        if (chunk == null) return null;
        BlockState state = chunk.getBlockState(pos);
        if (state.getBlock() instanceof WorldlyContainerHolder holder)
            return holder.getContainer(state, level, pos);
        if (!state.hasBlockEntity()) return null;
        var owner = chunk.getBlockEntity(pos);
        if (!(owner instanceof Container container) || !NtmCapabilities.itemsAvailable(owner))
            return null;
        return container;
    }

    public static @Nullable Container whole(Level level, BlockPos pos, @Nullable Container anchor) {
        if (!(anchor instanceof ChestBlockEntity)) return anchor;
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof ChestBlock chest
                ? ChestBlock.getContainer(chest, state, level, pos, true)
                : anchor;
    }

    public static boolean inventoryAt(Level level, BlockPos pos, @Nullable Direction face) {
        return ForeignItems.present(level, pos, face);
    }

    public static ItemStack insertAt(
            Level level, BlockPos pos, @Nullable Direction face, ItemStack toAdd) {
        if (toAdd.isEmpty()) return toAdd;
        toAdd.setCount(ForeignItems.insert(level, pos, face, toAdd.copy()).getCount());
        return toAdd;
    }

    public static boolean takeIngredients(
            Player player, List<CountIngredient> ingredients, boolean commit) {
        Inventory inventory = player.getInventory();
        StackedContents<ItemStack> contents = new StackedContents<>();
        List<ItemStack> distinct = new ArrayList<>();

        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty())
                contents.account(intern(distinct, stack, commit), stack.getCount());
        }

        List<StackedContents.IngredientInfo<ItemStack>> demand = new ArrayList<>();
        for (CountIngredient ingredient : ingredients) {
            for (int i = 0; i < ingredient.count(); i++) demand.add(ingredient);
        }

        List<ItemStack> spent = commit ? new ArrayList<>() : null;
        if (!contents.tryPick(demand, 1, spent == null ? null : spent::add)) return false;
        if (spent != null) spend(inventory, spent);
        return true;
    }

    private static ItemStack intern(List<ItemStack> distinct, ItemStack stack, boolean commit) {
        for (ItemStack known : distinct) {
            if (ItemStack.isSameItemSameComponents(known, stack)) return known;
        }
        ItemStack key = commit ? stack.copyWithCount(1) : stack;
        distinct.add(key);
        return key;
    }

    private static void spend(Inventory inventory, List<ItemStack> spent) {
        for (ItemStack unit : spent) {
            for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (stack.isEmpty() || !ItemStack.isSameItemSameComponents(stack, unit)) continue;
                stack.shrink(1);
                if (stack.isEmpty()) inventory.setItem(slot, ItemStack.EMPTY);
                break;
            }
        }
    }

    public static boolean hasIngredients(Player player, List<CountIngredient> ingredients) {
        return takeIngredients(player, ingredients, false);
    }

    public static boolean consumeIngredients(Player player, List<CountIngredient> ingredients) {
        return takeIngredients(player, ingredients, !player.hasInfiniteMaterials());
    }

    public static ItemStack exchangeHeld(Player player, ItemStack held, ItemStack remainder) {
        held.shrink(1);
        if (held.isEmpty()) return remainder;
        player.getInventory().placeItemBackInInventory(remainder, Prediction.SERVER_ONLY);
        return held;
    }

    public static void giveChanceOutputs(Player player, List<AnvilOutput> outputs) {
        RandomSource random = player.getRandom();
        for (AnvilOutput out : outputs) {
            if (out.chance() == 1.0F || random.nextFloat() < out.chance()) {
                player.getInventory()
                        .placeItemBackInInventory(out.stack().copy(), Prediction.SERVER_ONLY);
            }
        }
    }

    private interface Slots {

        ItemStack get(int slot);

        void set(int slot, ItemStack stack);

        void grown();
    }

    private static Slots slotsOf(List<ItemStack> inv) {
        return new Slots() {
            @Override
            public ItemStack get(int slot) {
                return inv.get(slot);
            }

            @Override
            public void set(int slot, ItemStack stack) {
                inv.set(slot, stack);
            }

            @Override
            public void grown() {}
        };
    }

    private static Slots slotsOf(Container inv) {
        return new Slots() {
            @Override
            public ItemStack get(int slot) {
                return inv.getItem(slot);
            }

            @Override
            public void set(int slot, ItemStack stack) {
                inv.setItem(slot, stack);
            }

            @Override
            public void grown() {
                inv.setChanged();
            }
        };
    }

    private static ItemStack topUp(Slots inv, int start, int end, ItemStack stack) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        boolean grown = false;

        for (int i = start; i <= end; i++) {
            ItemStack slot = inv.get(i);
            if (slot.isEmpty() || !ItemStack.isSameItemSameComponents(slot, stack)) continue;

            int transfer = Math.min(stack.getCount(), slot.getMaxStackSize() - slot.getCount());

            if (transfer > 0) {
                slot.grow(transfer);
                stack.shrink(transfer);
                grown = true;

                if (stack.isEmpty()) break;
            }
        }

        if (grown) inv.grown();
        return stack.isEmpty() ? ItemStack.EMPTY : stack;
    }

    private static boolean fillFreeSlot(Slots inv, int start, int end, ItemStack stack) {
        if (stack.isEmpty()) return true;

        for (int i = start; i <= end; i++) {
            if (inv.get(i).isEmpty()) {
                inv.set(i, stack.copy());
                stack.setCount(0);
                return true;
            }
        }

        return false;
    }

    private static ItemStack insert(Slots inv, int start, int end, ItemStack stack) {
        ItemStack rem = topUp(inv, start, end, stack);

        if (rem.isEmpty()) return ItemStack.EMPTY;

        return fillFreeSlot(inv, start, end, rem) ? ItemStack.EMPTY : rem;
    }

    public static ItemStack tryAddItemToExistingStack(
            List<ItemStack> inv, int start, int end, ItemStack stack) {
        return topUp(slotsOf(inv), start, end, stack);
    }

    public static boolean tryAddItemToNewSlot(
            List<ItemStack> inv, int start, int end, ItemStack stack) {
        return fillFreeSlot(slotsOf(inv), start, end, stack);
    }

    public static ItemStack tryAddItemToInventory(
            List<ItemStack> inv, int start, int end, ItemStack stack) {
        return insert(slotsOf(inv), start, end, stack);
    }

    public static ItemStack tryAddItemToExistingStack(
            Container inv, int start, int end, ItemStack stack) {
        return topUp(slotsOf(inv), start, end, stack);
    }

    public static boolean tryAddItemToNewSlot(Container inv, int start, int end, ItemStack stack) {
        return fillFreeSlot(slotsOf(inv), start, end, stack);
    }

    public static ItemStack tryAddItemToInventory(
            Container inv, int start, int end, ItemStack stack) {
        return insert(slotsOf(inv), start, end, stack);
    }

    public static boolean doesArrayHaveSpace(
            List<ItemStack> inv, int start, int end, ItemStack[] items) {
        List<ItemStack> copy = new ArrayList<>(end - start + 1);
        for (int i = start; i <= end; i++) copy.add(inv.get(i).copy());

        Slots slots = slotsOf(copy);
        for (ItemStack item : items) {
            if (item.isEmpty()) continue;
            if (!insert(slots, 0, copy.size() - 1, item.copy()).isEmpty()) return false;
        }

        return true;
    }
}
