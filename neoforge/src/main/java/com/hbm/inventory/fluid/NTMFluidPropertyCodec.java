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

package com.hbm.inventory.fluid;

import com.hbm.inventory.fluid.trait.FluidTrait;
import com.hbm.inventory.fluid.trait.FluidTraitCodecs;
import com.hbm.util.DataCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;

public final class NTMFluidPropertyCodec {

    private static final MapCodec<Nfpa> NFPA =
            RecordCodecBuilder.mapCodec(
                    i ->
                            i.group(
                                            Codec.INT.fieldOf("health").forGetter(Nfpa::health),
                                            Codec.INT.fieldOf("flame").forGetter(Nfpa::flame),
                                            Codec.INT.fieldOf("react").forGetter(Nfpa::react))
                                    .apply(i, Nfpa::new));
    private static final Codec<String> PHASE =
            Codec.STRING.validate(
                    name ->
                            FluidTraitCodecs.phases().containsKey(name)
                                    ? DataResult.success(name)
                                    : DataResult.error(
                                            () ->
                                                    "unknown fluid phase '"
                                                            + name
                                                            + "'; expected one of "
                                                            + FluidTraitCodecs.phases().keySet()));
    private static final Codec<List<String>> PHASES =
            DataCodecs.listOrSingle(PHASE)
                    .validate(
                            names ->
                                    names.isEmpty()
                                            ? DataResult.error(() -> "a fluid declares no phase")
                                            : DataResult.success(names));
    private static final Codec<Map<String, FluidTrait>> TRAITS =
            Codec.dispatchedMap(
                    Codec.STRING,
                    name -> {
                        MapCodec<? extends FluidTrait> codec =
                                FluidTraitCodecs.parameterized().get(name);
                        return codec != null
                                ? codec.codec()
                                : wrongBucket(
                                        name,
                                        "a stateless one belongs in " + "\"flags\"",
                                        "parameterized trait");
                    });
    private static final Codec<Map<String, FluidTrait>> CONTAINERS =
            Codec.dispatchedMap(
                    Codec.STRING,
                    name -> {
                        MapCodec<? extends FluidTrait> codec =
                                FluidTraitCodecs.containers().get(name);
                        return codec != null
                                ? codec.codec()
                                : wrongBucket(
                                        name,
                                        "only canister and gastank are " + "container definitions",
                                        "container definition");
                    });

    public static final Codec<NTMFluidProperty> CODEC =
            RecordCodecBuilder.create(
                    i ->
                            i.group(
                                            PHASES.fieldOf("type")
                                                    .forGetter(NTMFluidPropertyCodec::phaseNames),
                                            FluidTraitCodecs.COLOR
                                                    .fieldOf("color")
                                                    .forGetter(NTMFluidProperty::color),
                                            HazardSymbol.CODEC
                                                    .optionalFieldOf("symbol", HazardSymbol.NONE)
                                                    .forGetter(NTMFluidProperty::symbol),
                                            Codec.INT
                                                    .fieldOf("temperature")
                                                    .forGetter(NTMFluidProperty::temperature),
                                            NFPA.fieldOf("nfpa").forGetter(Nfpa::of),
                                            Codec.STRING
                                                    .listOf()
                                                    .optionalFieldOf("flags", List.of())
                                                    .forGetter(NTMFluidPropertyCodec::flagNames),
                                            TRAITS.optionalFieldOf("traits", Map.of())
                                                    .forGetter(p -> group(p, false)),
                                            CONTAINERS
                                                    .optionalFieldOf("containers", Map.of())
                                                    .forGetter(p -> group(p, true)),
                                            DataCodecs.listOrSingle(
                                                            TagKey.hashedCodec(Registries.FLUID))
                                                    .optionalFieldOf("shares", List.of())
                                                    .forGetter(NTMFluidProperty::shares))
                                    .apply(i, NTMFluidPropertyCodec::assemble));

    private NTMFluidPropertyCodec() {}

    private static Codec<FluidTrait> wrongBucket(String name, String hint, String expected) {
        return MapCodec.<FluidTrait>unit(() -> null)
                .codec()
                .validate(
                        ignored ->
                                DataResult.error(
                                        () -> "'" + name + "' is not a " + expected + "; " + hint));
    }

    private static List<String> phaseNames(NTMFluidProperty property) {
        List<String> out = new ArrayList<>();
        for (FluidTrait trait : property.traits()) {
            String name = FluidTraitCodecs.nameOf(trait);
            if (name != null && FluidTraitCodecs.phases().containsKey(name)) out.add(name);
        }
        if (out.isEmpty()) {
            throw new IllegalStateException(
                    "a fluid carries no phase trait, so it has no type to ship; every "
                            + "fluid must declare at least one of "
                            + FluidTraitCodecs.phases().keySet());
        }
        return out;
    }

    private static List<String> flagNames(NTMFluidProperty property) {
        List<String> out = new ArrayList<>();
        for (FluidTrait trait : property.traits()) {
            String name = FluidTraitCodecs.nameOf(trait);
            if (name != null && FluidTraitCodecs.flags().containsKey(name)) out.add(name);
        }
        return out;
    }

    private static Map<String, FluidTrait> group(NTMFluidProperty property, boolean containers) {
        Map<String, FluidTrait> out = new LinkedHashMap<>();
        Map<String, ?> bucket =
                containers ? FluidTraitCodecs.containers() : FluidTraitCodecs.parameterized();
        for (FluidTrait trait : property.traits()) {
            String name = FluidTraitCodecs.nameOf(trait);
            if (name != null && bucket.containsKey(name)) out.put(name, trait);
        }
        return out;
    }

    private static NTMFluidProperty assemble(
            List<String> phases,
            int color,
            HazardSymbol symbol,
            int temperature,
            Nfpa nfpa,
            List<String> flags,
            Map<String, FluidTrait> traits,
            Map<String, FluidTrait> containers,
            List<TagKey<Fluid>> shares) {
        List<FluidTrait> all = new ArrayList<>();
        for (String phase : phases) all.add(FluidTraitCodecs.phases().get(phase));
        for (String flag : flags) {
            FluidTrait trait = FluidTraitCodecs.flags().get(flag);
            if (trait == null) {
                throw new IllegalStateException(
                        "'"
                                + flag
                                + "' is not a stateless trait; a parameterized one "
                                + "belongs in \"traits\"");
            }
            all.add(trait);
        }
        all.addAll(traits.values());
        all.addAll(containers.values());
        return new NTMFluidProperty(
                color,
                symbol,
                temperature,
                nfpa.health(),
                nfpa.flame(),
                nfpa.react(),
                all.toArray(new FluidTrait[0]),
                List.copyOf(shares));
    }

    private record Nfpa(int health, int flame, int react) {

        static Nfpa of(NTMFluidProperty property) {
            return new Nfpa(property.nfpaHealth(), property.nfpaFlame(), property.nfpaReact());
        }
    }
}
