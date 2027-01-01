package com.clientm.setting;

import java.util.function.BooleanSupplier;

/** One of several entries of which exactly one is in use: a name and a button that picks it. It is not saved itself. */
public class PickSetting extends ActionSetting {

    private final BooleanSupplier picked;

    public PickSetting(String name, BooleanSupplier picked, Runnable pick) {
        super("", name, "Use", pick);
        this.picked = picked;
    }

    public boolean picked() {
        return picked.getAsBoolean();
    }
}
