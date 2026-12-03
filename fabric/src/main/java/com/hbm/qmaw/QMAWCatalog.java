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

package com.hbm.qmaw;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.advancements.predicates.ItemPredicate;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

public final class QMAWCatalog {
    public static final QMAWCatalog EMPTY = new QMAWCatalog(Map.of());
    private static volatile QMAWCatalog server = EMPTY;
    private static volatile QMAWCatalog remote = EMPTY;
    private final Map<Identifier, QuickManualAndWiki> pages;
    private final Map<String, Identifier> names;
    private final Map<Item, Candidate[]> byItem;
    private final Candidate[] loose;

    public QMAWCatalog(Map<Identifier, QuickManualAndWiki> pages) {
        this.pages = Map.copyOf(pages);
        Map<String, Identifier> names = new HashMap<>();
        pages.forEach(
                (id, page) -> {
                    alias(names, id, page.name());
                    for (String alias : page.aliases()) alias(names, id, alias);
                });
        this.names = Map.copyOf(names);
        Entry[] ordered =
                pages.entrySet().stream()
                        .map(e -> new Entry(e.getKey(), e.getValue()))
                        .sorted(
                                Comparator.<Entry>comparingInt(e -> e.page.priority())
                                        .reversed()
                                        .thenComparing(e -> e.id.toString()))
                        .toArray(Entry[]::new);
        List<Candidate> loose = new ArrayList<>();
        Map<Item, List<Candidate>> direct = new IdentityHashMap<>();
        int sequence = 0;
        for (Entry entry : ordered) {
            for (ItemPredicate trigger : entry.page.triggers()) {
                var candidate = new Candidate(entry, trigger, sequence++);
                if (trigger.items().orElse(null) instanceof HolderSet.Direct<Item> items) {
                    for (Holder<Item> item : items) {
                        List<Candidate> list =
                                direct.computeIfAbsent(
                                        item.value(),
                                        _ -> new ArrayList<>());
                        if (list.isEmpty() || list.getLast() != candidate) list.add(candidate);
                    }
                } else {
                    loose.add(candidate);
                }
            }
        }
        this.loose = loose.toArray(Candidate[]::new);
        byItem = new IdentityHashMap<>(direct.size());
        direct.forEach(
                (item, list) -> {
                    var merged = new ArrayList<Candidate>(list.size() + loose.size());
                    merged.addAll(list);
                    merged.addAll(loose);
                    merged.sort(Comparator.comparingInt(Candidate::sequence));
                    byItem.put(item, merged.toArray(Candidate[]::new));
                });
    }

    private static void alias(Map<String, Identifier> names, Identifier id, String name) {
        Identifier previous = names.putIfAbsent(id.getNamespace() + ":" + name, id);
        if (previous != null && !previous.equals(id)) {
            throw new IllegalArgumentException(
                    "QMAW name '" + name + "' is shared by " + previous + " and " + id);
        }
    }

    public static QMAWCatalog server() {
        return server;
    }

    public static QMAWCatalog remote() {
        return remote;
    }

    public static void publishServer(QMAWCatalog catalog) {
        server = catalog;
    }

    public static void publishRemote(QMAWCatalog catalog) {
        remote = catalog;
    }

    public static void clearServer() {
        server = EMPTY;
    }

    public static void clearRemote() {
        remote = EMPTY;
    }

    public Map<Identifier, QuickManualAndWiki> pages() {
        return pages;
    }

    public @Nullable QuickManualAndWiki page(Identifier id) {
        return pages.get(id);
    }

    public @Nullable Identifier link(Identifier from, String target) {
        if (target.indexOf(':') >= 0) {
            Identifier id = Identifier.tryParse(target);
            return id != null && pages.containsKey(id) ? id : null;
        }
        return names.get(from.getNamespace() + ":" + target);
    }

    public String compose(Identifier from, String language, String content) {
        return compose(from, language, content, new ArrayList<>());
    }

    private String compose(
            Identifier from, String language, String content, List<Identifier> active) {
        if (active.contains(from) || active.size() == 100) {
            throw new IllegalArgumentException(
                    "QMAW composition cycle or depth limit at " + from + " through " + active);
        }
        active.add(from);
        StringBuilder result = new StringBuilder();
        int at = 0;
        while (at < content.length()) {
            int begin = content.indexOf("{{", at);
            if (begin < 0) break;
            int end = content.indexOf("}}", begin + 2);
            if (end < 0) break;
            result.append(content, at, begin);
            String name = content.substring(begin + 2, end);
            Identifier target = link(from, name);
            if (target == null) {
                result.append(name);
            } else {
                QuickManualAndWiki page = pages.get(target);
                String replacement =
                        page.content()
                                .getOrDefault(language, page.content().getOrDefault("en_us", name));
                result.append(compose(target, language, replacement, active));
            }
            at = end + 2;
        }
        result.append(content, at, content.length());
        active.removeLast();
        return result.toString();
    }

    public @Nullable Identifier forStack(ItemStack stack) {
        if (stack.isEmpty()) return null;
        Entry best = null;
        boolean specific = false;
        for (Candidate candidate : byItem.getOrDefault(stack.getItem(), loose)) {
            Entry entry = candidate.entry;
            if (best != null && entry.page.priority() < best.page.priority()) break;
            if (!candidate.trigger.test(stack)) continue;
            boolean exact = !candidate.trigger.components().isEmpty();
            if (best == null || exact && !specific) {
                best = entry;
                specific = exact;
            }
        }
        return best == null ? null : best.id;
    }

    private record Entry(Identifier id, QuickManualAndWiki page) {}

    private record Candidate(Entry entry, ItemPredicate trigger, int sequence) {}
}
