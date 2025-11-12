package xyz.kaijiieow.onlinerewards;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.UUID;

public class RewardTask extends BukkitRunnable {

    private final OnlineRewards plugin;

    public RewardTask(OnlineRewards plugin) {
        this.plugin = plugin;
    }

    @Override
    public void run() {
        // ใช้ .keySet() ตรงๆ ไม่ปลอดภัยถ้า Map ถูกแก้ไขระหว่างวนลูป
        // เราจึงต้อง copy key set ออกมาก่อน
        for (UUID playerId : new java.util.HashSet<>(plugin.playerTimeMap.keySet())) {
            
            // ตรวจสอบว่าผู้เล่นยังอยู่ใน Map (อาจจะเพิ่งออกเกมไป)
            if (!plugin.playerTimeMap.containsKey(playerId)) continue;

            int newTime = plugin.playerTimeMap.get(playerId) + 1;
            Player player = Bukkit.getPlayer(playerId);

            // ตรวจสอบว่าผู้เล่นยังออนไลน์อยู่จริง
            if (player == null || !player.isOnline()) {
                // ถ้าไม่เจอ (อาจจะหลุด) ให้บันทึกข้อมูลก่อนลบ
                plugin.savePlayerData(playerId, true);
                continue; 
            }

            for (RewardBox box : plugin.rewardBoxes) {
                int intervalSeconds = box.getIntervalSeconds();
                if (intervalSeconds <= 0) continue;
                
                // 1. ตรวจสอบว่าเวลาครบ (หารลงตัว)
                if (newTime > 0 && newTime % intervalSeconds == 0) {
                    
                    // 2. (v2.5/v2.6) ตรวจสอบ Cooldown/Limit
                    if (plugin.canClaimReward(playerId, box)) {
                        // ถ้าผ่าน -> แจกของ
                        plugin.giveRewardBox(player, box);
                    }
                    // ถ้าไม่ผ่าน (else) ก็ไม่ต้องทำอะไร (ข้ามไป)
                }
            }
            
            // อัปเดตเวลาสะสมของผู้เล่นใน Map
            plugin.playerTimeMap.put(playerId, newTime);
        }
    }
}