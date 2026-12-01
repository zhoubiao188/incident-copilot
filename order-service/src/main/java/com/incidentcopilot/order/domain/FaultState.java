package com.incidentcopilot.order.domain;

import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicReference;

/**
 * 演示用的故障开关。真实项目里它对应配置中心或混沌工程平台。
 */
@Component
public class FaultState {

    public enum Mode {
        NORMAL,
        PAYMENT_TIMEOUT
    }

    private final AtomicReference<Mode> mode = new AtomicReference<>(Mode.NORMAL);

    public Mode mode() {
        return mode.get();
    }

    public void set(Mode mode) {
        this.mode.set(mode);
    }

    public void set(String value) {
        try {
            set(Mode.valueOf(value.trim().toUpperCase()));
        } catch (Exception e) {
            throw new IllegalArgumentException("unknown fault mode: " + value + ", allowed: NORMAL, PAYMENT_TIMEOUT");
        }
    }
}
