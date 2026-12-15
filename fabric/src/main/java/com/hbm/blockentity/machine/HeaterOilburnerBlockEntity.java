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

package com.hbm.blockentity.machine;

import com.hbm.api.environment.Environment;
import com.hbm.api.fluidmk2.FluidFlushOutputs;
import com.hbm.api.fluidmk2.FluidTankHandler;
import com.hbm.api.fluidmk2.FlushFaces;
import com.hbm.api.fluidmk2.FlushLanes;
import com.hbm.api.redstoneoverradio.RadioCommandParser;
import com.hbm.api.redstoneoverradio.RadioControlHandler;
import com.hbm.api.redstoneoverradio.RadioValueProvider;
import com.hbm.api.tile.HeatHandler;
import com.hbm.api.tile.MachineReadout;
import com.hbm.api.tile.Readout;
import com.hbm.blockentity.FluidSettingsHandler;
import com.hbm.blockentity.PollutingMachineBlockEntity;
import com.hbm.blockentity.UpgradeInfoProvider;
import com.hbm.blocks.ModBlockEntities;
import com.hbm.inventory.container.OilburnerMenu;
import com.hbm.inventory.fluid.NTMFluidProperties;
import com.hbm.inventory.fluid.NTMFluids;
import com.hbm.inventory.fluid.tank.FluidTankAccess;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import com.hbm.inventory.fluid.trait.FlammableTrait;
import com.hbm.inventory.fluid.trait.FluidReleaseType;
import com.hbm.items.machine.FluidIdentifierItem;
import com.hbm.items.machine.upgrade.MachineUpgradeItem;
import com.hbm.items.machine.upgrade.UpgradeLimits;
import com.hbm.items.machine.upgrade.UpgradeManager;
import com.hbm.items.machine.upgrade.UpgradeType;
import com.hbm.packet.SyncUnitSchema;
import com.hbm.util.NumberFormatter;
import com.hbm.util.TickPhase;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import static com.hbm.api.redstoneoverradio.RadioCommandParser.FUN;
import static com.hbm.api.redstoneoverradio.RadioCommandParser.NAME_SEP;
import static com.hbm.api.redstoneoverradio.RadioCommandParser.VAL;

