package xyz.kaijiieow.onlinerewards;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;

public class PlayerListener implements Listener {

    private final OnlineRewards plugin;

    public PlayerListener(OnlineRewards plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        
        // (v2.5) โหลดข้อมูลผู้เล่นทั้งหมด (เวลา + ประวัติการรับ)
        // เมธอดนี้จะสร้างข้อมูลใหม่ใน memory อัตโนมัติถ้าเป็นผู้เล่นใหม่
        plugin.loadPlayerData(player.getUniqueId());
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        // (v2.5) บันทึกข้อมูลผู้เล่นทั้งหมด (เวลา + ประวัติการรับ)
        // และลบข้อมูลออกจาก Memory (true)
        plugin.savePlayerData(uuid, true);
    }
}