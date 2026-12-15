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

package com.hbm.fabric.mixin.bulk;

import com.hbm.fabric.integration.bulk.AxiomBulkData;
import com.llamalad7.mixinextras.sugar.Local;
import com.moulberry.axiom.packets.AxiomServerboundSetBuffer;
import com.moulberry.axiom.world_modification.BlockBuffer;
import com.moulberry.axiom.world_modification.ServerChunkLoadProvider;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = AxiomServerboundSetBuffer.class, remap = false)
public abstract class MixinAxiomServerboundSetBuffer {
    @ModifyArg(
            method = "applyBlockBufferServer",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/moulberry/axiom/world_modification/ServerChunkLoadProvider;request(Ljava/util/UUID;ZLit/unimi/dsi/fastutil/longs/LongCollection;Lcom/moulberry/axiom/world_modification/ServerChunkLoadProvider$ChunkProcessHandler;)Z"),
            index = 3)
    private static ServerChunkLoadProvider.ChunkProcessHandler hbm$bulk(
            ServerChunkLoadProvider.ChunkProcessHandler handler,
            @Local(argsOnly = true) BlockBuffer buffer,
            @Local(argsOnly = true) @Nullable ServerPlayer source) {
        return AxiomBulkData.paste(handler, buffer, source);
    }
}
