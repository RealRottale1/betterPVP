package com.betterpvp.soulenergy;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class Clan {
    public enum Role { CHIEF, COCHIEF, MEMBER }
    public record Request(String clan, long time) { }

    public final String name;
    public final Map<UUID, Role> members = new LinkedHashMap<>();

    Clan(String name) { this.name = name; }

    public boolean isLeader(UUID id) {
        Role r = members.get(id);
        return r == Role.CHIEF || r == Role.COCHIEF;
    }
}
