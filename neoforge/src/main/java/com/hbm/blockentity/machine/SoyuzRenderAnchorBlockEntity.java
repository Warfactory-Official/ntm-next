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

package com.hbm.blockentity.machine;

import com.hbm.blockentity.BlockEntityTicks;
import com.hbm.blockentity.Synced;
import com.hbm.blocks.ModBlockEntities;
import com.hbm.blocks.machine.LaunchpadSoyuzAnchorCellBlock;
import com.hbm.blocks.machine.LaunchpadSoyuzBlock;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.client.ClientSyncRecovery;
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
import com.hbm.saveddata.SoyuzRenderSavedData;
import com.hbm.util.ChunkUtil;
import com.hbm.util.SyncInterpolation;
import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.nio.ByteBuffer;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.VarLong;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

public final class SoyuzRenderAnchorBlockEntity extends BlockEntity
        implements BlockEntityTicks, Synced, SyncUnitSchema, SoyuzRenderSource {
    private static final int POSE_COUNT = 8;
    private static final String[] POSE_KEYS = {"p0", "p1", "p2", "p3", "p4", "p5", "p6", "p7"};
    private static final LaunchpadSoyuzBlockEntity.SoyuzStatus[] STATUSES =
            LaunchpadSoyuzBlockEntity.SoyuzStatus.values();

    private final float[] targetPose = new float[POSE_COUNT];
    private int skin;

    {
        hbm$syncSet$SoyuzRenderAnchorBlockEntity$skin(-1);
    }

    private LaunchpadSoyuzBlockEntity.SoyuzStatus status;

    {
        hbm$syncSet$SoyuzRenderAnchorBlockEntity$status(
                LaunchpadSoyuzBlockEntity.SoyuzStatus.ABSENT);
    }

    private int blockLight;
    private int skyLight;

    private final float[] previousPose = new float[POSE_COUNT];
    private final float[] displayedPose = new float[POSE_COUNT];
    private final SyncInterpolation easing = new SyncInterpolation();
    private final BlockPos.MutableBlockPos electionPosition = new BlockPos.MutableBlockPos();
    private BlockState coreState;
    private BlockPos corePosition = BlockPos.ZERO;
    private boolean reconciled;
    private boolean selected = true;

    public SoyuzRenderAnchorBlockEntity(BlockPos position, BlockState state) {
        super(ModBlockEntities.LAUNCHPAD_SOYUZ_ANCHOR.get(), position, state);
    }

    public void copyFrom(LaunchpadSoyuzBlockEntity controller, int blockLight, int skyLight) {
        boolean changed = false;
        for (int index = 0; index < POSE_COUNT; index++) {
            changed |= replacePose(index, controller.positions[index], true);
        }
        changed |=
                replaceAppearance(
                        controller.renderSkin(), controller.renderStatus(), blockLight, skyLight);
        finishReconciliation(changed);
    }

    @Override
    public void tickServer() {
        if (reconciled) {
            return;
        }
        var savedPoses = SoyuzRenderSavedData.getExisting((ServerLevel) level);
        if (savedPoses == null) {
            return;
        }
        var snapshot = savedPoses.snapshot(renderCorePos().asLong());
        if (snapshot == null) {
            return;
        }
        boolean changed = false;
        for (int index = 0; index < POSE_COUNT; index++) {
            changed |= replacePose(index, snapshot.positions().get(index), true);
        }
        changed |=
                replaceAppearance(
                        snapshot.skin(),
                        decodeStatus(snapshot.status()),
                        snapshot.blockLight(),
                        snapshot.skyLight());
        finishReconciliation(changed);
    }

    private void finishReconciliation(boolean changed) {
        reconciled = true;
        if (changed) {
            setChanged();
            networkPackNTTracking();
        }
    }

    private boolean replacePose(int index, float value, boolean immediate) {
        if (Float.floatToIntBits(targetPose[index]) == Float.floatToIntBits(value)) {
            return false;
        }
        hbm$syncArraySet$SoyuzRenderAnchorBlockEntity$targetPose(targetPose, index, value);
        if (immediate) {
            previousPose[index] = value;
            displayedPose[index] = value;
        }
        return true;
    }

    private boolean replaceAppearance(
            int nextSkin,
            LaunchpadSoyuzBlockEntity.SoyuzStatus nextStatus,
            int nextBlockLight,
            int nextSkyLight) {
        boolean changed = false;
        if (skin != nextSkin) {
            hbm$syncSet$SoyuzRenderAnchorBlockEntity$skin(nextSkin);
            changed = true;
        }
        if (status != nextStatus) {
            hbm$syncSet$SoyuzRenderAnchorBlockEntity$status(nextStatus);
            changed = true;
        }
        if (blockLight != nextBlockLight) {
            hbm$syncSet$SoyuzRenderAnchorBlockEntity$blockLight(nextBlockLight);
            changed = true;
        }
        if (skyLight != nextSkyLight) {
            hbm$syncSet$SoyuzRenderAnchorBlockEntity$skyLight(nextSkyLight);
            changed = true;
        }
        return changed;
    }

    @Override
    public void tickClient() {
        for (int index = 0; index < POSE_COUNT; index++) {
            previousPose[index] = displayedPose[index];
            displayedPose[index] = easing.toward(displayedPose[index], targetPose[index]);
        }
        easing.tick();
        selected = electSource();
    }

    private boolean electSource() {
        var core = renderCorePos();
        if (loadedEntity(core) instanceof LaunchpadSoyuzBlockEntity) {
            return false;
        }
        var state = getBlockState();
        int segment = state.getValue(LaunchpadSoyuzAnchorCellBlock.SEGMENT);
        var facing = state.getValue(MultiblockCoreBlock.FACING);
        for (int earlier = 1; earlier < segment; earlier++) {
            int x = core.getX() + LaunchpadSoyuzBlock.anchorX(earlier, facing);
            int z = core.getZ() + LaunchpadSoyuzBlock.anchorZ(earlier, facing);
            electionPosition.set(x, core.getY(), z);
            if (loadedEntity(electionPosition) instanceof SoyuzRenderAnchorBlockEntity) {
                return false;
            }
        }
        return true;
    }

    private @Nullable BlockEntity loadedEntity(BlockPos position) {
        var chunk =
                level.getChunk(position.getX() >> 4, position.getZ() >> 4, ChunkStatus.FULL, false);
        if (chunk instanceof LevelChunk loadedChunk) {
            return loadedChunk.getBlockEntity(position);
        }
        return null;
    }

    @Override
    public BlockPos renderCorePos() {
        var state = getBlockState();
        if (coreState != state) {
            corePosition = LaunchpadSoyuzAnchorCellBlock.core(getBlockPos(), state);
            coreState = state;
        }
        return corePosition;
    }

    @Override
    public float renderPosition(int index, float partialTick) {
        return previousPose[index] + (displayedPose[index] - previousPose[index]) * partialTick;
    }

    @Override
    public int renderSkin() {
        return skin;
    }

    @Override
    public LaunchpadSoyuzBlockEntity.SoyuzStatus renderStatus() {
        return status;
    }

    @Override
    public boolean renderSelected() {
        return selected;
    }

    public int blockLight() {
        return blockLight;
    }

    public int skyLight() {
        return skyLight;
    }

    @Override
    public long syncUnitMask() {
        return 1;
    }

    @Override
    public void writeSyncUnit(int unit, ByteBuf output) {
        requirePoseUnit(unit);
        for (float value : targetPose) {
            output.writeFloat(value);
        }
        output.writeInt(skin);
        output.writeByte(status.ordinal());
        output.writeByte(blockLight);
        output.writeByte(skyLight);
    }

    @Override
    public void readSyncUnit(int unit, ByteBuf input) {
        requirePoseUnit(unit);
        boolean poseChanged = false;
        for (int index = 0; index < POSE_COUNT; index++) {
            poseChanged |= replacePose(index, input.readFloat(), false);
        }
        replaceAppearance(
                input.readInt(),
                decodeStatus(input.readUnsignedByte()),
                input.readUnsignedByte(),
                input.readUnsignedByte());
        if (poseChanged) {
            easing.restart(2);
        }
    }

    private static void requirePoseUnit(int unit) {
        if (unit != 0) {
            throw new IllegalArgumentException("Unknown Soyuz pose unit: " + unit);
        }
    }

    private static LaunchpadSoyuzBlockEntity.SoyuzStatus decodeStatus(int ordinal) {
        if (ordinal < 0 || ordinal >= STATUSES.length) {
            throw new IllegalArgumentException("Invalid Soyuz status: " + ordinal);
        }
        return STATUSES[ordinal];
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        for (int index = 0; index < POSE_COUNT; index++) {
            output.putFloat(POSE_KEYS[index], targetPose[index]);
        }
        output.putInt("skin", skin);
        output.putInt("status", status.ordinal());
        output.putInt("block_light", blockLight);
        output.putInt("sky_light", skyLight);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        for (int index = 0; index < POSE_COUNT; index++) {
            float value = input.getFloatOr(POSE_KEYS[index], 0);
            hbm$syncArraySet$SoyuzRenderAnchorBlockEntity$targetPose(targetPose, index, value);
            previousPose[index] = value;
            displayedPose[index] = value;
        }
        hbm$syncSet$SoyuzRenderAnchorBlockEntity$skin(input.getIntOr("skin", -1));
        hbm$syncSet$SoyuzRenderAnchorBlockEntity$status(decodeStatus(input.getIntOr("status", 0)));
        hbm$syncSet$SoyuzRenderAnchorBlockEntity$blockLight(input.getIntOr("block_light", 0));
        hbm$syncSet$SoyuzRenderAnchorBlockEntity$skyLight(input.getIntOr("sky_light", 0));
        easing.restart(0);
        reconciled = false;
    }

    public final float hbm$syncArraySet$SoyuzRenderAnchorBlockEntity$targetPose(
            float[] array, int index, float next) {
        if (Float.floatToRawIntBits(array[index]) != Float.floatToRawIntBits(next)) {
            array[index] = next;
            if (array == this.targetPose) {
                syncArrayChanged(array, index, 3, 1);
            }
        }
        return next;
    }

    public final void hbm$syncSet$SoyuzRenderAnchorBlockEntity$skin(int next) {
        if (this.skin != next) {
            this.skin = next;
            if ((1) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 1);
        }
    }

    public final void hbm$syncSet$SoyuzRenderAnchorBlockEntity$status(
            LaunchpadSoyuzBlockEntity.SoyuzStatus next) {
        if (this.status != next) {
            boolean bound = syncBound();
            if (bound) com.hbm.packet.SyncBindings.unbind(this, this.status);
            this.status = next;
            if (bound) bindSyncValue(next, 3, 1);
            if ((1) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 1);
        }
    }

    public final void hbm$syncSet$SoyuzRenderAnchorBlockEntity$blockLight(int next) {
        if (this.blockLight != next) {
            this.blockLight = next;
            if ((1) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 1);
        }
    }

    public final void hbm$syncSet$SoyuzRenderAnchorBlockEntity$skyLight(int next) {
        if (this.skyLight != next) {
            this.skyLight = next;
            if ((1) == 0L) syncChanged(3);
            else syncUnitsChanged(3, 1);
        }
    }

    static {
        com.hbm.packet.SyncBindings.field(SoyuzRenderAnchorBlockEntity.class, "targetPose", 3, 1);
        com.hbm.packet.SyncBindings.field(SoyuzRenderAnchorBlockEntity.class, "status", 3, 1);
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
