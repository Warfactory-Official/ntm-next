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

package com.hbm.api.fluidmk2;

import com.hbm.blockentity.machine.ChimneyBaseBlockEntity;
import com.hbm.blockentity.machine.CustomMachineBlockEntity;
import com.hbm.blockentity.machine.PWRControllerBlockEntity;
import com.hbm.blocks.machine.CustomMachinePorts;
import com.hbm.blocks.machine.rbmk.RBMKBlock;
import com.hbm.blocks.machine.rbmk.RBMKLoaderBlock;
import com.hbm.blocks.multiblock.AssembledMembers;
import com.hbm.blocks.multiblock.MultiblockCoreBlock;
import com.hbm.blocks.multiblock.MultiblockCoreIndex;
import com.hbm.blocks.multiblock.MultiblockMaskTable;
import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.capability.MachineCaps;
import com.hbm.capability.NtmCapabilities.CapRole;
import com.hbm.capability.port.CapabilityPortProvider;
import com.hbm.capability.port.FluidPort;
import com.hbm.inventory.fluid.tank.FluidTankAccess;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import com.hbm.platform.Caps;
import com.hbm.uninos.graph.EndpointRegistry;
import com.hbm.uninos.graph.GraphNode;
import com.hbm.uninos.graph.LevelNodeGraph;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.BlockCapability;
import org.jspecify.annotations.Nullable;

public final class FluidPassthrough {
    private static final CapRole[] ROLES = {CapRole.FLUID_IN, CapRole.FLUID_OUT};

    private FluidPassthrough() {}

    public static boolean selected(BlockState state) {
        return caps(state).hasFluidPassthrough();
    }

    private static MachineCaps caps(BlockState state) {
        MachineCaps caps = MachineCaps.declared(state.getBlock());
        return caps == null ? MachineCaps.NONE : caps;
    }

    public static void refresh(BlockEntity owner) {
        refresh(owner, null);
    }

    public static void refresh(BlockEntity owner, @Nullable Collection<BlockPos> members) {
        if (!(owner.getLevel() instanceof ServerLevel level) || !selected(owner.getBlockState()))
            return;
        if (!LevelNodeGraph.resident(level, owner.getBlockPos().asLong())) return;
        if (owner instanceof CustomMachineBlockEntity custom && !custom.assembled) return;
        Projection previous = collect(owner, owner.getBlockState(), members, null, null, false);
        Projection current = collect(owner, owner.getBlockState(), members, null, null, true);
        watch(owner, members, previous, current);
        reconcile(level, owner.getBlockPos().asLong(), previous, current);
    }

    public static void declaredFluidChanged(
            BlockEntity owner, FluidTankNTM tank, @Nullable Fluid previous) {
        declaredFluidChanged(owner, null, tank, previous);
    }

    private static void declaredFluidChanged(
            BlockEntity owner,
            @Nullable Collection<BlockPos> members,
            FluidTankNTM tank,
            @Nullable Fluid previous) {
        if (!(owner.getLevel() instanceof ServerLevel level) || !selected(owner.getBlockState()))
            return;
        Projection before = collect(owner, owner.getBlockState(), members, tank, previous, false);
        if (owner instanceof CustomMachineBlockEntity custom && !custom.assembled) {
            captureStoredCustomBank(level, owner.getBlockPos().asLong(), before);
        }
        LevelNodeGraph.afterRound(
                () -> {
                    Projection after =
                            collect(owner, owner.getBlockState(), members, null, null, true);
                    watch(owner, members, before, after);
                    reconcile(level, owner.getBlockPos().asLong(), before, after);
                });
    }

    public static void stateChanged(
            ServerLevel level, BlockPos pos, BlockState previous, BlockState current) {
        if (previous.getBlock() != current.getBlock() || !selected(current)) return;
        LevelChunk chunk = MultiblockCoreBlock.readableChunk(level, pos.getX(), pos.getZ());
        BlockEntity owner = chunk == null ? null : chunk.getBlockEntities().get(pos);
        if (owner == null) return;
        Projection before = collect(owner, previous, null, null, null, false);
        if (owner instanceof CustomMachineBlockEntity custom && !custom.assembled) {
            captureStoredCustomBank(level, owner.getBlockPos().asLong(), before);
        }
        Projection after = collect(owner, current, null, null, null, true);
        watch(owner, null, before, after);
        reconcile(level, owner.getBlockPos().asLong(), before, after);
    }

