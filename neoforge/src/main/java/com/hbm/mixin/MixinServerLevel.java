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

package com.hbm.mixin;

import com.hbm.api.environment.LevelWeather;
import com.hbm.api.fluidmk2.FluidPassthrough;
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
import com.hbm.interfaces.injected.ServerLevelExtension;
import com.hbm.packet.BeSyncTable;
import com.hbm.uninos.graph.EndpointRegistry;
import com.hbm.uninos.graph.LevelNodeGraph;
import com.hbm.uninos.graph.PhysicalGraph;
import com.hbm.util.ChunkUtil;
import com.hbm.util.PositionWatchers;
import com.hbm.world.NtmWorldgenFields;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class MixinServerLevel implements ServerLevelExtension {

    @Unique private @Nullable EndpointRegistry hbm$endpoints;
    @Unique private LevelNodeGraph<?>[] hbm$graphs = LevelNodeGraph.emptySlots();
    @Unique private FluidPipeGraph.@Nullable State hbm$fluidGraphs;
    @Unique private long hbm$exposureEpoch;
    @Unique private NtmWorldgenFields hbm$worldgenFields;
    @Unique private @Nullable ResolvedCapCache hbm$resolvedCaps;

    @Unique private final Set<Entity> hbm$radarTargets = new ObjectLinkedOpenHashSet<>();
    @Unique private final Set<LivingEntity> hbm$livingTargets = new ObjectLinkedOpenHashSet<>();
    @Unique private final Set<Entity> hbm$storageEntities = new ObjectOpenHashSet<>();
    @Unique private @Nullable LongOpenHashSet hbm$publishedChunks;
    @Unique private PhysicalGraph.@Nullable Batch hbm$physicalBatch;
    @Unique private @Nullable FlushIndex hbm$flushIndex;
    @Unique private @Nullable PollutionSavedData hbm$pollution;
    @Unique private final List<NeutronRay> hbm$neutronRays = new ArrayList<>();
    @Unique private final RadioSystem.Table hbm$radio = new RadioSystem.Table();
    @Unique private final TransitionWatch hbm$transitions = new TransitionWatch();
    @Unique private @Nullable ConductorFaces hbm$conductorFaces;
    @Unique private @Nullable SnapshotRefresh hbm$snapshotRefresh;
    @Unique private final PositionWatchers hbm$positionWatchers = new PositionWatchers();

    @Unique
    private final List<StructureAssemblyBlockEntity> hbm$assemblyPending = new ArrayList<>();

    @Unique private final List<ChunkPublication.Loading> hbm$loadingChunks = new ArrayList<>(2);
    @Unique private final List<LevelChunk> hbm$risenChunks = new ArrayList<>();

    @Unique
    private final Long2ObjectMap<LongOpenHashSet> hbm$waitingMembers =
            new Long2ObjectOpenHashMap<>();

    @Unique private final Int2ObjectMap<WormTypes.Worm> hbm$worms = new Int2ObjectOpenHashMap<>();
    @Unique private @Nullable LongLinkedOpenHashSet hbm$ductRedraw;
    @Unique private @Nullable LongLinkedOpenHashSet hbm$ductOwners;
    @Unique private volatile ChunkUtil.@Nullable Mirror hbm$chunkMirror;
    @Unique private final Long2IntOpenHashMap hbm$blastClaims = new Long2IntOpenHashMap();
    @Unique private volatile FalloutJournal.@Nullable Runtime hbm$falloutRuntime;
    @Unique private @Nullable WorldRadiationData hbm$radiation;
    @Unique private double hbm$disabledAmbientRad = Double.NaN;

    @Unique
    private final Long2ObjectOpenHashMap<ObjectArrayList<ServerPlayer>> hbm$chunkTrackers =
            new Long2ObjectOpenHashMap<>();

    @Unique private final BeSyncTable hbm$beSync = new BeSyncTable();

    @Unique
    private final ReferenceOpenHashSet<Synced> hbm$syncSources = new ReferenceOpenHashSet<>();

    @Override
    public @Nullable PollutionSavedData hbm$pollution() {
        return hbm$pollution;
    }

    @Override
    public void hbm$pollution(PollutionSavedData field) {
        hbm$pollution = field;
    }

    @Override
    public List<NeutronRay> hbm$neutronRays() {
        return hbm$neutronRays;
    }

    @Override
    public RadioSystem.Table hbm$radio() {
        return hbm$radio;
    }

    @Override
    public TransitionWatch hbm$transitions() {
        return hbm$transitions;
    }

    @Override
    public Long2ObjectOpenHashMap<ObjectArrayList<ServerPlayer>> hbm$chunkTrackers() {
        return hbm$chunkTrackers;
    }

    @Override
    public BeSyncTable hbm$beSync() {
        return hbm$beSync;
    }

    @Override
    public ReferenceOpenHashSet<Synced> hbm$syncSources() {
        return hbm$syncSources;
    }

    @Override
    public ConductorFaces hbm$conductorFaces() {
        ConductorFaces faces = hbm$conductorFaces;
        if (faces == null) {
            hbm$conductorFaces = faces = new ConductorFaces((ServerLevel) (Object) this);
            hbm$transitions.watchChunks(faces);
        }
        return faces;
    }

    @Override
    public SnapshotRefresh hbm$snapshotRefresh() {
        SnapshotRefresh refresh = hbm$snapshotRefresh;
        if (refresh == null) hbm$snapshotRefresh = refresh = new SnapshotRefresh();
        return refresh;
    }

    @Override
    public PositionWatchers hbm$positionWatchers() {
        return hbm$positionWatchers;
    }

    @Override
    public List<StructureAssemblyBlockEntity> hbm$assemblyPending() {
        return hbm$assemblyPending;
    }

    @Override
    public List<ChunkPublication.Loading> hbm$loadingChunks() {
        return hbm$loadingChunks;
    }

    @Override
    public List<LevelChunk> hbm$risenChunks() {
        return hbm$risenChunks;
    }

    @Override
    public Long2ObjectMap<LongOpenHashSet> hbm$waitingMembers() {
        return hbm$waitingMembers;
    }

    @Override
    public Int2ObjectMap<WormTypes.Worm> hbm$worms() {
        return hbm$worms;
    }

    @Override
    public @Nullable LongLinkedOpenHashSet hbm$ductRedraw() {
        return hbm$ductRedraw;
    }

    @Override
    public void hbm$ductRedraw(@Nullable LongLinkedOpenHashSet positions) {
        hbm$ductRedraw = positions;
    }

    @Override
    public @Nullable LongLinkedOpenHashSet hbm$ductOwners() {
        return hbm$ductOwners;
    }

    @Override
    public void hbm$ductOwners(@Nullable LongLinkedOpenHashSet positions) {
        hbm$ductOwners = positions;
    }

    @Override
    public ChunkUtil.@Nullable Mirror hbm$chunkMirror() {
        return hbm$chunkMirror;
    }

    @Override
    public void hbm$chunkMirror(ChunkUtil.@Nullable Mirror mirror) {
        hbm$chunkMirror = mirror;
    }

    @Override
    public Long2IntOpenHashMap hbm$blastClaims() {
        return hbm$blastClaims;
    }

    @Override
    public FalloutJournal.@Nullable Runtime hbm$falloutRuntime() {
        return hbm$falloutRuntime;
    }

    @Override
    public void hbm$falloutRuntime(FalloutJournal.@Nullable Runtime runtime) {
        hbm$falloutRuntime = runtime;
    }

    @Override
    public @Nullable WorldRadiationData hbm$radiation() {
        return hbm$radiation;
    }

    @Override
    public void hbm$radiation(@Nullable WorldRadiationData data) {
        hbm$radiation = data;
    }

    @Override
    public double hbm$disabledAmbientRad() {
        return hbm$disabledAmbientRad;
    }

    @Override
    public void hbm$disabledAmbientRad(double rad) {
        hbm$disabledAmbientRad = rad;
    }

    @Override
    public LongOpenHashSet hbm$publishedChunks() {
        LongOpenHashSet published = hbm$publishedChunks;
        if (published == null) hbm$publishedChunks = published = new LongOpenHashSet();
        return published;
    }

    @Override
    public PhysicalGraph.@Nullable Batch hbm$physicalBatch() {
        return hbm$physicalBatch;
    }

    @Override
    public void hbm$physicalBatch(PhysicalGraph.@Nullable Batch batch) {
        hbm$physicalBatch = batch;
    }

    @Override
    public @Nullable FlushIndex hbm$flushIndex() {
        return hbm$flushIndex;
    }

    @Override
    public void hbm$flushIndex(FlushIndex index) {
        hbm$flushIndex = index;
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void hbm$initializeWorldgenFields(CallbackInfo ci) {
        ServerLevel level = (ServerLevel) (Object) this;
        hbm$worldgenFields = new NtmWorldgenFields(level.getSeed(), level.dimension().identifier());
    }

    public void setBlocksDirty(BlockPos pos, BlockState previous, BlockState current) {
        FluidPassthrough.stateChanged((ServerLevel) (Object) this, pos, previous, current);
    }

    @Override
    public EndpointRegistry hbm$endpoints() {
        EndpointRegistry registry = hbm$endpoints;
        if (registry == null) hbm$endpoints = registry = new EndpointRegistry();
        return registry;
    }

    @Override
    public ResolvedCapCache hbm$resolvedCaps() {
        ResolvedCapCache cache = hbm$resolvedCaps;
        if (cache == null) hbm$resolvedCaps = cache = new ResolvedCapCache();
        return cache;
    }

    @Override
    public LevelNodeGraph<?>[] hbm$graphs() {
        return hbm$graphs;
    }

    @Override
    public void hbm$graphs(LevelNodeGraph<?>[] graphs) {
        hbm$graphs = graphs;
    }

    @Override
    public FluidPipeGraph.State hbm$fluidGraphs() {
        FluidPipeGraph.State state = hbm$fluidGraphs;
        if (state == null) {
            hbm$fluidGraphs = state = new FluidPipeGraph.State();
            hbm$transitions.watchChunks(state);
        }
        return state;
    }

    @Override
    public long hbm$exposureEpoch() {
        return hbm$exposureEpoch;
    }

    @Override
    public void hbm$exposureChanged() {
        hbm$exposureEpoch++;
    }

    @Override
    public NtmWorldgenFields hbm$worldgenFields() {
        return hbm$worldgenFields;
    }

    @Unique private @Nullable Long2IntOpenHashMap hbm$capGraphChunks;

    @Override
    public Long2IntOpenHashMap hbm$capGraphChunks() {
        Long2IntOpenHashMap chunks = hbm$capGraphChunks;
        if (chunks == null) hbm$capGraphChunks = chunks = new Long2IntOpenHashMap();
        return chunks;
    }

    @Unique
    private CapabilityInvalidation.ChunkNotice hbm$chunkNotice =
            CapabilityInvalidation.ChunkNotice.BROADCAST;

    @Override
    public void hbm$chunkNotice(CapabilityInvalidation.ChunkNotice notice) {
        hbm$chunkNotice = notice;
    }

    @Unique private @Nullable Long2IntOpenHashMap hbm$capShapePending;
    @Unique private @Nullable Long2IntOpenHashMap hbm$capShapeDraining;

    @Inject(method = "invalidateCapabilities(Lnet/minecraft/core/BlockPos;)V", at = @At("TAIL"))
    private void hbm$capabilityPositionInvalidated(BlockPos pos, CallbackInfo ci) {
        if (hbm$graphs.length == 0 && hbm$endpoints == null
                || !((ServerLevel) (Object) this).getServer().isSameThread()) return;
        hbm$exposureEpoch++;
        long posKey = pos.asLong();
        int neighbours =
                CapabilityInvalidation.invalidatePosition(
                        (ServerLevel) (Object) this,
                        hbm$graphs,
                        hbm$capGraphChunks,
                        hbm$endpoints,
                        posKey);
        if (neighbours != 0) CapabilityInvalidation.queue(hbm$capShapes(), posKey, neighbours);
    }

    @Inject(
            method = "invalidateCapabilities(Lnet/minecraft/world/level/ChunkPos;)V",
            at = @At("TAIL"))
    private void hbm$capabilityChunkInvalidated(ChunkPos pos, CallbackInfo ci) {
        if (hbm$graphs.length == 0 && hbm$endpoints == null
                || !((ServerLevel) (Object) this).getServer().isSameThread()) return;
        hbm$exposureEpoch++;
        FlushIndex.invalidateChunk((ServerLevel) (Object) this, pos.pack());
        if (!CapabilityInvalidation.hasConsumers(hbm$capGraphChunks, hbm$endpoints)) return;
        CapabilityInvalidation.invalidateChunk(
                hbm$graphs,
                hbm$capGraphChunks,
                hbm$endpoints,
                pos.pack(),
                hbm$chunkNotice,
                hbm$capShapes());
    }

    @Unique
    private Long2IntOpenHashMap hbm$capShapes() {
        Long2IntOpenHashMap pending = hbm$capShapePending;
        if (pending == null) hbm$capShapePending = pending = new Long2IntOpenHashMap();
        return pending;
    }

    @Override
    public void hbm$redrawCapabilityShapes() {
        Long2IntOpenHashMap pending = hbm$capShapePending;
        if (pending == null || pending.isEmpty()) return;
        hbm$capShapePending = hbm$capShapeDraining;
        hbm$capShapeDraining = pending;
        CapabilityInvalidation.redrawShapes((ServerLevel) (Object) this, pending);
    }

    @Override
    public Set<Entity> hbm$radarTargets() {
        return hbm$radarTargets;
    }

    @Override
    public Set<LivingEntity> hbm$livingTargets() {
        return hbm$livingTargets;
    }

    @Override
    public Set<Entity> hbm$storageEntities() {
        return hbm$storageEntities;
    }

    @Inject(method = "advanceWeatherCycle", at = @At("HEAD"), cancellable = true)
    private void hbm$addonWeather(CallbackInfo ci) {
        if (LevelWeather.advance((ServerLevel) (Object) this)) ci.cancel();
    }

    @Inject(method = "wakeUpAllPlayers", at = @At("HEAD"))
    private void hbm$sleptThrough(CallbackInfo ci) {
        LevelWeather.sleptThrough((ServerLevel) (Object) this);
    }

    @Inject(method = "onBlockEntityAdded", at = @At("TAIL"))
    private void hbm$graphResidentLoad(BlockEntity blockEntity, CallbackInfo ci) {
        ChunkPublication.added((ServerLevel) (Object) this, blockEntity);
    }

    @Inject(method = "tickChunk", at = @At("HEAD"))
    private void hbm$falloutCores(LevelChunk chunk, int tickSpeed, CallbackInfo ci) {
        FalloutJournal.tickCores((ServerLevel) (Object) this, chunk);
    }

    @Inject(method = "startTickingChunk", at = @At("HEAD"))
    private void hbm$publishBeforeTicking(LevelChunk chunk, CallbackInfo ci) {
        ChunkPublication.promote((ServerLevel) (Object) this, chunk);
    }
}
