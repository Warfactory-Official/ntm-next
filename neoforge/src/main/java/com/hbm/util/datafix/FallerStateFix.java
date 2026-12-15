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

package com.hbm.util.datafix;

import com.mojang.datafixers.DSL;
import com.mojang.datafixers.DataFix;
import com.mojang.datafixers.TypeRewriteRule;
import com.mojang.datafixers.schemas.Schema;
import com.mojang.serialization.Dynamic;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

final class FallerStateFix extends DataFix {
    private static final String BATCH = "hbm:entity_falling_block_batch";
    private static final Map<String, List<String>> FLAGS =
            Map.of(
                    "hbm:barrel_corroded", List.of("north", "east", "south", "west"),
                    "hbm:pedestal", List.of("shaft"));
    private static final Map<String, Integer> SKIN_COUNTS =
            Map.of(
                    "hbm:sliding_blast_door", 2,
                    "hbm:qe_sliding_door", 5,
                    "hbm:sliding_seal_door", 3,
                    "hbm:large_vehicle_door", 4);

    FallerStateFix(Schema schema) {
        super(schema, false);
    }

    @Override
    protected TypeRewriteRule makeRule() {
        return TypeRewriteRule.seq(
                rule(
                        HbmDataFixers.CHUNK,
                        chunk ->
                                list(
                                        list(chunk, "hbm_pending_fallers", FallerStateFix::faller),
                                        "entities",
                                        FallerStateFix::batch)),
                rule(
                        HbmDataFixers.ENTITY_CHUNK,
                        chunk -> list(chunk, "Entities", FallerStateFix::batch)),
                rule(
                        HbmDataFixers.STRUCTURE,
                        structure ->
                                list(
                                        structure,
                                        "entities",
                                        entity -> entity.update("nbt", FallerStateFix::batch))));
    }

    private TypeRewriteRule rule(DSL.TypeReference type, UnaryOperator<Dynamic<?>> fix) {
        return fixTypeEverywhereTyped(
                "FallerStateFix " + type.typeName(),
                getInputSchema().getType(type),
                typed -> typed.update(DSL.remainderFinder(), fix));
    }

    private static Dynamic<?> list(
            Dynamic<?> parent, String key, UnaryOperator<Dynamic<?>> element) {
        return parent.get(key).result().isEmpty()
                ? parent
                : parent.update(key, values -> values.createList(values.asStream().map(element)));
    }

    private static Dynamic<?> batch(Dynamic<?> entity) {
        if (!entity.get("id").asString("").equals(BATCH)) return entity;
        return entity.update(
                "fallers", fallers -> list(fallers, "records", FallerStateFix::faller));
    }

    private static Dynamic<?> faller(Dynamic<?> faller) {
        return faller.update(
                "state",
                state -> {
                    String name = BlockStateEncoding14.name(state);
                    var flags = FLAGS.get(name);
                    var skins = SKIN_COUNTS.get(name);
                    if (flags == null && skins == null) return state;
                    var properties = BlockStateEncoding14.properties(state);
                    var fixed = properties;
                    if (flags != null) {
                        for (var flag : flags) {
                            if (fixed.get(flag).result().isEmpty())
                                fixed = fixed.set(flag, fixed.createString("false"));
                        }
                    } else {
                        var saved = fixed.get("skin").asString().result().map(Integer::parseInt);
                        if (saved.isEmpty() || saved.get() >= skins) {
                            fixed =
                                    fixed.set(
                                            "skin",
                                            fixed.createString(
                                                    Integer.toString(saved.orElse(0) % skins)));
                        }
                    }
                    return fixed == properties ? state : BlockStateEncoding14.current(state, fixed);
                });
    }
}
