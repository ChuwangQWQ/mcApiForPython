package com.pycraft.client.input;

public final class RotationController {
    public static final RotationController INSTANCE = new RotationController();

    private volatile boolean active;

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    private RotationController() {
    }
}
