package com.sortbot.state;

import java.util.Locale;
import java.util.Optional;

public enum ChestCategory {
    TOOLS("tools"),
    BLOCKS("blocks"),
    FOOD("food"),
    VALUABLES("valuables"),
    COMBAT("combat"),
    MISC("misc");

    private final String id;

    ChestCategory(String id) {
        this.id = id;
    }

    public String getId() {
        return id;
    }

    public static Optional<ChestCategory> fromString(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        for (ChestCategory category : values()) {
            if (category.id.equals(normalized)) {
                return Optional.of(category);
            }
        }
        return Optional.empty();
    }

    public static String validList() {
        return "tools, blocks, food, valuables, combat, misc";
    }
}
