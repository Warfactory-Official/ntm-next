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

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.hbm.items.ModItems;
import com.hbm.items.special.Autogen;
import com.hbm.items.special.MaterialShapeItem;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.util.InclusiveRange;
import net.minecraft.world.flag.FeatureFlagSet;
import org.jspecify.annotations.Nullable;

public final class ConfiguredMaterialPack implements PackResources {
    private final PackLocationInfo location;
    public static final String ID = "hbm:configured_materials";
    private static final Component TITLE = Component.literal(ID);
    private final PackRepository repository;
    private final Map<Identifier, byte[]> client = new ConcurrentHashMap<>();
    private final Map<Identifier, byte[]> data = new LinkedHashMap<>();
    private final Map<Identifier, MaterialShapeItem> sprites = new LinkedHashMap<>();

    private ConfiguredMaterialPack(PackLocationInfo location, PackRepository repository) {
        this.location = location;
        this.repository = repository;
        Map<Identifier, JsonArray> tags = new LinkedHashMap<>();
        for (Material material : MaterialRegistry.ordered()) {
            if (!material.isConfigured()) continue;
            for (MaterialShape shape : MaterialShape.ALL) {
                if (!shape.hasTags()) continue;
                Identifier tag =
                        material.tag(shape).location().withPrefix("tags/item/").withSuffix(".json");
                tags.computeIfAbsent(tag, ignored -> new JsonArray());
            }
        }
        for (var handle : Autogen.items()) {
            MaterialShapeItem item = handle.get();
            if (!item.material.isConfigured() && !item.shape.isConfigured()) continue;
            Identifier id = handle.id();
            Identifier sprite = id.withPrefix("textures/item/").withSuffix(".png");
            sprites.put(sprite, item);
            model(id, id.withPrefix("item/"));
            Identifier tag =
                    item.material
                            .tag(item.shape)
                            .location()
                            .withPrefix("tags/item/")
                            .withSuffix(".json");
            tags.computeIfAbsent(tag, ignored -> new JsonArray()).add(id.toString());
        }
        for (var mold : ConfiguredMaterials.molds()) {
            Identifier id = BuiltInRegistries.ITEM.getKey(ModItems.byName(mold.name));
            model(
                    id,
                    Identifier.fromNamespaceAndPath(
                            "hbm", "item/mold_" + mold.shape.itemPrefix() + "." + mold.amount));
        }
        tags.forEach(
                (id, values) -> {
                    JsonObject tag = new JsonObject();
                    tag.add("values", values);
                    data.put(id, bytes(tag));
                });
    }

    private void model(Identifier id, Identifier sprite) {
        JsonObject itemModel = new JsonObject();
        itemModel.addProperty("type", "minecraft:model");
        itemModel.addProperty("model", id.withPrefix("item/").toString());
        JsonObject definition = new JsonObject();
        definition.add("model", itemModel);
        client.put(id.withPrefix("items/").withSuffix(".json"), bytes(definition));
        JsonObject model = new JsonObject();
        model.addProperty("parent", "minecraft:item/generated");
        JsonObject textures = new JsonObject();
        textures.addProperty("layer0", sprite.toString());
        model.add("textures", textures);
        client.put(id.withPrefix("models/item/").withSuffix(".json"), bytes(model));
    }

    public static Pack create(PackRepository repository) {
        PackLocationInfo location =
                new PackLocationInfo(ID, TITLE, PackSource.BUILT_IN, Optional.empty());
        Pack.ResourcesSupplier supplier =
                new Pack.ResourcesSupplier() {
                    @Override
                    public PackResources openMetadata(PackLocationInfo info) {
                        return new ConfiguredMaterialPack(info, repository);
                    }

                    @Override
                    public Stream<PackResources> openResources(
                            PackLocationInfo info, Pack.Metadata metadata) {
                        return Stream.of(new ConfiguredMaterialPack(info, repository));
                    }
                };
        return new Pack(
                location,
                supplier,
                new Pack.Metadata(
                        TITLE, PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of()),
                new PackSelectionConfig(true, Pack.Position.BOTTOM, true));
    }

    @Override
    public PackLocationInfo location() {
        return location;
    }

