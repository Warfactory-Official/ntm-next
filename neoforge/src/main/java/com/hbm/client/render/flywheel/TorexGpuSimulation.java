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

package com.hbm.client.render.flywheel;

import com.hbm.client.TorexClientFX;
import com.hbm.client.render.TorexRenderer;
import com.hbm.entity.effect.NukeTorexEntity.Cloudlet;
import com.hbm.entity.effect.NukeTorexEntity.TorexType;
import com.hbm.entity.effect.NukeTorexEntity;
import com.hbm.util.RegistryUtil;
import dev.engine_room.flywheel.api.instance.GpuPopulation;
import dev.engine_room.flywheel.api.instance.GpuSimulation;
import dev.engine_room.flywheel.api.lod.LodSurface;
import dev.engine_room.flywheel.api.model.Model;
import dev.engine_room.flywheel.api.visual.DynamicVisual;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.instance.InstanceTypes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

public final class TorexGpuSimulation implements NukeTorexEntity.ClientSimulation {
    static final int CAPACITY = (NukeTorexEntity.maxCloudlets + 12_450 + 398 + 127) / 128 * 128;
    static final int STATE_STRIDE = 144;
    static final int TERRAIN_RADIUS = 228;
    static final int TERRAIN_WIDTH = 2 * TERRAIN_RADIUS + 1;
    static final int SIN_TABLE_SIZE = 65_536;
    private static final double SIN_SCALE = SIN_TABLE_SIZE / (Math.PI * 2.0D);
    static final int TERRAIN_OFFSET = SIN_TABLE_SIZE * Integer.BYTES;
    static final int IMPORT_OFFSET =
            (SIN_TABLE_SIZE + TERRAIN_WIDTH * TERRAIN_WIDTH + CAPACITY) * Integer.BYTES;
    private static final int MAX_TICKS_PER_FRAME = 128;
    private static final Recipe BASE_RECIPE =
            new Recipe(
                    RegistryUtil.id("torex/initialize.comp"),
                    RegistryUtil.id("torex/tick.comp"),
                    RegistryUtil.id("torex/frame.comp"),
                    RegistryUtil.id("torex/effects_tick.comp"),
                    TorexGpuSimulation::encodeBaseKind,
                    TorexGpuSimulation::decodeBaseKind,
                    List.of(),
                    true);
    private static final List<RecipeEntry> RECIPES = new ArrayList<>();

    public record Recipe(
            Identifier initializeShader,
            Identifier tickShader,
            Identifier frameShader,
            Identifier effectsTickShader,
            ToIntFunction<TorexType> encodeKind,
            IntFunction<TorexType> decodeKind,
            List<String> defines,
            boolean viewDepthSorted) {
        public Recipe {
            defines = List.copyOf(defines);
        }

        public Recipe(
                Identifier initializeShader,
                Identifier tickShader,
                Identifier frameShader,
                Identifier effectsTickShader,
                ToIntFunction<TorexType> encodeKind,
                IntFunction<TorexType> decodeKind) {
            this(
                    initializeShader,
                    tickShader,
                    frameShader,
                    effectsTickShader,
                    encodeKind,
                    decodeKind,
                    List.of(),
                    false);
        }

        public Recipe(
                Identifier initializeShader,
                Identifier tickShader,
                Identifier frameShader,
                Identifier effectsTickShader,
                ToIntFunction<TorexType> encodeKind,
                IntFunction<TorexType> decodeKind,
                List<String> defines) {
            this(
                    initializeShader,
                    tickShader,
                    frameShader,
                    effectsTickShader,
                    encodeKind,
                    decodeKind,
                    defines,
                    false);
        }
    }

    private record RecipeEntry(Predicate<NukeTorexEntity> claims, Recipe recipe) {}

    public static void registerRecipe(Predicate<NukeTorexEntity> claims, Recipe recipe) {
        RECIPES.add(new RecipeEntry(claims, recipe));
    }

    static @Nullable Recipe recipe(NukeTorexEntity entity) {
        var selected = entity.selectedSimulation();
        for (var entry : RECIPES) {
            if (entry.claims.test(entity)) return entry.recipe;
        }
        return selected == null && (entity.getTorexType() == 0 || entity.getTorexType() == 1)
                ? BASE_RECIPE
                : null;
    }

