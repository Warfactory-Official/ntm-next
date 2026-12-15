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

package com.hbm.compat.computercraft;

import java.util.Arrays;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class SnapshotRefresh {

    private RefreshedPeripheral<?>[] armed = new RefreshedPeripheral<?>[8];
    private int size;

    static SnapshotRefresh of(BlockEntity be) {
        return ((com.hbm.interfaces.injected.ServerLevelExtension) (((ServerLevel) be.getLevel())))
                .hbm$snapshotRefresh();
    }

    void add(RefreshedPeripheral<?> peripheral) {
        if (size == armed.length) armed = Arrays.copyOf(armed, size * 2);
        peripheral.refreshIndex = size;
        armed[size++] = peripheral;
    }

    void remove(RefreshedPeripheral<?> peripheral) {
        var last = armed[--size];
        armed[peripheral.refreshIndex] = last;
        last.refreshIndex = peripheral.refreshIndex;
        armed[size] = null;
    }

    void refresh() {
        for (int i = 0; i < size; i++) armed[i].refresh();
    }
}
