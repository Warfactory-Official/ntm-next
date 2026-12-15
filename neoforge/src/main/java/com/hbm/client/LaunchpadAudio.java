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

package com.hbm.client;

import com.hbm.sound.AudioSystem;
import com.hbm.sound.SoundHandle;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

final class LaunchpadAudio {

    private LaunchpadAudio() {}

    static boolean update(
            SoundHandle[] loops,
            int index,
            boolean running,
            SoundEvent event,
            double x,
            double y,
            double z,
            float volume,
            float range,
            float pitch,
            int keepAlive) {
        SoundHandle loop = loops[index];
        if (!running) {
            if (loop == null) return false;
            loop.stop();
            loops[index] = null;
            return true;
        }
        if (loop == null || !loop.isPlaying()) {
            if (loop != null) loop.stop();
            loop =
                    AudioSystem.getLoopedSound(
                            event,
                            SoundSource.BLOCKS,
                            (float) x,
                            (float) y,
                            (float) z,
                            volume,
                            range,
                            pitch,
                            keepAlive);
            loops[index] = loop;
            loop.start();
        }
        loop.moveTo((float) x, (float) y, (float) z);
        loop.refresh();
        return false;
    }
}
