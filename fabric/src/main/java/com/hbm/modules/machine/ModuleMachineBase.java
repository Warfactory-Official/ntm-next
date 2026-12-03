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

package com.hbm.modules.machine;

import com.hbm.api.energymk2.EnergyHandler;
import com.hbm.inventory.fluid.FluidStackNTM;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import com.hbm.inventory.recipes.ingredient.CountIngredient;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.inventory.recipes.loader.GenericRecipes;
import com.hbm.inventory.recipes.loader.Outputs;
import com.hbm.items.machine.BlueprintsItem;
import com.hbm.items.special.UnstableItem;
import com.hbm.packet.SyncBindings;
import com.hbm.packet.SyncSource;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.random.Weighted;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

public class ModuleMachineBase implements SyncSource {

    private static final int[] EMPTY_INT = new int[0];

    public final int index;
    protected final GenericRecipes<?, ?> recipeSet;
    protected final Container inventory;
    protected final int[] inputSlots;
    protected final int[] outputSlots;
    protected final FluidTankNTM[] inputTanks;
    protected final FluidTankNTM[] outputTanks;
    private final @Nullable EnergyHandler battery;

    protected String recipe;

    {
        hbm$syncSet$ModuleMachineBase$recipe("");
    }

    public double progress;
    private double progressError;
    private double progressExpected;
    public boolean restrictedMode;
    public boolean didProcess;
    public boolean markDirty;

    public ModuleMachineBase(
            int index,
            @Nullable EnergyHandler battery,
            GenericRecipes<?, ?> recipeSet,
            Container inventory,
            int[] inputSlots,
            int[] outputSlots,
            FluidTankNTM[] inputTanks,
            FluidTankNTM[] outputTanks) {
        this.index = index;
        this.battery = battery;
        this.recipeSet = recipeSet;
        this.inventory = inventory;
        this.inputSlots = inputSlots;
        this.outputSlots = outputSlots;
        this.inputTanks = inputTanks;
        this.outputTanks = outputTanks;
    }

    public ModuleMachineBase(
            GenericRecipes<?, ?> recipeSet,
            Container inventory,
            int[] inputSlots,
            int[] outputSlots,
            FluidTankNTM[] inputTanks,
            FluidTankNTM[] outputTanks) {
        this(0, null, recipeSet, inventory, inputSlots, outputSlots, inputTanks, outputTanks);
    }

    private static int[] trim(int[] array, int length) {
        if (length == array.length) return array;
        int[] out = new int[length];
        System.arraycopy(array, 0, out, 0, length);
        return out;
    }

    protected static long consumption(GenericRecipe recipe, double power) {
        return power == 1D ? recipe.power : (long) (recipe.power * power);
    }

    protected void sizeTanks(FluidTankNTM[] tanks, FluidStackNTM[] fluids, int floor) {
        for (int i = 0; i < tanks.length && i < fluids.length; i++) {
            int size = tanks[i].getMaxFill();
            tanks[i].changeTankSize(
                    (int) Math.max(Math.max(tanks[i].getFill(), fluids[i].amount() * 2L), floor));
            if (tanks[i].getMaxFill() != size) markDirty = true;
        }
    }

    private void conform(FluidTankNTM[] tanks, FluidStackNTM @Nullable [] fluids) {
        for (int i = 0; i < tanks.length; i++) {
            Fluid type = tanks[i].getTankType();
            int pressure = tanks[i].getPressure();
            int fill = tanks[i].getFill();
            if (fluids != null && fluids.length > i) tanks[i].conform(fluids[i]);
            else tanks[i].resetTank();
            if (tanks[i].getTankType() != type
                    || tanks[i].getPressure() != pressure
                    || tanks[i].getFill() != fill) {
                markDirty = true;
            }
        }
    }

    protected EnergyHandler battery() {
        return battery;
    }

    public String getRecipeName() {
        return recipe;
    }

    public String legacyRecipeName() {
        return recipe.isEmpty() ? "null" : recipe;
    }

    public void setRecipe(String name) {
        setRecipe(name, false);
    }

    public void setRecipe(String name, boolean ror) {
        this.hbm$syncSet$ModuleMachineBase$recipe("null".equals(name) ? "" : name);
        this.hbm$syncSet$ModuleMachineBase$restrictedMode(ror);
    }

