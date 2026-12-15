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

import com.hbm.blockentity.network.BlockEntityFlowControlPump;
import com.hbm.inventory.container.BlockEntityMenu;
import com.hbm.packet.ControlAuthority;
import com.hbm.packet.PayloadHandlerContext;
import com.hbm.packet.threading.EncodedPayload;
import com.hbm.uninos.ConnectionPriority;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import net.minecraft.server.level.ServerPlayer;

import static com.hbm.lib.internal.UnsafeHolder.BA_BASE;
import static com.hbm.lib.internal.UnsafeHolder.U;

public final class FlowControlPumpSettingsLayout {
    public static final int VARIANT = 95;
    public static final int VARIANT_BITS = 8;
    public static final int MIN_BODY_BYTES = 3;
    public static final int MAX_BODY_BYTES = 7;
    private static final ConnectionPriority[] priorityValues = ConnectionPriority.VALUES;

    static {
        if (priorityValues.length != 5)
            throw new ExceptionInInitializerError("Enum table size changed: priority");
    }

    private FlowControlPumpSettingsLayout() {}

    public static EncodedPayload encode(
            int containerId,
            boolean capacityPresent,
            int capacity,
            int pressure,
            ConnectionPriority priority) {
        if (((long) (containerId - (1)) & 0xFFFFFFFFL) > 99L)
            throw new IllegalArgumentException("Invalid containerId");
        if (((long) pressure & 0xFFFFFFFFL) > 5L)
            throw new IllegalArgumentException("Invalid pressure");
        int bodyBytes = capacityPresent ? 7 : 3;
        EncodedPayload payload =
                EncodedPayload.allocate(
                        PacketFamilyControls.TYPE, bodyBytes, MAX_BODY_BYTES, false, false, false);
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
            long containerIdBits = ((long) containerId - 1L);
            U.putByte(storageBase, storageAddress, (byte) (95L));
            long settingsWord = containerIdBits | ((capacityPresent ? 1L : 0L) << 7);
            if (capacityPresent) {
                long capacityBits = capacity & 0xFFFFFFFFL;
                settingsWord |= (capacityBits << (8));
            }
            int settingsBitOffset = capacityPresent ? 40 : 8;
            long pressureBits = (long) pressure;
            settingsWord |= (pressureBits << (settingsBitOffset));
            settingsBitOffset += 3;
            long priorityBits = priority.ordinal();
            settingsWord |= (priorityBits << (settingsBitOffset));
            if (bodyBytes == 3) {
                U.putShort(storageBase, storageAddress + 1L, (short) (settingsWord));
            } else {
                U.putInt(storageBase, storageAddress + 1L, (int) (settingsWord));
                U.putShort(storageBase, storageAddress + 5L, (short) (settingsWord >>> 32));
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
        long settingsWord;
        if (bodyBytes == 3) {
            settingsWord = (U.getShort(storageBase, storageAddress + 1L) & 65535L);
        } else {
            if (bodyBytes != 7) throw new DecoderException("Invalid packet length");
            settingsWord =
                    ((U.getInt(storageBase, storageAddress + 1L) & 0xFFFFFFFFL)
                            | ((U.getShort(storageBase, storageAddress + 5L) & 65535L) << 32));
        }
        long containerIdBits = (settingsWord & 127L);
        if (containerIdBits > 99L) throw new DecoderException("Invalid containerId");
        int containerId = (int) (containerIdBits + 1L);
        boolean capacityPresent = ((settingsWord >>> (7)) & 1L) != 0;
        int capacity = 0;
        if (capacityPresent) {
            long capacityBits = ((settingsWord >>> (8)) & 0xFFFFFFFFL);
            capacity = (int) capacityBits;
        }
        int settingsBitOffset = capacityPresent ? 40 : 8;
        long pressureBits = ((settingsWord >>> (settingsBitOffset)) & 7L);
        if (pressureBits > 5L) throw new DecoderException("Invalid pressure");
        int pressure = (int) pressureBits;
        settingsBitOffset += 3;
        long priorityBits = ((settingsWord >>> (settingsBitOffset)) & 7L);
        if (priorityBits >= 5L) throw new DecoderException("Invalid priority ordinal");
        ConnectionPriority priority = priorityValues[(int) priorityBits];
        settingsBitOffset += 3;
        if (bodyBytes != (capacityPresent ? 7 : 3))
            throw new DecoderException("Unexpected packet tail");
        if ((settingsWord >>> (settingsBitOffset)) != 0)
            throw new DecoderException("Nonzero packet padding");
        if (!(context.player() instanceof ServerPlayer player)
                || player.isSpectator()
                || !(ControlAuthority.openMenu(player, containerId)
                        instanceof BlockEntityMenu<?> menu)
                || !(menu.blockEntity() instanceof BlockEntityFlowControlPump receiver)) return;
        receiver.setControlSettings(capacityPresent, capacity, pressure, priority);
    }
}
