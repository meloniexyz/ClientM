package com.clientm.setting;

import java.util.function.Supplier;

/** A read-only line in a settings list. It holds no value and is not saved. */
public class InfoSetting extends Setting {

    public final Supplier<String> text;

    public InfoSetting(String id, String name, Supplier<String> text) {
        super(id, name);
        this.text = text;
    }
}
