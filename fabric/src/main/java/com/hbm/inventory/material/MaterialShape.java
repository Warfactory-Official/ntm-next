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

package com.hbm.inventory.material;

import com.hbm.util.RegistryUtil;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;

public final class MaterialShape {
    private static final List<MaterialShape> SHAPES = new ArrayList<>();
    public static final List<MaterialShape> ALL = Collections.unmodifiableList(SHAPES);

    public static final MaterialShape ORE = define("ORE", 0, "c:ores", null, true);
    public static final MaterialShape QUANTUM = define("QUANTUM", 1, null, null, false);
    public static final MaterialShape NUGGET = define("NUGGET", 8, "c:nuggets", "nugget_raw", true);
    public static final MaterialShape FRAGMENT =
            define("FRAGMENT", 8, "hbm:bedrock_ore_fragments", "bedrock_ore_fragment", false);
    public static final MaterialShape TINY_DUST =
            define("TINY_DUST", 8, "c:tiny_dusts", null, true);
    public static final MaterialShape FINE_WIRE =
            define("FINE_WIRE", 9, "c:fine_wires", "wire_fine", false);
    public static final MaterialShape BOLT = define("BOLT", 9, "c:bolts", "bolt", false);
    public static final MaterialShape BILLET = define("BILLET", 48, "hbm:billets", null, true);
    public static final MaterialShape INGOT = define("INGOT", 72, "c:ingots", "ingot_raw", true);
    public static final MaterialShape GEM = define("GEM", 72, "c:gems", null, true);
    public static final MaterialShape CRYSTAL = define("CRYSTAL", 72, "c:crystals", null, true);
    public static final MaterialShape DUST = define("DUST", 72, "c:dusts", null, true);
    public static final MaterialShape DENSE_WIRE =
            define("DENSE_WIRE", 72, "hbm:wires_dense", "wire_dense", false);
    public static final MaterialShape PLATE = define("PLATE", 72, "c:plates", null, true);
    public static final MaterialShape CAST_PLATE =
            define("CAST_PLATE", 216, "hbm:plates_cast", "plate_cast", true);
    public static final MaterialShape WELDED_PLATE =
            define("WELDED_PLATE", 432, "hbm:plates_welded", "plate_welded", false);
    public static final MaterialShape SHELL = define("SHELL", 288, "hbm:shells", "shell", false);
    public static final MaterialShape PIPE = define("PIPE", 216, "hbm:pipes", "pipe", false);
    public static final MaterialShape QUART = define("QUART", 162, null, null, false);
    public static final MaterialShape BLOCK = define("BLOCK", 648, "c:storage_blocks", null, true);
    public static final MaterialShape LIGHT_BARREL =
            define("LIGHT_BARREL", 216, "hbm:barrels_light", "part_barrel_light", false);
    public static final MaterialShape HEAVY_BARREL =
            define("HEAVY_BARREL", 432, "hbm:barrels_heavy", "part_barrel_heavy", false);
    public static final MaterialShape LIGHT_RECEIVER =
            define("LIGHT_RECEIVER", 288, "hbm:receivers_light", "part_receiver_light", false);
    public static final MaterialShape HEAVY_RECEIVER =
            define("HEAVY_RECEIVER", 648, "hbm:receivers_heavy", "part_receiver_heavy", false);
    public static final MaterialShape MECHANISM =
            define("MECHANISM", 288, "hbm:gun_mechanisms", "part_mechanism", false);
    public static final MaterialShape STOCK =
            define("STOCK", 288, "hbm:stocks", "part_stock", false);
    public static final MaterialShape GRIP = define("GRIP", 144, "hbm:grips", "part_grip", false);
    public static final MaterialShape ANY = define("ANY", 0, null, null, false);
    public static final MaterialShape ONLY_ORE = define("ONLY_ORE", 0, null, null, false);
    public static final MaterialShape TINY = define("TINY", 8, "c:nuggets", null, false);
    public static final MaterialShape ORE_NETHER =
            define("ORE_NETHER", 0, "c:ores_in_ground/netherrack", null, false);

    private final int ordinal;
    private final String name;
    private final int quanta;
    private final @Nullable String tagNamespace;
    private final @Nullable String plural;
    private final @Nullable String itemPrefix;
    private final boolean hazardable;
    private final boolean configured;

    private MaterialShape(
            String name,
            int quanta,
            @Nullable String family,
            @Nullable String itemPrefix,
            boolean hazardable,
            boolean configured) {
        this.ordinal = SHAPES.size();
        this.name = name;
        this.quanta = quanta;
        int colon = family == null ? -1 : family.indexOf(':');
        this.tagNamespace = colon < 0 ? null : family.substring(0, colon);
        this.plural = colon < 0 ? null : family.substring(colon + 1);
        this.itemPrefix = itemPrefix;
        this.hazardable = hazardable;
        this.configured = configured;
        SHAPES.add(this);
    }

    private static MaterialShape define(
            String name,
            int quanta,
            @Nullable String family,
            @Nullable String itemPrefix,
            boolean hazardable) {
        return new MaterialShape(name, quanta, family, itemPrefix, hazardable, false);
    }

    public static MaterialShape configured(String name, int quanta) {
        if (quanta <= 0)
            throw new IllegalArgumentException("Shape quantity must be positive: " + name);
        String path = name.toLowerCase(Locale.ROOT);
        Identifier.fromNamespaceAndPath("hbm", path);
        var shape = new MaterialShape(name, quanta, "hbm:shapes/" + path, path, false, true);
        MaterialTags.addShape(shape);
        MaterialRegistry.addShape(shape);
        return shape;
    }

    public int ordinal() {
        return ordinal;
    }

    public String name() {
        return name;
    }

    public boolean isConfigured() {
        return configured;
    }

    public int quanta() {
        return quanta;
    }

    public int amount(int count) {
        return quanta * count;
    }

    public int share(int units, int products) {
        if (products <= 0)
            throw new IllegalArgumentException(this + " shared over " + products + " products");
        return quanta * units / products;
    }

    public boolean hasTags() {
        return plural != null;
    }

    public String plural() {
        if (plural == null) throw new IllegalStateException("Shape has no tag path: " + this);
        return plural;
    }

    public String tagNamespace() {
        if (tagNamespace == null) throw new IllegalStateException("Shape has no tag path: " + this);
        return tagNamespace;
    }

    public TagKey<Item> tag(String segment) {
        return TagKey.create(
                Registries.ITEM,
                Identifier.fromNamespaceAndPath(tagNamespace(), plural + "/" + segment));
    }

    public TagKey<Item> privateTag(String segment) {
        return TagKey.create(Registries.ITEM, RegistryUtil.id(plural() + "/" + segment));
    }

    public @Nullable String itemPrefix() {
        return itemPrefix;
    }

    public String autogenItemId(String segment) {
        if (itemPrefix == null)
            throw new IllegalStateException("Shape is not autogen-eligible: " + this);
        return itemPrefix + "_" + segment;
    }

    public boolean hazardable() {
        return hazardable;
    }

    @Override
    public String toString() {
        return name;
    }
}
