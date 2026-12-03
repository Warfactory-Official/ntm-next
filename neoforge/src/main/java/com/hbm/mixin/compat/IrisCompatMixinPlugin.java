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

package com.hbm.mixin.compat;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class IrisCompatMixinPlugin implements IMixinConfigPlugin {
    private static final boolean IRIS =
            IrisCompatMixinPlugin.class
                            .getClassLoader()
                            .getResource("net/irisshaders/iris/Iris.class")
                    != null;
    private static final boolean EXPERIMENTAL =
            IrisCompatMixinPlugin.class
                            .getClassLoader()
                            .getResource("net/irisshaders/iris/backend/RenderBackend.class")
                    != null;

    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
        if (mixin.startsWith("com.hbm.mixin.compat.iris.experimental.")) return EXPERIMENTAL;
        if (mixin.startsWith("com.hbm.mixin.compat.iris.stable.")) return IRIS && !EXPERIMENTAL;
        return IRIS;
    }

    @Override
    public void onLoad(String mixinPackage) {}

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> mine, Set<String> other) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String name, ClassNode node, String mixin, IMixinInfo info) {}

    @Override
    public void postApply(String name, ClassNode node, String mixin, IMixinInfo info) {}
}
