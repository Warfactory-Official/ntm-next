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

package com.hbm.blocks.multiblock;

import com.hbm.api.fluidmk2.FluidPassthrough;
import com.hbm.uninos.graph.EndpointRegistry;
import it.unimi.dsi.fastutil.longs.LongCollection;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jspecify.annotations.Nullable;

public final class AssembledMembers {

    private AssembledMembers() {}

    public static void assemble(ServerLevel level, BlockPos owner, Collection<BlockPos> members) {
        FluidPassthrough.retireChangedClaims(level, owner, members);
        MultiblockCoreBlock.claimCells(level, owner, members, MultiblockCoreIndex.MEMBER);
        for (BlockPos member : members) {
            BlockState state = level.getBlockState(member);
            if (!declare(level, member, state, owner)) continue;
            MultiblockCoreBlock.notifyCell(level, member);
            MultiblockCoreBlock.renotifyNeighbours(level, member);
        }
        LevelChunk ownerChunk =
                MultiblockCoreBlock.readableChunk(level, owner.getX(), owner.getZ());
        BlockEntity carrier = ownerChunk == null ? null : ownerChunk.getBlockEntities().get(owner);
        if (carrier != null) FluidPassthrough.refresh(carrier, members);
    }

    public static void claimBulk(ServerLevel level, BlockPos owner, LongCollection members) {
        long core = owner.asLong();
        var pos = new BlockPos.MutableBlockPos();
        for (long cell : members) {
            pos.set(cell);
            long previous =
                    MultiblockSurface.recordedCorePacked(level, pos.getX(), pos.getY(), pos.getZ());
            if (MultiblockSurface.hasCore(previous) && previous != core) {
                FluidPassthrough.retireContact(level, pos, previous);
            }
        }
        MultiblockCoreBlock.claimBulkCells(level, owner, members, MultiblockCoreIndex.MEMBER);
        for (long cell : members) {
            pos.set(cell);
            declare(level, pos, level.getBlockState(pos), owner);
        }
        LevelChunk ownerChunk =
                MultiblockCoreBlock.readableChunk(level, owner.getX(), owner.getZ());
        BlockEntity carrier = ownerChunk == null ? null : ownerChunk.getBlockEntities().get(owner);
        if (carrier != null) FluidPassthrough.refresh(carrier);
    }

    private static boolean declare(
            ServerLevel level, BlockPos member, BlockState state, BlockPos owner) {
        int domains = state.getBlock() instanceof Member m ? m.endpointDomains(state) : 0;
        if (domains == 0) return false;
        EndpointRegistry.of(level).declare(member, owner, MultiblockCoreBlock.MASK_ALL, domains);
        return true;
    }

    public static @Nullable BlockPos owner(ServerLevel level, BlockPos member) {
        long packed =
                MultiblockSurface.recordedCorePacked(
                        level, member.getX(), member.getY(), member.getZ());
        return MultiblockSurface.hasCore(packed) ? BlockPos.of(packed) : null;
    }

    public static void release(ServerLevel level, BlockPos member) {
        BlockPos owning = owner(level, member);
        LevelChunk chunk =
                owning == null
                        ? null
                        : MultiblockCoreBlock.readableChunk(level, owning.getX(), owning.getZ());
        BlockEntity carrier = chunk == null ? null : chunk.getBlockEntity(owning);
        FluidPassthrough.Snapshot previous =
                carrier == null ? null : FluidPassthrough.beforeChange(carrier);
        if (owning != null) FluidPassthrough.retireContact(level, member, owning.asLong());
        MultiblockCoreBlock.unindexCell(level, member);
        EndpointRegistry endpoints = EndpointRegistry.of(level);
        if (endpoints.declared(member.asLong()) != null) {
            endpoints.withdraw(member);
            MultiblockCoreBlock.notifyCell(level, member);
        }
        if (carrier != null) FluidPassthrough.afterChange(carrier, previous);
    }