    public @Nullable GenericRecipe getRecipe() {
        return recipeSet.getRecipe(recipe);
    }

    public void update(double speed, double power, boolean extraCondition, ItemStack blueprint) {
        GenericRecipe selected = getRecipe();

        if (selected != null
                && selected.isPooled()
                && !selected.isPartOfPool(BlueprintsItem.grabPool(blueprint))) {
            didProcess = false;
            resetProgress();
            hbm$syncSet$ModuleMachineBase$recipe("");
            markDirty = true;
            return;
        }

        didProcess = false;
        markDirty = false;

        setupTanks(selected);

        Match match = extraCondition ? canProcess(selected, power) : null;
        if (match != null) {
            if (match.pending && progress >= 1D) return;
            process(match, speed, power);
            didProcess = true;
        } else if (progress != 0D || progressError != 0D) {
            resetProgress();
            markDirty = true;
        }
    }

    public void setupTanks(@Nullable GenericRecipe recipe) {
        if (recipe == null) return;
        conform(inputTanks, recipe.inputFluid);
        conform(outputTanks, recipe.outputFluid);
    }

    public @Nullable Match canProcess(@Nullable GenericRecipe recipe, double power) {
        if (recipe == null) return null;

        String switched = autoSwitchTarget(recipe, this.recipe);
        if (switched != null) {
            this.hbm$syncSet$ModuleMachineBase$recipe(switched);
            markDirty = true;
            return null;
        }

        if (battery.getPower() < consumption(recipe, power)) return null;

        Match match = match(recipe);
        if (match == null) return null;
        if (!hasInputFluids(recipe)) return null;
        return canFitOutput(recipe) ? match : null;
    }

    protected boolean hasInputFluids(GenericRecipe recipe) {
        return recipe.matchesInputFluids(inputTanks);
    }

    public void process(Match match, double speed, double power) {
        GenericRecipe recipe = match.recipe;
        if (progress < 1D) {
            battery.setPower(battery.getPower() - consumption(recipe, power));
            advanceProgress(step(recipe, speed));
        }

        if (progress >= 1D) {
            if (match.pending) {
                hbm$syncSet$ModuleMachineBase$progress(1D);
                progressError = 0D;
                progressExpected = 1D;
                return;
            }
            craft(match);
            finishProgress(canProcess(recipe, power) != null);
        }
    }

    protected final void advanceProgress(double step) {
        if (progress != progressExpected) progressError = 0D;
        double adjusted = step - progressError;
        double sum = progress + adjusted;
        progressError = (sum - progress) - adjusted;
        hbm$syncSet$ModuleMachineBase$progress(sum);
        if (progress == Math.nextDown(1D)) {
            hbm$syncSet$ModuleMachineBase$progress(1D);
            progressError = 0D;
        }
        progressExpected = progress;
    }

    protected final void finishProgress(boolean continued) {
        if (!continued) {
            resetProgress();
            return;
        }
        hbm$syncSet$ModuleMachineBase$progress((double) (progress - (1D)));
        if (progress == 0D) progressError = 0D;
        progressExpected = progress;
    }

    private void resetProgress() {
        hbm$syncSet$ModuleMachineBase$progress(0D);
        progressError = 0D;
        progressExpected = 0D;
    }

    public void craft(Match match) {
        consumeInput(match);
        produceItem(match.recipe);
    }

    public Match findMatch() {
        for (GenericRecipe recipe : recipeSet.recipes()) {
            Match match = match(recipe);
            if (match == null) continue;
            if (!hasInputFluids(recipe)) continue;
            if (!canFitOutput(recipe)) continue;
            return match;
        }
        return null;
    }

