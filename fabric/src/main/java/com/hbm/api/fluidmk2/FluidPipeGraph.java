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

import com.hbm.blockentity.TransitionWatch;
import com.hbm.inventory.fluid.NTMFluids;
import com.hbm.uninos.graph.GraphNode;
import com.hbm.uninos.graph.GraphSegment;
import com.hbm.uninos.graph.LevelNodeGraph;
import com.hbm.uninos.graph.NodeNetwork;
import com.hbm.util.RegistryUtil;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.jspecify.annotations.Nullable;

public final class FluidPipeGraph {

    private static final String PREFIX = "fluid_pipe_graph/";
    private static final Map<Fluid, LevelNodeGraph.Kind<PipeData>> KINDS =
            new ConcurrentHashMap<>();
    private static final LevelNodeGraph<PipeData>[] NONE = graphArray(0);

    private FluidPipeGraph() {}

    @SuppressWarnings("unchecked")
    private static LevelNodeGraph<PipeData>[] graphArray(int length) {
        return (LevelNodeGraph<PipeData>[]) new LevelNodeGraph<?>[length];
    }

    public static Fluid[] smokes() {
        return new Fluid[] {NTMFluids.SMOKE, NTMFluids.SMOKE_LEADED, NTMFluids.SMOKE_POISON};
    }

    public static boolean isSmoke(Fluid fluid) {
        return fluid == NTMFluids.SMOKE
                || fluid == NTMFluids.SMOKE_LEADED
                || fluid == NTMFluids.SMOKE_POISON;
    }

    public static LevelNodeGraph<PipeData> get(ServerLevel level) {
        return get(level, Fluids.EMPTY);
    }

    public static LevelNodeGraph<PipeData> get(ServerLevel level, Fluid fluid) {
        State state = state(level);
        LevelNodeGraph<PipeData> graph = state.graphs.get(fluid);
        if (graph == null) {
            graph = LevelNodeGraph.getOrCreate(level, typeFor(fluid));
            state.attach(fluid, graph);
        }
        return graph;
    }

    public static @Nullable LevelNodeGraph<PipeData> existing(ServerLevel level, Fluid fluid) {
        return state(level).graphs.get(fluid);
    }

    public static void install(ServerLevel level, Fluid fluid, LevelNodeGraph<PipeData> graph) {
        assert holds(graph, fluid);
        State state = state(level);
        LevelNodeGraph.install(level, typeFor(fluid), graph);
        state.attach(fluid, graph);
    }

    private static boolean holds(LevelNodeGraph<PipeData> graph, Fluid fluid) {
        for (NodeNetwork<PipeData> net : graph.networks()) {
            for (GraphNode<PipeData> node : net.nodes) if (node.data.fluid() != fluid) return false;
            for (GraphSegment<PipeData> segment : net.segments)
                if (segment.data.fluid() != fluid) return false;
        }
        return true;
    }

    public static LevelNodeGraph.Kind<PipeData> typeFor(Fluid fluid) {
        return KINDS.computeIfAbsent(
                fluid,
                f -> {
                    Identifier id = BuiltInRegistries.FLUID.getKey(f);
                    return LevelNodeGraph.kind(
                            new FluidPipeGraphProvider(f),
                            PREFIX + id.getNamespace() + "/" + id.getPath());
                });
    }

    public static LevelNodeGraph<PipeData>[] all(ServerLevel level) {
        return state(level).active;
    }

    public static LevelNodeGraph<PipeData>[] candidates(ServerLevel level, long posKey) {
        LevelNodeGraph<PipeData>[] graphs =
                state(level).byChunk.get(LevelNodeGraph.chunkOf(posKey));
        return graphs == null ? NONE : graphs;
    }

    public static @Nullable LevelNodeGraph<PipeData> graphAt(ServerLevel level, long posKey) {
        for (LevelNodeGraph<PipeData> graph : candidates(level, posKey)) {
            if (graph.containsCell(posKey)) return graph;
        }
        return null;
    }

