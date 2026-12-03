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

package com.hbm.api.tile;

import com.hbm.util.NumberFormatter;
import java.util.Locale;
import net.minecraft.network.chat.Component;

public final class Readout {

    private Readout() {}

    public static Component status(boolean active) {
        return Component.translatable(
                "readout.hbm.status",
                Component.translatable(
                        active ? "readout.hbm.status.active" : "readout.hbm.status.idle"));
    }

    public static Component output(Component value) {
        return Component.translatable("readout.hbm.output", value);
    }

    public static Component consumption(Component value) {
        return Component.translatable("readout.hbm.consumption", value);
    }

    public static Component input(Component value) {
        return Component.translatable("readout.hbm.input", value);
    }

    public static Component progress(Component value) {
        return Component.translatable("readout.hbm.progress", value);
    }

    public static Component heat(Component value) {
        return Component.translatable("readout.hbm.heat", value);
    }

    public static Component temperature(Component value) {
        return Component.translatable("readout.hbm.temperature", value);
    }

    public static Component energyPerTick(long he) {
        return Component.translatable("unit.energy_per_tick", NumberFormatter.formatCompact(he));
    }

    public static Component millibucketsPerTick(double millibuckets) {
        String amount =
                millibuckets == Math.rint(millibuckets)
                        ? NumberFormatter.formatGrouped((long) millibuckets)
                        : String.format(Locale.ROOT, "%.2f", millibuckets);
        return Component.translatable("unit.millibuckets_per_tick_spaced", amount);
    }

    public static Component heatUnits(long tu) {
        return Component.translatable("unit.heat_spaced", NumberFormatter.formatGrouped(tu));
    }

    public static Component heatUnits(String stored, String capacity) {
        return Component.translatable("unit.heat_of_spaced", stored, capacity);
    }

    public static Component celsius(long celsius) {
        return Component.translatable("unit.celsius", Long.toString(celsius));
    }

    public static Component percent(double percent) {
        return Component.translatable("unit.percent", Long.toString((long) percent));
    }
}
