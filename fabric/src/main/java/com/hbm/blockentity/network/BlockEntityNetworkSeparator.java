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

package com.hbm.blockentity.network;

import com.hbm.api.energymk2.CableData;
import com.hbm.api.energymk2.EnergyCaps;
import com.hbm.api.energymk2.EnergyHandler;
import com.hbm.api.energymk2.PowerGraph;
import com.hbm.api.energymk2.PowerNetwork;
import com.hbm.api.redstoneoverradio.RadioCommandParser;
import com.hbm.api.redstoneoverradio.RadioControlHandler;
import com.hbm.api.redstoneoverradio.RadioValueProvider;
import com.hbm.blockentity.BlockEntityTicks;
import com.hbm.blockentity.GraphResident;
import com.hbm.blockentity.Synced;
import com.hbm.blocks.ModBlockEntities;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.client.ClientSyncRecovery;
import com.hbm.inventory.container.ModMenus;
import com.hbm.inventory.container.ScreenMenu;
import com.hbm.packet.BeSyncTable;
import com.hbm.packet.BlobSynced;
import com.hbm.packet.ChunkTrackerIndex;
import com.hbm.packet.PacketWire;
import com.hbm.packet.SyncAudience;
import com.hbm.packet.SyncBindings;
import com.hbm.packet.SyncSource;
import com.hbm.packet.SyncUnitFrame;
import com.hbm.packet.SyncUnitSchema;
import com.hbm.packet.SyncUnitState;
import com.hbm.packet.SyncWire;
import com.hbm.packet.WireReplayServer;
import com.hbm.platform.BlockLookupCache;
import com.hbm.platform.Caps;
import com.hbm.uninos.ConnectionPriority;
import com.hbm.uninos.graph.LevelNodeGraph;
import com.hbm.uninos.graph.NodeNetwork;
import com.hbm.util.ChunkUtil;
import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Optional;
import java.util.function.ToLongFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.VarLong;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

