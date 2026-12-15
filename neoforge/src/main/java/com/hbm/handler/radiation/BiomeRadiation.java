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

package com.hbm.handler.radiation;

import com.hbm.util.DataCodecs;
import com.hbm.util.RegistryUtil;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;

public record BiomeRadiation(HolderSet<Biome> targets, double radPerSecond, double wetMultiplier) {

    public static final ResourceKey<Registry<BiomeRadiation>> REGISTRY =
            ResourceKey.createRegistryKey(RegistryUtil.id("biome_radiation"));

    public static final Codec<BiomeRadiation> CODEC =
            DataCodecs.strict(
                            RecordCodecBuilder.<BiomeRadiation>mapCodec(
                                    instance ->
                                            instance.group(
                                                            RegistryCodecs.<Biome>holderSet(
                                                                            (ResourceKey<
                                                                                            ? extends
                                                                                                    Registry<
                                                                                                            Biome>>)
                                                                                    Registries
                                                                                            .BIOME)
                                                                    .fieldOf("targets")
                                                                    .forGetter(
                                                                            BiomeRadiation
                                                                                    ::targets),
                                                            Codec.doubleRange(0D, Double.MAX_VALUE)
                                                                    .fieldOf("rad_per_second")
                                                                    .forGetter(
                                                                            BiomeRadiation
                                                                                    ::radPerSecond),
                                                            Codec.doubleRange(0D, Double.MAX_VALUE)
                                                                    .optionalFieldOf(
                                                                            "wet_multiplier", 1D)
                                                                    .forGetter(
                                                                            BiomeRadiation
                                                                                    ::wetMultiplier))
                                                    .apply(instance, BiomeRadiation::new)))
                    .codec()
                    .validate(
                            rule ->
                                    Double.isFinite(rule.radPerSecond * rule.wetMultiplier)
                                            ? DataResult.success(rule)
                                            : DataResult.error(
                                                    () ->
                                                            "biome radiation wet dose must be finite"));

    private record Exposure(double dry, double wet) {}

    private static Reference2ObjectOpenHashMap<Biome, Exposure> doses =
            new Reference2ObjectOpenHashMap<>(0);

    public static void applyDataPack(RegistryAccess registries) {
        var loaded = new Reference2ObjectOpenHashMap<Biome, Exposure>();
        Map<Biome, Identifier> claims = new HashMap<>();
        for (var holder : registries.lookupOrThrow(REGISTRY).listElements().toList()) {
            BiomeRadiation rule = holder.value();
            Identifier id = holder.key().identifier();
            var exposure = new Exposure(rule.radPerSecond, rule.radPerSecond * rule.wetMultiplier);
            for (Holder<Biome> target : rule.targets) {
                Biome biome = target.value();
                Identifier prior = claims.putIfAbsent(biome, id);
                if (prior != null) {
                    throw new IllegalStateException(
                            "Duplicate biome radiation target "
                                    + target.unwrapKey().orElseThrow().identifier()
                                    + ": "
                                    + prior
                                    + " and "
                                    + id);
                }
                loaded.put(biome, exposure);
            }
        }
        doses = loaded;
    }

    public static double dose(ServerLevel level, BlockPos pos, LivingEntity entity) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return 0D;
        return dose(
                chunk.getNoiseBiome(
                        QuartPos.fromBlock(pos.getX()),
                        QuartPos.fromBlock(pos.getY()),
                        QuartPos.fromBlock(pos.getZ())),
                entity);
    }

    public static double dose(Holder<Biome> biome, LivingEntity entity) {
        var exposure = doses.get(biome.value());
        if (exposure == null) return 0D;
        return exposure.dry != exposure.wet && entity.isInWaterOrRain()
                ? exposure.wet
                : exposure.dry;
    }

    public static void clear() {
        doses = new Reference2ObjectOpenHashMap<>(0);
    }
}