    public static @Nullable Snapshot beforeChange(BlockEntity owner) {
        if (!(owner.getLevel() instanceof ServerLevel level) || !selected(owner.getBlockState()))
            return null;
        LevelChunk chunk =
                MultiblockCoreBlock.readableChunk(
                        level, owner.getBlockPos().getX(), owner.getBlockPos().getZ());
        if (chunk == null || chunk.getBlockEntities().get(owner.getBlockPos()) != owner)
            return null;
        Projection previous = collect(owner, owner.getBlockState(), null, null, null, false);
        if (owner instanceof CustomMachineBlockEntity custom && !custom.assembled) {
            captureStoredCustomBank(level, owner.getBlockPos().asLong(), previous);
        }
        return new Snapshot(previous);
    }

    private static void captureStoredCustomBank(
            ServerLevel level, long owner, Projection previous) {
        for (LevelNodeGraph<PipeData> graph : FluidPipeGraph.candidates(level, owner)) {
            GraphNode<PipeData> root = graph.getNode(owner);
            if (root == null || !root.ownedBy(owner)) continue;
            Profile profile =
                    previous.fluids.computeIfAbsent(root.data.fluid(), fluid -> new Profile());
            LongOpenHashSet visited = new LongOpenHashSet();
            LongArrayList pending = new LongArrayList();
            pending.add(owner);
            for (int i = 0; i < pending.size(); i++) {
                long key = pending.getLong(i);
                if (!visited.add(key)) continue;
                GraphNode<PipeData> node = graph.getNode(key);
                if (node == null || !node.ownedBy(owner)) continue;
                profile.nodes.put(key, node.openConnections);
                if (node.hasRemoteLinks()) {
                    for (long peer : node.remoteLinks) pending.add(peer);
                }
            }
        }
    }

    public static void afterChange(BlockEntity owner, @Nullable Snapshot previous) {
        if (previous == null || !(owner.getLevel() instanceof ServerLevel level)) return;
        Projection current = collect(owner, owner.getBlockState(), null, null, null, true);
        watch(owner, null, previous.projection, current);
        reconcile(level, owner.getBlockPos().asLong(), previous.projection, current);
    }

    public static void detach(BlockEntity owner) {
        detach(owner, owner.getBlockState(), null);
    }

    public static void detach(
            BlockEntity owner, BlockState previous, @Nullable Collection<BlockPos> members) {
        if (!(owner.getLevel() instanceof ServerLevel level) || !selected(previous)) return;
        Projection before = collect(owner, previous, members, null, null, false);
        if (owner instanceof CustomMachineBlockEntity custom && !custom.assembled) {
            captureStoredCustomBank(level, owner.getBlockPos().asLong(), before);
        }
        for (FluidTankNTM tank : before.tanks) tank.onDeclaredFluidChange(null);
        reconcile(level, owner.getBlockPos().asLong(), before, new Projection());
    }

    public static void detachAt(ServerLevel level, BlockPos pos, BlockState previous) {
        if (!selected(previous)) return;
        LevelChunk chunk = MultiblockCoreBlock.readableChunk(level, pos.getX(), pos.getZ());
        BlockEntity owner = chunk == null ? null : chunk.getBlockEntities().get(pos);
        if (owner != null && owner.getBlockState().getBlock() == previous.getBlock())
            detach(owner, previous, null);
    }

    public static void retireChangedClaims(
            ServerLevel level, BlockPos owner, Collection<BlockPos> contacts) {
        long core = owner.asLong();
        for (BlockPos contact : contacts) {
            long previous =
                    MultiblockSurface.recordedCorePacked(
                            level, contact.getX(), contact.getY(), contact.getZ());
            if (MultiblockSurface.hasCore(previous) && previous != core)
                retireContact(level, contact, previous);
        }
    }