public class HeaterOilburnerBlockEntity extends PollutingMachineBlockEntity
        implements FluidTankAccess,
                FluidTankHandler,
                HeatHandler,
                FluidSettingsHandler,
                MenuProvider,
                RadioValueProvider,
                RadioControlHandler,
                SyncUnitSchema,
                UpgradeInfoProvider,
                MachineReadout {

    public static final String[] ROR =
            new String[] {
                VAL + "heat",
                VAL + "fuel",
                VAL + "burnRate",
                VAL + "state",
                FUN + "setstate" + NAME_SEP + "active",
                FUN + "setburnrate" + NAME_SEP + "rate"
            };
    public static final int SLOT_FLUID_IN = 0;
    public static final int SLOT_FLUID_OUT = 1;
    public static final int SLOT_FLUID_ID = 2;

    public static final int SLOT_UPGRADE = 3;
    private static final UpgradeLimits VALID_UPGRADES = UpgradeLimits.of(UpgradeType.OVERDRIVE, 3);
    private final UpgradeManager upgradeManager = new UpgradeManager(this);
    public static final int MAX_HEAT_ENERGY = 500_000;
    public static final int TANK_CAPACITY = 16_000;
    public final FluidTankNTM tank;
    private final FluidTankNTM[] receiving;
    public boolean isOn;

    {
        hbm$syncSet$HeaterOilburnerBlockEntity$isOn(false);
    }

    public int burnRate;

    {
        hbm$syncSet$HeaterOilburnerBlockEntity$burnRate(1);
    }

    public int maxBurnRate;

    {
        hbm$syncSet$HeaterOilburnerBlockEntity$maxBurnRate(10);
    }

    public int maxHeatEnergy;

    {
        hbm$syncSet$HeaterOilburnerBlockEntity$maxHeatEnergy(MAX_HEAT_ENERGY);
    }

    public int heatEnergy;

    private final FluidFlushOutputs flush = new FluidFlushOutputs();

    public HeaterOilburnerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.OILBURNER.get(), pos, state, 4, 100);
        tank = new FluidTankNTM(NTMFluids.HEATINGOIL, TANK_CAPACITY);
        receiving = new FluidTankNTM[] {tank};
    }

    @Override
    public void tickServer() {
        boolean changed = tank.loadTank(SLOT_FLUID_IN, SLOT_FLUID_OUT, inventory);
        changed |= tank.setType(SLOT_FLUID_ID, SLOT_FLUID_ID, inventory);
        if (changed) setChanged();

        upgradeManager.scan(this, SLOT_UPGRADE, SLOT_UPGRADE);
        int overdrive = upgradeManager.getLevel(UpgradeType.OVERDRIVE);
        hbm$syncSet$HeaterOilburnerBlockEntity$maxBurnRate(10 * (overdrive + 1));
        hbm$syncSet$HeaterOilburnerBlockEntity$maxHeatEnergy(MAX_HEAT_ENERGY * (overdrive + 1));
        int clampedRate = Math.min(burnRate, maxBurnRate);
        int clampedHeat = Math.min(heatEnergy, maxHeatEnergy);
        if (burnRate != clampedRate || heatEnergy != clampedHeat) {
            hbm$syncSet$HeaterOilburnerBlockEntity$burnRate(clampedRate);
            hbm$syncSet$HeaterOilburnerBlockEntity$heatEnergy(clampedHeat);
            markChanged();
        }

        boolean shouldCool = true;

        if (isOn && heatEnergy < maxHeatEnergy) {
            FlammableTrait trait =
                    NTMFluidProperties.getTrait(tank.getTankType(), FlammableTrait.class);
            if (trait != null) {
                int toBurn = Math.min(burnRate, tank.getFill());
                if (toBurn > 0 ? breatheAir(toBurn) : !Environment.installed()) {
                    tank.setFill(tank.getFill() - toBurn);

                    int heat = (int) (trait.heatPerBucket() / 1000L);
                    this.hbm$syncSet$HeaterOilburnerBlockEntity$heatEnergy(
                            (int) (this.heatEnergy + (heat * toBurn)));
                    if (toBurn > 0) markChanged();

                    if (TickPhase.every(this, 5) && toBurn > 0) {
                        pollute(tank.getTankType(), FluidReleaseType.BURN, toBurn * 5);
                    }

                    shouldCool = false;
                }
            }
        }

        if (this.heatEnergy >= maxHeatEnergy) shouldCool = false;

        if (shouldCool) {
            if (this.heatEnergy > 0) markChanged();
            this.hbm$syncSet$HeaterOilburnerBlockEntity$heatEnergy(
                    Math.max(this.heatEnergy - Math.max(this.heatEnergy / 1000, 1), 0));
        }

        flush.provide((ServerLevel) level, this);

        networkPackNT(25);
    }

    public void setBurnRate(int rate) {
        if (rate < 1 || rate > maxBurnRate || burnRate == rate) return;
        hbm$syncSet$HeaterOilburnerBlockEntity$burnRate(rate);
        markChanged();
    }

    @Override
    public UpgradeLimits upgradeCaps() {
        return VALID_UPGRADES;
    }

    @Override
    public void appendUpgradeInfo(UpgradeType type, int level, List<Component> tooltip) {}

    @Override
    public int getHeatStored() {
        return heatEnergy;
    }

    @Override
    public void setHeatStored(int remaining) {
        hbm$syncSet$HeaterOilburnerBlockEntity$heatEnergy(remaining);
        markChanged();
    }

    @Override
    public void appendReadout(Consumer<Component> lines) {
        lines.accept(
                Readout.heat(
                        Readout.heatUnits(
                                NumberFormatter.formatGrouped(Math.min(heatEnergy, maxHeatEnergy)),
                                NumberFormatter.formatGrouped(maxHeatEnergy))));
    }

    public void toggleFromControl() {
        hbm$syncSet$HeaterOilburnerBlockEntity$isOn(!isOn);
        setChanged();
    }

    @Override
    public FluidTankNTM[] getReceivingTanks() {
        return receiving;
    }

    @Override
    public FluidTankNTM[] getSendingTanks() {
        return getSmokeTanks();
    }

    @Override
    public void declareFlush(FlushLanes out) {
        for (FluidTankNTM tank : getSendingTanks()) out.add(tank, FlushFaces.own());
    }

    @Override
    public int tankCount() {
        return 1;
    }

    @Override
    public FluidTankNTM tank(int index) {
        if (index != 0) throw new IndexOutOfBoundsException(index);
        return tank;
    }

    @Override
    public FluidTankNTM pasteTank() {
        return tank;
    }

    @Override
    public CompoundTag copySettings(Level level, BlockPos pos) {
        CompoundTag tag = FluidSettingsHandler.super.copySettings(level, pos);
        tag.putInt("burnRate", burnRate);
        tag.putBoolean("isOn", isOn);
        return tag;
    }

    @Override
    public void pasteSettings(
            CompoundTag nbt, int index, Level level, Player player, BlockPos pos) {
        FluidSettingsHandler.super.pasteSettings(nbt, index, level, player, pos);
        if (nbt.contains("isOn"))
            hbm$syncSet$HeaterOilburnerBlockEntity$isOn(nbt.getBooleanOr("isOn", isOn));
        if (nbt.contains("burnRate"))
            hbm$syncSet$HeaterOilburnerBlockEntity$burnRate(
                    Math.min(nbt.getIntOr("burnRate", burnRate), maxBurnRate));
        markChanged();
    }

    @Override
    public String[] getFunctionInfo() {
        return ROR;
    }

    @Override
    public @Nullable String getRadioValue(String name) {
        if ((VAL + "heat").equals(name)) return "" + heatEnergy;
        if ((VAL + "fuel").equals(name)) return "" + tank.getFill();
        if ((VAL + "burnrate").equals(name)) return "" + burnRate;
        if ((VAL + "state").equals(name)) return isOn ? "1" : "0";
        return null;
    }

    @Override
    public void runRadioFunction(String name, String[] params) {
        if ((FUN + "setstate").equals(name) && params.length > 0) {
            this.hbm$syncSet$HeaterOilburnerBlockEntity$isOn(
                    RadioCommandParser.boolParam(params[0]));
            markChanged();
            return;
        }
        if ((FUN + "setburnrate").equals(name) && params.length > 0) {
            setBurnRate(RadioCommandParser.intParam(params[0], 1, maxBurnRate));
            markChanged();
            return;
        }
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return switch (slot) {
            case SLOT_FLUID_ID -> stack.getItem() instanceof FluidIdentifierItem;
            case SLOT_FLUID_IN -> true;
            case SLOT_UPGRADE -> stack.getItem() instanceof MachineUpgradeItem;
            default -> false;
        };
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.heaterOilburner");
    }

    @Override
    public Component getDisplayName() {
        return getName();
    }

    @Override
    public AbstractContainerMenu createMenu(
            int containerId, Inventory playerInventory, Player player) {
        return new OilburnerMenu(containerId, playerInventory, this);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        input.child("tank").ifPresent(tank::deserialize);
        hbm$syncSet$HeaterOilburnerBlockEntity$isOn(input.getBooleanOr("isOn", isOn));
        hbm$syncSet$HeaterOilburnerBlockEntity$heatEnergy(input.getIntOr("heatEnergy", heatEnergy));
        hbm$syncSet$HeaterOilburnerBlockEntity$burnRate(input.getIntOr("burnRate", burnRate));
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        tank.serialize(output.child("tank"));
        output.putBoolean("isOn", isOn);
        output.putInt("heatEnergy", heatEnergy);
        output.putInt("burnRate", burnRate);
    }

    private void writeSetting(ByteBuf output) {
        output.writeByte(burnRate);
        output.writeByte(maxBurnRate);
        output.writeInt(maxHeatEnergy);
    }

    private void readSetting(ByteBuf input) {
        hbm$syncSet$HeaterOilburnerBlockEntity$burnRate(input.readByte());
        hbm$syncSet$HeaterOilburnerBlockEntity$maxBurnRate(input.readByte());
        hbm$syncSet$HeaterOilburnerBlockEntity$maxHeatEnergy(input.readInt());
    }

    @Override
    public long syncUnitMask() {
        return 0xfL;
    }

    @Override
    public void writeSyncUnit(int unit, ByteBuf output) {
        switch (unit) {
            case 0 -> this.tank.packetSerialize(output);
            case 1 -> output.writeBoolean(this.isOn);
            case 2 -> output.writeInt(this.heatEnergy);
            case 3 -> writeSetting(output);
            default -> throw new IllegalArgumentException();
        }
    }

    @Override
    public void readSyncUnit(int unit, ByteBuf input) {
        switch (unit) {
            case 0 -> this.tank.packetDeserialize(input);
            case 1 -> this.hbm$syncSet$HeaterOilburnerBlockEntity$isOn(input.readBoolean());
            case 2 -> this.hbm$syncSet$HeaterOilburnerBlockEntity$heatEnergy(input.readInt());
            case 3 -> readSetting(input);
            default -> throw new IllegalArgumentException();
        }
    }

    public final void hbm$syncSet$HeaterOilburnerBlockEntity$isOn(boolean next) {
        if (this.isOn != next) {
            this.isOn = next;
            if ((1L << 1) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 1L << 1);
        }
    }

    public final void hbm$syncSet$HeaterOilburnerBlockEntity$burnRate(int next) {
        if (this.burnRate != next) {
            this.burnRate = next;
            if ((1L << 3) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 1L << 3);
        }
    }

    public final void hbm$syncSet$HeaterOilburnerBlockEntity$maxBurnRate(int next) {
        if (this.maxBurnRate != next) {
            this.maxBurnRate = next;
            if ((1L << 3) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 1L << 3);
        }
    }

    public final void hbm$syncSet$HeaterOilburnerBlockEntity$maxHeatEnergy(int next) {
        if (this.maxHeatEnergy != next) {
            this.maxHeatEnergy = next;
            if ((1L << 3) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 1L << 3);
        }
    }

    public final void hbm$syncSet$HeaterOilburnerBlockEntity$heatEnergy(int next) {
        if (this.heatEnergy != next) {
            this.heatEnergy = next;
            if ((1L << 2) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 1L << 2);
        }
    }

    static {
        com.hbm.packet.SyncBindings.field(HeaterOilburnerBlockEntity.class, "tank", 3, 1L << 0);
    }
}
