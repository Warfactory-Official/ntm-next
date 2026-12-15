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

import com.hbm.client.ClientPacketEvents;
import com.hbm.packet.PayloadHandlerContext;
import com.hbm.packet.threading.EncodedPayload;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;

import static com.hbm.lib.internal.UnsafeHolder.BA_BASE;
import static com.hbm.lib.internal.UnsafeHolder.U;

public final class GunAnimationLayout {
    public static final int VARIANT = 0;
    public static final int VARIANT_BITS = 6;
    public static final int MIN_BODY_BYTES = 21;
    public static final int MAX_BODY_BYTES = 21;
    public static final int BODY_BYTES = MIN_BODY_BYTES;

    private GunAnimationLayout() {}

    public static EncodedPayload encode(
            int type, int receiverIndex, int itemIndex, int sentSlot, int sentItem) {
        EncodedPayload payload =
                EncodedPayload.allocate(
                        PacketFamilyClientEvents.TYPE,
                        BODY_BYTES,
                        MAX_BODY_BYTES,
                        true,
                        false,
                        false);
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
            long typeBits = type;
            long receiverIndexBits = receiverIndex;
            long itemIndexBits = itemIndex;
            long sentSlotBits = sentSlot;
            long sentItemBits = sentItem;
            U.putLong(
                    storageBase,
                    storageAddress,
                    ((typeBits & 0xFFFFFFFFL) << 6) | (receiverIndexBits << 38));
            U.putLong(
                    storageBase,
                    storageAddress + 8L,
                    ((receiverIndexBits >>> 26) & 63L)
                            | ((itemIndexBits & 0xFFFFFFFFL) << 6)
                            | (sentSlotBits << 38));
            U.putLong(
                    storageBase,
                    storageAddress + 13L,
                    ((sentSlotBits >>> 2) & 0x3FFFFFFFL) | ((sentItemBits & 0xFFFFFFFFL) << 30));
            encodedBuffer.writerIndex(bufferStart + BODY_BYTES);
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
        if (bodyBytes != BODY_BYTES) throw new DecoderException("Invalid packet length");
        long typeToReceiverIndexWord = U.getLong(storageBase, storageAddress);
        long receiverIndexToSentSlotWord = U.getLong(storageBase, storageAddress + 8L);
        long sentSlotToSentItemWord = U.getLong(storageBase, storageAddress + 13L);
        int type = (int) (typeToReceiverIndexWord >>> 6);
        int receiverIndex =
                (int) ((typeToReceiverIndexWord >>> 38) | (receiverIndexToSentSlotWord << 26));
        int itemIndex = (int) (receiverIndexToSentSlotWord >>> 6);
        int sentSlot =
                (int)
                        ((receiverIndexToSentSlotWord >>> 38)
                                | ((sentSlotToSentItemWord >>> 24) << 26));
        int sentItem = (int) (sentSlotToSentItemWord >>> 30);
        if ((sentSlotToSentItemWord >>> 62) != 0)
            throw new DecoderException("Nonzero packet padding");
        ClientPacketEvents.gunAnimation(type, receiverIndex, itemIndex, sentSlot, sentItem);
    }
}