    public static @Nullable PipeData dataAt(ServerLevel level, long posKey) {
        for (LevelNodeGraph<PipeData> graph : candidates(level, posKey)) {
            PipeData data = graph.dataAt(posKey);
            if (data != null) return data;
        }
        return null;
    }

    private static State state(ServerLevel level) {
        State state =
                ((com.hbm.interfaces.injected.ServerLevelExtension) (level)).hbm$fluidGraphs();
        if (!state.ready) state.initialize(level);
        return state;
    }

    public static final class State implements TransitionWatch.ChunkWatcher {
        private final Reference2ObjectOpenHashMap<Fluid, LevelNodeGraph<PipeData>> graphs =
                new Reference2ObjectOpenHashMap<>();
        private final Long2ObjectOpenHashMap<LevelNodeGraph<PipeData>[]> byChunk =
                new Long2ObjectOpenHashMap<>();
        private LevelNodeGraph<PipeData>[] active = NONE;
        private boolean ready;

        public State() {}

        @Override
        public void suspended(long chunk) {
            LevelNodeGraph<PipeData>[] held = byChunk.get(chunk);
            if (held == null) return;
            for (LevelNodeGraph<PipeData> graph : held) FluidNetwork.disarmContactsIn(graph, chunk);
        }

        @Override
        public void resumed(long chunk) {}

        private void attach(Fluid fluid, LevelNodeGraph<PipeData> graph) {
            graphs.put(fluid, graph);
            active = graphs.values().toArray(NONE);
        }

        void chunkMembership(LevelNodeGraph<PipeData> graph, long chunkKey, boolean present) {
            LevelNodeGraph<PipeData>[] held = byChunk.get(chunkKey);
            int at = held == null ? -1 : Arrays.asList(held).indexOf(graph);
            if (present) {
                assert at < 0;
                LevelNodeGraph<PipeData>[] next =
                        held == null ? graphArray(1) : Arrays.copyOf(held, held.length + 1);
                next[next.length - 1] = graph;
                byChunk.put(chunkKey, next);
                return;
            }
            assert at >= 0;
            if (held.length == 1) {
                byChunk.remove(chunkKey);
                return;
            }
            LevelNodeGraph<PipeData>[] next = graphArray(held.length - 1);
            System.arraycopy(held, 0, next, 0, at);
            System.arraycopy(held, at + 1, next, at, next.length - at);
            byChunk.put(chunkKey, next);
        }

        private void initialize(ServerLevel level) {
            assert level.getServer().isSameThread();
            SavedDataStorage storage = level.getDataStorage();
            Path directory = RegistryUtil.id("fluid_pipe_graph").resolveAgainst(storage.dataFolder);
            if (Files.isDirectory(directory)) {
                try (var files = Files.walk(directory)) {
                    for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                        String name = directory.relativize(file).toString().replace('\\', '/');
                        if (!name.endsWith(".dat")) continue;
                        int separator = name.indexOf('/');
                        if (separator < 1)
                            throw new IllegalStateException("invalid fluid graph path " + file);
                        Identifier id =
                                Identifier.fromNamespaceAndPath(
                                        name.substring(0, separator),
                                        name.substring(separator + 1, name.length() - 4));
                        if (!BuiltInRegistries.FLUID.containsKey(id)) {
                            throw new IllegalStateException(
                                    "saved fluid graph references absent fluid " + id);
                        }
                        Fluid fluid = BuiltInRegistries.FLUID.getValue(id);
                        LevelNodeGraph.Kind<PipeData> kind = typeFor(fluid);
                        LevelNodeGraph<PipeData> saved = storage.get(kind.type);
                        if (saved == null)
                            throw new IllegalStateException(
                                    "cannot load saved fluid graph " + file);
                        if (saved.nodeCount() != 0)
                            attach(fluid, LevelNodeGraph.getOrCreate(level, kind));
                    }
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
            ready = true;
        }
    }
}
