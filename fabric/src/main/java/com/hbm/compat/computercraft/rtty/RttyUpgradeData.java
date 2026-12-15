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

package com.hbm.compat.computercraft.rtty;

import com.hbm.items.ModDataComponents;
import com.hbm.items.machine.RttyCardState;
import dan200.computercraft.api.upgrades.MutableUpgradeHandle;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.ItemStackTemplate;

final class RttyUpgradeData {

    private RttyUpgradeData() {}

    static RttyCardState state(DataComponentPatch data) {
        RttyCardState state =
                data.get(DataComponentMap.EMPTY, ModDataComponents.RTTY_CARD_STATE.get());
        assert state != null;
        return state;
    }

    static DataComponentPatch ensure(DataComponentPatch data) {
        if (data.get(DataComponentMap.EMPTY, ModDataComponents.RTTY_CARD_STATE.get()) != null)
            return data;
        return withState(data, new RttyCardState(UUID.randomUUID(), List.of()));
    }

    static DataComponentPatch withState(DataComponentPatch data, RttyCardState state) {
        DataComponentPatch.SplitResult old = data.split();
        DataComponentPatch.Builder builder = DataComponentPatch.builder().set(old.added());
        old.removed().forEach(builder::remove);
        return builder.set(ModDataComponents.RTTY_CARD_STATE.get(), state).build();
    }

    static RttyCardState state(MutableUpgradeHandle<?> handle) {
        ItemStackTemplate card = handle.getItem();
        DataComponentPatch data = ensure(card.components());
        if (data != card.components())
            handle.setItem(new ItemStackTemplate(card.item(), card.count(), data));
        return state(data);
    }

    static void bindings(MutableUpgradeHandle<?> handle, List<String> channels) {
        RttyCardState state = state(handle);
        ItemStackTemplate card = handle.getItem();
        handle.setItem(
                new ItemStackTemplate(
                        card.item(),
                        card.count(),
                        withState(card.components(), state.withBindings(channels))));
    }
}