    public static void retireContact(ServerLevel level, BlockPos contact, long owner) {
        assert level.getServer().isSameThread();
        long key = contact.asLong();
        boolean changed = false;
        for (LevelNodeGraph<PipeData> graph : FluidPipeGraph.candidates(level, key)) {
            GraphNode<PipeData> node = graph.getNode(key);
            if (node == null || !node.ownedBy(owner)) continue;
            long[] peers = node.hasRemoteLinks() ? node.remoteLinks.toLongArray() : new long[0];
            FluidNetwork.disarmSelf(node);
            graph.removeNode(key);
            GraphNode<PipeData> first = null;
            for (long peer : peers) {
                GraphNode<PipeData> surviving = graph.getNode(peer);
                if (surviving == null || !surviving.ownedBy(owner)) continue;
                if (first == null) first = surviving;
                else graph.addRemoteLink(first, surviving);
            }
            changed = true;
        }
        if (changed) Caps.invalidateCaps(level, contact);
    }

    public static void withdraw(BlockEntity owner) {
        if (!(owner.getLevel() instanceof ServerLevel level) || !selected(owner.getBlockState()))
            return;
        long core = owner.getBlockPos().asLong();
        Projection current = collect(owner, owner.getBlockState(), null, null, null, false);
        for (LongOpenHashSet contacts : current.contacts.values()) {
            for (long key : contacts) {
                for (LevelNodeGraph<PipeData> graph : FluidPipeGraph.candidates(level, key)) {
                    GraphNode<PipeData> node = graph.getNode(key);
                    if (node == null || !node.ownedBy(core)) continue;
                    FluidNetwork.disarmSelf(node);
                    graph.setSelfEndpoint(node, false);
                }
            }
        }
        for (FluidTankNTM tank : current.tanks) tank.onDeclaredFluidChange(null);
    }

    public static void onChunkFull(ServerLevel level, LevelChunk chunk) {
        for (BlockEntity owner : List.copyOf(chunk.getBlockEntities().values())) {
            if (!selected(owner.getBlockState())) continue;
            if (owner.isRemoved() || !LevelNodeGraph.resident(level, owner.getBlockPos().asLong()))
                continue;
            if (owner.getBlockState().getBlock() instanceof MultiblockCoreBlock folded) {
                folded.reindexLoadedCells(level, owner.getBlockPos());
            } else refresh(owner);
        }
        refreshRemoteOwners(level, chunk);
    }

    private static void refreshRemoteOwners(ServerLevel level, LevelChunk chunk) {
        long[] entries = ((com.hbm.interfaces.injected.ChunkExtension) (chunk)).hbm$coreIndex();
        LongOpenHashSet cores = null;
        for (int i = 0,
                        n =
                                entries == null
                                        ? 0
                                        : ((com.hbm.interfaces.injected.ChunkExtension) (chunk))
                                                .hbm$coreIndexSize();
                i < n;
                i++) {
            long entry = entries[i];
            if (entry < 0) continue;
            int population = MultiblockCoreIndex.populationOf(entry);
            if (population != MultiblockCoreIndex.FOLDED && population != MultiblockCoreIndex.PORT)
                continue;
            long cell = MultiblockCoreIndex.cellPacked(chunk.getPos(), level, entry);
            int x = BlockPos.getX(cell), z = BlockPos.getZ(cell);
            if (MultiblockCoreIndex.coreInSameChunk(x, z, entry)) continue;
            if (cores == null) cores = new LongOpenHashSet();
            cores.add(MultiblockCoreIndex.corePacked(entry, x, BlockPos.getY(cell), z));
        }
        if (cores == null) return;
        for (LongIterator it = cores.iterator(); it.hasNext(); ) {
            BlockPos pos = BlockPos.of(it.nextLong());
            LevelChunk ownerChunk =
                    MultiblockCoreBlock.readableChunk(level, pos.getX(), pos.getZ());
            BlockEntity owner = ownerChunk == null ? null : ownerChunk.getBlockEntities().get(pos);
            if (owner != null) refresh(owner);
        }
    }

    private static void watch(
            BlockEntity owner,
            @Nullable Collection<BlockPos> members,
            Projection previous,
            Projection current) {
        for (FluidTankNTM tank : previous.tanks) {
            if (!current.tanks.contains(tank)) tank.onDeclaredFluidChange(null);
        }
        BiConsumer<FluidTankNTM, @Nullable Fluid> listener =
                (tank, fluid) -> declaredFluidChanged(owner, members, tank, fluid);
        for (FluidTankNTM tank : current.tanks) tank.onDeclaredFluidChange(listener);
    }

