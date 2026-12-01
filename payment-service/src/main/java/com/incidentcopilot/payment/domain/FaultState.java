package com.incidentcopilot.payment.domain;

import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicReference;

@Component
public class FaultState {

    public enum Mode {
        NORMAL,
        SLOW,
        ERROR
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
            throw new IllegalArgumentException("unknown fault mode: " + value + ", allowed: NORMAL, SLOW, ERROR");
        }
    }
}
