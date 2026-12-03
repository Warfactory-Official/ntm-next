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

package com.hbm.blocks.generic;

import com.hbm.blockentity.GraphResident;
import com.hbm.blockentity.Synced;
import com.hbm.blocks.ModBlockEntities;
import com.hbm.blocks.ModBlocks;
import com.hbm.client.ClientSyncRecovery;
import com.hbm.packet.BeSyncTable;
import com.hbm.packet.BlobSynced;
import com.hbm.packet.ChunkTrackerIndex;
import com.hbm.packet.PacketWire;
import com.hbm.packet.SyncAudience;
import com.hbm.packet.SyncBindings;
import com.hbm.packet.SyncEnvelope;
import com.hbm.packet.SyncList;
import com.hbm.packet.SyncSource;
import com.hbm.packet.SyncUnitFrame;
import com.hbm.packet.SyncUnitSchema;
import com.hbm.packet.SyncUnitState;
import com.hbm.packet.SyncWire;
import com.hbm.packet.WireReplayServer;
import com.hbm.util.ChunkUtil;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.VarLong;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public class LootBlock extends Block implements EntityBlock {

    private static final int PARTICLES_PER_ENTRY = 6;

    private static final VoxelShape SHAPE = Shapes.box(0D, 0D, 0D, 1D, 0.0625D, 1D);

    public LootBlock(Properties props) {
        super(props);
    }

    public static @Nullable BlockEntityLoot placeEmpty(LevelAccessor level, BlockPos pos) {
        level.setBlock(pos, ModBlocks.LOOT.get().defaultBlockState(), Block.UPDATE_CLIENTS);
        return level.getBlockEntity(pos) instanceof BlockEntityLoot pile && pile.items.isEmpty()
                ? pile
                : null;
    }

    @Override
    protected VoxelShape getShape(
            BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected VoxelShape getCollisionShape(
            BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (player.isShiftKeyDown()) return InteractionResult.PASS;
        level.removeBlock(pos, false);
        return InteractionResult.SUCCESS;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntityLoot(pos, state);
    }

    public static class BlockEntityLoot extends BlockEntity
            implements Synced, SyncUnitSchema, GraphResident {

        private static final String ITEMS = "items";

        public final List<Entry> items = new SyncList<>();

        public BlockEntityLoot(BlockPos pos, BlockState state) {
            super(ModBlockEntities.NTM_LOOT.get(), pos, state);
        }

        @Override
        public void preRemoveSideEffects(BlockPos pos, BlockState state) {
            if (!(level instanceof ServerLevel server)) return;
            for (Entry entry : items) {
                server.sendParticles(
                        new ItemParticleOption(
                                ParticleTypes.ITEM,
                                ItemStackTemplate.fromNonEmptyStack(entry.stack())),
                        pos.getX() + entry.x() + 0.25D,
                        pos.getY() + entry.y(),
                        pos.getZ() + entry.z() + 0.25D,
                        PARTICLES_PER_ENTRY,
                        0.1D,
                        0.05D,
                        0.1D,
                        0.05D);
                server.addFreshEntity(
                        new ItemEntity(
                                server,
                                pos.getX() + 0.5,
                                pos.getY(),
                                pos.getZ() + 0.5,
                                entry.stack().copy()));
            }
            items.clear();
        }

        public BlockEntityLoot addItem(ItemStack stack, double x, double y, double z) {
            if (stack.isEmpty()) return this;
            items.add(new Entry(stack, x, y, z));
            setChanged();
            return this;
        }

        public void fill(List<Entry> entries) {
            items.addAll(entries);
            setChanged();
        }

        public static boolean holdsEntries(CompoundTag tag) {
            return !tag.getListOrEmpty(ITEMS).isEmpty();
        }

        @Override
        public long syncUnitMask() {
            return 1L;
        }

        @Override
        public void writeSyncUnit(int unit, ByteBuf output) {
            if (unit != 0) throw new IllegalArgumentException();
            output.writeInt(items.size());
            RegistryFriendlyByteBuf buf =
                    new RegistryFriendlyByteBuf(output, level.registryAccess());
            for (Entry e : items) {
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, e.stack());
                buf.writeDouble(e.x());
                buf.writeDouble(e.y());
                buf.writeDouble(e.z());
            }
        }

        @Override
        public void readSyncUnit(int unit, ByteBuf input) {
            if (unit != 0) throw new IllegalArgumentException();
            int count = input.readInt();
            if (count < 0 || count > input.readableBytes() / 25)
                throw new DecoderException("Invalid loot entry count");
            RegistryFriendlyByteBuf buf =
                    new RegistryFriendlyByteBuf(input, level.registryAccess());
            items.clear();
            for (int i = 0; i < count; i++) {
                ItemStack stack = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
                double x = buf.readDouble();
                double y = buf.readDouble();
                double z = buf.readDouble();
                if (!stack.isEmpty()) items.add(new Entry(stack, x, y, z));
            }
        }

        @Override
        protected void loadAdditional(ValueInput input) {
            super.loadAdditional(input);
            items.clear();
            input.listOrEmpty(ITEMS, Entry.CODEC).forEach(items::add);
        }

        @Override
        protected void saveAdditional(ValueOutput output) {
            super.saveAdditional(output);
            ValueOutput.TypedOutputList<Entry> list = output.list(ITEMS, Entry.CODEC);
            for (Entry e : items) list.add(e);
        }

        public static CompoundTag tagOf(List<Entry> items, HolderLookup.Provider registries) {
            CompoundTag tag = new CompoundTag();
            tag.put(
                    ITEMS,
                    Entry.CODEC
                            .listOf()
                            .encodeStart(
                                    registries.createSerializationContext(NbtOps.INSTANCE), items)
                            .getOrThrow());
            return tag;
        }

        public record Entry(ItemStack stack, double x, double y, double z) implements SyncEnvelope {
            @Override
            public void bindSyncChildren(SyncSource owner, int mask) {
                SyncBindings.bind(owner, stack, mask);
            }

            @Override
            public void unbindSyncChildren(SyncSource owner) {
                SyncBindings.unbind(owner, stack);
            }

            public static final Codec<Entry> CODEC =
                    RecordCodecBuilder.create(
                            i ->
                                    i.group(
                                                    ItemStack.CODEC
                                                            .fieldOf("item")
                                                            .forGetter(Entry::stack),
                                                    Codec.DOUBLE.fieldOf("x").forGetter(Entry::x),
                                                    Codec.DOUBLE.fieldOf("y").forGetter(Entry::y),
                                                    Codec.DOUBLE.fieldOf("z").forGetter(Entry::z))
                                            .apply(i, Entry::new));
        }

        static {
            com.hbm.packet.SyncBindings.field(BlockEntityLoot.class, "items", 3, 1L);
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
            if (!hbm$syncWatched
                    || (hbm$syncDirty & 1) == 0 && hbm$syncSentVersion == hbm$syncVersion) return;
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
            if (!hbm$syncWatched
                    || (hbm$syncDirty & 1) == 0 && hbm$syncSentVersion == hbm$syncVersion) return;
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
                                    schema,
                                    bytes,
                                    full,
                                    hbm$syncUnitState,
                                    SyncWire.nextRevision());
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
                schema.afterSyncUnits(
                        SyncUnitFrame.readUnits(schema, body, false, capture, revision));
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
                ChunkTrackerIndex.initialSnapshot(
                        this, publication, schema.initialMatchesSyncUnits());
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
}
