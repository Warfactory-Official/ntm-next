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

import com.hbm.api.energymk2.EnergyHandler;
import com.hbm.api.energymk2.EnergyItem;
import com.hbm.api.energymk2.ItemEnergyTransfer;
import com.hbm.api.fluidmk2.PlainFluidReceiver;
import com.hbm.api.redstoneoverradio.RadioCommandParser;
import com.hbm.api.redstoneoverradio.RadioControlHandler;
import com.hbm.api.redstoneoverradio.RadioValueProvider;
import com.hbm.blockentity.MachineBlockEntity;
import com.hbm.blocks.ModBlockEntities;
import com.hbm.entity.ModEntities;
import com.hbm.entity.missile.EntityRocketLambda;
import com.hbm.inventory.container.MenuLaunchpadLambda;
import com.hbm.inventory.fluid.NTMFluids;
import com.hbm.inventory.fluid.tank.FluidTankAccess;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import com.hbm.items.ModItems;
import com.hbm.items.SatelliteFrequencyProvider;
import com.hbm.items.machine.FluidContainerInfiniteItem;
import com.hbm.packet.SyncUnitSchema;
import com.hbm.sound.ModSounds;
import com.hbm.sound.SoundHandle;
import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

public final class BlockEntityLaunchpadLambda extends MachineBlockEntity
        implements FluidTankAccess,
                EnergyHandler,
                PlainFluidReceiver,
                MenuProvider,
                SyncUnitSchema,
                RadioControlHandler,
                RadioValueProvider {

    public static final int SLOT_COUNT = 7;
    public static final int INDEX_DOORS = 0;
    public static final int INDEX_ERECTOR = 1;
    public static final int INDEX_ROTOR = 2;
    public static final int INDEX_CLAMPS = 3;
    public static final int INDEX_PISTONS = 4;
    public static final long MAX_POWER = 1_000_000L;
    public static final long CONSUMPTION = 10_000L;
    public static final int TANK_CAPACITY = 64_000;
    public static final int LAUNCH_FUEL = 24_000;
    public static final int COUNTDOWN_DURATION = 200;
    public static @Nullable Consumer<BlockEntityLaunchpadLambda> CLIENT_EFFECTS;

    public long power;
    public final FluidTankNTM fuelTank = new FluidTankNTM(TANK_CAPACITY);
    public final FluidTankNTM oxidizerTank = new FluidTankNTM(TANK_CAPACITY);
    private final FluidTankNTM[] tanks = {fuelTank, oxidizerTank};
    public boolean erected;
    public boolean erecting;
    public boolean autolaunch;
    public int countdown;
    public final float[] target = new float[5];
    public final float[] positions = new float[5];
    public final float[] prevPositions = new float[5];
    public final float[] speed = new float[5];
    public final float[] syncPositions = new float[5];
    private int turnProgress;
    public int animationDelay;
    public final SoundHandle[] audio = new SoundHandle[4];

    public BlockEntityLaunchpadLambda(BlockPos pos, BlockState state) {
        super(ModBlockEntities.LAUNCHPAD_LAMBDA.get(), pos, state, SLOT_COUNT);
        fuelTank.setTankType(NTMFluids.GASOLINE_LEADED);
        oxidizerTank.setTankType(NTMFluids.PEROXIDE);
    }

    @Override
    public void tickServer() {
        long priorPower = power;
        hbm$syncSet$BlockEntityLaunchpadLambda$power(
                (long) (power + (ItemEnergyTransfer.extract(this, 6, MAX_POWER - power, false))));
        boolean changed = fuelTank.loadTank(2, 3, inventory) || power != priorPower;
        changed |= oxidizerTank.loadTank(4, 5, inventory);
        if (!hasRocketLoaded()) {
            changed |= erected || erecting || countdown != 0;
            hbm$syncSet$BlockEntityLaunchpadLambda$erected(false);
            hbm$syncSet$BlockEntityLaunchpadLambda$erecting(false);
            hbm$syncSet$BlockEntityLaunchpadLambda$countdown(0);
        }
        if (power >= CONSUMPTION) {
            updateStates();
            move();
            hbm$syncSet$BlockEntityLaunchpadLambda$power((long) (power - (CONSUMPTION)));
            changed = true;
            if (autolaunch && erected && canLaunch() && countdown <= 0)
                hbm$syncSet$BlockEntityLaunchpadLambda$countdown(COUNTDOWN_DURATION);
        }
        if (changed) setChanged();
        networkPackNT(300);
    }

    @Override
    public void tickClient() {
        for (int i = 0; i < positions.length; i++) {
            prevPositions[i] = positions[i];
            if (turnProgress > 0)
                hbm$syncArraySet$BlockEntityLaunchpadLambda$positions(
                        positions,
                        i,
                        (float)
                                (positions[i]
                                        + ((syncPositions[i] - positions[i]) / turnProgress)));
            else
                hbm$syncArraySet$BlockEntityLaunchpadLambda$positions(
                        positions, i, syncPositions[i]);
        }
        if (turnProgress > 0) turnProgress--;
        if (CLIENT_EFFECTS != null) CLIENT_EFFECTS.accept(this);
    }

    public void updateStates() {
        if (finishedAllMoving() && erecting && !erected) {
            if (erectorDown() && doorsClosed()) {
                setTarget(INDEX_DOORS, 3F, 3F, 60);
                setTarget(INDEX_PISTONS, 0F, 1F, 1);
                setTarget(INDEX_CLAMPS, 0F, 1F, 1);
                setTarget(INDEX_ROTOR, 180F, 180F, 1);
            } else if (erectorDown() && doorsOpen()) {
                animationDelay = 20;
                setTarget(INDEX_ERECTOR, 27F, 27F, 100);
            } else if (erectorUp() && rotorDown()) {
                animationDelay = 20;
                setTarget(INDEX_ROTOR, 0F, 180F, 60);
                setTarget(INDEX_DOORS, 0F, 3F, 60);
            } else if (erectorUp() && rotorUp() && doorsClosed()) {
                animationDelay = 20;
                setTarget(INDEX_ERECTOR, 25F, 2F, 60);
            } else if (erectorCenter() && rotorUp() && doorsClosed()) {
                hbm$syncSet$BlockEntityLaunchpadLambda$erected(true);
                setChanged();
            } else {
                hbm$syncSet$BlockEntityLaunchpadLambda$erecting(false);
                setChanged();
            }
        }
        if (erected && countdown <= 20 && countdown > 0) {
            hbm$syncSet$BlockEntityLaunchpadLambda$erecting(false);
            setChanged();
        }
        if (finishedAllMoving() && !erecting) {
            setTarget(INDEX_DOORS, 0F, 3F, 60);
            if (clampsOn()) {
                setTarget(INDEX_PISTONS, 0.75F, 0.75F, 20);
            } else if (clampsOff() && clampsDown()) {
                animationDelay = 10;
                setTarget(INDEX_CLAMPS, 90F, 90F, 40);
            } else if (clampsUp() && !erectorDown()) {
                animationDelay = 20;
                setTarget(INDEX_ERECTOR, 0F, 25F, 100);
            } else if (erectorDown() && doorsClosed() && hasRocketLoaded()) {
                hbm$syncSet$BlockEntityLaunchpadLambda$erecting(true);
                setChanged();
            }
        }
        if (erected && countdown > 0) {
            hbm$syncSet$BlockEntityLaunchpadLambda$countdown((int) (countdown - 1));
            if (countdown <= 0) {
                setChanged();
                level.playSound(
                        null,
                        worldPosition,
                        ModSounds.SOYUZ_TAKEOFF.get(),
                        SoundSource.BLOCKS,
                        100F,
                        1.1F);
                liftOff();
            }
        }
    }

    public void setTarget(int index, float value, float span, int duration) {
        hbm$syncArraySet$BlockEntityLaunchpadLambda$target(target, index, value);
        speed[index] = (span <= 0 ? 1F : span) / duration;
    }

    public void move() {
        if (animationDelay > 0) animationDelay--;
        for (int i = 0; i < positions.length; i++) {
            prevPositions[i] = positions[i];
            if (animationDelay > 0) continue;
            if (Math.abs(positions[i] - target[i]) <= speed[i])
                hbm$syncArraySet$BlockEntityLaunchpadLambda$positions(positions, i, target[i]);
            else if (positions[i] < target[i])
                hbm$syncArraySet$BlockEntityLaunchpadLambda$positions(
                        positions, i, (float) (positions[i] + (speed[i])));
            else
                hbm$syncArraySet$BlockEntityLaunchpadLambda$positions(
                        positions, i, (float) (positions[i] - (speed[i])));
        }
    }

    public void liftOff() {
        EntityRocketLambda rocket = new EntityRocketLambda(ModEntities.LAMBDA_ROCKET.get(), level);
        rocket.snapTo(
                worldPosition.getX() + 0.5D,
                worldPosition.getY() + 2D,
                worldPosition.getZ() + 0.5D,
                0F,
                0F);
        rocket.setSat(getItem(1).copy());
        level.addFreshEntity(rocket);
        fuelTank.setFill(fuelTank.getFill() - LAUNCH_FUEL);
        oxidizerTank.setFill(oxidizerTank.getFill() - LAUNCH_FUEL);
        setItem(0, ItemStack.EMPTY);
        setItem(1, ItemStack.EMPTY);
        hbm$syncSet$BlockEntityLaunchpadLambda$erected(false);
        setChanged();
    }

    public boolean canLaunch() {
        ItemStack satellite = getItem(1);
        return hasRocketLoaded()
                && hasAllFuel()
                && power >= CONSUMPTION
                && !satellite.isEmpty()
                && canPlaceItem(1, satellite)
                && !LaunchpadSoyuzBlockEntity.needsOrbiter(satellite);
    }

    public boolean hasRocketLoaded() {
        return getItem(0).is(ModItems.MISSILE_LAMBDA.get());
    }

    public boolean hasAllFuel() {
        return hasJetFuel() && hasOxidizer();
    }

    public boolean hasJetFuel() {
        return fuelTank.getFill() >= LAUNCH_FUEL;
    }

    public boolean hasOxidizer() {
        return oxidizerTank.getFill() >= LAUNCH_FUEL;
    }

    public boolean finishedMoving(int index) {
        return positions[index] == target[index];
    }

    public boolean wasMoving(int index) {
        return positions[index] != prevPositions[index];
    }

    public boolean finishedAllMoving() {
        for (int i = 0; i < positions.length; i++) if (!finishedMoving(i)) return false;
        return true;
    }

    public float getInterpPos(int index, float partialTick) {
        return prevPositions[index] + (positions[index] - prevPositions[index]) * partialTick;
    }

    public boolean doorsClosed() {
        return positions[INDEX_DOORS] == 0F;
    }

    public boolean doorsOpen() {
        return positions[INDEX_DOORS] == 3F;
    }

    public boolean erectorDown() {
        return positions[INDEX_ERECTOR] == 0F;
    }

    public boolean erectorCenter() {
        return positions[INDEX_ERECTOR] == 25F;
    }

    public boolean erectorUp() {
        return positions[INDEX_ERECTOR] == 27F;
    }

    public boolean rotorUp() {
        return positions[INDEX_ROTOR] == 0F;
    }

    public boolean rotorDown() {
        return positions[INDEX_ROTOR] == 180F;
    }

    public boolean clampsOn() {
        return positions[INDEX_PISTONS] == 0F;
    }

    public boolean clampsOff() {
        return positions[INDEX_PISTONS] == 0.75F;
    }

    public boolean clampsUp() {
        return positions[INDEX_CLAMPS] == 90F;
    }

    public boolean clampsDown() {
        return positions[INDEX_CLAMPS] == 0F;
    }

    private static final int[] ACCESSIBLE = {0, 1};

    @Override
    public int[] getSlotsForFace(Direction side) {
        return ACCESSIBLE;
    }

    static boolean fluidContainer(ItemStack stack, FluidTankNTM tank) {
        return stack.getItem() instanceof FluidContainerInfiniteItem
                || FluidTankNTM.containerContent(stack, tank.getFluid()) > 0;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return switch (slot) {
            case 0 -> stack.is(ModItems.MISSILE_LAMBDA.get());
            case 1 ->
                    stack.getItem() instanceof SatelliteFrequencyProvider
                            && !LaunchpadSoyuzBlockEntity.needsOrbiter(stack);
            case 2 -> fluidContainer(stack, fuelTank);
            case 3, 5 -> false;
            case 4 -> fluidContainer(stack, oxidizerTank);
            case 6 -> EnergyItem.matches(stack);
            default -> true;
        };
    }

    @Override
    protected double interactionRangeSq() {
        return 24D * 24D;
    }

    public void setAutolaunch(boolean automatic) {
        if (autolaunch != automatic) {
            hbm$syncSet$BlockEntityLaunchpadLambda$autolaunch(automatic);
            markChanged();
        }
    }

    public void launchFromControl() {
        if (canLaunch() && countdown != COUNTDOWN_DURATION) {
            hbm$syncSet$BlockEntityLaunchpadLambda$countdown(COUNTDOWN_DURATION);
            markChanged();
        }
    }

    @Override
    public String[] getFunctionInfo() {
        return new String[] {
            RadioCommandParser.VAL + "countdown",
            RadioCommandParser.VAL + "power",
            RadioCommandParser.VAL + "fuel",
            RadioCommandParser.VAL + "oxidizer",
            RadioCommandParser.VAL + "isauto",
            RadioCommandParser.VAL + "canlaunch",
            RadioCommandParser.FUN + "launch",
            RadioCommandParser.FUN + "setauto" + RadioCommandParser.NAME_SEP + "on/off"
        };
    }

    @Override
    public String getRadioValue(String name) {
        return switch (name) {
            case RadioCommandParser.VAL + "countdown" -> Integer.toString(countdown);
            case RadioCommandParser.VAL + "power" -> Long.toString(power);
            case RadioCommandParser.VAL + "fuel" -> Integer.toString(fuelTank.getFill());
            case RadioCommandParser.VAL + "oxidizer" -> Integer.toString(oxidizerTank.getFill());
            case RadioCommandParser.VAL + "isauto" -> autolaunch ? "1" : "0";
            case RadioCommandParser.VAL + "canlaunch" -> canLaunch() ? "1" : "0";
            default -> null;
        };
    }

    @Override
    public void runRadioFunction(String name, String[] params) {
        if ((RadioCommandParser.FUN + "setauto").equals(name) && params.length == 1)
            setAutolaunch(RadioCommandParser.boolParam(params[0]));
        else if ((RadioCommandParser.FUN + "launch").equals(name)) launchFromControl();
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        for (int i = 0; i < audio.length; i++) {
            if (audio[i] != null) {
                audio[i].stop();
                audio[i] = null;
            }
        }
    }

    @Override
    public long getPower() {
        return power;
    }

    @Override
    public void setPower(long value) {
        if (power != value) setChanged();
        hbm$syncSet$BlockEntityLaunchpadLambda$power(value);
    }

    @Override
    public long getMaxPower() {
        return MAX_POWER;
    }

    @Override
    public int tankCount() {
        return tanks.length;
    }

    @Override
    public FluidTankNTM tank(int index) {
        return tanks[index];
    }

    @Override
    public long getDemand(Fluid type, int pressure) {
        if (pressure != 0) return 0;
        long demand = 0;
        for (FluidTankNTM tank : tanks)
            if (tank.accepts(type)) demand += tank.getMaxFill() - tank.getFill();
        return demand;
    }

    @Override
    public long transferFluid(Fluid type, int pressure, long amount) {
        if (pressure != 0) return amount;
        long left = amount;
        for (FluidTankNTM tank : tanks) {
            if (left <= 0) break;
            if (tank.accepts(type))
                left -= tank.fill(type, (int) Math.min(left, Integer.MAX_VALUE), true);
        }
        if (left != amount) setChanged();
        return left;
    }

    @Override
    public long syncUnitMask() {
        return super.syncUnitMask() | 0x1fL;
    }

    @Override
    public void writeSyncUnit(int unit, ByteBuf output) {
        switch (unit) {
            case 0 -> output.writeLong(power);
            case 1 -> fuelTank.packetSerialize(output);
            case 2 -> oxidizerTank.packetSerialize(output);
            case 3 -> {
                output.writeBoolean(erecting);
                output.writeBoolean(erected);
                output.writeBoolean(autolaunch);
                output.writeInt(countdown);
                for (float value : target) output.writeFloat(value);
            }
            case 4 -> {
                for (float value : positions) output.writeFloat(value);
            }
            default -> super.writeSyncUnit(unit, output);
        }
    }

    @Override
    public void readSyncUnit(int unit, ByteBuf input) {
        switch (unit) {
            case 0 -> hbm$syncSet$BlockEntityLaunchpadLambda$power(input.readLong());
            case 1 -> fuelTank.packetDeserialize(input);
            case 2 -> oxidizerTank.packetDeserialize(input);
            case 3 -> {
                hbm$syncSet$BlockEntityLaunchpadLambda$erecting(input.readBoolean());
                hbm$syncSet$BlockEntityLaunchpadLambda$erected(input.readBoolean());
                hbm$syncSet$BlockEntityLaunchpadLambda$autolaunch(input.readBoolean());
                hbm$syncSet$BlockEntityLaunchpadLambda$countdown(input.readInt());
                for (int i = 0; i < target.length; i++)
                    hbm$syncArraySet$BlockEntityLaunchpadLambda$target(
                            target, i, input.readFloat());
            }
            case 4 -> {
                for (int i = 0; i < syncPositions.length; i++) {
                    float value = input.readFloat();
                    if (syncPositions[i] != value) {
                        syncPositions[i] = value;
                        turnProgress = 3;
                    }
                }
            }
            default -> super.readSyncUnit(unit, input);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        hbm$syncSet$BlockEntityLaunchpadLambda$power(input.getLongOr("power", 0L));
        input.child("fuel").ifPresent(fuelTank::deserialize);
        input.child("oxidizer").ifPresent(oxidizerTank::deserialize);
        hbm$syncSet$BlockEntityLaunchpadLambda$erected(input.getBooleanOr("erected", false));
        hbm$syncSet$BlockEntityLaunchpadLambda$erecting(input.getBooleanOr("erecting", false));
        hbm$syncSet$BlockEntityLaunchpadLambda$autolaunch(input.getBooleanOr("autolaunch", false));
        hbm$syncSet$BlockEntityLaunchpadLambda$countdown(input.getIntOr("countdown", 0));
        animationDelay = input.getIntOr("animationDelay", 0);
        loadFloats(input, "positions", positions);
        loadFloats(input, "speed", speed);
        loadFloats(input, "target", target);
        System.arraycopy(positions, 0, prevPositions, 0, positions.length);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putLong("power", power);
        fuelTank.serialize(output.child("fuel"));
        oxidizerTank.serialize(output.child("oxidizer"));
        output.putBoolean("erected", erected);
        output.putBoolean("erecting", erecting);
        output.putBoolean("autolaunch", autolaunch);
        output.putInt("countdown", countdown);
        output.putInt("animationDelay", animationDelay);
        saveFloats(output, "positions", positions);
        saveFloats(output, "speed", speed);
        saveFloats(output, "target", target);
    }

    private static void loadFloats(ValueInput input, String key, float[] values) {
        input.read(key, Codec.FLOAT.listOf())
                .ifPresent(
                        saved -> {
                            assert saved.size() == values.length;
                            for (int i = 0; i < values.length; i++) values[i] = saved.get(i);
                        });
    }

    private static void saveFloats(ValueOutput output, String key, float[] values) {
        List<Float> saved = new ArrayList<>(values.length);
        for (float value : values) saved.add(value);
        output.store(key, Codec.FLOAT.listOf(), saved);
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable(getBlockState().getBlock().getDescriptionId());
    }

    @Override
    public Component getDisplayName() {
        return getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new MenuLaunchpadLambda(containerId, inventory, this);
    }

    public final void hbm$syncSet$BlockEntityLaunchpadLambda$power(long next) {
        if (this.power != next) {
            this.power = next;
            if ((1L) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 1L);
        }
    }

    public final void hbm$syncSet$BlockEntityLaunchpadLambda$erected(boolean next) {
        if (this.erected != next) {
            this.erected = next;
            if ((1L << 3) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 1L << 3);
        }
    }

    public final void hbm$syncSet$BlockEntityLaunchpadLambda$erecting(boolean next) {
        if (this.erecting != next) {
            this.erecting = next;
            if ((1L << 3) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 1L << 3);
        }
    }

    public final void hbm$syncSet$BlockEntityLaunchpadLambda$autolaunch(boolean next) {
        if (this.autolaunch != next) {
            this.autolaunch = next;
            if ((1L << 3) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 1L << 3);
        }
    }

    public final void hbm$syncSet$BlockEntityLaunchpadLambda$countdown(int next) {
        if (this.countdown != next) {
            this.countdown = next;
            if ((1L << 3) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 1L << 3);
        }
    }

    public final float hbm$syncArraySet$BlockEntityLaunchpadLambda$target(
            float[] array, int index, float next) {
        if (Float.floatToRawIntBits(array[index]) != Float.floatToRawIntBits(next)) {
            array[index] = next;
            if (array == this.target) {
                syncArrayChanged(array, index, 3, 1L << 3);
            }
        }
        return next;
    }

    public final float hbm$syncArraySet$BlockEntityLaunchpadLambda$positions(
            float[] array, int index, float next) {
        if (Float.floatToRawIntBits(array[index]) != Float.floatToRawIntBits(next)) {
            array[index] = next;
            if (array == this.positions) {
                syncArrayChanged(array, index, 3, 1L << 4);
            }
        }
        return next;
    }

    static {
        com.hbm.packet.SyncBindings.field(BlockEntityLaunchpadLambda.class, "fuelTank", 3, 1L << 1);
        com.hbm.packet.SyncBindings.field(
                BlockEntityLaunchpadLambda.class, "oxidizerTank", 3, 1L << 2);
        com.hbm.packet.SyncBindings.field(BlockEntityLaunchpadLambda.class, "target", 3, 1L << 3);
        com.hbm.packet.SyncBindings.field(
                BlockEntityLaunchpadLambda.class, "positions", 3, 1L << 4);
    }
}
