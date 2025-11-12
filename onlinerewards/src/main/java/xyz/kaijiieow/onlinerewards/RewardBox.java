package xyz.kaijiieow.onlinerewards;

import org.bukkit.configuration.ConfigurationSection;
import java.util.List;
import java.util.Map;

public class RewardBox {

    private final String id;
    private final int intervalSeconds;
    private final int limitAmount; // (v2.6)
    private final long limitWindowHours; // (v2.6)
    private final String message;
    private final List<Map<?, ?>> actions;

    public RewardBox(String id, ConfigurationSection config) {
        this.id = id;
        this.intervalSeconds = config.getInt("interval-minutes", 0) * 60;
        this.limitAmount = config.getInt("limit-amount", 0); // (v2.6)
        this.limitWindowHours = config.getLong("limit-window-hours", 0); // (v2.6)
        this.message = config.getString("message", "&aคุณได้รับรางวัล!");
        this.actions = config.getMapList("actions");
    }

    public String getId() { return id; }
    public int getIntervalSeconds() { return intervalSeconds; }
    public int getLimitAmount() { return limitAmount; } // (v2.6)
    public long getLimitWindowHours() { return limitWindowHours; } // (v2.6)
    public String getMessage() { return message; }
    public List<Map<?, ?>> getActions() { return actions; }
}