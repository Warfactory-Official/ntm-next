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

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hbm.items.CreativeContents;
import com.hbm.items.ModItems;
import com.hbm.items.machine.MoldItem.MoldShape;
import com.hbm.items.special.Autogen;
import com.hbm.items.special.MaterialShapeItem;
import com.hbm.registration.RegistryHandle;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

public final class ConfiguredMaterials {
    public record Shape(String name, MaterialShape shape) {}

    private enum Trait {
        METAL,
        NONMETAL
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final List<Shape> SHAPES = new ArrayList<>();
    private static final List<MoldShape> MOLDS = new ArrayList<>();
    private static final Map<String, MaterialShape> PREFIXES = new LinkedHashMap<>();
    private static final Map<String, Material> NAMES = new LinkedHashMap<>();
    private static boolean initialized;

    private ConfiguredMaterials() {}

    public static void init() {
        if (initialized)
            throw new IllegalStateException("Configured materials already initialized");
        initialized = true;
        aliases();
        for (var material : MaterialRegistry.ordered()) NAMES.put(material.name(), material);
        materialNames();
        Path root = FabricLoader.getInstance().getConfigDir().resolve("hbm");
        loadMaterials(read(root.resolve("hbmMats.json"), defaultMaterials()));
        loadShapes(read(root.resolve("hbmShapes.json"), defaultShapes()));
    }

    public static List<Shape> shapes() {
        return List.copyOf(SHAPES);
    }

    public static List<MoldShape> molds() {
        return List.copyOf(MOLDS);
    }

    public static boolean initialized() {
        return initialized;
    }

    public static void listCreativeContents() {
        for (RegistryHandle<MaterialShapeItem> handle : Autogen.items()) {
            MaterialShapeItem item = handle.get();
            if (!item.material.isConfigured() || item.shape.isConfigured()) continue;
            RegistryHandle<MaterialShapeItem> anchor = null;
            for (RegistryHandle<MaterialShapeItem> candidate : Autogen.items()) {
                if (candidate.get().shape == item.shape && !candidate.get().material.isConfigured())
                    anchor = candidate;
            }
            if (anchor == null)
                throw new IllegalStateException(
                        "No creative shape anchor for " + item.shape.name());
            CreativeContents.insertAfter(
                    CreativeContents.Tab.PARTS, anchor.id(), () -> new ItemStack(handle.get()));
        }
        Identifier previous = Identifier.fromNamespaceAndPath("hbm", "part_grip_pvc");
        for (Shape definition : SHAPES)
            for (Material material : MaterialRegistry.ordered()) {
                RegistryHandle<MaterialShapeItem> handle =
                        Autogen.handle(definition.shape(), material);
                if (handle == null) continue;
                CreativeContents.insertAfter(
                        CreativeContents.Tab.PARTS, previous, () -> new ItemStack(handle.get()));
                previous = handle.id();
            }
        previous = Identifier.fromNamespaceAndPath("hbm", "mold_grip");
        for (int size = 0; size <= 1; size++)
            for (MoldShape mold : MOLDS) {
                if (mold.size != size) continue;
                var item = ModItems.byName(mold.name);
                CreativeContents.insertAfter(
                        CreativeContents.Tab.CONTROL, previous, () -> new ItemStack(item));
                previous = BuiltInRegistries.ITEM.getKey(item);
            }
    }

    private static void aliases() {
        PREFIXES.put("any", MaterialShape.ANY);
        PREFIXES.put("ore", MaterialShape.ORE);
        PREFIXES.put("nugget", MaterialShape.NUGGET);
        PREFIXES.put("tiny", MaterialShape.TINY);
        PREFIXES.put("dustTiny", MaterialShape.TINY_DUST);
        PREFIXES.put("billet", MaterialShape.BILLET);
        PREFIXES.put("gem", MaterialShape.GEM);
        PREFIXES.put("crystal", MaterialShape.CRYSTAL);
        PREFIXES.put("dust", MaterialShape.DUST);
        PREFIXES.put("plate", MaterialShape.PLATE);
        PREFIXES.put("block", MaterialShape.BLOCK);
        PREFIXES.put("bolt", MaterialShape.BOLT);
        PREFIXES.put("bedrockorefragment", MaterialShape.FRAGMENT);
        PREFIXES.put("shell", MaterialShape.SHELL);
        PREFIXES.put("ntmpipe", MaterialShape.PIPE);
        PREFIXES.put("ingot", MaterialShape.INGOT);
        PREFIXES.put("plateTriple", MaterialShape.CAST_PLATE);
        PREFIXES.put("plateSextuple", MaterialShape.WELDED_PLATE);
        PREFIXES.put("wireFine", MaterialShape.FINE_WIRE);
        PREFIXES.put("oreNether", MaterialShape.ORE_NETHER);
        PREFIXES.put("wireDense", MaterialShape.DENSE_WIRE);
        PREFIXES.put("barrelLight", MaterialShape.LIGHT_BARREL);
        PREFIXES.put("barrelHeavy", MaterialShape.HEAVY_BARREL);
        PREFIXES.put("receiverLight", MaterialShape.LIGHT_RECEIVER);
        PREFIXES.put("receiverHeavy", MaterialShape.HEAVY_RECEIVER);
        PREFIXES.put("gunMechanism", MaterialShape.MECHANISM);
        PREFIXES.put("stock", MaterialShape.STOCK);
        PREFIXES.put("grip", MaterialShape.GRIP);
    }

