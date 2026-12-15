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

package com.hbm.util.datafix;

import com.hbm.util.RegistryUtil;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.storage.SavedDataStorage;

final class SatellitePositionFix {
    private SatellitePositionFix() {}

    static void apply(SavedDataStorage storage) {
        var file =
                RegistryUtil.id("satellites").withSuffix(".dat").resolveAgainst(storage.dataFolder);
        if (!Files.exists(file)) return;
        try {
            CompoundTag saved =
                    storage.readTagFromDisk(
                            file,
                            null,
                            SharedConstants.getCurrentVersion().dataVersion().version());
            var random = RandomSource.create();
            boolean placed = false;
            for (var entry : saved.getCompound("data").orElseThrow().getListOrEmpty("sats")) {
                var state =
                        ((CompoundTag) entry)
                                .getCompound("sat")
                                .orElseThrow()
                                .getCompound("state")
                                .orElseThrow();
                if (state.contains("posX")) continue;
                state.putInt("posX", random.nextInt(100_000));
                state.putInt("posY", random.nextInt(100_000));
                state.putInt("posZ", random.nextInt(100_000));
                placed = true;
            }
            if (placed) NbtIo.writeCompressed(saved, file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