    private static Projection collect(
            BlockEntity owner,
            BlockState state,
            @Nullable Collection<BlockPos> members,
            @Nullable FluidTankNTM changed,
            @Nullable Fluid previous,
            boolean validate) {
        Projection projection = new Projection();
        MachineCaps caps = caps(state);
        if (!caps.hasFluidPassthrough()) return projection;
        if (validate
                && (owner instanceof PWRControllerBlockEntity pwr && !pwr.assembled
                        || owner instanceof CustomMachineBlockEntity custom && !custom.assembled))
            return projection;
        ServerLevel level = (ServerLevel) owner.getLevel();
        BlockPos core = owner.getBlockPos();
        if (validate) {
            LevelChunk chunk = MultiblockCoreBlock.readableChunk(level, core.getX(), core.getZ());
            if (owner.isRemoved()
                    || chunk != null && chunk.getBlockState(core).getBlock() != state.getBlock())
                return projection;
        }
        FlushLanes flush = null;
        if (!(state.getBlock() instanceof MultiblockCoreBlock)
                && !(owner instanceof CustomMachineBlockEntity)
                && owner instanceof FluidFlushSender sender) {
            flush = new FlushLanes(sender);
            sender.declareFlush(flush);
        }
        for (CapRole role : ROLES) {
            if ((caps.declaredBits() & role.bit) == 0) continue;
            FaceVisitor visitor =
                    (cell, side) -> {
                        BlockPos query = cell;
                        Direction querySide = side;
                        if (state.getBlock() instanceof MultiblockCoreBlock
                                && state != owner.getBlockState()) {
                            Direction from = MultiblockCoreBlock.coreFacing(state);
                            Direction to = MultiblockCoreBlock.coreFacing(owner.getBlockState());
                            int dx = cell.getX() - core.getX(),
                                    dy = cell.getY() - core.getY(),
                                    dz = cell.getZ() - core.getZ();
                            int lx = MultiblockMaskTable.localX(dx, dy, dz, from);
                            int lz = MultiblockMaskTable.localZ(dx, dy, dz, from);
                            query =
                                    core.offset(
                                            MultiblockMaskTable.worldX(lx, dy, lz, to),
                                            dy,
                                            MultiblockMaskTable.worldZ(lx, dy, lz, to));
                            Direction localSide = MultiblockMaskTable.toLocal(side, from);
                            for (Direction candidate : Direction.VALUES) {
                                if (MultiblockMaskTable.toLocal(candidate, to) == localSide) {
                                    querySide = candidate;
                                    break;
                                }
                            }
                        }
                        int group = caps.fluidPortGroup(owner, query);
                        projection
                                .contacts
                                .computeIfAbsent(group, g -> new LongOpenHashSet())
                                .add(cell.asLong());
                        boolean rbmkContact =
                                state.getBlock() instanceof RBMKBlock
                                        && cell.equals(
                                                RBMKLoaderBlock.fluidContact(
                                                        level, core, validate));
                        if (validate && !rbmkContact && !owned(level, owner, state, cell)) return;
                        if (!validate && !cell.equals(core)) {
                            long recorded =
                                    MultiblockSurface.recordedCorePacked(
                                            level, cell.getX(), cell.getY(), cell.getZ());
                            if (MultiblockSurface.hasCore(recorded) && recorded != core.asLong())
                                return;
                        }
                        if (!MachineCaps.accepts(owner, FluidFace.any(querySide), role)) return;
                        FluidHandler handler = handler(owner, query, querySide, role);
                        if (handler == null) return;
                        BlockPos contact = cell.immutable();
                        Direction gated = querySide;
                        if (handler instanceof ChimneyBaseBlockEntity) {
                            for (Fluid fluid : FluidPipeGraph.smokes()) {
                                if (MachineCaps.accepts(owner, FluidFace.of(gated, fluid), role)) {
                                    addContact(projection, group, contact, side, fluid);
                                }
                            }
                        } else
                            visitTanks(
                                    handler,
                                    role,
                                    tank -> {
                                        projection.tanks.add(tank);
                                        Fluid fluid =
                                                tank == changed
                                                        ? previous
                                                        : tank.getDeclaredFluid();
                                        if (fluid != null
                                                && fluid != Fluids.EMPTY
                                                && MachineCaps.accepts(
                                                        owner, FluidFace.of(gated, fluid), role)) {
                                            addContact(projection, group, contact, side, fluid);
                                        }
                                    });
                    };
            if (state.getBlock() instanceof RBMKBlock) {
                RBMKLoaderBlock.visitFluidContacts(level, core, validate, visitor::face);
            } else if (state.getBlock() instanceof MultiblockCoreBlock folded) {
                MultiblockSurface.forEachActiveFace(
                        folded, core, MultiblockCoreBlock.coreFacing(state), role, visitor::face);
            } else if (owner instanceof CustomMachineBlockEntity custom) {
                custom.visitFluidContactCells(
                        cell -> {
                            EndpointRegistry.Endpoint endpoint =
                                    ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                                            .hbm$endpoints()
                                            .declared(cell.asLong());
                            for (Direction side : Direction.VALUES) {
                                if (endpoint != null
                                        && (endpoint.owner() != core.asLong()
                                                || (endpoint.domains() & role.bit) == 0
                                                || !endpoint.isOpen(side))) continue;
                                if (endpoint == null && validate && !cell.equals(core)) {
                                    LevelChunk chunk =
                                            MultiblockCoreBlock.readableChunk(
                                                    level, cell.getX(), cell.getZ());
                                    if (chunk != null
                                            && (caps(chunk.getBlockState(cell)).declaredBits()
                                                            & role.bit)
                                                    == 0) continue;
                                }
                                visitor.face(cell, side);
                            }
                        });
            } else if (flush != null) {
                for (FlushLane lane : flush.lanes()) {
                    lane.faces()
                            .collect(
                                    level,
                                    core,
                                    (contact, targetSide) -> {
                                        BlockPos cell = contact.relative(targetSide);
                                        Direction side = targetSide.getOpposite();
                                        EndpointRegistry.Endpoint endpoint =
                                                ((com.hbm.interfaces.injected.ServerLevelExtension)
                                                                (level))
                                                        .hbm$endpoints()
                                                        .declared(cell.asLong());
                                        if (endpoint != null) {
                                            if (endpoint.owner() != core.asLong()
                                                    || (endpoint.domains() & role.bit) == 0
                                                    || !endpoint.isOpen(side)) return;
                                        } else if (validate && !cell.equals(core)) {
                                            LevelChunk chunk =
                                                    MultiblockCoreBlock.readableChunk(
                                                            level, cell.getX(), cell.getZ());
                                            if (chunk != null) {
                                                BlockState actual = chunk.getBlockState(cell);
                                                int domains =
                                                        actual.getBlock()
                                                                        instanceof
                                                                        AssembledMembers.Member
                                                                                member
                                                                ? member.endpointDomains(actual)
                                                                : caps(actual).declaredBits();
                                                if ((domains & role.bit) == 0) return;
                                            }
                                        }
                                        visitor.face(cell, side);
                                    });
                }
            } else if (members != null) {
                for (BlockPos cell : members) {
                    EndpointRegistry.Endpoint endpoint =
                            ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                                    .hbm$endpoints()
                                    .declared(cell.asLong());
                    if (endpoint == null
                            || endpoint.owner() != core.asLong()
                            || (endpoint.domains() & role.bit) == 0) continue;
                    for (Direction side : Direction.VALUES)
                        if (endpoint.isOpen(side)) visitor.face(cell, side);
                }
            } else {
                for (Direction side : Direction.VALUES) visitor.face(core, side);
            }
        }
        for (Profile profile : projection.fluids.values()) {
            for (var iterator = profile.groups.int2ObjectEntrySet().iterator();
                    iterator.hasNext(); ) {
                var entry = iterator.next();
                if (projection.contacts.get(entry.getIntKey()).size() >= 2) continue;
                for (long cell : entry.getValue()) profile.nodes.remove(cell);
                iterator.remove();
            }
            profile.join();
        }
        projection.fluids.values().removeIf(profile -> profile.nodes.isEmpty());
        return projection;
    }

