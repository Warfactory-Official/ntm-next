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
import com.hbm.packet.codec.PacketValues;
import com.hbm.packet.threading.EncodedPayload;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;

import static com.hbm.lib.internal.UnsafeHolder.BA_BASE;
import static com.hbm.lib.internal.UnsafeHolder.U;
import static java.lang.Double.doubleToRawLongBits;
import static java.lang.Double.longBitsToDouble;
import static java.lang.Float.floatToRawIntBits;
import static java.lang.Float.intBitsToFloat;

public final class DebugParticleLayout {
    public static final int VARIANT = 5;
    public static final int VARIANT_BITS = 6;
    public static final int MIN_BODY_BYTES = 59;
    public static final int MAX_BODY_BYTES = 32829;

    private DebugParticleLayout() {}

    public static EncodedPayload encode(
            double x,
            double y,
            double z,
            double mx,
            double my,
            double mz,
            int mode,
            int color,
            float scale,
            String text) {
        int textBytes = PacketValues.utf8Length(text, 32767, 32767);
        if (mode < -128 || mode > 127) throw new IllegalArgumentException("Invalid mode");
        int bodyBytes = 58 + (PacketValues.varIntSize(textBytes) + textBytes);
        EncodedPayload payload =
                EncodedPayload.allocate(
                        PacketFamilyClientEvents.TYPE,
                        bodyBytes,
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
            {
                long xBits = doubleToRawLongBits(x);
                long yBits = doubleToRawLongBits(y);
                long zBits = doubleToRawLongBits(z);
                long mxBits = doubleToRawLongBits(mx);
                long myBits = doubleToRawLongBits(my);
                long mzBits = doubleToRawLongBits(mz);
                long modeBits = mode;
                long colorBits = color;
                long scaleBits = floatToRawIntBits(scale);
                U.putLong(storageBase, storageAddress, 5L | (xBits << 6));
                U.putLong(storageBase, storageAddress + 8L, (xBits >>> 58) | (yBits << 6));
                U.putLong(storageBase, storageAddress + 16L, (yBits >>> 58) | (zBits << 6));
                U.putLong(storageBase, storageAddress + 24L, (zBits >>> 58) | (mxBits << 6));
                U.putLong(storageBase, storageAddress + 32L, (mxBits >>> 58) | (myBits << 6));
                U.putLong(storageBase, storageAddress + 40L, (myBits >>> 58) | (mzBits << 6));
                U.putLong(
                        storageBase,
                        storageAddress + 48L,
                        (mzBits >>> 58)
                                | ((modeBits & 255L) << 6)
                                | ((colorBits & 0xFFFFFFFFL) << 14)
                                | (scaleBits << 46));
                U.putShort(
                        storageBase,
                        storageAddress + 56L,
                        (short) (((scaleBits >>> 18) & 0x3FFFL)));
            }
            PacketValues.putUtf8(storageBase, storageAddress + 58L, text, textBytes);
            encodedBuffer.writerIndex(bufferStart + bodyBytes);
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
        long bodyLimit = storageAddress + bodyBytes;
        long xWord = U.getLong(storageBase, storageAddress);
        long xToYWord = U.getLong(storageBase, storageAddress + 8L);
        long yToZWord = U.getLong(storageBase, storageAddress + 16L);
        long zToMxWord = U.getLong(storageBase, storageAddress + 24L);
        long mxToMyWord = U.getLong(storageBase, storageAddress + 32L);
        long myToMzWord = U.getLong(storageBase, storageAddress + 40L);
        long mzToScaleWord = U.getLong(storageBase, storageAddress + 48L);
        long scaleWord = (U.getShort(storageBase, storageAddress + 56L) & 65535L);
        double x = longBitsToDouble(((xWord >>> 6) | (xToYWord << 58)));
        double y = longBitsToDouble(((xToYWord >>> 6) | (yToZWord << 58)));
        double z = longBitsToDouble(((yToZWord >>> 6) | (zToMxWord << 58)));
        double mx = longBitsToDouble(((zToMxWord >>> 6) | (mxToMyWord << 58)));
        double my = longBitsToDouble(((mxToMyWord >>> 6) | (myToMzWord << 58)));
        double mz = longBitsToDouble(((myToMzWord >>> 6) | (mzToScaleWord << 58)));
        int mode = (byte) (mzToScaleWord >>> 6);
        int color = (int) (mzToScaleWord >>> 14);
        float scale = intBitsToFloat((int) ((mzToScaleWord >>> 46) | (scaleWord << 18)));
        if ((scaleWord >>> 14) != 0) throw new DecoderException("Nonzero packet padding");
        int textBytes = PacketValues.getVarInt(storageBase, storageAddress + 58L, bodyLimit);
        long textAddress = storageAddress + 58L + PacketValues.varIntSize(textBytes);
        if ((textBytes & 0xFFFFFFFFL) > 32767 || textBytes > bodyLimit - textAddress)
            throw new DecoderException("Invalid text length");
        String text = PacketValues.getUtf8(storageBase, textAddress, textBytes, 32767);
        long textEnd = textAddress + textBytes;
        if (bodyLimit != textEnd) throw new DecoderException("Unexpected packet tail");
        ClientPacketEvents.debugParticle(x, y, z, mx, my, mz, mode, color, scale, text);
    }
}