    public Match match(GenericRecipe recipe) {
        CountIngredient[] ingredients = recipe.inputItem;
        if (ingredients == null || ingredients.length == 0) {
            return new Match(recipe, EMPTY_INT, EMPTY_INT, false);
        }

        boolean[] used = new boolean[inputSlots.length];
        int[] debitSlot = new int[ingredients.length * inputSlots.length];
        int[] debitCount = new int[debitSlot.length];
        int debits = 0;
        boolean pending = false;

        for (int i = 0; i < ingredients.length; i++) {
            CountIngredient ingredient = ingredients[i];
            int needed = ingredient.count();
            int first = debits;
            for (int s = 0; s < inputSlots.length && needed > 0; s++) {
                if (used[s]) continue;
                ItemStack stack = inventory.getItem(inputSlots[s]);
                if (stack.isEmpty() || !ingredient.matchesItem(stack)) continue;
                int take = Math.min(needed, stack.getCount());
                used[s] = true;
                debitSlot[debits] = inputSlots[s];
                debitCount[debits] = take;
                debits++;
                needed -= take;
            }
            if (needed == 0) continue;
            if (!recipe.isLateInput(i)) return null;
            for (int k = first; k < debits; k++) {
                for (int s = 0; s < inputSlots.length; s++)
                    if (inputSlots[s] == debitSlot[k]) used[s] = false;
            }
            debits = first;
            pending = true;
        }

        return new Match(recipe, trim(debitSlot, debits), trim(debitCount, debits), pending);
    }

    public boolean canFitOutput(GenericRecipe recipe) {
        return canFitOutputItems(recipe) && recipe.outputFluidsFit(outputTanks);
    }

    private boolean canFitOutputItems(GenericRecipe recipe) {
        WeightedList<ItemStack>[] outputs = recipe.outputItems();
        if (outputs == null) return true;
        int n = Math.min(outputs.length, outputSlots.length);
        for (int i = 0; i < n; i++) {
            if (!Outputs.fits(inventory.getItem(outputSlots[i]), outputs[i])) return false;
        }
        return true;
    }

    private static ItemStack roll(WeightedList<ItemStack> out) {
        List<Weighted<ItemStack>> entries = out.unwrap();
        ItemStack single = Outputs.single(out);
        if (entries.size() != 2 || single == null)
            return out.getRandom(GenericRecipes.RNG).orElse(ItemStack.EMPTY);
        int total = entries.get(0).weight() + entries.get(1).weight();
        int weight =
                entries.get(0).value().isEmpty()
                        ? entries.get(1).weight()
                        : entries.get(0).weight();
        float chance = (float) weight / (float) total;
        int count = 0;
        for (int k = 0; k < single.getCount(); k++) {
            if (GenericRecipes.RNG.nextFloat() <= chance) count++;
        }
        return count == 0 ? ItemStack.EMPTY : single.copyWithCount(count);
    }

    public boolean isItemValid(int slot, ItemStack stack) {
        GenericRecipe recipe = getRecipe();
        if (recipe == null || recipe.inputItem == null) return false;
        return inputIndex(recipe, slot, stack) >= 0 || autoSwitchInput(recipe, slot, stack);
    }

    public boolean canInsert(int slot, ItemStack stack, double speed, long gameTime) {
        return canInsert(slot, stack, speed, 0L, speed, gameTime);
    }

    public boolean canInsert(
            int slot,
            ItemStack stack,
            double boostedSpeed,
            long boosted,
            double speed,
            long gameTime) {
        GenericRecipe recipe = getRecipe();
        if (recipe == null || recipe.inputItem == null) return false;
        int input = inputIndex(recipe, slot, stack);
        if (input < 0) return autoSwitchInput(recipe, slot, stack);
        long fuseEnd = UnstableItem.fuseEnd(stack);
        if (!recipe.isLateInput(input) || fuseEnd == Long.MAX_VALUE) return true;
        ItemStack held = inventory.getItem(slot);
        if (ItemStack.isSameItemSameComponents(held, stack)
                && held.getCount() >= recipe.inputItem[input].count()) {
            return false;
        }
        return completesWithin(recipe, fuseEnd - gameTime - 1L, boostedSpeed, boosted, speed);
    }