public class BlockEntityNetworkSeparator extends BlockEntity
        implements BlockEntityTicks,
                Synced,
                GraphResident,
                EnergyHandler,
                MenuProvider,
                ScreenMenu.Host,
                RadioValueProvider,
                RadioControlHandler,
                SyncUnitSchema {

    public static final long MAX_LIMIT = 10_000_000_000L;
    private static final ToLongFunction<EnergyHandler> OUTGOING_DEMAND =
            receiver ->
                    receiver instanceof BlockEntityNetworkSeparator separator
                            ? separator.actualLimit
                            : Math.min(
                                    receiver.getMaxPower() - receiver.getPower(),
                                    receiver.getReceiveRate());

    private long power;
    private long deltaTracker;
    public ConnectionPriority priority;

    {
        hbm$syncSet$BlockEntityNetworkSeparator$priority(ConnectionPriority.NORMAL);
    }

    public boolean redstone;
    public long configuredLimit;

    {
        hbm$syncSet$BlockEntityNetworkSeparator$configuredLimit(1_000L);
    }

    public long actualLimit = configuredLimit;
    public final long[] deltaTick = new long[20];
    public long deltaSecond;

    private @Nullable Direction cachedOutput;
    private @Nullable BlockLookupCache<EnergyHandler> outputReceiver;
    private boolean outputInForeignChunk;
    private final ArrayList<EnergyHandler> touching = new ArrayList<>(1);

    public BlockEntityNetworkSeparator(BlockPos pos, BlockState state) {
        super(ModBlockEntities.NETWORK_SEPARATOR.get(), pos, state);
    }

    public Direction output() {
        return getBlockState().getValue(MultiblockCoreBlock.FACING).getCounterClockWise();
    }

    public Direction intake() {
        return output().getOpposite();
    }

    @Override
    public void onGraphLoad(ServerLevel server) {
        refreshRedstone();
    }

    public void refreshRedstone() {
        hbm$syncSet$BlockEntityNetworkSeparator$redstone(
                level.hasNeighborSignal(worldPosition)
                        || level.hasNeighborSignal(worldPosition.relative(output()))
                        || level.hasNeighborSignal(worldPosition.relative(intake())));
    }

    public void tickServer() {
        long limit = configuredLimit;
        Direction direction = output();
        BlockPos contact = worldPosition.relative(direction, 2);
        long key = contact.asLong();
        ServerLevel server = (ServerLevel) level;
        LevelNodeGraph<CableData> graph = PowerGraph.get(server);
        EnergyHandler direct = null;
        if (graph.containsCell(key)) {
            NodeNetwork<CableData> net =
                    graph.isOpenAt(key, direction.getOpposite()) ? graph.networkAt(key) : null;
            if (net != null) {
                limit =
                        Math.min(
                                limit,
                                PowerNetwork.receiverDemand(server, graph, net, OUTGOING_DEMAND));
            }
        } else {
            direct = touchingReceiver(server, direction, contact);
            if (direct != null) limit = Math.min(limit, OUTGOING_DEMAND.applyAsLong(direct));
        }
        limit = Math.max(limit, power);
        if (limit != actualLimit) {
            actualLimit = limit;
            setChanged();
        }
        if (direct != null) {
            touching.add(direct);
            PowerNetwork.provideDirect(this, touching);
            touching.clear();
        }

        long total = deltaTick[0];
        for (int i = 1; i < deltaTick.length; i++) {
            total += deltaTick[i];
            hbm$syncArraySet$BlockEntityNetworkSeparator$deltaTick(deltaTick, i - 1, deltaTick[i]);
        }
        hbm$syncArraySet$BlockEntityNetworkSeparator$deltaTick(deltaTick, 19, deltaTracker);
        deltaTracker = 0L;
        hbm$syncSet$BlockEntityNetworkSeparator$deltaSecond(total);
        networkPackNT(15);
    }

    private @Nullable EnergyHandler touchingReceiver(
            ServerLevel server, Direction direction, BlockPos contact) {
        if (direction != cachedOutput) {
            cachedOutput = direction;
            outputReceiver =
                    Caps.createCache(EnergyCaps.RECEIVER, server, contact, direction.getOpposite());
            outputInForeignChunk =
                    contact.getX() >> 4 != worldPosition.getX() >> 4
                            || contact.getZ() >> 4 != worldPosition.getZ() >> 4;
        }
        if (outputInForeignChunk && ChunkUtil.chunkIfLoaded(server, contact) == null) return null;
        EnergyHandler receiver = outputReceiver.find();
        return receiver != null && receiver.canReceiveDirectly() ? receiver : null;
    }

    public boolean bufferMismatch() {
        return configuredLimit < actualLimit;
    }

    @Override
    public long getReceiveRate() {
        return redstone || bufferMismatch() ? 0L : actualLimit;
    }

    @Override
    public long getSendRate() {
        return redstone ? 0L : actualLimit;
    }

    @Override
    public long getMaxPower() {
        return actualLimit;
    }

    @Override
    public long getPower() {
        return power;
    }

    @Override
    public void setPower(long power) {
        this.power = power;
        setChanged();
    }

    @Override
    public void usePower(long power) {
        setPower(this.power - power);
        deltaTracker += power;
    }

    @Override
    public ConnectionPriority getEnergyTier() {
        return priority;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.distanceToSqr(
                        worldPosition.getX() + 0.5D,
                        worldPosition.getY() + 0.5D,
                        worldPosition.getZ() + 0.5D)
                <= 128D;
    }

    public void setControlSettings(boolean limitPresent, long limit, ConnectionPriority priority) {
        var nextLimit = limitPresent ? Math.clamp(limit, 0L, MAX_LIMIT) : configuredLimit;
        if (configuredLimit == nextLimit && this.priority == priority) return;
        hbm$syncSet$BlockEntityNetworkSeparator$configuredLimit(nextLimit);
        this.hbm$syncSet$BlockEntityNetworkSeparator$priority(priority);
        setChanged();
        networkPackNT(15);
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new ScreenMenu<>(ModMenus.NETWORK_SEPARATOR.get(), containerId, this);
    }

    @Override
    public String[] getFunctionInfo() {
        return new String[] {
            RadioCommandParser.VAL + "deltatick",
            RadioCommandParser.VAL + "deltasecond",
            RadioCommandParser.FUN + "setpriority" + RadioCommandParser.NAME_SEP + "priority (0-2)",
            RadioCommandParser.FUN + "setlimit" + RadioCommandParser.NAME_SEP + "limit"
        };
    }

    @Override
    public String getRadioValue(String name) {
        if ((RadioCommandParser.VAL + "deltatick").equals(name))
            return Long.toString(deltaTick[19]);
        if ((RadioCommandParser.VAL + "deltasecond").equals(name))
            return Long.toString(deltaSecond);
        return null;
    }

    @Override
    public void runRadioFunction(String name, String[] params) {
        if ((RadioCommandParser.FUN + "setpriority").equals(name) && params.length > 0) {
            hbm$syncSet$BlockEntityNetworkSeparator$priority(
                    ConnectionPriority.VALUES[RadioCommandParser.intParam(params[0], 0, 2) + 1]);
            setChanged();
        }
        if ((RadioCommandParser.FUN + "setlimit").equals(name) && params.length > 0) {
            hbm$syncSet$BlockEntityNetworkSeparator$configuredLimit(
                    RadioCommandParser.longParam(params[0], 0L, MAX_LIMIT));
            setChanged();
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        power = input.getLongOr("power", power);
        hbm$syncSet$BlockEntityNetworkSeparator$configuredLimit(
                Math.clamp(input.getLongOr("configuredLimit", configuredLimit), 0L, MAX_LIMIT));
        actualLimit = input.getLongOr("actualLimit", actualLimit);
        hbm$syncSet$BlockEntityNetworkSeparator$priority(
                ConnectionPriority.VALUES[
                        Math.clamp(
                                input.getByteOr("p", (byte) priority.ordinal()),
                                0,
                                ConnectionPriority.VALUES.length - 1)]);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putLong("power", power);
        output.putLong("configuredLimit", configuredLimit);
        output.putLong("actualLimit", actualLimit);
        output.putByte("p", (byte) priority.ordinal());
    }

    @Override
    public long syncUnitMask() {
        return 0x1fL;
    }

    @Override
    public void writeSyncUnit(int unit, ByteBuf output) {
        switch (unit) {
            case 0 -> output.writeByte(priority.ordinal());
            case 1 -> output.writeBoolean(redstone);
            case 2 -> output.writeLong(configuredLimit);
            case 3 -> output.writeLong(deltaTick[19]);
            case 4 -> output.writeLong(deltaSecond);
            default -> throw new IllegalArgumentException();
        }
    }

    @Override
    public void readSyncUnit(int unit, ByteBuf input) {
        switch (unit) {
            case 0 ->
                    hbm$syncSet$BlockEntityNetworkSeparator$priority(
                            ConnectionPriority.VALUES[
                                    Math.clamp(
                                            input.readByte(),
                                            0,
                                            ConnectionPriority.VALUES.length - 1)]);
            case 1 -> hbm$syncSet$BlockEntityNetworkSeparator$redstone(input.readBoolean());
            case 2 -> hbm$syncSet$BlockEntityNetworkSeparator$configuredLimit(input.readLong());
            case 3 ->
                    hbm$syncArraySet$BlockEntityNetworkSeparator$deltaTick(
                            deltaTick, 19, input.readLong());
            case 4 -> hbm$syncSet$BlockEntityNetworkSeparator$deltaSecond(input.readLong());
            default -> throw new IllegalArgumentException();
        }
    }

    public final void hbm$syncSet$BlockEntityNetworkSeparator$priority(ConnectionPriority next) {
        if (this.priority != next) {
            boolean bound = syncBound();
            if (bound) com.hbm.packet.SyncBindings.unbind(this, this.priority);
            this.priority = next;
            if (bound) bindSyncValue(next, 3, 1L);
            if ((1L) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 1L);
        }
    }

    public final void hbm$syncSet$BlockEntityNetworkSeparator$redstone(boolean next) {
        if (this.redstone != next) {
            this.redstone = next;
            if ((1L << 1) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 1L << 1);
        }
    }

    public final void hbm$syncSet$BlockEntityNetworkSeparator$configuredLimit(long next) {
        if (this.configuredLimit != next) {
            this.configuredLimit = next;
            if ((1L << 2) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 1L << 2);
        }
    }

    public final long hbm$syncArraySet$BlockEntityNetworkSeparator$deltaTick(
            long[] array, int index, long next) {
        if (array[index] != next) {
            array[index] = next;
            if (array == this.deltaTick) {
                syncArrayChanged(array, index, 3, 1L << 3);
            }
        }
        return next;
    }

    public final void hbm$syncSet$BlockEntityNetworkSeparator$deltaSecond(long next) {
        if (this.deltaSecond != next) {
            this.deltaSecond = next;
            if ((1L << 4) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 1L << 4);
        }
    }

    static {
        com.hbm.packet.SyncBindings.field(BlockEntityNetworkSeparator.class, "priority", 3, 1L);
        com.hbm.packet.SyncBindings.field(
                BlockEntityNetworkSeparator.class, "deltaTick", 3, 1L << 3);
    }

    private int hbm$syncDirty = 3;

    private int hbm$syncVersion;

    private int hbm$syncSentVersion;

    private boolean hbm$syncBound;

    private boolean hbm$syncWatched = true;

    private boolean hbm$syncedOnce;

    private CompoundTag hbm$syncInitial;

    private int hbm$syncInitialVersion;

    private long hbm$syncUnits;

    private long hbm$syncClientUnitRevision;

    private SyncUnitState hbm$syncUnitState;

    private SyncUnitState.Snapshot hbm$syncPublishedUnits;

    public final boolean syncBound() {
        return hbm$syncBound;
    }

    public final void syncChanged(int mask) {
        hbm$syncDirty |= mask;
        if ((mask & 1) != 0 && (Object) this instanceof SyncUnitSchema schema)
            hbm$syncUnits |= schema.syncUnitMask();
    }

    public final void syncUnitsChanged(int mask, long units) {
        if ((mask & 1) != 0 && (Object) this instanceof SyncUnitSchema schema) {
            hbm$syncUnits |= units & schema.syncUnitMask();
        }
        hbm$syncDirty |= mask;
    }

    public final void markSyncEvent() {
        hbm$syncDirty |= 7;
    }

    public final void bindSync(SyncSource owner, int mask) {
        throw new IllegalStateException("A block entity cannot be another snapshot's child");
    }

    public final void unbindSync(SyncSource owner) {
        throw new IllegalStateException("A block entity cannot be another snapshot's child");
    }

    private void hbm$syncBind() {
        if (hbm$syncBound) return;
        SyncBindings.bindFields(this);
        hbm$syncBound = true;
    }

    public void networkPackNT(int range) {
        if (!hbm$syncWatched || (hbm$syncDirty & 1) == 0 && hbm$syncSentVersion == hbm$syncVersion)
            return;
        Level level = getLevel();
        if (level == null || level.isClientSide()) return;
        ServerLevel server = (ServerLevel) level;
        SyncUnitState.Snapshot publication = hbm$syncGated(server);
        if (publication == null) return;
        hbm$syncedOnce = true;
        BeSyncTable.refresh(
                publication,
                (BlockEntity) this,
                server,
                getBlockPos(),
                BuiltInRegistries.BLOCK_ENTITY_TYPE.getId(getType()),
                range,
                (Object) this instanceof SyncAudience audience ? audience : null);
    }

    public void networkPackNTTracking() {
        if (!hbm$syncWatched || (hbm$syncDirty & 1) == 0 && hbm$syncSentVersion == hbm$syncVersion)
            return;
        Level level = getLevel();
        if (level == null || level.isClientSide()) return;
        ServerLevel server = (ServerLevel) level;
        SyncUnitState.Snapshot publication = hbm$syncGated(server);
        if (publication != null) {
            PacketWire.sendSyncTracking(
                    publication,
                    server,
                    getBlockPos(),
                    BuiltInRegistries.BLOCK_ENTITY_TYPE.getId(getType()));
        }
    }

    public final void syncToTracking() {
        Level level = getLevel();
        if (level == null || level.isClientSide()) return;
        ServerLevel server = (ServerLevel) level;
        SyncUnitState.Snapshot publication = hbm$syncGated(server, true);
        if (publication != null)
            PacketWire.sendSyncTracking(
                    publication,
                    server,
                    getBlockPos(),
                    BuiltInRegistries.BLOCK_ENTITY_TYPE.getId(getType()));
    }

    public void markChanged() {
        ChunkUtil.markUnsaved(this);
    }

    private SyncUnitState.Snapshot hbm$syncUnitSnapshot(SyncUnitSchema schema) {
        hbm$syncBind();
        if (!hbm$syncRelays()) {
            if ((hbm$syncDirty & 1) == 0 && hbm$syncPublishedUnits != null)
                return hbm$syncPublishedUnits;
            if (hbm$syncUnitState == null) {
                hbm$syncUnitState = new SyncUnitState(schema);
            }
            hbm$syncUnitState.publish(hbm$syncUnits, (hbm$syncDirty & 4) != 0);
        }
        hbm$syncUnits = 0;
        hbm$syncDirty &= ~5;
        SyncUnitState.Snapshot current = hbm$syncUnitState.snapshot();
        if (hbm$syncPublishedUnits == current) return current;
        if (hbm$syncPublishedUnits == null) SyncWire.retain(this);
        hbm$syncPublishedUnits = current;
        hbm$syncVersion++;
        return current;
    }

    private SyncUnitState hbm$syncCapture(SyncUnitSchema schema) {
        if (!SyncWire.replayCompat()) return null;
        Level level = getLevel();
        if (level == null
                || !level.isClientSide() && !(level.getServer() instanceof WireReplayServer))
            return null;
        if (hbm$syncUnitState == null) hbm$syncUnitState = new SyncUnitState(schema);
        return hbm$syncUnitState;
    }

    private boolean hbm$syncRelays() {
        return SyncWire.replayCompat()
                && hbm$syncUnitState != null
                && hbm$syncUnitState.captured()
                && !getLevel().isClientSide();
    }

    private SyncUnitState.Snapshot hbm$syncGated(ServerLevel server) {
        return hbm$syncGated(server, false);
    }

    private SyncUnitState.Snapshot hbm$syncGated(ServerLevel server, boolean includePublished) {
        if (!((Object) this instanceof SyncUnitSchema schema)) return null;
        if (!PacketWire.hasPlayersTracking(server, getBlockPos())) {
            syncWatching(false);
            if (hbm$syncedOnce) {
                hbm$syncedOnce = false;
                BeSyncTable.evict(server, getBlockPos(), (BlockEntity) this);
            }
            return null;
        }
        SyncUnitState.Snapshot publication = hbm$syncUnitSnapshot(schema);
        if (!includePublished && hbm$syncSentVersion == hbm$syncVersion) return null;
        hbm$syncSentVersion = hbm$syncVersion;
        return publication;
    }

    private void hbm$syncRemove() {
        releaseSync();
        syncWatching(false);
    }

    public final void releaseSync() {
        if ((Object) this instanceof BlobSynced source) source.syncBlob().release();
        hbm$syncClientUnitRevision = 0;
        if (getLevel() instanceof ServerLevel server) {
            PacketWire.dropSyncPosition(server, getBlockPos(), (BlockEntity) this);
        }
        if (getLevel() instanceof ServerLevel server) {
            hbm$syncedOnce = false;
            BeSyncTable.evict(server, getBlockPos(), (BlockEntity) this);
        }
        if (hbm$syncPublishedUnits != null) {
            hbm$syncPublishedUnits = null;
            SyncWire.release(this);
        }
        if (hbm$syncUnitState != null) hbm$syncUnitState.release();
        hbm$syncUnitState = null;
        hbm$syncUnits = 0;
        hbm$syncInitial = null;
        hbm$syncDirty = 3;
        hbm$syncWatched = true;
        if (hbm$syncBound) {
            SyncBindings.unbindFields(this);
            hbm$syncBound = false;
        }
    }

    public final void syncWatching(boolean watched) {
        hbm$syncWatched = watched;
        if ((Object) this instanceof BlobSynced source) source.syncBlob().watching(watched);
    }

    private void hbm$syncLoad(ValueInput input) {
        Optional<ByteBuffer> stored = input.read(SyncWire.KEY, Codec.BYTE_BUFFER);
        if (stored.isPresent()) {
            ByteBuf bytes = Unpooled.wrappedBuffer(stored.get());
            try {
                long revision = VarLong.read(bytes);
                SyncUnitSchema schema = (SyncUnitSchema) (Object) this;
                SyncUnitState capture = hbm$syncCapture(schema);
                if (capture == null) SyncUnitFrame.readUnits(schema, bytes, true);
                else
                    SyncUnitFrame.readUnits(
                            schema,
                            bytes,
                            true,
                            capture,
                            level.isClientSide() ? revision : SyncWire.nextRevision());
                schema.readInitialExtras(bytes);
                if (capture == null || level.isClientSide()) schema.afterInitialSyncUnits();
                else schema.afterRelayedSyncUnits(schema.syncUnitMask(), true);
                if (bytes.isReadable())
                    throw new DecoderException("Trailing machine sync unit data");
                hbm$syncClientUnitRevision =
                        schema.initialMatchesSyncUnits() ? revision : -revision;
            } finally {
                bytes.release();
            }
            if (level != null && level.isClientSide()) {
                int parts = (Object) this instanceof BlobSynced ? 3 : 1;
                ClientSyncRecovery.received(getBlockPos(), parts);
            }
        }
    }

    private boolean hbm$syncRecorded(ValueInput input) {
        if (!(getLevel() instanceof ServerLevel server)
                || !(server.getServer() instanceof WireReplayServer replay)) {
            return false;
        }
        Optional<ByteBuffer> frame = input.read(SyncWire.FRAME_KEY, Codec.BYTE_BUFFER);
        Optional<ByteBuffer> blob = input.read(SyncWire.BLOB_KEY, Codec.BYTE_BUFFER);
        if (frame.isEmpty() && blob.isEmpty()) return false;
        if (frame.isPresent()) {
            if (!((Object) this instanceof SyncUnitSchema schema)) {
                throw new DecoderException("Recorded unit state without a schema");
            }
            if (hbm$syncUnitState == null) hbm$syncUnitState = new SyncUnitState(schema);
            if (hbm$syncUnitState.snapshot() == null)
                hbm$syncUnitState.publish(schema.syncUnitMask());
            ByteBuf bytes = Unpooled.wrappedBuffer(frame.get());
            try {
                boolean full = bytes.readBoolean();
                long units =
                        SyncUnitFrame.readUnits(
                                schema, bytes, full, hbm$syncUnitState, SyncWire.nextRevision());
                if (bytes.isReadable())
                    throw new DecoderException("Trailing machine sync unit data");
                if (schema.afterRelayedSyncUnits(units, false) && replay.skipsViewerTicks()) {
                    replay.resendWhenCaughtUp(this);
                }
            } finally {
                bytes.release();
            }
        }
        if (blob.isPresent()) {
            if (!((Object) this instanceof BlobSynced source)) {
                throw new DecoderException("Recorded blob without a carrier");
            }
            ByteBuf bytes = Unpooled.wrappedBuffer(blob.get());
            try {
                source.syncBlob().ingest(bytes);
            } finally {
                bytes.release();
            }
            source.flushSyncBlob();
        }
        return true;
    }

    public void loadWithComponents(ValueInput input) {
        if (SyncWire.replayCompat() && hbm$syncRecorded(input)) return;
        super.loadWithComponents(input);
        hbm$syncLoad(input);
    }

    public void loadCustomOnly(ValueInput input) {
        super.loadCustomOnly(input);
        hbm$syncLoad(input);
    }

    public final boolean applyUnitSync(long revision, long base, ByteBuf body) {
        if (!((Object) this instanceof SyncUnitSchema schema)) return false;
        if (revision <= Math.abs(hbm$syncClientUnitRevision)) return true;
        if (base != 0 && base != hbm$syncClientUnitRevision) return false;
        SyncUnitState capture = hbm$syncCapture(schema);
        if (capture == null) {
            if (base == 0) SyncUnitFrame.readInitial(schema, body);
            else SyncUnitFrame.read(schema, body);
        } else if (base == 0) {
            SyncUnitFrame.readUnits(schema, body, true, capture, revision);
            schema.afterInitialSyncUnits();
        } else {
            schema.afterSyncUnits(SyncUnitFrame.readUnits(schema, body, false, capture, revision));
        }
        if (body.isReadable()) throw new DecoderException("Trailing machine sync unit data");
        hbm$syncClientUnitRevision = revision;
        return true;
    }

    public final void syncTo(ServerPlayer player) {
        if (!((Object) this instanceof SyncUnitSchema schema)) return;
        if ((SyncWire.initialLayout(getClass()) & SyncWire.INITIAL_EXTRAS) != 0
                && schema.initialMatchesSyncUnits()) {
            ChunkTrackerIndex.beginInitial(player);
            try {
                player.connection.send(ClientboundBlockEntityDataPacket.create(this));
            } finally {
                ChunkTrackerIndex.endInitial();
            }
            return;
        }
        SyncUnitState.Snapshot publication = hbm$syncUnitSnapshot(schema);
        int type = BuiltInRegistries.BLOCK_ENTITY_TYPE.getId(getType());
        long base = publication.base(0);
        long units = publication.selectedUnits(base);
        PacketWire.sendTo(
                publication.retainFrame(getBlockPos().asLong(), type, base, units), player);
        ChunkTrackerIndex.snapshotSent(player, this, publication.revision());
        if ((Object) this instanceof BlobSynced source) source.syncBlob().sendFull(player);
    }

    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        if (!((Object) this instanceof SyncUnitSchema schema))
            return super.getUpdateTag(registries);
        if (SyncWire.replayCompat() && getLevel() != null && getLevel().isClientSide()) {
            return hbm$syncReceivedTag(registries, schema);
        }
        return hbm$syncUnitUpdateTag(registries, schema);
    }

    private CompoundTag hbm$syncReceivedTag(
            HolderLookup.Provider registries, SyncUnitSchema schema) {
        CompoundTag tag = super.getUpdateTag(registries);
        SyncUnitState state = hbm$syncUnitState;
        SyncUnitState.Snapshot received = state == null ? null : state.snapshot();
        if (received == null) return tag;
        ByteBuf scratch = SyncWire.SCRATCH.get();
        scratch.clear();
        VarLong.write(scratch, received.revision());
        received.writeBody(schema.syncUnitMask(), scratch);
        schema.writeInitialExtras(scratch);
        byte[] bytes = new byte[scratch.readableBytes()];
        scratch.getBytes(scratch.readerIndex(), bytes);
        tag.putByteArray(SyncWire.KEY, bytes);
        return tag;
    }

    private CompoundTag hbm$syncUnitUpdateTag(
            HolderLookup.Provider registries, SyncUnitSchema schema) {
        hbm$syncBind();
        SyncUnitState.Snapshot publication = hbm$syncUnitSnapshot(schema);
        int layout = SyncWire.initialLayout(getClass());
        boolean published = (layout & SyncWire.INITIAL_REPUBLISHES) != 0 || hbm$syncRelays();
        if (hbm$syncInitial != null
                && hbm$syncInitialVersion == hbm$syncVersion
                && (published && (layout & SyncWire.INITIAL_EXTRAS) == 0
                        || (hbm$syncDirty & 2) == 0 && !hbm$syncRelays())) {
            hbm$syncDirty &= ~2;
            ChunkTrackerIndex.initialSnapshot(this, publication, schema.initialMatchesSyncUnits());
            return hbm$syncInitial;
        }
        ByteBuf scratch = SyncWire.SCRATCH.get();
        scratch.clear();
        VarLong.write(scratch, publication.revision());
        if (published) publication.writeBody(schema.syncUnitMask(), scratch);
        else SyncUnitFrame.writeInitial(schema, scratch);
        schema.writeInitialExtras(scratch);
        byte[] bytes = new byte[scratch.readableBytes()];
        scratch.getBytes(scratch.readerIndex(), bytes);
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putByteArray(SyncWire.KEY, bytes);
        hbm$syncDirty &= ~2;
        hbm$syncInitialVersion = hbm$syncVersion;
        ChunkTrackerIndex.initialSnapshot(this, publication, schema.initialMatchesSyncUnits());
        return hbm$syncInitial = tag;
    }

    public Packet<ClientGamePacketListener> getUpdatePacket() {
        if ((Object) this instanceof SyncUnitSchema) syncToTracking();
        return null;
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        hbm$syncRemove();
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        syncWatching(true);
    }
}
