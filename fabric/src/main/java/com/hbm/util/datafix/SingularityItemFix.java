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

import com.mojang.datafixers.schemas.Schema;
import com.mojang.serialization.Dynamic;
import java.util.Map;

final class SingularityItemFix extends EntityTagFix {
    private static final Map<String, String> SUBTYPES =
            Map.of(
                    "hbm:singularity", "hbm:singularity_standard",
                    "hbm:black_hole", "hbm:singularity_bhole");

    SingularityItemFix(Schema schema) {
        super(schema);
    }

    @Override
    protected Dynamic<?> fixEntity(Dynamic<?> tag) {
        var id = tag.get("id").asString().result();
        if (id.isEmpty()) return tag;
        var subtype = SUBTYPES.get(id.get());
        return subtype == null ? tag : tag.set("id", tag.createString(subtype));
    }
}
