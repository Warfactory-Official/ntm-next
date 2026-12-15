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

package com.hbm.blockentity.machine;

import com.hbm.api.energymk2.EnergyHandler;
import com.hbm.api.energymk2.EnergyItem;
import com.hbm.api.energymk2.ItemEnergyTransfer;
import com.hbm.api.redstoneoverradio.RadioCommandParser;
import com.hbm.api.redstoneoverradio.RadioControlHandler;
import com.hbm.api.redstoneoverradio.RadioValueProvider;
import com.hbm.blockentity.MachineBlockEntity;
import com.hbm.blocks.ModBlockEntities;
import com.hbm.blocks.machine.TrackingRadarBlock;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.handler.radio.RadioSystem;
import com.hbm.inventory.container.TrackingRadarMenu;
import com.hbm.items.machine.BatteryCreativeItem;
import com.hbm.packet.SyncUnitSchema;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.satellites.RadiationBursts;
import com.hbm.saveddata.satellites.Satellite;
import com.hbm.saveddata.satellites.SatelliteRayEvents;
import com.hbm.saveddata.satellites.SatelliteType;
import com.hbm.sound.ModSounds;
import com.hbm.sound.WorldSounds;
import com.hbm.util.ChunkUtil;
import com.hbm.util.TickPhase;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

