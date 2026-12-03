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

package com.hbm.blockentity;

import com.hbm.platform.Caps;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

public final class CapChangeListener implements BooleanSupplier {

    private static final BooleanSupplier DEAD = () -> false;

    private BooleanSupplier target;
    private @Nullable Object registration;

    private CapChangeListener(Runnable onChange) {
        target =
                () -> {
                    onChange.run();
                    return true;
                };
    }

    public static CapChangeListener listen(
            ServerLevel level, Iterable<BlockPos> cells, Runnable onChange) {
        var listener = new CapChangeListener(onChange);
        listener.registration = Caps.listenForCapChanges(level, cells, listener);
        return listener;
    }

    @Override
    public boolean getAsBoolean() {
        return target.getAsBoolean();
    }

    public void expire() {
        Caps.stopListening(registration);
        target = DEAD;
        registration = null;
    }
}