    private final NukeTorexEntity entity;
    private final Recipe recipe;
    private final GpuPopulation cloud;
    private @Nullable GpuPopulation flare;
    private @Nullable GpuPopulation flash;
    private final float flareEndAge;
    private final float flashEndAge;
    private final Object flareIdentity = new Object();
    private final Object flashIdentity = new Object();
    private final int initialTick;
    private final int initialCount;
    private final List<Cloudlet> initialCloudlets;
    private final long initialSeed;
    private final boolean initialHasGaussian;
    private final double initialGaussian;
    private final double initialCoreHeight;
    private final double initialTorusWidth;
    private final double initialRollerSize;
    private final double initialConvectionHeight;
    private final double initialHeat;
    private final double initialLastSpawnY;
    private final float[] flareGaussians = new float[9];
    private final int terrainMinX;
    private final int terrainMinZ;
    private final int[] terrain = new int[TERRAIN_WIDTH * TERRAIN_WIDTH];
    private final TerrainChunk[] terrainChunks;
    private LodSurface lodSurface;
    private int terrainTick = Integer.MIN_VALUE;
    private boolean terrainUploaded;

    static TorexGpuSimulation acquire(
            VisualizationContext context,
            NukeTorexEntity entity,
            Model cloudModel,
            Model flareModel,
            Model flashModel,
            Recipe recipe) {
        synchronized (entity) {
            if (entity.clientSimulation() instanceof TorexGpuSimulation simulation) {
                if (!simulation.cloud.deleted()) return simulation;
                simulation.restoreInitial();
            }
            var simulation =
                    new TorexGpuSimulation(
                            context, entity, cloudModel, flareModel, flashModel, recipe);
            entity.clientSimulation(simulation);
            entity.cloudlets.clear();
            return simulation;
        }
    }

    private TorexGpuSimulation(
            VisualizationContext context,
            NukeTorexEntity entity,
            Model cloudModel,
            Model flareModel,
            Model flashModel,
            Recipe recipe) {
        this.entity = entity;
        this.recipe = recipe;
        float scale = (float) entity.getScaleVal();
        flareEndAge = scale * TorexRenderer.flareBaseDuration + 1F;
        flashEndAge = scale * TorexRenderer.flashBaseDuration;
        initialTick = entity.simulatedAge();
        initialCount = entity.cloudlets.size();
        initialCloudlets = List.copyOf(entity.cloudlets);
        var random = (LegacyRandomSource) entity.getRandom();
        initialSeed = random.seed.get();
        initialHasGaussian = random.gaussianSource.haveNextNextGaussian;
        initialGaussian = random.gaussianSource.nextNextGaussian;
        initialCoreHeight = entity.coreHeight;
        initialTorusWidth = entity.torusWidth;
        initialRollerSize = entity.rollerSize;
        initialConvectionHeight = entity.convectionHeight;
        initialHeat = entity.heat;
        initialLastSpawnY = entity.lastSpawnY;
        if (entity.humidity == -1) {
            entity.humidity =
                    entity.level()
                            .getBiome(entity.blockPosition())
                            .value()
                            .getModifiedClimateSettings()
                            .downfall();
        }
        var flareRandom = new Random(entity.getId());
        for (int i = 0; i < flareGaussians.length; i++)
            flareGaussians[i] = (float) flareRandom.nextGaussian();
        terrainMinX = Mth.floor(entity.getX()) - TERRAIN_RADIUS;
        terrainMinZ = Mth.floor(entity.getZ()) - TERRAIN_RADIUS;
        Arrays.fill(terrain, (int) entity.getY());
        int maxX = terrainMinX + TERRAIN_WIDTH - 1;
        int maxZ = terrainMinZ + TERRAIN_WIDTH - 1;
        int chunkWidth = (maxX >> 4) - (terrainMinX >> 4) + 1;
        int chunkDepth = (maxZ >> 4) - (terrainMinZ >> 4) + 1;
        terrainChunks = new TerrainChunk[chunkWidth * chunkDepth];
        int chunkIndex = 0;
        for (int z = terrainMinZ >> 4; z <= maxZ >> 4; z++) {
            for (int x = terrainMinX >> 4; x <= maxX >> 4; x++) {
                terrainChunks[chunkIndex++] = new TerrainChunk(x, z);
            }
        }
        var provider = context.instancerProvider();
        cloud =
                provider.gpuPopulation(
                        entity,
                        InstanceTypes.BILLBOARD,
                        cloudModel,
                        cloudSimulation(recipe, initialCount),
                        CAPACITY);
        cloud.initialize(initialTick);
        if (entity.age() < flareEndAge) {
            flare =
                    provider.gpuPopulation(
                            flareIdentity,
                            InstanceTypes.BILLBOARD,
                            flareModel,
                            effectSimulation("flare_frame.comp", recipe.effectsTickShader()),
                            3);
            flare.initialize(initialTick);
        }
        if (entity.age() < flashEndAge) {
            flash =
                    provider.gpuPopulation(
                            flashIdentity,
                            InstanceTypes.TRANSFORMED,
                            flashModel,
                            effectSimulation("flash_frame.comp", recipe.effectsTickShader()),
                            1);
            flash.initialize(initialTick);
        }
        cloud.auxiliary(0, TERRAIN_OFFSET, TorexGpuSimulation::writeSinTable);
        if (initialCount != 0) {
            cloud.auxiliary(
                    IMPORT_OFFSET,
                    initialCount * STATE_STRIDE,
                    address -> {
                        for (int i = 0; i < initialCount; i++) {
                            exportCloudlet(
                                    address + (long) i * STATE_STRIDE, initialCloudlets.get(i));
                        }
                    });
        }
        cloud.onInvalidate(this::restore);
        updateTerrain();
    }

