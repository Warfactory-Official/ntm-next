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

package com.hbm.util.datafix;

import com.hbm.api.fluidmk2.FluidPipeGraph;
import com.hbm.api.fluidmk2.FluidPipeGraphProvider;
import com.hbm.api.fluidmk2.PipeData;
import com.hbm.uninos.graph.GraphNode;
import com.hbm.uninos.graph.GraphSegment;
import com.hbm.uninos.graph.LevelNodeGraph;
import com.hbm.uninos.graph.NodeNetwork;
import com.hbm.util.RegistryUtil;
import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.util.FileUtil;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.storage.SavedDataStorage;

final class FluidGraphSplitFix {
    private static final String[] MIXED = {
        "fluid_pipe_graph",
        "fluid_pipe_graph_smoke",
        "fluid_pipe_graph_smoke_leaded",
        "fluid_pipe_graph_smoke_poison"
    };
    private static final Codec<LevelNodeGraph<PipeData>> CODEC =
            LevelNodeGraph.codec(FluidPipeGraphProvider.INSTANCE);

    private FluidGraphSplitFix() {}

    static void apply(SavedDataStorage storage) {
        Path dataFolder = storage.dataFolder;
        var mixed = new ArrayList<Path>();
        var partitions = new Reference2ObjectOpenHashMap<Fluid, LevelNodeGraph<PipeData>>();
        try {
            for (String name : MIXED) {
                Path file = RegistryUtil.id(name).withSuffix(".dat").resolveAgainst(dataFolder);
                if (!Files.exists(file)) continue;
                CompoundTag saved =
                        storage.readTagFromDisk(
                                file,
                                null,
                                SharedConstants.getCurrentVersion().dataVersion().version());
                partition(CODEC.parse(NbtOps.INSTANCE, saved.get("data")).getOrThrow(), partitions);
                mixed.add(file);
            }
            for (var entry : partitions.reference2ObjectEntrySet()) {
                var type = FluidPipeGraph.typeFor(entry.getKey()).type;
                var tag = new CompoundTag();
                tag.put(
                        "data",
                        type.codec().encodeStart(NbtOps.INSTANCE, entry.getValue()).getOrThrow());
                NbtUtils.addCurrentDataVersion(tag);
                Path file = type.id().withSuffix(".dat").resolveAgainst(dataFolder);
                FileUtil.createDirectoriesSafe(file.getParent());
                NbtIo.writeCompressed(tag, file);
            }
            for (Path file : mixed) Files.delete(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void partition(
            LevelNodeGraph<PipeData> previous,
            Reference2ObjectOpenHashMap<Fluid, LevelNodeGraph<PipeData>> partitions) {
        CompoundTag raw = encode(previous);
        LevelNodeGraph<PipeData> aligned = CODEC.parse(NbtOps.INSTANCE, raw).getOrThrow();
        Long2IntOpenHashMap nodeTypes = nodeTypes(raw);
        for (var tag : raw.getListOrEmpty("segs")) {
            CompoundTag segment = (CompoundTag) tag;
            int data = segment.getInt("d").orElseThrow();
            long[] cells = segment.getLongArray("cells").orElseThrow();
            if (cells.length == 0) continue;
            if (nodeTypes.get(segment.getLong("a").orElseThrow()) != data)
                aligned.firstClass(cells[0]);
            if (nodeTypes.get(segment.getLong("b").orElseThrow()) != data) {
                aligned.firstClass(cells[cells.length - 1]);
            }
        }
        raw = encode(aligned);
        nodeTypes = nodeTypes(raw);
        ListTag dataTable = raw.getList("data").orElseThrow();
        Fluid[] fluids = new Fluid[dataTable.size()];
        for (int i = 0; i < fluids.length; i++) {
            fluids[i] =
                    PipeData.CODEC.parse(NbtOps.INSTANCE, dataTable.get(i)).getOrThrow().fluid();
        }
        Reference2ObjectOpenHashMap<Fluid, CompoundTag> tags = new Reference2ObjectOpenHashMap<>();
        for (var tag : raw.getList("nodes").orElseThrow()) {
            CompoundTag node = (CompoundTag) tag;
            Fluid fluid = fluids[node.getInt("d").orElseThrow()];
            graphTag(tags, fluid, dataTable).getList("nodes").orElseThrow().add(node.copy());
        }
        for (var tag : raw.getListOrEmpty("segs")) {
            CompoundTag segment = (CompoundTag) tag;
            int data = segment.getInt("d").orElseThrow();
            if (nodeTypes.get(segment.getLong("a").orElseThrow()) != data
                    || nodeTypes.get(segment.getLong("b").orElseThrow()) != data) {
                assert segment.getLongArray("cells").orElseThrow().length == 0;
                continue;
            }
            graphTag(tags, fluids[data], dataTable)
                    .getList("segs")
                    .orElseThrow()
                    .add(segment.copy());
        }
        int cells = 0;
        for (var entry : tags.reference2ObjectEntrySet()) {
            Fluid fluid = entry.getKey();
            LevelNodeGraph<PipeData> graph =
                    FluidPipeGraph.typeFor(fluid)
                            .type
                            .codec()
                            .parse(NbtOps.INSTANCE, entry.getValue())
                            .getOrThrow();
            cells += graph.nodeCount();
            LevelNodeGraph<PipeData> existing = partitions.get(fluid);
            partitions.put(fluid, existing == null ? graph : merge(fluid, existing, graph));
        }
        if (cells != previous.nodeCount()) {
            throw new IllegalStateException(
                    "fluid graph split changed cell population: "
                            + previous.nodeCount()
                            + " -> "
                            + cells);
        }
    }

    private static CompoundTag encode(LevelNodeGraph<PipeData> graph) {
        return (CompoundTag) CODEC.encodeStart(NbtOps.INSTANCE, graph).getOrThrow();
    }

    private static Long2IntOpenHashMap nodeTypes(CompoundTag tag) {
        Long2IntOpenHashMap types = new Long2IntOpenHashMap();
        types.defaultReturnValue(-1);
        for (var value : tag.getList("nodes").orElseThrow()) {
            CompoundTag node = (CompoundTag) value;
            types.put(node.getLong("p").orElseThrow(), node.getInt("d").orElseThrow());
        }
        return types;
    }

    private static CompoundTag graphTag(
            Reference2ObjectOpenHashMap<Fluid, CompoundTag> tags, Fluid fluid, ListTag dataTable) {
        CompoundTag tag = tags.get(fluid);
        if (tag == null) {
            tag = new CompoundTag();
            tag.putInt("v", LevelNodeGraph.DATA_VERSION);
            tag.put("data", dataTable.copy());
            tag.put("nodes", new ListTag());
            tag.put("segs", new ListTag());
            tags.put(fluid, tag);
        }
        return tag;
    }

    private static LevelNodeGraph<PipeData> merge(
            Fluid fluid, LevelNodeGraph<PipeData> first, LevelNodeGraph<PipeData> second) {
        Long2ObjectOpenHashMap<Cell> cells = cells(first);
        Long2ObjectOpenHashMap<Cell> added = cells(second);
        int duplicate = 0;
        for (var entry : added.long2ObjectEntrySet()) {
            Cell previous = cells.get(entry.getLongKey());
            if (previous == null) continue;
            if (!previous.same(entry.getValue())) {
                throw new IllegalStateException(
                        "conflicting saved fluid cell " + entry.getLongKey());
            }
            duplicate++;
        }
        if (duplicate == added.size()) return first;
        if (duplicate == cells.size()) return second;
        cells.putAll(added);
        LevelNodeGraph<PipeData> result = FluidPipeGraph.typeFor(fluid).type.constructor().get();
        for (var entry : cells.long2ObjectEntrySet()) {
            long pos = entry.getLongKey();
            Cell cell = entry.getValue();
            if (cell.ownerKnown)
                result.addMachineNode(pos, cell.data, cell.mask, false, cell.owner);
            else if (cell.owned) result.addMachineNode(pos, cell.data, cell.mask, false);
            else result.addNode(pos, cell.data, cell.mask);
            if (cell.device) result.firstClass(pos).device = true;
        }
        for (var entry : cells.long2ObjectEntrySet()) {
            long pos = entry.getLongKey();
            for (long peer : entry.getValue().remote) {
                if (result.containsCell(peer)) result.addRemoteLink(pos, peer);
                else result.addDormantLink(pos, peer);
            }
        }
        result.compact();
        return result;
    }

    private static Long2ObjectOpenHashMap<Cell> cells(LevelNodeGraph<PipeData> graph) {
        Long2ObjectOpenHashMap<Cell> cells = new Long2ObjectOpenHashMap<>();
        ReferenceOpenHashSet<GraphSegment<PipeData>> segments = new ReferenceOpenHashSet<>();
        for (NodeNetwork<PipeData> net : graph.networks()) {
            for (GraphNode<PipeData> node : net.nodes) {
                long[] remote =
                        node.hasRemoteLinks() ? node.remoteLinks.toLongArray() : new long[0];
                Arrays.sort(remote);
                cells.put(
                        node.posKey,
                        new Cell(
                                node.data,
                                node.openConnections,
                                node.device,
                                node.machineOwned,
                                node.machineOwnerKnown,
                                node.machineOwner,
                                remote));
            }
            segments.addAll(net.segments);
        }
        for (GraphSegment<PipeData> segment : segments) {
            for (int i = 0; i < segment.cellCount(); i++) {
                cells.put(
                        segment.cellAt(i),
                        new Cell(segment.data, 0x3f, false, false, false, 0, new long[0]));
            }
        }
        return cells;
    }

    private record Cell(
            PipeData data,
            int mask,
            boolean device,
            boolean owned,
            boolean ownerKnown,
            long owner,
            long[] remote) {
        boolean same(Cell other) {
            return data.equals(other.data)
                    && mask == other.mask
                    && device == other.device
                    && owned == other.owned
                    && ownerKnown == other.ownerKnown
                    && (!ownerKnown || owner == other.owner)
                    && Arrays.equals(remote, other.remote);
        }
    }
}