    private static void addContact(
            Projection projection, int group, BlockPos cell, Direction side, Fluid fluid) {
        Profile profile = projection.fluids.computeIfAbsent(fluid, f -> new Profile());
        long key = cell.asLong();
        profile.nodes.put(key, profile.nodes.get(key) | 1 << side.ordinal());
        profile.groups.computeIfAbsent(group, g -> new LongLinkedOpenHashSet()).add(key);
    }

    private static boolean owned(
            ServerLevel level, BlockEntity owner, BlockState state, BlockPos cell) {
        if (cell.equals(owner.getBlockPos())) return true;
        LevelChunk chunk = MultiblockCoreBlock.readableChunk(level, cell.getX(), cell.getZ());
        if (chunk == null) return true;
        if (MultiblockSurface.recordedCorePacked(level, cell.getX(), cell.getY(), cell.getZ())
                != owner.getBlockPos().asLong()) return false;
        BlockState actual = chunk.getBlockState(cell);
        if (state.getBlock() instanceof MultiblockCoreBlock folded) return folded.isCellOf(actual);
        if (actual.getBlock() instanceof AssembledMembers.Member member)
            return member.endpointDomains(actual) != 0;
        return CustomMachinePorts.ownerAt(level, cell, actual) == owner;
    }

    private static @Nullable FluidHandler handler(
            BlockEntity owner, BlockPos cell, Direction side, CapRole role) {
        if (owner instanceof CapabilityPortProvider host) {
            FluidPort port = host.fluidAccess(cell, side);
            if (port != null) return port.as(FluidHandler.class, role);
        }
        return owner instanceof FluidHandler fluid ? fluid : null;
    }

