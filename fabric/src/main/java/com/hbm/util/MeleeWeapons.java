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

package com.hbm.util;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

public final class MeleeWeapons {

    private MeleeWeapons() {}

    public static boolean carriesAttackDamage(ItemStack held) {
        boolean[] found = {false};
        for (EquipmentSlot slot : EquipmentSlot.VALUES) {
            held.forEachModifier(
                    slot,
                    (attribute, modifier) -> {
                        if (attribute.value() == Attributes.ATTACK_DAMAGE.value()) found[0] = true;
                    });
        }
        return found[0];
    }
}