public class TrackingRadarBlockEntity extends MachineBlockEntity
        implements EnergyHandler,
                MenuProvider,
                SyncUnitSchema,
                RadioValueProvider,
                RadioControlHandler {

    public static final long MAX_POWER = 100_000_000L;
    public static final long CONSUMPTION = 1_000_000L;
    public static final int MODE_NONE = -1;
    public static final int MODE_PRIMARY = 0;
    public static final int MODE_SECONDARY = 1;
    public static final int MODE_TERTIARY = 2;
    public static final int FEED_TICKS = 20;
    private static final double MAX_SPEED = 1D / 300D;
    private static final float ANGULAR_STEP = 0.25F;
    private static final float ACTIVE_ROTATION = -15F;
    private static final float ACTIVE_LIFT = -45F;
    private static final float IDLE_ROTATION = 0F;
    private static final float IDLE_LIFT = -85F;
    private static final String[] PRIMARY_INFO = {
        "VAL:detectioncount",
        "FUN:sec!x:y:z:data",
        "FUN:tert!x:y:z:data",
        "FUN:getdata!index:returnfreq",
        "FUN:clear"
    };
    private static final String[] FEEDING_INFO = {
        "VAL:datastream", PRIMARY_INFO[1], PRIMARY_INFO[2], PRIMARY_INFO[3], PRIMARY_INFO[4]
    };
    private static final Codec<KnownSatellite> KNOWN_CODEC =
            RecordCodecBuilder.create(
                    i ->
                            i.group(
                                            Codec.INT
                                                    .fieldOf("freq")
                                                    .forGetter(KnownSatellite::frequency),
                                            Codec.INT.fieldOf("x").forGetter(KnownSatellite::x),
                                            Codec.INT.fieldOf("y").forGetter(KnownSatellite::y),
                                            Codec.INT.fieldOf("z").forGetter(KnownSatellite::z))
                                    .apply(i, KnownSatellite::new));

    private long power;
    private int mode;

    {
        hbm$syncSet$TrackingRadarBlockEntity$mode(MODE_NONE);
    }

    private int secondaryTicks;
    private int tertiaryTicks;
    private double progress;
    private boolean active;
    private List<Contact> contacts;

    {
        hbm$syncSet$TrackingRadarBlockEntity$contacts(List.of());
    }

    private final List<KnownSatellite> known = new ArrayList<>();
    private int dataStream;
    private @Nullable BlockPos secondary;
    private @Nullable BlockPos tertiary;
    private final BlockPos.MutableBlockPos skyCursor = new BlockPos.MutableBlockPos();
    private float rotation = IDLE_ROTATION;
    private float previousRotation = IDLE_ROTATION;
    private float lift = IDLE_LIFT;
    private float previousLift = IDLE_LIFT;

    public TrackingRadarBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TRACKING_RADAR.get(), pos, state, 1);
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.machineTrackingRadar");
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return EnergyItem.matches(stack) || stack.getItem() instanceof BatteryCreativeItem;
    }

    @Override
    public void tickServer() {
        var server = (ServerLevel) level;
        long before = power;
        boolean dirty = false;
        hbm$syncSet$TrackingRadarBlockEntity$power(
                (long) (power + (ItemEnergyTransfer.extract(this, 0, MAX_POWER - power, false))));

        if (mode == MODE_NONE) {
            hbm$syncSet$TrackingRadarBlockEntity$active(false);
        } else {
            hbm$syncSet$TrackingRadarBlockEntity$active(
                    power >= CONSUMPTION
                            && MultiblockCoreBlock.openSky(
                                    server, worldPosition, TrackingRadarBlock.HEIGHT, skyCursor));
            if (active) {
                hbm$syncSet$TrackingRadarBlockEntity$power((long) (power - (CONSUMPTION)));
                if (TickPhase.every(this, 20)) {
                    SatelliteRayEvents.report(
                            server, worldPosition, SatelliteRayEvents.RADIO_WAVES, 300);
                    RadiationBursts.report(
                            server,
                            60,
                            RadiationBursts.Intensity.MEDIUM,
                            worldPosition.getX(),
                            worldPosition.getZ());
                }
            }

            if (mode == MODE_PRIMARY) {
                double speed = active ? processingSpeed() : 0D;
                if (speed > 0) {
                    hbm$syncSet$TrackingRadarBlockEntity$progress((double) (progress + (speed)));
                    if (progress >= 1D) {
                        hbm$syncSet$TrackingRadarBlockEntity$progress((double) (progress - (1D)));
                        discover();
                    }
                    dirty = true;
                }
            } else if (TickPhase.every(this, 20)) {
                dataStream = server.getRandom().nextInt();
                dirty = true;
            }
        }

        if (secondaryTicks > 0) {
            hbm$syncSet$TrackingRadarBlockEntity$secondaryTicks((int) (secondaryTicks - 1));
            dirty = true;
        }
        if (tertiaryTicks > 0) {
            hbm$syncSet$TrackingRadarBlockEntity$tertiaryTicks((int) (tertiaryTicks - 1));
            dirty = true;
        }
        if (dirty || power != before) setChanged();

        if (!isMuffled() && active && TickPhase.every(this, 60)) {
            WorldSounds.machine(
                    server,
                    null,
                    worldPosition,
                    ModSounds.SONAR_PING.get(),
                    SoundSource.BLOCKS,
                    2.0F,
                    1.25F);
        }

        publishContacts(SatelliteSavedData.at(server, worldPosition.getX(), worldPosition.getZ()));
        networkPackNT(100);
    }

    public double processingSpeed() {
        if (secondaryTicks <= 0 || tertiaryTicks <= 0 || secondary == null || tertiary == null)
            return 0D;
        double toSecondary = horizontal(worldPosition, secondary);
        double toTertiary = horizontal(worldPosition, tertiary);
        double between = horizontal(secondary, tertiary);
        double shortest = Math.min(toSecondary, Math.min(toTertiary, between));
        return Math.min(shortest * MAX_SPEED / 1_000D, MAX_SPEED);
    }

    private static double horizontal(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    public void discover() {
        var server = (ServerLevel) level;
        var sats = SatelliteSavedData.at(server, worldPosition.getX(), worldPosition.getZ()).sats;
        if (sats.isEmpty()) return;
        int pick = server.getRandom().nextInt(sats.size());
        for (var entry : sats.entrySet()) {
            if (pick-- > 0) continue;
            var satellite = entry.getValue();
            if (!satellite.trackable()) return;
            int frequency = entry.getKey();
            for (var sat : known) if (sat.names(frequency, satellite)) return;
            known.add(
                    new KnownSatellite(
                            frequency, satellite.posX(), satellite.posY(), satellite.posZ()));
            return;
        }
    }

    private void publishContacts(SatelliteSavedData registry) {
        int index = 0;
        boolean unchanged = true;
        for (var sat : known) {
            var satellite = sat.inOrbit(registry);
            if (satellite == null) continue;
            if (unchanged
                    && (index >= contacts.size()
                            || !contacts.get(index).matches(satellite.kind(), sat))) {
                unchanged = false;
            }
            index++;
        }
        if (unchanged && index == contacts.size()) return;
        var next = new ArrayList<Contact>(index);
        for (var sat : known) {
            var satellite = sat.inOrbit(registry);
            if (satellite != null)
                next.add(new Contact(satellite.kind(), sat.x(), sat.y(), sat.z()));
        }
        hbm$syncSet$TrackingRadarBlockEntity$contacts(List.copyOf(next));
    }

    @Override
    public void tickClient() {
        previousRotation = rotation;
        previousLift = lift;
        rotation = approach(rotation, active ? ACTIVE_ROTATION : IDLE_ROTATION);
        lift = approach(lift, active ? ACTIVE_LIFT : IDLE_LIFT);
    }

    private static float approach(float current, float target) {
        return current < target
                ? Math.min(current + ANGULAR_STEP, target)
                : Math.max(current - ANGULAR_STEP, target);
    }

    public float rotation(float partialTick) {
        return previousRotation + (rotation - previousRotation) * partialTick;
    }

    public float lift(float partialTick) {
        return previousLift + (lift - previousLift) * partialTick;
    }

    public void toggleMode(int selected) {
        hbm$syncSet$TrackingRadarBlockEntity$mode(mode == selected ? MODE_NONE : selected);
        setChanged();
    }

    public int mode() {
        return mode;
    }

    public boolean active() {
        return active;
    }

    public double progress() {
        return progress;
    }

    public int secondaryTicks() {
        return secondaryTicks;
    }

    public int tertiaryTicks() {
        return tertiaryTicks;
    }

    public int dataStream() {
        return dataStream;
    }

    public List<KnownSatellite> known() {
        return known;
    }

    public List<Contact> contacts() {
        return contacts;
    }

    @Override
    public String[] getFunctionInfo() {
        return mode > MODE_PRIMARY ? FEEDING_INFO : PRIMARY_INFO;
    }

    @Override
    public @Nullable String getRadioValue(String key) {
        if (mode > MODE_PRIMARY && key.equals("VAL:datastream")) {
            return (mode == MODE_SECONDARY ? "sec" : "tert")
                    + RadioCommandParser.NAME_SEP
                    + worldPosition.getX()
                    + RadioCommandParser.PARAM_SEP
                    + worldPosition.getY()
                    + RadioCommandParser.PARAM_SEP
                    + worldPosition.getZ()
                    + RadioCommandParser.PARAM_SEP
                    + dataStream;
        }
        if (mode == MODE_PRIMARY && key.equals("VAL:detectioncount"))
            return Integer.toString(known.size());
        return null;
    }

    @Override
    public void runRadioFunction(String key, String[] params) {
        switch (key) {
            case "FUN:sec" -> {
                if (params.length != 4) return;
                var feeder = validFeeder(params, MODE_SECONDARY);
                if (feeder == null) return;
                secondary = feeder;
                hbm$syncSet$TrackingRadarBlockEntity$secondaryTicks(FEED_TICKS);
                setChanged();
            }
            case "FUN:tert" -> {
                if (params.length != 4) return;
                var feeder = validFeeder(params, MODE_TERTIARY);
                if (feeder == null) return;
                tertiary = feeder;
                hbm$syncSet$TrackingRadarBlockEntity$tertiaryTicks(FEED_TICKS);
                setChanged();
            }
            case "FUN:getdata" -> {
                if (params.length != 2) return;
                int index = RadioCommandParser.intParam(params[0]) - 1;
                if (index < 0 || index >= known.size()) return;
                var sat = known.get(index);
                RadioSystem.send(level, params[1], sat.x() + "-" + sat.y() + "-" + sat.z());
            }
            case "FUN:clear" -> {
                if (known.isEmpty()) return;
                known.clear();
                setChanged();
            }
            default -> {}
        }
    }

    private @Nullable BlockPos validFeeder(String[] params, int requiredMode) {
        var pos =
                new BlockPos(
                        RadioCommandParser.intParam(params[0]),
                        RadioCommandParser.intParam(params[1]),
                        RadioCommandParser.intParam(params[2]));
        int data = RadioCommandParser.intParam(params[3]);
        return ChunkUtil.blockEntityIfLoaded(level, pos) instanceof TrackingRadarBlockEntity feeder
                        && feeder.dataStream == data
                        && feeder.mode == requiredMode
                        && feeder.active
                ? pos
                : null;
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new TrackingRadarMenu(containerId, inventory, this);
    }

    @Override
    public long getPower() {
        return power;
    }

    @Override
    public long getMaxPower() {
        return MAX_POWER;
    }

    @Override
    public void setPower(long stored) {
        if (power != stored) {
            hbm$syncSet$TrackingRadarBlockEntity$power(stored);
            setChanged();
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        hbm$syncSet$TrackingRadarBlockEntity$power(input.getLongOr("power", 0));
        hbm$syncSet$TrackingRadarBlockEntity$progress(input.getDoubleOr("progress", 0));
        hbm$syncSet$TrackingRadarBlockEntity$mode(input.getIntOr("mode", MODE_NONE));
        dataStream = input.getIntOr("dataStream", 0);
        hbm$syncSet$TrackingRadarBlockEntity$secondaryTicks(
                input.getIntOr("lastSecondaryTimer", 0));
        hbm$syncSet$TrackingRadarBlockEntity$tertiaryTicks(input.getIntOr("lastTertiaryTimer", 0));
        secondary = input.read("lastSecondary", BlockPos.CODEC).orElse(null);
        tertiary = input.read("lastTertiary", BlockPos.CODEC).orElse(null);
        known.clear();
        known.addAll(input.read("knownSats", KNOWN_CODEC.listOf()).orElse(List.of()));
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putLong("power", power);
        output.putDouble("progress", progress);
        output.putInt("mode", mode);
        output.putInt("dataStream", dataStream);
        output.putInt("lastSecondaryTimer", secondaryTicks);
        output.putInt("lastTertiaryTimer", tertiaryTicks);
        if (secondary != null) output.store("lastSecondary", BlockPos.CODEC, secondary);
        if (tertiary != null) output.store("lastTertiary", BlockPos.CODEC, tertiary);
        output.store("knownSats", KNOWN_CODEC.listOf(), known);
    }

    @Override
    public long syncUnitMask() {
        return 127;
    }

    @Override
    public void writeSyncUnit(int unit, ByteBuf output) {
        switch (unit) {
            case 0 -> output.writeLong(power);
            case 1 -> output.writeByte(mode);
            case 2 -> output.writeByte(secondaryTicks);
            case 3 -> output.writeByte(tertiaryTicks);
            case 4 -> output.writeFloat((float) progress);
            case 5 -> output.writeBoolean(active);
            case 6 -> {
                output.writeInt(contacts.size());
                for (var contact : contacts) {
                    SatelliteType.STREAM_CODEC.encode(output, contact.kind());
                    output.writeInt(contact.x());
                    output.writeInt(contact.y());
                    output.writeInt(contact.z());
                }
            }
            default -> throw new IllegalArgumentException();
        }
    }

    @Override
    public void readSyncUnit(int unit, ByteBuf input) {
        switch (unit) {
            case 0 -> hbm$syncSet$TrackingRadarBlockEntity$power(input.readLong());
            case 1 -> hbm$syncSet$TrackingRadarBlockEntity$mode(input.readByte());
            case 2 -> hbm$syncSet$TrackingRadarBlockEntity$secondaryTicks(input.readByte());
            case 3 -> hbm$syncSet$TrackingRadarBlockEntity$tertiaryTicks(input.readByte());
            case 4 -> hbm$syncSet$TrackingRadarBlockEntity$progress(input.readFloat());
            case 5 -> hbm$syncSet$TrackingRadarBlockEntity$active(input.readBoolean());
            case 6 -> {
                int count = input.readInt();
                if (count < 0) throw new DecoderException("Negative tracking radar contact count");
                var next = new ArrayList<Contact>(count);
                for (int i = 0; i < count; i++) {
                    next.add(
                            new Contact(
                                    SatelliteType.STREAM_CODEC.decode(input),
                                    input.readInt(),
                                    input.readInt(),
                                    input.readInt()));
                }
                hbm$syncSet$TrackingRadarBlockEntity$contacts(List.copyOf(next));
            }
            default -> throw new IllegalArgumentException();
        }
    }

    public record KnownSatellite(int frequency, int x, int y, int z) {
        boolean names(int frequency, Satellite satellite) {
            return this.frequency == frequency
                    && x == satellite.posX()
                    && y == satellite.posY()
                    && z == satellite.posZ();
        }

        @Nullable Satellite inOrbit(SatelliteSavedData registry) {
            var satellite = registry.getSatFromFreq(frequency);
            return satellite != null && names(frequency, satellite) ? satellite : null;
        }
    }

    public record Contact(SatelliteType kind, int x, int y, int z) {
        boolean matches(SatelliteType kind, KnownSatellite sat) {
            return this.kind == kind && x == sat.x() && y == sat.y() && z == sat.z();
        }
    }

    public final void hbm$syncSet$TrackingRadarBlockEntity$power(long next) {
        if (this.power != next) {
            this.power = next;
            if ((1) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 1);
        }
    }

    public final void hbm$syncSet$TrackingRadarBlockEntity$mode(int next) {
        if (this.mode != next) {
            this.mode = next;
            if ((2) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 2);
        }
    }

    public final void hbm$syncSet$TrackingRadarBlockEntity$secondaryTicks(int next) {
        if (this.secondaryTicks != next) {
            this.secondaryTicks = next;
            if ((4) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 4);
        }
    }

    public final void hbm$syncSet$TrackingRadarBlockEntity$tertiaryTicks(int next) {
        if (this.tertiaryTicks != next) {
            this.tertiaryTicks = next;
            if ((8) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 8);
        }
    }

    public final void hbm$syncSet$TrackingRadarBlockEntity$progress(double next) {
        if (Double.doubleToRawLongBits(this.progress) != Double.doubleToRawLongBits(next)) {
            this.progress = next;
            if ((16) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 16);
        }
    }

    public final void hbm$syncSet$TrackingRadarBlockEntity$active(boolean next) {
        if (this.active != next) {
            this.active = next;
            if ((32) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 32);
        }
    }

    public final void hbm$syncSet$TrackingRadarBlockEntity$contacts(List<Contact> next) {
        if (this.contacts != next) {
            boolean bound = syncBound();
            if (bound) com.hbm.packet.SyncBindings.unbind(this, this.contacts);
            this.contacts = next;
            if (bound) bindSyncValue(next, 3, 64);
            if ((64) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 64);
        }
    }

    static {
        com.hbm.packet.SyncBindings.field(TrackingRadarBlockEntity.class, "contacts", 3, 64);
    }
}