    static void writeSinTable(long address) {
        float[] sin = Mth.SIN;
        if (sin != null && sin.length == SIN_TABLE_SIZE) {
            for (int i = 0; i < SIN_TABLE_SIZE; i++) {
                MemoryUtil.memPutFloat(address + (long) i * Float.BYTES, sin[i]);
            }
            return;
        }
        for (int i = 0; i < SIN_TABLE_SIZE; i++) {
            MemoryUtil.memPutFloat(
                    address + (long) i * Float.BYTES, Mth.sin((i + 0.5D) / SIN_SCALE));
        }
    }

    private static List<String> defines(Recipe recipe) {
        var defines = new ArrayList<>(recipe.defines());
        defines.add("TOREX_FLOAT_NEXT_DOUBLE");
        return defines;
    }

    static List<GpuSimulation> simulations() {
        var simulations = new ArrayList<GpuSimulation>();
        addSimulations(simulations, BASE_RECIPE);
        for (var entry : RECIPES) addSimulations(simulations, entry.recipe);
        return simulations;
    }

    private static void addSimulations(List<GpuSimulation> simulations, Recipe recipe) {
        simulations.add(cloudSimulation(recipe, 0));
        simulations.add(effectSimulation("flare_frame.comp", recipe.effectsTickShader()));
        simulations.add(effectSimulation("flash_frame.comp", recipe.effectsTickShader()));
    }

    private static GpuSimulation cloudSimulation(Recipe recipe, int initialCount) {
        return new GpuSimulation(
                recipe.initializeShader(),
                recipe.tickShader(),
                recipe.frameShader(),
                STATE_STRIDE,
                128,
                256,
                IMPORT_OFFSET + initialCount * STATE_STRIDE,
                128,
                MAX_TICKS_PER_FRAME,
                true,
                defines(recipe),
                recipe.viewDepthSorted());
    }

    private static GpuSimulation effectSimulation(String frameShader, Identifier tickShader) {
        return new GpuSimulation(
                RegistryUtil.id("torex/effects_initialize.comp"),
                tickShader,
                RegistryUtil.id("torex/" + frameShader),
                STATE_STRIDE,
                128,
                256,
                Integer.BYTES,
                128,
                MAX_TICKS_PER_FRAME,
                true);
    }

    @Override
    public boolean tick(int targetAge) {
        if (cloud.deleted()) {
            restoreInitial();
            return false;
        }
        TorexClientFX.hudFlash(entity);
        if (targetAge < 120 * entity.getScaleVal()) TorexClientFX.skyFlash(entity.level());
        if (targetAge < 150) TorexClientFX.shockwaveArrival(entity);
        updateTerrain();
        return true;
    }

    void frame(DynamicVisual.Context context, Vec3i origin) {
        synchronized (entity) {
            int target = entity.age();
            cloud.parameters(target, address -> parameters(address, context, origin));
            flare = effectFrame(flare, flareEndAge, target, context, origin);
            flash = effectFrame(flash, flashEndAge, target, context, origin);
        }
    }

