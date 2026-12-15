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

package com.hbm.packet.layout;

import com.hbm.packet.PayloadHandlerContext;
import com.hbm.packet.action.ServerActions;
import com.hbm.packet.codec.PacketValues;
import com.hbm.packet.threading.EncodedPayload;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.material.Fluid;

import static com.hbm.lib.internal.UnsafeHolder.BA_BASE;
import static com.hbm.lib.internal.UnsafeHolder.U;

public final class FluidIdentifierBookmarksLayout {
    public static final int VARIANT = 9;
    public static final int VARIANT_BITS = 5;
    public static final int MIN_BODY_BYTES = 3;
    public static final int MAX_BODY_BYTES = 32767;

    private FluidIdentifierBookmarksLayout() {}

    public static EncodedPayload encode(int containerId, Collection<Fluid> bookmarks) {
        int bookmarksCount = bookmarks.size();
        if (((long) (containerId - (1)) & 0xFFFFFFFFL) > 99L)
            throw new IllegalArgumentException("Invalid containerId");
        if (bookmarksCount > 18) throw new IllegalArgumentException("Invalid bookmarks count");
        EncodedPayload payload =
                EncodedPayload.allocate(
                        PacketFamilyServerActions.TYPE, 7, MAX_BODY_BYTES, false, false, false);
        try {
            ByteBuf encodedBuffer = payload.buffer();
            int bufferStart = encodedBuffer.writerIndex();
            Object storageBase;
            long storageAddress;
            if (encodedBuffer.hasArray()) {
                storageBase = encodedBuffer.array();
                storageAddress = BA_BASE + encodedBuffer.arrayOffset() + bufferStart;
            } else {
                storageBase = null;
                storageAddress = encodedBuffer.memoryAddress() + bufferStart;
            }
            ByteBuf codecBuffer = encodedBuffer;
            {
                long containerIdBits = ((long) containerId - 1L);
                U.putShort(storageBase, storageAddress, (short) (9L | (containerIdBits << 5)));
            }
            long bookmarksAddress =
                    PacketValues.putVarInt(storageBase, storageAddress + 2L, bookmarksCount);
            encodedBuffer.writerIndex(bufferStart + (int) (bookmarksAddress - storageAddress));
            for (Fluid fluid : bookmarks) {
                Identifier.STREAM_CODEC.encode(codecBuffer, BuiltInRegistries.FLUID.getKey(fluid));
            }
            return payload;
        } catch (Throwable encodingFailure) {
            payload.release();
            throw encodingFailure;
        }
    }

    static void receiveFields(
            ByteBuf decodedBuffer,
            PayloadHandlerContext context,
            Object storageBase,
            long storageAddress,
            int bufferStart,
            int bodyBytes) {
        if (bodyBytes < MIN_BODY_BYTES) throw new DecoderException("Invalid packet length");
        if (!(context.player() instanceof ServerPlayer player)) return;
        ByteBuf codecBuffer = decodedBuffer;
        long bodyLimit = storageAddress + bodyBytes;
        long containerIdWord = (U.getShort(storageBase, storageAddress) & 65535L);
        long containerIdBits = ((containerIdWord >>> 5) & 127L);
        if (containerIdBits > 99L) throw new DecoderException("Invalid containerId");
        int containerId = (int) (containerIdBits + 1L);
        if ((containerIdWord >>> 12) != 0) throw new DecoderException("Nonzero packet padding");
        int bookmarksCount = PacketValues.getVarInt(storageBase, storageAddress + 2L, bodyLimit);
        if ((bookmarksCount & 0xFFFFFFFFL) > 18L)
            throw new DecoderException("Invalid collection count");
        long bookmarksAddress = storageAddress + 2L + PacketValues.varIntSize(bookmarksCount);
        List<Fluid> bookmarks = new ArrayList<>(bookmarksCount);
        decodedBuffer.readerIndex(bufferStart + (int) (bookmarksAddress - storageAddress));
        for (int elementIndex = 0; elementIndex < bookmarksCount; elementIndex++) {
            Identifier fluidId = Identifier.STREAM_CODEC.decode(codecBuffer);
            Fluid fluid = BuiltInRegistries.FLUID.getOptional(fluidId).orElse(null);
            if (fluid == null) return;
            bookmarks.add(fluid);
        }
        if (decodedBuffer.readerIndex() != bufferStart + bodyBytes)
            throw new DecoderException("Unexpected packet tail");
        ServerActions.fluidIdentifierBookmarks(player, containerId, bookmarks);
    }
}
