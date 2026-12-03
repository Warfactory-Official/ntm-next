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

package com.hbm.integration;

import com.hbm.api.tile.MachineReadout;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class ProbeReadouts {

    public static final StreamCodec<RegistryFriendlyByteBuf, List<Component>> STREAM_CODEC =
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list());

    private ProbeReadouts() {}

    public static List<Component> of(BlockEntity blockEntity) {
        if (!(blockEntity instanceof MachineReadout readout)) return List.of();
        List<Component> lines = new ArrayList<>();
        readout.appendReadout(lines::add);
        return lines;
    }
}
