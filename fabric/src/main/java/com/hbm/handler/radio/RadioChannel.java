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

package com.hbm.handler.radio;

import org.jspecify.annotations.Nullable;

public final class RadioChannel {

    private volatile @Nullable Snapshot current;

    RadioChannel() {}

    public long stamp() {
        return current.stamp();
    }

    public RadioSignal signal() {
        return current.signal();
    }

    public String text() {
        return current.text();
    }

    public Snapshot snapshot() {
        return current;
    }

    boolean readable() {
        return current != null;
    }

    void publish(long stamp, RadioSignal signal) {
        current = new Snapshot(stamp, signal);
    }

    public static final class Snapshot {
        private final long stamp;
        private final RadioSignal signal;
        private @Nullable String text;

        private Snapshot(long stamp, RadioSignal signal) {
            this.stamp = stamp;
            this.signal = signal;
        }

        public long stamp() {
            return stamp;
        }

        public RadioSignal signal() {
            return signal;
        }

        public String text() {
            var rendered = text;
            if (rendered == null) text = rendered = signal.text();
            return rendered;
        }
    }
}
