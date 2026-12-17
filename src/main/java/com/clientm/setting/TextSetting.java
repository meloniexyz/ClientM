package com.clientm.setting;

/** A text that is saved with the other settings. It is not shown by itself. */
public class TextSetting extends Setting {

    public String value;

    public TextSetting(String id, String name, String value) {
        super(id, name);
        this.value = value;
    }
}