    public int insertLimit(int slot, ItemStack stack) {
        GenericRecipe recipe = getRecipe();
        if (recipe == null
                || recipe.inputItem == null
                || UnstableItem.fuseEnd(stack) == Long.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        int input = inputIndex(recipe, slot, stack);
        return input >= 0 && recipe.isLateInput(input)
                ? recipe.inputItem[input].count()
                : Integer.MAX_VALUE;
    }

    public boolean awaitsLateInput(int slot) {
        GenericRecipe recipe = getRecipe();
        if (progress < 1D || recipe == null || recipe.inputItem == null) return false;
        for (int i = 0; i < Math.min(inputSlots.length, recipe.inputItem.length); i++) {
            if (inputSlots[i] == slot) {
                ItemStack held = inventory.getItem(slot);
                return recipe.isLateInput(i)
                        && (!recipe.inputItem[i].matchesItem(held)
                                || held.getCount() < recipe.inputItem[i].count());
            }
        }
        return false;
    }

    private boolean completesWithin(
            GenericRecipe recipe, long updates, double boostedSpeed, long boosted, double speed) {
        if (updates < 1L) return false;
        if (progress >= 1D) return true;
        double remaining = 1D - progress;
        double normalStep = step(recipe, speed);
        double boostedStep = boosted > 0L ? step(recipe, boostedSpeed) : normalStep;
        if ((updates - 2D) * Math.min(boostedStep, normalStep) >= remaining) return true;
        if ((updates + 2D) * Math.max(boostedStep, normalStep) < remaining) return false;
        double projected = progress;
        double error = progress != progressExpected ? 0D : progressError;
        for (long update = 0L; update < updates; update++) {
            double adjusted = (update < boosted ? boostedStep : normalStep) - error;
            double sum = projected + adjusted;
            error = (sum - projected) - adjusted;
            projected = sum;
            if (projected >= Math.nextDown(1D)) return true;
        }
        return false;
    }

    private double step(GenericRecipe recipe, double speed) {
        return Math.min((restrictedMode ? speed * 0.25D : speed) / recipe.duration, 1D);
    }

    private int inputIndex(GenericRecipe recipe, int slot, ItemStack stack) {
        for (int i = 0; i < Math.min(inputSlots.length, recipe.inputItem.length); i++) {
            if (inputSlots[i] == slot && recipe.inputItem[i].matchesItem(stack)) return i;
        }
        return -1;
    }

    private boolean autoSwitchInput(GenericRecipe recipe, int slot, ItemStack stack) {
        if (recipe.autoSwitchGroup == null || !isFirstInputSlot(slot)) return false;
        for (GenericRecipe sibling : recipeSet.autoSwitchGroup(recipe.autoSwitchGroup)) {
            if (sibling.inputItem == null || sibling.inputItem.length == 0) continue;
            if (sibling.inputItem[0].matchesItem(stack)) return true;
        }
        return false;
    }

    public boolean isSlotClogged(int slot) {
        if (!isInputSlot(slot)) return false;
        ItemStack stack = inventory.getItem(slot);
        if (stack.isEmpty()) return false;
        return !isItemValid(slot, stack);
    }

    private @Nullable String autoSwitchTarget(GenericRecipe recipe, String currentName) {
        if (recipe.autoSwitchGroup == null || inputSlots.length == 0) return null;

        ItemStack switchBy = inventory.getItem(inputSlots[0]);
        if (switchBy.isEmpty()) return null;

        for (GenericRecipe sibling : recipeSet.autoSwitchGroup(recipe.autoSwitchGroup)) {
            if (sibling.getInternalName().equals(currentName)) continue;
            if (sibling.inputItem == null || sibling.inputItem.length == 0) continue;
            if (sibling.inputItem[0].matchesItem(switchBy)) return sibling.getInternalName();
        }
        return null;
    }

    private boolean isInputSlot(int slot) {
        for (int i : inputSlots) if (i == slot) return true;
        return false;
    }

    private boolean isFirstInputSlot(int slot) {
        return inputSlots.length > 0 && inputSlots[0] == slot;
    }

    protected void consumeInput(Match match) {
        for (int k = 0; k < match.debitSlot.length; k++) {
            int slot = match.debitSlot[k];
            ItemStack stack = inventory.getItem(slot).copy();
            stack.shrink(match.debitCount[k]);
            inventory.setItem(slot, stack.isEmpty() ? ItemStack.EMPTY : stack);
        }
        match.recipe.drainInputFluids(inputTanks);
    }

    protected void produceItem(GenericRecipe recipe) {
        WeightedList<ItemStack>[] outputs = recipe.outputItems();
        if (outputs != null) {
            int n = Math.min(outputs.length, outputSlots.length);
            for (int i = 0; i < n; i++) {
                ItemStack rolled = roll(outputs[i]);
                if (rolled.isEmpty()) continue;
                int idx = outputSlots[i];
                ItemStack slot = inventory.getItem(idx);
                if (slot.isEmpty()) {
                    inventory.setItem(idx, rolled.copy());
                } else {
                    ItemStack grown = slot.copy();
                    grown.grow(rolled.getCount());
                    inventory.setItem(idx, grown);
                }
            }
        }
        recipe.fillOutputFluids(outputTanks);
        markDirty = true;
    }

    public void serialize(ByteBuf buf) {
        buf.writeDouble(progress);
        buf.writeBoolean(restrictedMode);
        new FriendlyByteBuf(buf).writeUtf(recipe);
    }

    public void deserialize(ByteBuf buf) {
        hbm$syncSet$ModuleMachineBase$progress(buf.readDouble());
        progressError = 0D;
        progressExpected = progress;
        hbm$syncSet$ModuleMachineBase$restrictedMode(buf.readBoolean());
        hbm$syncSet$ModuleMachineBase$recipe(new FriendlyByteBuf(buf).readUtf());
    }

    public void save(ValueOutput out) {
        out.putDouble("progress" + index, progress);
        if (progressError != 0D) out.putDouble("progressError" + index, progressError);
        if (!recipe.isEmpty()) out.putString("recipe" + index, recipe);
        if (restrictedMode) out.putBoolean("restrictedMode" + index, true);
    }

    public void load(ValueInput in) {
        hbm$syncSet$ModuleMachineBase$progress(in.getDoubleOr("progress" + index, progress));
        progressError = in.getDoubleOr("progressError" + index, 0D);
        progressExpected = progress;
        setRecipe(
                in.getStringOr("recipe" + index, recipe),
                in.getBooleanOr("restrictedMode" + index, false));
    }

    public static final class Match {

        public final GenericRecipe recipe;
        private final int[] debitSlot;
        private final int[] debitCount;
        private final boolean pending;

        private Match(GenericRecipe recipe, int[] debitSlot, int[] debitCount, boolean pending) {
            this.recipe = recipe;
            this.debitSlot = debitSlot;
            this.debitCount = debitCount;
            this.pending = pending;
        }
    }

    public final void hbm$syncSet$ModuleMachineBase$recipe(String next) {
        if (this.recipe != next) {
            boolean changed = !java.util.Objects.equals(this.recipe, next);
            this.recipe = next;
            if (changed)
                if ((0L) == 0L) syncChanged(3);
                else syncUnitsChanged(3, 0L);
        }
    }

    public final void hbm$syncSet$ModuleMachineBase$progress(double next) {
        if (Double.doubleToRawLongBits(this.progress) != Double.doubleToRawLongBits(next)) {
            this.progress = next;
            if ((0L) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 0L);
        }
    }

    public final void hbm$syncSet$ModuleMachineBase$restrictedMode(boolean next) {
        if (this.restrictedMode != next) {
            this.restrictedMode = next;
            if ((0L) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 0L);
        }
    }

    static {
        com.hbm.packet.SyncBindings.field(ModuleMachineBase.class, "recipe", 3, 0L);
    }

    private SyncSource hbm$syncOwner;

    private int hbm$syncMask;

    private int hbm$syncBindings;

    private long hbm$syncUnits;

    public final boolean syncBound() {
        return hbm$syncOwner != null;
    }

    public final void syncChanged(int mask) {
        if (hbm$syncOwner == null) return;
        if (hbm$syncUnits == 0) hbm$syncOwner.syncChanged(hbm$syncMask);
        else hbm$syncOwner.syncUnitsChanged(hbm$syncMask, hbm$syncUnits);
    }

    public final void syncUnitsChanged(int mask, long units) {
        syncChanged(mask);
    }

    public final void bindSync(SyncSource owner, int mask) {
        bindSyncUnits(owner, mask, 0);
    }

    public final void bindSyncUnits(SyncSource owner, int mask, long units) {
        if (hbm$syncOwner != null && hbm$syncOwner != owner) {
            throw new IllegalStateException("Mutable sync state has two owners");
        }
        hbm$syncOwner = owner;
        hbm$syncMask |= mask;
        hbm$syncUnits |= units;
        if (hbm$syncBindings++ == 0) SyncBindings.bindFields(this, owner);
    }

    public final void unbindSync(SyncSource owner) {
        assert hbm$syncOwner == owner;
        if (--hbm$syncBindings != 0) return;
        SyncBindings.unbindFields(this, owner);
        hbm$syncOwner = null;
        hbm$syncMask = 0;
        hbm$syncUnits = 0;
    }
}