    static void visitTanks(FluidHandler handler, CapRole role, Consumer<FluidTankNTM> visitor) {
        if (handler instanceof FluidPort port) port.visitTanks(role, visitor);
        else if (role == CapRole.FLUID_IN && handler instanceof PWRControllerBlockEntity pwr) {
            visitor.accept(pwr.tanks[0]);
        } else if (handler instanceof FluidTankHandler endpoint) {
            FluidTankNTM[] tanks =
                    role == CapRole.FLUID_IN
                            ? endpoint.getReceivingTanks()
                            : endpoint.getSendingTanks();
            for (FluidTankNTM tank : tanks) visitor.accept(tank);
        } else if (role == CapRole.FLUID_OUT && handler instanceof FluidFlushSender sender) {
            for (FluidTankNTM tank : sender.getSendingTanks()) visitor.accept(tank);
        } else {
            FluidTankAccess storage = FluidTankAccess.of(handler);
            for (int i = 0; i < storage.tankCount(); i++) visitor.accept(storage.tank(i));
        }
    }

    static @Nullable BlockEntity ownerAt(ServerLevel level, long key, LevelChunk chunk) {
        EndpointRegistry.Endpoint endpoint =
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                        .hbm$endpoints()
                        .declared(key);
        if (endpoint != null)
            return ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                    .hbm$endpoints()
                    .resolve(level, key, null, MachineCaps.FLUID_IN | MachineCaps.FLUID_OUT);
        BlockPos cell = BlockPos.of(key);
        long recorded =
                MultiblockSurface.recordedCorePacked(level, cell.getX(), cell.getY(), cell.getZ());
        if (MultiblockSurface.hasCore(recorded)) {
            BlockPos core = BlockPos.of(recorded);
            LevelChunk ownerChunk =
                    MultiblockCoreBlock.readableChunk(level, core.getX(), core.getZ(), chunk);
            return ownerChunk == null ? null : ownerChunk.getBlockEntity(core);
        }
        return chunk.getBlockEntity(cell);
    }

    static long blockingChunk(ServerLevel level, long key) {
        EndpointRegistry.Endpoint endpoint =
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                        .hbm$endpoints()
                        .declared(key);
        if (endpoint != null && !LevelNodeGraph.resident(level, endpoint.owner()))
            return LevelNodeGraph.chunkOf(endpoint.owner());
        return MultiblockSurface.coreBlockingChunk(level, BlockPos.of(key));
    }

