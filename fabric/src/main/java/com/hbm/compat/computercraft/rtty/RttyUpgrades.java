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

package com.hbm.compat.computercraft.rtty;

import com.hbm.registration.Registrar;
import com.hbm.registration.RegistryHandle;
import dan200.computercraft.api.pocket.IPocketUpgrade;
import dan200.computercraft.api.turtle.ITurtleUpgrade;
import dan200.computercraft.api.upgrades.UpgradeType;

public final class RttyUpgrades {

    public static RegistryHandle<UpgradeType<? extends ITurtleUpgrade>> TURTLE;
    public static RegistryHandle<UpgradeType<? extends IPocketUpgrade>> POCKET;

    private RttyUpgrades() {}

    public static void init() {
        TURTLE =
                Registrar.register(
                        ITurtleUpgrade.typeRegistry(),
                        "rtty_card",
                        () -> UpgradeType.simpleWithCustomIngredient(RttyTurtleUpgrade::new));
        POCKET =
                Registrar.register(
                        IPocketUpgrade.typeRegistry(),
                        "rtty_card",
                        () -> UpgradeType.simpleWithCustomIngredient(RttyPocketUpgrade::new));
    }
}
