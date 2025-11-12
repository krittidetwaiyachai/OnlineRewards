package xyz.kaijiieow.onlinerewards;

import org.bukkit.scheduler.BukkitRunnable;
import java.util.Map;
import java.util.UUID;

/**
 * Task นี้ทำงานแบบ Asynchronously (ไม่หน่วงเซิร์ฟเวอร์)
 * เพื่อบันทึกเวลาของผู้เล่นที่ออนไลน์ทุกคนลงไฟล์เป็นระยะๆ
 * ป้องกันข้อมูลเวลาหายหากเซิร์ฟเวอร์แครช
 */
public class SaveTask extends BukkitRunnable {

    private final OnlineRewards plugin;

    public SaveTask(OnlineRewards plugin) {
        this.plugin = plugin;
    }

    @Override
    public void run() {
        // เรา copy 'keySet' ของผู้เล่นที่ออนไลน์อยู่
        for (UUID uuid : new java.util.HashSet<>(plugin.playerTimeMap.keySet())) {
            
            // (v2.5) บันทึกข้อมูลผู้เล่น (เวลา + ประวัติการรับ)
            // โดยไม่ลบออกจาก memory (false)
            plugin.savePlayerData(uuid, false);
        }
    }
}