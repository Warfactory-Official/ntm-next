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
import com.hbm.extprop.ContaminationEffect;
import com.hbm.extprop.LivingHazards;
import com.hbm.packet.PayloadHandlerContext;
import com.hbm.packet.codec.PacketValues;
import com.hbm.packet.threading.EncodedPayload;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import java.util.List;

import static com.hbm.lib.internal.UnsafeHolder.BA_BASE;
import static com.hbm.lib.internal.UnsafeHolder.U;
import static java.lang.Double.doubleToRawLongBits;
import static java.lang.Double.longBitsToDouble;

public final class HbmPlayerSyncLayout {
    public static final int VARIANT = 22;
    public static final int VARIANT_BITS = 6;
    public static final int MIN_BODY_BYTES = 42;
    public static final int MAX_BODY_BYTES = 1048576;

    private HbmPlayerSyncLayout() {}

    public static EncodedPayload encode(
            double radiation,
            double digamma,
            double radBuf,
            int asbestos,
            int contagion,
            int blacklung,
            int oil,
            List<ContaminationEffect> contamination) {
        int contaminationCount = contamination.size();
        if (contaminationCount > 2097151)
            throw new IllegalArgumentException("Invalid contamination count");
        long bodyBits = 328L + 8L * (PacketValues.varIntSize(contaminationCount));
        bodyBits += (long) contaminationCount * 129L;
        if (bodyBits > 8388608L) throw new EncoderException("Packet exceeds frame limit");
        int bodyBytes = (int) ((bodyBits + 7L) >>> 3);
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
            long bitOffset;
            long partialByte = 0L;
            {
                long radiationBits = doubleToRawLongBits(radiation);
                long digammaBits = doubleToRawLongBits(digamma);
                long radBufBits = doubleToRawLongBits(radBuf);
                long asbestosBits = asbestos;
                long contagionBits = contagion;
                long blacklungBits = blacklung;
                long oilBits = oil;
                U.putLong(storageBase, storageAddress, 22L | (radiationBits << 6));
                U.putLong(
                        storageBase,
                        storageAddress + 8L,
                        (radiationBits >>> 58) | (digammaBits << 6));
                U.putLong(
                        storageBase,
                        storageAddress + 16L,
                        (digammaBits >>> 58) | (radBufBits << 6));
                U.putLong(
                        storageBase,
                        storageAddress + 24L,
                        (radBufBits >>> 58)
                                | ((asbestosBits & 0xFFFFFFFFL) << 6)
                                | (contagionBits << 38));
                U.putLong(
                        storageBase,
                        storageAddress + 32L,
                        ((contagionBits >>> 26) & 63L)
                                | ((blacklungBits & 0xFFFFFFFFL) << 6)
                                | (oilBits << 38));
                U.putByte(storageBase, storageAddress + 40L, (byte) (((oilBits >>> 26) & 63L)));
            }
            long contaminationAddress =
                    PacketValues.putVarInt(storageBase, storageAddress + 41L, contaminationCount);
            bitOffset = (contaminationAddress - storageAddress) * 8;
            for (int rowIndex = 0; rowIndex < contaminationCount; rowIndex++) {
                {
                    long fieldAddress = storageAddress + (bitOffset >>> 3);
                    int fieldShift = (int) bitOffset & 7;
                    long maxRadBits = doubleToRawLongBits(contamination.get(rowIndex).peak());
                    long maxTimeBits = contamination.get(rowIndex).lifetime();
                    long timeBits = contamination.get(rowIndex).remaining();
                    long ignoreArmorBits = contamination.get(rowIndex).bypassesArmor() ? 1L : 0L;
                    U.putLong(
                            storageBase,
                            fieldAddress,
                            partialByte & ((1L << fieldShift) - 1) | maxRadBits << fieldShift);
                    long maxTimeToTimeWord = (maxTimeBits & 0xFFFFFFFFL) | (timeBits << 32);
                    U.putLong(
                            storageBase,
                            fieldAddress + 8L,
                            maxRadBits >>> 1 >>> 63 - fieldShift | maxTimeToTimeWord << fieldShift);
                    long fieldWord =
                            maxTimeToTimeWord >>> 1 >>> 63 - fieldShift
                                    | ignoreArmorBits << fieldShift;
                    U.putByte(storageBase, fieldAddress + 16L, (byte) (fieldWord));
                    partialByte = fieldWord >>> (fieldShift + 1 & ~7);
                }
                bitOffset += 129L;
            }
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
        var player = context.playerOrNull();
        if (player == null) return;
        long bitOffset;
        long bodyLimit = storageAddress + bodyBytes;
        long radiationWord = U.getLong(storageBase, storageAddress);
        long radiationToDigammaWord = U.getLong(storageBase, storageAddress + 8L);
        long digammaToRadBufWord = U.getLong(storageBase, storageAddress + 16L);
        long radBufToContagionWord = U.getLong(storageBase, storageAddress + 24L);
        long contagionToOilWord = U.getLong(storageBase, storageAddress + 32L);
        long oilWord = (U.getByte(storageBase, storageAddress + 40L) & 255L);
        double radiation =
                longBitsToDouble(((radiationWord >>> 6) | (radiationToDigammaWord << 58)));
        double digamma =
                longBitsToDouble(((radiationToDigammaWord >>> 6) | (digammaToRadBufWord << 58)));
        double radBuf =
                longBitsToDouble(((digammaToRadBufWord >>> 6) | (radBufToContagionWord << 58)));
        int asbestos = (int) (radBufToContagionWord >>> 6);
        int contagion = (int) ((radBufToContagionWord >>> 38) | (contagionToOilWord << 26));
        int blacklung = (int) (contagionToOilWord >>> 6);
        int oil = (int) ((contagionToOilWord >>> 38) | (oilWord << 26));
        if ((oilWord >>> 6) != 0) throw new DecoderException("Nonzero packet padding");
        int contaminationCount =
                PacketValues.getVarInt(storageBase, storageAddress + 41L, bodyLimit);
        if ((contaminationCount & 0xFFFFFFFFL) > 2097151L)
            throw new DecoderException("Invalid collection count");
        long contaminationAddress =
                storageAddress + 41L + PacketValues.varIntSize(contaminationCount);
        if (((long) contaminationCount * 129 + 7) >>> 3 != bodyLimit - contaminationAddress)
            throw new DecoderException("Invalid packet tail length");
        LivingHazards hazards = LivingHazards.getOrCreate(player);
        hazards.clearDoses();
        bitOffset = (contaminationAddress - storageAddress) * 8;
        for (int rowIndex = 0; rowIndex < contaminationCount; rowIndex++) {
            long maxRadWord;
            long maxTimeToTimeWord;
            long ignoreArmorWord;
            {
                long fieldAddress = storageAddress + (bitOffset >>> 3);
                int fieldShift = (int) bitOffset & 7;
                long fieldLoad1 = U.getLong(storageBase, fieldAddress + 8L);
                long fieldLoad2 = (U.getByte(storageBase, fieldAddress + 16L) & 255L);
                maxRadWord =
                        U.getLong(storageBase, fieldAddress) >>> fieldShift
                                | fieldLoad1 << 1 << 63 - fieldShift;
                maxTimeToTimeWord = fieldLoad1 >>> fieldShift | fieldLoad2 << 1 << 63 - fieldShift;
                ignoreArmorWord = fieldLoad2 >>> fieldShift;
            }
            double maxRad = longBitsToDouble(maxRadWord);
            int maxTime = (int) maxTimeToTimeWord;
            int time = (int) (maxTimeToTimeWord >>> 32);
            boolean ignoreArmor = (ignoreArmorWord & 1L) != 0;
            bitOffset += 129L;
            hazards.addDose(new ContaminationEffect(maxRad, maxTime, time, ignoreArmor));
        }
        if ((bitOffset & 7) != 0
                && ((U.getByte(storageBase, storageAddress + (bitOffset >>> 3)) & 255)
                                >>> (int) (bitOffset & 7))
                        != 0) throw new DecoderException("Nonzero packet padding");
        ClientPacketEvents.hbmPlayerSync(
                player, radiation, digamma, radBuf, asbestos, contagion, blacklung, oil);
    }
}
