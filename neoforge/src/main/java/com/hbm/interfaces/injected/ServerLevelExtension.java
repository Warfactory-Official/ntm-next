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

package com.hbm.interfaces.injected;

import com.hbm.api.fluidmk2.FluidPipeGraph;
import com.hbm.api.fluidmk2.FlushIndex;
import com.hbm.blockentity.ChunkPublication;
import com.hbm.blockentity.StructureAssemblyBlockEntity;
import com.hbm.blockentity.Synced;
import com.hbm.blockentity.TransitionWatch;
import com.hbm.capability.CapabilityInvalidation;
import com.hbm.capability.ConductorFaces;
import com.hbm.capability.ResolvedCapCache;
import com.hbm.compat.computercraft.SnapshotRefresh;
import com.hbm.entity.mob.botprime.WormTypes;
import com.hbm.explosion.FalloutJournal;
import com.hbm.handler.neutron.NeutronRay;
import com.hbm.handler.pollution.PollutionSavedData;
import com.hbm.handler.radiation.WorldRadiationData;
import com.hbm.handler.radio.RadioSystem;
import com.hbm.packet.BeSyncTable;
import com.hbm.uninos.graph.EndpointRegistry;
import com.hbm.uninos.graph.LevelNodeGraph;
import com.hbm.uninos.graph.PhysicalGraph;
import com.hbm.util.ChunkUtil;
import com.hbm.util.PositionWatchers;
import com.hbm.world.NtmWorldgenFields;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

public interface ServerLevelExtension extends TransitionHost {

    EndpointRegistry hbm$endpoints();

    LevelNodeGraph<?>[] hbm$graphs();

    void hbm$graphs(LevelNodeGraph<?>[] graphs);

    FluidPipeGraph.State hbm$fluidGraphs();

    long hbm$exposureEpoch();

    void hbm$exposureChanged();

    Long2IntOpenHashMap hbm$capGraphChunks();

    void hbm$chunkNotice(CapabilityInvalidation.ChunkNotice notice);

    void hbm$redrawCapabilityShapes();

    ResolvedCapCache hbm$resolvedCaps();

    TransitionWatch hbm$transitions();

    ConductorFaces hbm$conductorFaces();

    LongOpenHashSet hbm$publishedChunks();

    PhysicalGraph.@Nullable Batch hbm$physicalBatch();

    void hbm$physicalBatch(PhysicalGraph.@Nullable Batch batch);

    @Nullable FlushIndex hbm$flushIndex();

    void hbm$flushIndex(FlushIndex index);

    NtmWorldgenFields hbm$worldgenFields();

    Set<Entity> hbm$radarTargets();

    Set<LivingEntity> hbm$livingTargets();

    Set<Entity> hbm$storageEntities();

    @Nullable PollutionSavedData hbm$pollution();

    void hbm$pollution(PollutionSavedData field);

    List<NeutronRay> hbm$neutronRays();

    RadioSystem.Table hbm$radio();

    SnapshotRefresh hbm$snapshotRefresh();

    PositionWatchers hbm$positionWatchers();

    List<StructureAssemblyBlockEntity> hbm$assemblyPending();

    List<ChunkPublication.Loading> hbm$loadingChunks();

    List<LevelChunk> hbm$risenChunks();

    Long2ObjectMap<LongOpenHashSet> hbm$waitingMembers();

    Int2ObjectMap<WormTypes.Worm> hbm$worms();

    @Nullable LongLinkedOpenHashSet hbm$ductRedraw();

    void hbm$ductRedraw(@Nullable LongLinkedOpenHashSet positions);

    @Nullable LongLinkedOpenHashSet hbm$ductOwners();

    void hbm$ductOwners(@Nullable LongLinkedOpenHashSet positions);

    ChunkUtil.@Nullable Mirror hbm$chunkMirror();

    void hbm$chunkMirror(ChunkUtil.@Nullable Mirror mirror);

    Long2IntOpenHashMap hbm$blastClaims();

    FalloutJournal.@Nullable Runtime hbm$falloutRuntime();

    void hbm$falloutRuntime(FalloutJournal.@Nullable Runtime runtime);

    @Nullable WorldRadiationData hbm$radiation();

    void hbm$radiation(@Nullable WorldRadiationData data);

    double hbm$disabledAmbientRad();

    void hbm$disabledAmbientRad(double rad);

    Long2ObjectOpenHashMap<ObjectArrayList<ServerPlayer>> hbm$chunkTrackers();

    BeSyncTable hbm$beSync();

    ReferenceOpenHashSet<Synced> hbm$syncSources();
}