    private @Nullable GpuPopulation effectFrame(
            @Nullable GpuPopulation effect,
            float endAge,
            int target,
            DynamicVisual.Context context,
            Vec3i origin) {
        if (effect == null) return null;
        if (target >= endAge) {
            effect.delete();
            return null;
        }
        effect.parameters(target, address -> parameters(address, context, origin));
        return effect;
    }

    private void parameters(long address, DynamicVisual.Context context, Vec3i origin) {
        var camera = context.camera();
        var position = camera.position();
        var forward = camera.forwardVector();
        MemoryUtil.memPutDouble(address, entity.getX());
        MemoryUtil.memPutDouble(address + 8, entity.getY());
        MemoryUtil.memPutDouble(address + 16, entity.getZ());
        MemoryUtil.memPutDouble(address + 24, entity.getScaleVal());
        MemoryUtil.memPutDouble(address + 32, position.x);
        MemoryUtil.memPutDouble(address + 40, position.y);
        MemoryUtil.memPutDouble(address + 48, position.z);
        MemoryUtil.memPutDouble(address + 56, origin.getX());
        MemoryUtil.memPutDouble(address + 64, origin.getY());
        MemoryUtil.memPutDouble(address + 72, origin.getZ());
        MemoryUtil.memPutFloat(address + 80, forward.x());
        MemoryUtil.memPutFloat(address + 84, forward.y());
        MemoryUtil.memPutFloat(address + 88, forward.z());
        MemoryUtil.memPutFloat(address + 92, context.partialTick());
        MemoryUtil.memPutFloat(address + 96, entity.humidity);
        MemoryUtil.memPutInt(address + 100, entity.maxAge);
        MemoryUtil.memPutInt(address + 104, entity.age());
        MemoryUtil.memPutInt(address + 108, entity.getTorexType());
        MemoryUtil.memPutInt(address + 112, terrainMinX);
        MemoryUtil.memPutInt(address + 116, terrainMinZ);
        MemoryUtil.memPutInt(address + 120, (int) entity.getY());
        MemoryUtil.memPutInt(address + 124, (int) initialSeed);
        MemoryUtil.memPutInt(address + 128, (int) (initialSeed >>> 32));
        MemoryUtil.memPutInt(address + 132, initialHasGaussian ? 1 : 0);
        MemoryUtil.memPutDouble(address + 136, initialGaussian);
        MemoryUtil.memPutInt(address + 144, 1);
        MemoryUtil.memPutInt(address + 148, initialTick);
        MemoryUtil.memPutInt(address + 152, initialCount);
        MemoryUtil.memPutDouble(address + 160, initialCoreHeight);
        MemoryUtil.memPutDouble(address + 168, initialTorusWidth);
        MemoryUtil.memPutDouble(address + 176, initialRollerSize);
        MemoryUtil.memPutDouble(address + 184, initialConvectionHeight);
        MemoryUtil.memPutDouble(address + 192, initialHeat);
        MemoryUtil.memPutDouble(address + 200, initialLastSpawnY);
        for (int i = 0; i < flareGaussians.length; i++) {
            MemoryUtil.memPutFloat(address + 208 + (long) i * Float.BYTES, flareGaussians[i]);
        }
    }

    private void updateTerrain() {
        if (terrainTick == entity.tickCount) return;
        terrainTick = entity.tickCount;
        TorexClientFX.lodSurface(entity, terrainMinX, terrainMinZ);
        var available = (LodSurface) entity.lodSurface.getNow(null);
        boolean lodChanged = available != lodSurface;
        lodSurface = available;
        boolean changed = terrainTick == 0 || lodChanged;
        for (var chunk : terrainChunks) changed |= chunk.update(lodChanged);
        if (!terrainUploaded || changed) {
            terrainUploaded = true;
            cloud.auxiliary(
                    TERRAIN_OFFSET,
                    terrain.length * Integer.BYTES,
                    address -> {
                        for (int i = 0; i < terrain.length; i++) {
                            MemoryUtil.memPutInt(address + (long) i * Integer.BYTES, terrain[i]);
                        }
                    });
        }
    }

