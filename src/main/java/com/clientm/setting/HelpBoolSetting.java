package com.clientm.setting;

/** A switch with an "i" in a circle after its name; hovering over that shows what the switch does. */
public class HelpBoolSetting extends BoolSetting {

    public final String help;

    public HelpBoolSetting(String id, String name, boolean value, String help) {
        super(id, name, value);
        this.help = help;
    }
}