    static void endpoints(
            ServerLevel level,
            BlockEntity owner,
            long key,
            Fluid fluid,
            BiConsumer<CapRole, FluidHandler> visitor) {
        LevelNodeGraph<PipeData> graph = FluidPipeGraph.existing(level, fluid);
        GraphNode<PipeData> contact = graph == null ? null : graph.getNode(key);
        if (contact == null || !contact.ownedBy(owner.getBlockPos().asLong())) return;
        BlockPos cell = BlockPos.of(key);
        BlockState state = owner.getBlockState();
        MachineCaps caps = caps(state);
        EndpointRegistry.Endpoint endpoint =
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level))
                        .hbm$endpoints()
                        .declared(key);
        for (CapRole role : ROLES) {
            if ((caps.declaredBits() & role.bit) == 0) continue;
            for (Direction side : Direction.VALUES) {
                if (state.getBlock() instanceof RBMKBlock) {
                    if ((RBMKLoaderBlock.fluidContactMask(level, owner.getBlockPos(), cell, true)
                                    & 1 << side.ordinal())
                            == 0) continue;
                } else if (state.getBlock() instanceof MultiblockCoreBlock folded) {
                    if (!folded.isOpenAt(
                            MultiblockCoreBlock.coreFacing(state),
                            cell.getX() - owner.getBlockPos().getX(),
                            cell.getY() - owner.getBlockPos().getY(),
                            cell.getZ() - owner.getBlockPos().getZ(),
                            side,
                            MultiblockCoreBlock.PASSIVE_NONE,
                            role)) continue;
                } else if (endpoint != null
                        && ((endpoint.domains() & role.bit) == 0 || !endpoint.isOpen(side)))
                    continue;
                FluidHandler handler =
                        ((BlockCapability<FluidHandler, FluidFace>)
                                        (role == CapRole.FLUID_OUT
                                                ? FluidCaps.PROVIDER
                                                : FluidCaps.RECEIVER))
                                .getCapability(
                                        (Level) level, cell, null, null, FluidFace.any(side));
                if (handler == null) continue;
                boolean[] matches = {
                    handler instanceof ChimneyBaseBlockEntity && FluidPipeGraph.isSmoke(fluid)
                };
                if (!(handler instanceof ChimneyBaseBlockEntity)) {
                    visitTanks(
                            handler, role, tank -> matches[0] |= tank.getDeclaredFluid() == fluid);
                }
                if (matches[0]) visitor.accept(role, handler);
            }
        }
    }

    private static void reconcile(
            ServerLevel level, long owner, Projection before, Projection after) {
        LongOpenHashSet changed = new LongOpenHashSet();
        LongOpenHashSet declaredContacts = new LongOpenHashSet();
        for (Profile profile : after.fluids.values())
            declaredContacts.addAll(profile.nodes.keySet());
        for (long key : declaredContacts) {
            if (!LevelNodeGraph.resident(level, key)) continue;
            for (LevelNodeGraph<PipeData> graph : FluidPipeGraph.candidates(level, key)) {
                if (!graph.containsCell(key)) continue;
                GraphNode<PipeData> node = graph.getNode(key);
                if (node != null && node.ownedBy(owner)) continue;
                if (node != null && node.machineOwnerKnown) {
                    retireContact(level, BlockPos.of(key), node.machineOwner);
                } else {
                    FluidNetwork.disarmSelf(node);
                    graph.removeNode(key);
                }
                changed.add(key);
            }
        }
        LongOpenHashSet previousContacts = new LongOpenHashSet(declaredContacts);
        for (LongOpenHashSet contacts : before.contacts.values()) previousContacts.addAll(contacts);
        for (LongOpenHashSet contacts : after.contacts.values()) previousContacts.addAll(contacts);
        for (Profile profile : before.fluids.values())
            previousContacts.addAll(profile.nodes.keySet());
        for (long key : previousContacts) {
            for (LevelNodeGraph<PipeData> graph : FluidPipeGraph.candidates(level, key)) {
                GraphNode<PipeData> node = graph.getNode(key);
                if (node != null && node.ownedBy(owner)) {
                    before.fluids
                            .computeIfAbsent(node.data.fluid(), fluid -> new Profile())
                            .nodes
                            .put(key, node.openConnections);
                }
            }
        }
        Map<Fluid, Profile> current = new IdentityHashMap<>();
        for (var entry : after.fluids.entrySet()) {
            LevelNodeGraph<PipeData> graph = FluidPipeGraph.existing(level, entry.getKey());
            Profile declared = entry.getValue();
            Profile next = new Profile();
            for (var contact : declared.nodes.long2IntEntrySet()) {
                long key = contact.getLongKey();
                GraphNode<PipeData> node = graph == null ? null : graph.getNode(key);
                if (LevelNodeGraph.resident(level, key)) next.nodes.put(key, contact.getIntValue());
                else if (node != null
                        && node.ownedBy(owner)
                        && node.openConnections == contact.getIntValue()) {
                    next.nodes.put(key, contact.getIntValue());
                }
            }
            for (var group : declared.groups.int2ObjectEntrySet()) {
                for (long key : group.getValue()) {
                    if (next.nodes.containsKey(key)) {
                        next.groups
                                .computeIfAbsent(
                                        group.getIntKey(), g -> new LongLinkedOpenHashSet())
                                .add(key);
                    }
                }
            }
            current.put(entry.getKey(), next);
        }
        for (Fluid fluid : before.fluids.keySet())
            current.computeIfAbsent(fluid, f -> new Profile());
        for (var entry : current.entrySet()) {
            Fluid fluid = entry.getKey();
            Profile next = entry.getValue();
            LevelNodeGraph<PipeData> graph =
                    next.nodes.isEmpty()
                            ? FluidPipeGraph.existing(level, fluid)
                            : FluidPipeGraph.get(level, fluid);
            if (graph == null) continue;
            next.join();
            LongOpenHashSet contacts = new LongOpenHashSet(next.nodes.keySet());
            Profile old = before.fluids.get(fluid);
            Profile declared = after.fluids.get(fluid);
            if (old != null) contacts.addAll(old.nodes.keySet());
            if (declared != null) contacts.addAll(declared.nodes.keySet());
            for (long key : contacts) {
                GraphNode<PipeData> node = graph.getNode(key);
                if (node == null || !node.ownedBy(owner)) continue;
                if (node.hasRemoteLinks()) {
                    for (long peer : node.remoteLinks.toLongArray()) {
                        if (!next.linked(key, peer)) graph.removeRemoteLink(key, peer);
                    }
                }
                if (!next.nodes.containsKey(key)) {
                    FluidNetwork.disarmSelf(node);
                    graph.removeNode(key);
                    changed.add(key);
                }
            }
            for (var contact : next.nodes.long2IntEntrySet()) {
                long key = contact.getLongKey();
                int mask = contact.getIntValue();
                graph.addMachineNode(key, new PipeData(fluid), mask, false, owner);
                graph.updateConnections(key, mask);
                if (LevelNodeGraph.resident(level, key)) {
                    graph.setSelfEndpoint(key, true);
                    graph.invalidateNode(key);
                } else {
                    FluidNetwork.disarmSelf(graph.getNode(key));
                    graph.setSelfEndpoint(key, false);
                }
                changed.add(key);
            }
            for (var links : next.links.long2ObjectEntrySet()) {
                for (long peer : links.getValue()) graph.addRemoteLink(links.getLongKey(), peer);
            }
        }
        for (long key : changed) Caps.invalidateCaps(level, BlockPos.of(key));
    }

    @FunctionalInterface
    private interface FaceVisitor {
        void face(BlockPos cell, Direction side);
    }

    public static final class Snapshot {
        private final Projection projection;

        private Snapshot(Projection projection) {
            this.projection = projection;
        }
    }

    private static final class Projection {
        final Map<Fluid, Profile> fluids = new IdentityHashMap<>();
        final Int2ObjectOpenHashMap<LongOpenHashSet> contacts = new Int2ObjectOpenHashMap<>();
        final ReferenceOpenHashSet<FluidTankNTM> tanks = new ReferenceOpenHashSet<>();
    }

    private static final class Profile {
        final Long2IntOpenHashMap nodes = new Long2IntOpenHashMap();
        final Int2ObjectOpenHashMap<LongLinkedOpenHashSet> groups = new Int2ObjectOpenHashMap<>();
        final Long2ObjectOpenHashMap<LongOpenHashSet> links = new Long2ObjectOpenHashMap<>();

        void join() {
            LongOpenHashSet claimed = new LongOpenHashSet();
            for (LongLinkedOpenHashSet group : groups.values()) {
                if (group.isEmpty()) continue;
                long first = group.firstLong();
                for (long cell : group) {
                    assert claimed.add(cell);
                    if (cell != first)
                        links.computeIfAbsent(first, k -> new LongOpenHashSet()).add(cell);
                }
            }
        }

        boolean linked(long first, long second) {
            LongOpenHashSet peers = links.get(first);
            if (peers != null && peers.contains(second)) return true;
            peers = links.get(second);
            return peers != null && peers.contains(first);
        }
    }
}