    private void exportCloudlet(long address, Cloudlet cloudlet) {
        MemoryUtil.memPutDouble(address, cloudlet.posX);
        MemoryUtil.memPutDouble(address + 8, cloudlet.posY);
        MemoryUtil.memPutDouble(address + 16, cloudlet.posZ);
        MemoryUtil.memPutDouble(address + 24, cloudlet.prevPosX);
        MemoryUtil.memPutDouble(address + 32, cloudlet.prevPosY);
        MemoryUtil.memPutDouble(address + 40, cloudlet.prevPosZ);
        MemoryUtil.memPutDouble(address + 48, cloudlet.colorR);
        MemoryUtil.memPutDouble(address + 56, cloudlet.colorG);
        MemoryUtil.memPutDouble(address + 64, cloudlet.colorB);
        MemoryUtil.memPutDouble(address + 72, cloudlet.prevColorR);
        MemoryUtil.memPutDouble(address + 80, cloudlet.prevColorG);
        MemoryUtil.memPutDouble(address + 88, cloudlet.prevColorB);
        MemoryUtil.memPutDouble(address + 96, cloudlet.motionMult);
        MemoryUtil.memPutFloat(address + 104, cloudlet.angle);
        MemoryUtil.memPutFloat(address + 108, cloudlet.rangeMod);
        MemoryUtil.memPutFloat(address + 112, cloudlet.colorMod);
        MemoryUtil.memPutFloat(address + 116, cloudlet.startingScale);
        MemoryUtil.memPutFloat(address + 120, cloudlet.growingScale);
        MemoryUtil.memPutInt(address + 124, cloudlet.cloudletLife);
        MemoryUtil.memPutInt(address + 128, cloudlet.age);
        MemoryUtil.memPutInt(address + 132, recipe.encodeKind().applyAsInt(cloudlet.type));
        MemoryUtil.memPutInt(address + 136, cloudlet.isDead ? 2 : 1);
        MemoryUtil.memPutInt(address + 140, 0);
    }

    private void restore(long state, long control, long auxiliary, long order) {
        synchronized (entity) {
            if (entity.clientSimulation() != this) return;
            entity.coreHeight = MemoryUtil.memGetDouble(control + 40);
            entity.torusWidth = MemoryUtil.memGetDouble(control + 48);
            entity.rollerSize = MemoryUtil.memGetDouble(control + 56);
            entity.convectionHeight = MemoryUtil.memGetDouble(control + 64);
            entity.heat = MemoryUtil.memGetDouble(control + 72);
            entity.lastSpawnY = MemoryUtil.memGetDouble(control + 80);
            entity.simulatedAge(MemoryUtil.memGetInt(control + 4));
            int count = MemoryUtil.memGetInt(control);
            entity.cloudlets.clear();
            for (int i = 0; i < count; i++) {
                int slot = MemoryUtil.memGetInt(order + (long) i * Integer.BYTES);
                long address = state + (long) slot * STATE_STRIDE;
                int kind = MemoryUtil.memGetInt(address + 132);
                var type = recipe.decodeKind().apply(kind);
                var cloudlet =
                        entity
                        .new Cloudlet(
                                MemoryUtil.memGetDouble(address),
                                MemoryUtil.memGetDouble(address + 8),
                                MemoryUtil.memGetDouble(address + 16),
                                MemoryUtil.memGetFloat(address + 104),
                                MemoryUtil.memGetInt(address + 128),
                                MemoryUtil.memGetInt(address + 124),
                                type);
                cloudlet.prevPosX = MemoryUtil.memGetDouble(address + 24);
                cloudlet.prevPosY = MemoryUtil.memGetDouble(address + 32);
                cloudlet.prevPosZ = MemoryUtil.memGetDouble(address + 40);
                cloudlet.colorR = MemoryUtil.memGetDouble(address + 48);
                cloudlet.colorG = MemoryUtil.memGetDouble(address + 56);
                cloudlet.colorB = MemoryUtil.memGetDouble(address + 64);
                cloudlet.prevColorR = MemoryUtil.memGetDouble(address + 72);
                cloudlet.prevColorG = MemoryUtil.memGetDouble(address + 80);
                cloudlet.prevColorB = MemoryUtil.memGetDouble(address + 88);
                cloudlet.motionMult = MemoryUtil.memGetDouble(address + 96);
                cloudlet.rangeMod = MemoryUtil.memGetFloat(address + 108);
                cloudlet.colorMod = MemoryUtil.memGetFloat(address + 112);
                cloudlet.startingScale = MemoryUtil.memGetFloat(address + 116);
                cloudlet.growingScale = MemoryUtil.memGetFloat(address + 120);
                cloudlet.isDead = MemoryUtil.memGetInt(address + 136) == 2;
                entity.cloudlets.add(cloudlet);
            }
            var random = (LegacyRandomSource) entity.getRandom();
            long seed =
                    Integer.toUnsignedLong(MemoryUtil.memGetInt(control + 16))
                            | Integer.toUnsignedLong(MemoryUtil.memGetInt(control + 20)) << 32;
            random.seed.set(seed);
            random.gaussianSource.nextNextGaussian = MemoryUtil.memGetDouble(control + 32);
            random.gaussianSource.haveNextNextGaussian = MemoryUtil.memGetInt(control + 24) != 0;
            entity.clientSimulation(null);
            deleteEffects();
        }
    }