    private static void materialNames() {
        try (var input =
                ConfiguredMaterials.class.getResourceAsStream(
                        "/data/hbm/config/material_names.json")) {
            JsonObject names =
                    JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8))
                            .getAsJsonObject();
            for (var row : names.entrySet()) {
                Material material = NAMES.get(row.getKey());
                if (material == null)
                    throw new IllegalStateException(
                            "Unknown material alias target " + row.getKey());
                for (JsonElement alias : row.getValue().getAsJsonArray()) {
                    String name = alias.getAsString().toLowerCase(Locale.ROOT);
                    Material previous = NAMES.putIfAbsent(name, material);
                    if (previous != null && previous != material)
                        throw new IllegalStateException("Ambiguous material name " + name);
                    MaterialRegistry.alias(name, material);
                }
            }
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static JsonObject read(Path path, JsonObject defaults) {
        try {
            Files.createDirectories(path.getParent());
            if (!Files.exists(path))
                Files.writeString(path, GSON.toJson(defaults), StandardCharsets.UTF_8);
            try (var reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        } catch (IOException exception) {
            throw new UncheckedIOException(path.toString(), exception);
        }
    }

    private static void loadMaterials(JsonObject definitions) {
        for (var entry : definitions.entrySet()) {
            JsonObject row = entry.getValue().getAsJsonObject();
            String name = entry.getKey().toLowerCase(Locale.ROOT);
            Identifier.fromNamespaceAndPath("hbm", name);
            if (MaterialRegistry.byName(name) != null)
                throw new IllegalArgumentException("Duplicate material " + name);
            Trait.valueOf(row.get("matTraits").getAsString());
            var declaration =
                    Material.define(
                                    row.get("id").getAsBigDecimal().intValueExact(),
                                    MaterialTags.of(name),
                                    SmeltingBehavior.valueOf(
                                            row.get("smeltingBehavior").getAsString()),
                                    row.get("solidColorLight").getAsBigDecimal().intValueExact(),
                                    row.get("solidColorDark").getAsBigDecimal().intValueExact(),
                                    row.get("moltenColor").getAsBigDecimal().intValueExact())
                            .configured();
            var shapes = new ArrayList<MaterialShape>();
            for (JsonElement requested : row.getAsJsonArray("shapes")) {
                MaterialShape shape = PREFIXES.get(requested.getAsString());
                if (shape == null)
                    throw new IllegalArgumentException("Unknown material shape " + requested);
                shapes.add(shape);
            }
            Material material =
                    declaration.autoShapes(shapes.toArray(MaterialShape[]::new)).register();
            NAMES.put(name, material);
        }
    }

    private static void loadShapes(JsonObject definitions) {
        for (var entry : definitions.entrySet()) {
            String name = entry.getKey();
            if (PREFIXES.containsKey(name))
                throw new IllegalArgumentException("Duplicate material shape " + name);
            JsonObject row = entry.getValue().getAsJsonObject();
            MaterialShape shape =
                    MaterialShape.configured(
                            name, row.get("quantity").getAsBigDecimal().intValueExact());
            PREFIXES.put(name, shape);
            SHAPES.add(new Shape(name, shape));
            for (JsonElement requested : row.getAsJsonArray("materials")) {
                Material material = NAMES.get(requested.getAsString().toLowerCase(Locale.ROOT));
                if (material != null) material.addAutoShapes(shape);
            }
            for (JsonElement requested : row.getAsJsonArray("molds")) {
                JsonObject mold = requested.getAsJsonObject();
                int size =
                        switch (mold.get("size").getAsString()) {
                            case "S" -> 0;
                            case "L" -> 1;
                            default ->
                                    throw new IllegalArgumentException(
                                            "Unknown mold size for " + name);
                        };
                int amount = mold.get("castAmount").getAsBigDecimal().intValueExact();
                if (amount <= 0)
                    throw new IllegalArgumentException("Nonpositive mold castAmount for " + name);
                MOLDS.add(
                        new MoldShape(
                                size,
                                name + "." + amount + (size == 1 ? ".large" : ""),
                                shape,
                                amount));
            }
        }
    }

    private static JsonObject defaultMaterials() {
        return JsonParser.parseString(
                        """
                {"DemoMat":{"id":20006,"solidColorLight":16632456,"solidColorDark":6299149,
                "moltenColor":12682038,"smeltingBehavior":"SMELTABLE","matTraits":"METAL",
                "shapes":["wireDense","plateTriple","plateSextuple","shell","ntmpipe"]}}
                """)
                .getAsJsonObject();
    }

    private static JsonObject defaultShapes() {
        return JsonParser.parseString(
                        """
                {"demoshape":{"quantity":288,"materials":["Iron","Steel","DemoMat"],
                "molds":[{"size":"S","castAmount":3}]}}
                """)
                .getAsJsonObject();
    }
}