    @Override
    public @Nullable IoSupplier<InputStream> getRootResource(String... path) {
        return null;
    }

    @Override
    public @Nullable IoSupplier<InputStream> getResource(PackType type, Identifier id) {
        Map<Identifier, byte[]> files = type == PackType.CLIENT_RESOURCES ? client : data;
        byte[] existing = files.get(id);
        if (existing != null) return () -> new ByteArrayInputStream(existing);
        if (type != PackType.CLIENT_RESOURCES || !sprites.containsKey(id)) return null;
        return () -> new ByteArrayInputStream(sprite(id));
    }

    private synchronized byte[] sprite(Identifier id) {
        byte[] cached = client.get(id);
        if (cached != null) return cached;
        MaterialShapeItem item = sprites.get(id);
        Identifier source =
                Identifier.fromNamespaceAndPath(
                        "hbm", "textures/item/" + item.shape.itemPrefix() + ".png");
        List<Pack> packs = new ArrayList<>(repository.getSelectedPacks());
        try {
            for (int i = packs.size() - 1; i >= 0; i--) {
                Pack pack = packs.get(i);
                if (pack.getId().equals(ID)) continue;
                List<PackResources> opened;
                try (Stream<PackResources> stream = pack.open()) {
                    opened = stream.toList();
                }
                try {
                    for (int resource = opened.size() - 1; resource >= 0; resource--) {
                        byte[] result = sprite(opened.get(resource), source, item);
                        if (result == null) continue;
                        client.put(id, result);
                        return result;
                    }
                } finally {
                    opened.forEach(PackResources::close);
                }
            }
            throw new IOException("Missing configured shape art " + source);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static byte @Nullable [] sprite(
            PackResources resources, Identifier source, MaterialShapeItem item) throws IOException {
        IoSupplier<InputStream> found = resources.getResource(PackType.CLIENT_RESOURCES, source);
        if (found == null) return null;
        try (InputStream input = found.get()) {
            BufferedImage base = ImageIO.read(input);
            BufferedImage image =
                    item.material.lightColor() != item.material.darkColor()
                            ? MaterialSpriteRemap.remap(
                                    base,
                                    0xffffff,
                                    0x505050,
                                    item.material.lightColor(),
                                    item.material.darkColor())
                            : MaterialSpriteRemap.tint(base, item.material.moltenColor());
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!ImageIO.write(image, "png", out)) throw new IOException("No PNG writer");
            return out.toByteArray();
        }
    }

    @Override
    public void listResources(
            PackType type, String namespace, String directory, ResourceOutput output) {
        Map<Identifier, byte[]> files = type == PackType.CLIENT_RESOURCES ? client : data;
        String prefix = directory + "/";
        for (Identifier id : List.copyOf(files.keySet())) {
            if (id.getNamespace().equals(namespace) && id.getPath().startsWith(prefix)) {
                output.accept(id, getResource(type, id));
            }
        }
        if (type == PackType.CLIENT_RESOURCES)
            for (Identifier id : sprites.keySet()) {
                if (!files.containsKey(id)
                        && id.getNamespace().equals(namespace)
                        && id.getPath().startsWith(prefix)) {
                    output.accept(id, getResource(type, id));
                }
            }
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        Set<String> namespaces = new HashSet<>();
        (type == PackType.CLIENT_RESOURCES ? client : data)
                .keySet()
                .forEach(id -> namespaces.add(id.getNamespace()));
        if (type == PackType.CLIENT_RESOURCES)
            sprites.keySet().forEach(id -> namespaces.add(id.getNamespace()));
        return Set.copyOf(namespaces);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> @Nullable T getMetadataSection(MetadataSectionType<T> serializer) {
        for (PackType type : PackType.values()) {
            if (serializer.equals(PackMetadataSection.forPackType(type))) {
                var format = SharedConstants.getCurrentVersion().packVersion(type);
                return (T) new PackMetadataSection(TITLE, new InclusiveRange<>(format));
            }
        }
        return null;
    }

    @Override
    public void close() {}

    private static byte[] bytes(JsonObject object) {
        return object.toString().getBytes(StandardCharsets.UTF_8);
    }
}