    private void restoreInitial() {
        entity.coreHeight = initialCoreHeight;
        entity.torusWidth = initialTorusWidth;
        entity.rollerSize = initialRollerSize;
        entity.convectionHeight = initialConvectionHeight;
        entity.heat = initialHeat;
        entity.lastSpawnY = initialLastSpawnY;
        entity.simulatedAge(initialTick);
        entity.cloudlets.clear();
        entity.cloudlets.addAll(initialCloudlets);
        var random = (LegacyRandomSource) entity.getRandom();
        random.seed.set(initialSeed);
        random.gaussianSource.haveNextNextGaussian = initialHasGaussian;
        random.gaussianSource.nextNextGaussian = initialGaussian;
        entity.clientSimulation(null);
        deleteEffects();
    }

    @Override
    public void delete() {
        cloud.delete();
        deleteEffects();
    }

    private void deleteEffects() {
        if (flare != null) {
            flare.delete();
            flare = null;
        }
        if (flash != null) {
            flash.delete();
            flash = null;
        }
    }

    public static int encodeBaseKind(TorexType type) {
        if (type == TorexType.STANDARD) return 0;
        if (type == TorexType.RING) return 1;
        if (type == TorexType.CONDENSATION) return 2;
        if (type == TorexType.SHOCK) return 3;
        throw new IllegalArgumentException("No GPU cloudlet kind for this behavior");
    }

    public static TorexType decodeBaseKind(int kind) {
        return switch (kind) {
            case 0 -> TorexType.STANDARD;
            case 1 -> TorexType.RING;
            case 2 -> TorexType.CONDENSATION;
            case 3 -> TorexType.SHOCK;
            default -> throw new IllegalArgumentException("Unknown cloudlet kind " + kind);
        };
    }

    private final class TerrainChunk {
        private final int x;
        private final int z;
        private long @Nullable [] heightmap;

        TerrainChunk(int x, int z) {
            this.x = x;
            this.z = z;
        }

        boolean update(boolean lodChanged) {
            var current = entity.level().getChunkSource().getChunk(x, z, false);
            if (current == null) {
                if (heightmap == null && !lodChanged) return false;
                heightmap = null;
                writeHeights(null);
                return true;
            }
            long[] data =
                    current.getOrCreateHeightmapUnprimed(Heightmap.Types.MOTION_BLOCKING)
                            .getRawData();
            if (Arrays.equals(data, heightmap)) return false;
            heightmap = data.clone();
            writeHeights(current);
            return true;
        }

        private void writeHeights(@Nullable LevelChunk current) {
            int minX = Math.max(x << 4, terrainMinX);
            int minZ = Math.max(z << 4, terrainMinZ);
            int maxX = Math.min((x << 4) + 16, terrainMinX + TERRAIN_WIDTH);
            int maxZ = Math.min((z << 4) + 16, terrainMinZ + TERRAIN_WIDTH);
            for (int blockZ = minZ; blockZ < maxZ; blockZ++) {
                for (int blockX = minX; blockX < maxX; blockX++) {
                    int height;
                    if (current != null) {
                        height =
                                current.getHeight(Heightmap.Types.MOTION_BLOCKING, blockX, blockZ)
                                        + 1;
                    } else {
                        height =
                                lodSurface == null
                                        ? LodSurface.UNKNOWN
                                        : lodSurface.top(blockX, blockZ);
                        if (height == LodSurface.UNKNOWN) height = (int) entity.getY();
                    }
                    terrain[(blockZ - terrainMinZ) * TERRAIN_WIDTH + blockX - terrainMinX] = height;
                }
            }
        }
    }
}