    public static List<BlockPos> members(ServerLevel level, BlockPos owner, BoundingBox bounds) {
        List<BlockPos> found = new ArrayList<>();
        long ownerPacked = owner.asLong();
        for (int cx = bounds.minX() >> 4; cx <= bounds.maxX() >> 4; cx++) {
            for (int cz = bounds.minZ() >> 4; cz <= bounds.maxZ() >> 4; cz++) {
                LevelChunk chunk = MultiblockCoreBlock.readableChunk(level, cx << 4, cz << 4);
                if (chunk == null) continue;
                long[] entries =
                        ((com.hbm.interfaces.injected.ChunkExtension) (chunk)).hbm$coreIndex();
                for (int i = 0,
                                n =
                                        entries == null
                                                ? 0
                                                : ((com.hbm.interfaces.injected.ChunkExtension)
                                                                (chunk))
                                                        .hbm$coreIndexSize();
                        i < n;
                        i++) {
                    long entry = entries[i];
                    if (entry < 0) continue;
                    long cell = MultiblockCoreIndex.cellPacked(chunk.getPos(), level, entry);
                    int x = BlockPos.getX(cell), y = BlockPos.getY(cell), z = BlockPos.getZ(cell);
                    if (MultiblockCoreIndex.corePacked(entry, x, y, z) != ownerPacked) continue;
                    BlockPos pos = BlockPos.of(cell);
                    if (chunk.getBlockState(pos).getBlock() instanceof Member) found.add(pos);
                }
            }
        }
        return found;
    }

    public static @Nullable LongOpenHashSet declareIn(ServerLevel level, LevelChunk chunk) {
        LongOpenHashSet due =
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                        .hbm$waitingMembers()
                        .remove(chunk.getPos().pack());
        long[] entries = ((com.hbm.interfaces.injected.ChunkExtension) (chunk)).hbm$coreIndex();
        for (int i = 0,
                        n =
                                entries == null
                                        ? 0
                                        : ((com.hbm.interfaces.injected.ChunkExtension) (chunk))
                                                .hbm$coreIndexSize();
                i < n;
                i++) {
            long entry = entries[i];
            if (entry < 0 || MultiblockCoreIndex.populationOf(entry) != MultiblockCoreIndex.MEMBER)
                continue;
            long cell = MultiblockCoreIndex.cellPacked(chunk.getPos(), level, entry);
            BlockPos pos = BlockPos.of(cell);
            BlockState state = chunk.getBlockState(pos);
            if (!(state.getBlock() instanceof Member)) continue;
            declare(
                    level,
                    pos,
                    state,
                    BlockPos.of(
                            MultiblockCoreIndex.corePacked(
                                    entry, pos.getX(), pos.getY(), pos.getZ())));
            if (due == null) due = new LongOpenHashSet();
            due.add(cell);
        }
        return due;
    }

    public static void check(ServerLevel level, LongOpenHashSet members) {
        members.forEach((long cell) -> check(level, BlockPos.of(cell)));
    }

    private static void check(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = MultiblockCoreBlock.readableChunk(level, pos.getX(), pos.getZ());
        if (chunk == null) return;
        BlockState state = chunk.getBlockState(pos);
        if (!(state.getBlock() instanceof Member member)) return;
        BlockPos owner = owner(level, pos);
        if (owner == null) return;
        LevelChunk ownerChunk =
                MultiblockCoreBlock.readableChunk(level, owner.getX(), owner.getZ());
        if (ownerChunk == null) {
            ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                    .hbm$waitingMembers()
                    .computeIfAbsent(
                            ChunkPos.pack(owner), _ -> new LongOpenHashSet())
                    .add(pos.asLong());
            return;
        }
        member.verify(level, pos, state, owner);
        BlockEntity carrier = ownerChunk.getBlockEntity(owner);
        if (carrier != null) FluidPassthrough.refresh(carrier);
    }

    public static int awaiting(ServerLevel level, long chunkKey) {
        LongOpenHashSet waiting =
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                        .hbm$waitingMembers()
                        .get(chunkKey);
        return waiting == null ? 0 : waiting.size();
    }

    public interface Member {

        default boolean bulkMemberRelevant(BlockState ignoredState) {
            return true;
        }

        default boolean bulkMemberCell(BlockState ignoredState) {
            return true;
        }

        void verify(ServerLevel level, BlockPos pos, BlockState state, BlockPos owner);

        default int endpointDomains(BlockState state) {
            return 0;
        }
    }
}
