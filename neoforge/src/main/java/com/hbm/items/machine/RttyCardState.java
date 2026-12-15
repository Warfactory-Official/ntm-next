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

package com.hbm.items.machine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record RttyCardState(UUID address, List<String> bindings) {

    public static final Codec<RttyCardState> CODEC =
            RecordCodecBuilder.create(
                    instance ->
                            instance.group(
                                            UUIDUtil.CODEC
                                                    .fieldOf("address")
                                                    .forGetter(RttyCardState::address),
                                            Codec.STRING
                                                    .listOf()
                                                    .fieldOf("bindings")
                                                    .forGetter(RttyCardState::bindings))
                                    .apply(instance, RttyCardState::new));
    public static final StreamCodec<ByteBuf, RttyCardState> STREAM_CODEC =
            StreamCodec.composite(
                    UUIDUtil.STREAM_CODEC,
                    RttyCardState::address,
                    ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()),
                    RttyCardState::bindings,
                    RttyCardState::new);

    public RttyCardState {
        bindings = List.copyOf(bindings);
    }

    public RttyCardState withBindings(List<String> bindings) {
        return new RttyCardState(address, bindings);
    }
}
