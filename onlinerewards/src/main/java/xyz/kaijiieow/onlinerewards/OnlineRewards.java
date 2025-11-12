package xyz.kaijiieow.onlinerewards;

import net.milkbowl.vault.economy.Economy;
// (ลบ) import org.black_ixx.playerpoints.PlayerPoints;
// (ลบ) import org.black_ixx.playerpoints.PlayerPointsAPI;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
// (ลบ) import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
// (ใหม่) เพิ่ม Imports ของ CoinsEngine
import su.nightexpress.coinsengine.api.CoinsEngineAPI;
import su.nightexpress.coinsengine.api.currency.Currency;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public class OnlineRewards extends JavaPlugin {

    public final HashMap<UUID, Integer> playerTimeMap = new HashMap<>();
    public final HashMap<UUID, Map<String, List<Long>>> playerClaimMap = new HashMap<>();
    public final List<RewardBox> rewardBoxes = new ArrayList<>();

    // API connections
    private Economy vaultEcon = null;
    // (ลบ) private PlayerPointsAPI playerPointsApi = null;
    // (ใหม่) เพิ่มตัวแปรสำหรับเช็ค CoinsEngine
    private boolean coinsEngineApiAvailable = false;
    
    // Config values
    private boolean logEnabled;
    private String logFilename;
    private boolean discordEnabled;
    private String discordWebhookUrl;
    private String discordUsername;
    private String discordAvatarUrl;
    private String discordEmbedTitle;
    private int discordEmbedColor;
    private String discordEmbedFooter;
    private String discordFieldPlayer;
    private String discordFieldReward;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadConfigSettings(); 
        setupEconomy(); // เชื่อมต่อ Vault
        // (ลบ) setupPlayerPoints(); 
        setupCoinsEngine(); // (ใหม่) เชื่อมต่อ CoinsEngine API
        
        getServer().getPluginManager().registerEvents(new PlayerListener(this), this);
        new RewardTask(this).runTaskTimer(this, 20L, 20L); 

        long saveIntervalTicks = 20L * 60 * 5; 
        new SaveTask(this).runTaskTimerAsynchronously(this, saveIntervalTicks, saveIntervalTicks);

        for (Player player : Bukkit.getOnlinePlayers()) {
            loadPlayerData(player.getUniqueId());
        }

        getLogger().info("OnlineRewards v2.7 (CoinsEngine API) has been enabled!");
    }

    @Override
    public void onDisable() {
        getLogger().info("กำลังบันทึกข้อมูลผู้เล่นทั้งหมด...");
        for (UUID uuid : playerTimeMap.keySet()) {
            savePlayerData(uuid, false);
        }
        playerTimeMap.clear();
        playerClaimMap.clear();
        rewardBoxes.clear();
        getLogger().info("OnlineRewards has been disabled.");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("rw")) {
            if (!sender.hasPermission("onlinerewards.admin")) {
                sender.sendMessage(ChatColor.RED + "คุณไม่มีสิทธิ์ใช้คำสั่งนี้");
                return true;
            }
            if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
                this.reloadConfig(); 
                this.loadConfigSettings(); 
                sender.sendMessage(ChatColor.GREEN + "[OnlineRewards] " + ChatColor.AQUA + "รีโหลด Config เรียบร้อยแล้ว!");
                return true;
            }
            sender.sendMessage(ChatColor.RED + "ใช้คำสั่งผิด! " + ChatColor.YELLOW + "/rw reload");
            return true;
        }
        return false;
    }

    // (v2.6) เมธอดช่วยสำหรับลบ Timestamp ที่เก่าเกินหน้าต่างเวลา
    private List<Long> pruneTimestamps(List<Long> timestamps, long windowHours) {
        if (windowHours <= 0 || timestamps == null || timestamps.isEmpty()) {
            if(windowHours <= 0 && timestamps != null) {
                return timestamps;
            }
            return new ArrayList<>();
        }
        long windowMillis = windowHours * 60 * 60 * 1000L;
        long cutoffTimestamp = System.currentTimeMillis() - windowMillis;
        return timestamps.stream()
                         .filter(timestamp -> timestamp >= cutoffTimestamp)
                         .collect(Collectors.toList());
    }

    // (v2.6) โหลดข้อมูลผู้เล่น (เวลา + ประวัติการรับ)
    public void loadPlayerData(UUID uuid) {
        File dataFolder = new File(getDataFolder(), "playerdata");
        File playerFile = new File(dataFolder, uuid.toString() + ".yml");

        int time = 0;
        Map<String, List<Long>> claims = new HashMap<>();

        if (playerFile.exists()) {
            FileConfiguration playerData = YamlConfiguration.loadConfiguration(playerFile);
            time = playerData.getInt("totalOnlineTimeSeconds", 0);
            
            ConfigurationSection claimsSection = playerData.getConfigurationSection("reward-claims");
            if (claimsSection != null) {
                for (String boxId : claimsSection.getKeys(false)) {
                    List<Long> timestamps = claimsSection.getLongList(boxId);
                    RewardBox box = rewardBoxes.stream().filter(b -> b.getId().equals(boxId)).findFirst().orElse(null);
                    long windowHours = (box != null) ? box.getLimitWindowHours() : 0;
                    List<Long> validTimestamps = pruneTimestamps(timestamps, windowHours);
                    
                    if (!validTimestamps.isEmpty()) {
                        claims.put(boxId, validTimestamps);
                    }
                }
            }
        }
        playerTimeMap.put(uuid, time);
        playerClaimMap.put(uuid, claims);
    }

    // (v2.6) บันทึกข้อมูลผู้เล่น (เวลา + ประวัติการรับ)
    public synchronized void savePlayerData(UUID uuid, boolean removeFromMemory) {
        if (!playerTimeMap.containsKey(uuid)) return;
        int time = playerTimeMap.get(uuid);
        Map<String, List<Long>> claims = playerClaimMap.getOrDefault(uuid, new HashMap<>());

        try {
            File dataFolder = new File(getDataFolder(), "playerdata");
            if (!dataFolder.exists()) dataFolder.mkdirs();
            File playerFile = new File(dataFolder, uuid.toString() + ".yml");
            FileConfiguration playerData = YamlConfiguration.loadConfiguration(playerFile);

            playerData.set("totalOnlineTimeSeconds", time);
            playerData.set("reward-claims", null); 
            
            if (!claims.isEmpty()) {
                ConfigurationSection claimsSection = playerData.createSection("reward-claims");
                for (Map.Entry<String, List<Long>> entry : claims.entrySet()) {
                    RewardBox box = rewardBoxes.stream().filter(b -> b.getId().equals(entry.getKey())).findFirst().orElse(null);
                    long windowHours = (box != null) ? box.getLimitWindowHours() : 0;
                    List<Long> validTimestamps = pruneTimestamps(entry.getValue(), windowHours);
                    
                    if (!validTimestamps.isEmpty()) {
                        claimsSection.set(entry.getKey(), validTimestamps);
                    }
                }
            }
            playerData.save(playerFile);
        } catch (IOException e) {
            getLogger().warning("ไม่สามารถบันทึกข้อมูลสำหรับ " + uuid + ": " + e.getMessage());
        }
        
        if (removeFromMemory) {
            playerTimeMap.remove(uuid);
            playerClaimMap.remove(uuid);
        }
    }

    // (v2.6) เช็คว่ารับรางวัลได้หรือยัง
    public boolean canClaimReward(UUID uuid, RewardBox box) {
        int limitAmount = box.getLimitAmount();
        if (limitAmount <= 0) return true;
        Map<String, List<Long>> playerClaims = playerClaimMap.getOrDefault(uuid, new HashMap<>());
        List<Long> timestamps = playerClaims.getOrDefault(box.getId(), new ArrayList<>());
        List<Long> validTimestamps = pruneTimestamps(timestamps, box.getLimitWindowHours());
        return validTimestamps.size() < limitAmount;
    }

    // (v2.6) บันทึกว่ารับรางวัลแล้ว
    private void recordRewardClaim(UUID uuid, RewardBox box) {
        if (box.getLimitAmount() <= 0) return;
        Map<String, List<Long>> playerClaims = playerClaimMap.getOrDefault(uuid, new HashMap<>());
        List<Long> timestamps = playerClaims.getOrDefault(box.getId(), new ArrayList<>());
        List<Long> validTimestamps = pruneTimestamps(timestamps, box.getLimitWindowHours());
        validTimestamps.add(System.currentTimeMillis());
        playerClaims.put(box.getId(), validTimestamps);
        playerClaimMap.put(uuid, playerClaims);
    }

    // (v2.3) โหลด Config
    public void loadConfigSettings() {
        rewardBoxes.clear();
        ConfigurationSection rewardsSection = getConfig().getConfigurationSection("rewards");
        if (rewardsSection == null) {
            getLogger().warning("ไม่พบ 'rewards' section ใน config.yml!");
            return;
        }
        for (String boxId : rewardsSection.getKeys(false)) {
            ConfigurationSection boxConfig = rewardsSection.getConfigurationSection(boxId);
            if (boxConfig != null) {
                RewardBox box = new RewardBox(boxId, boxConfig);
                rewardBoxes.add(box);
            }
        }
        getLogger().info("โหลดกล่องรางวัลทั้งหมด " + rewardBoxes.size() + " กล่องเรียบร้อย");

        logEnabled = getConfig().getBoolean("logging.enable-file-log", false);
        logFilename = getConfig().getString("logging.log-filename", "rewards_history.log");
        discordEnabled = getConfig().getBoolean("discord.enable", false);
        discordWebhookUrl = getConfig().getString("discord.webhook-url", "");
        discordUsername = getConfig().getString("discord.username", "เซิร์ฟเวอร์ MC");
        discordAvatarUrl = getConfig().getString("discord.avatar-url", "");
        discordEmbedTitle = getConfig().getString("discord.embed-title", "🎁 แจกรางวัลออนไลน์!");
        discordEmbedColor = getConfig().getInt("discord.embed-color", 3066993);
        discordEmbedFooter = getConfig().getString("discord.embed-footer-text", "OnlineRewards");
        discordFieldPlayer = getConfig().getString("discord.field-player-name", "ผู้เล่น");
        discordFieldReward = getConfig().getString("discord.field-reward-name", "กล่องรางวัล");
    }

    // (v2.7 อัปเดต) แจกของรางวัล
    public void giveRewardBox(Player player, RewardBox box) {
        if (player == null || !player.isOnline()) return;

        for (Map<?, ?> action : box.getActions()) {
            String type = (String) action.getOrDefault("type", "INVALID");

            switch (type.toUpperCase()) {
                case "MONEY":
                    if (vaultEcon != null) {
                        double amount = ((Number) action.getOrDefault("amount", 0.0)).doubleValue();
                        vaultEcon.depositPlayer(player, amount);
                    } else {
                        getLogger().warning("พยายามให้ MONEY, แต่ไม่พบ Vault!");
                    }
                    break;
                
                // (ใหม่) เพิ่ม Case สำหรับ COINSENGINE
                case "COINS":
                    if (coinsEngineApiAvailable) {
                        String currencyId = (String) action.getOrDefault("currency", "");
                        double amount = ((Number) action.getOrDefault("amount", 0.0)).doubleValue();
                        
                        if (currencyId.isEmpty()) {
                            getLogger().warning("ไม่ได้ระบุ 'currency:' ในกล่อง '" + box.getId() + "'");
                            continue; // ข้าม action นี้
                        }
                        
                        // ตรวจสอบว่าสกุลเงินมีอยู่จริง (ตาม API ที่คุณให้มา)
                        Currency currency = CoinsEngineAPI.getCurrency(currencyId);
                        if (currency == null) {
                             getLogger().warning("ไม่พบสกุลเงิน '" + currencyId + "' ใน CoinsEngine (ในกล่อง '" + box.getId() + "')");
                             continue; // ข้าม action นี้
                        }

                        // เพิ่มเงิน (ตาม API ที่คุณให้มา)
                        CoinsEngineAPI.addBalance(player.getUniqueId(), currency, amount);
                    } else {
                        getLogger().warning("พยายามให้ COINS, แต่ไม่พบ CoinsEngine!");
                    }
                    break;

                // (ลบ) ลบ Case "POINTS"
                // case "POINTS": ...

                case "COMMAND":
                    String command = (String) action.getOrDefault("command", "");
                    if (!command.isEmpty()) {
                        String formattedCommand = command.replace("%player%", player.getName());
                        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), formattedCommand);
                    }
                    break;
                default:
                    getLogger().warning("ไม่รู้จักประเภท action '" + type + "' ในกล่อง '" + box.getId() + "'.");
                    break;
            }
        }

        String message = ChatColor.translateAlternateColorCodes('&', box.getMessage());
        player.sendMessage(message);

        recordRewardClaim(player.getUniqueId(), box);
        handlePostRewardActions(player, box);
    }
    
    // (v2.3) จัดการ Log
    private void handlePostRewardActions(Player player, RewardBox box) {
        if (logEnabled) {
            logRewardToFile(player.getName(), box.getId());
        }
        if (discordEnabled && discordWebhookUrl != null && !discordWebhookUrl.isEmpty()) {
            Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
                DiscordWebhook.sendEmbed(
                        discordWebhookUrl, discordUsername, discordAvatarUrl,
                        discordEmbedTitle, discordEmbedColor, discordEmbedFooter,
                        discordFieldPlayer, player.getName(),
                        discordFieldReward, box.getId()
                );
            });
        }
    }

    // (v2.3) บันทึก Log
    private void logRewardToFile(String playerName, String boxId) {
        File logFile = new File(getDataFolder(), logFilename);
        if (!logFile.exists()) {
            try { logFile.createNewFile(); } catch (IOException e) { /* ... */ }
        }
        try (FileWriter fw = new FileWriter(logFile, true);
             BufferedWriter bw = new BufferedWriter(fw);
             PrintWriter pw = new PrintWriter(bw)) {
            String timestamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
            pw.println(String.format("[%s] ผู้เล่น: %s, ได้รับกล่อง: %s", timestamp, playerName, boxId));
        } catch (IOException e) {
            getLogger().warning("ไม่สามารถเขียน log: " + e.getMessage());
        }
    }

    // (v2.0) เชื่อมต่อ Vault
    private boolean setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) {
            getLogger().warning("ไม่พบ Vault! ระบบเงิน MONEY ถูกปิดใช้งาน");
            return false;
        }
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) {
            getLogger().warning("ไม่พบปลั๊กอินเศรษฐกิจ (เช่น CoinsEngine/EssentialsX)! ระบบเงิน MONEY ถูกปิดใช้งาน");
            return false;
        }
        vaultEcon = rsp.getProvider();
        return vaultEcon != null;
    }

    // (ใหม่) เชื่อมต่อ CoinsEngine API
    private void setupCoinsEngine() {
        if (getServer().getPluginManager().getPlugin("CoinsEngine") != null) {
            try {
                // แค่ลองเรียก API ง่ายๆ เพื่อเช็คว่ามันทำงานได้
                CoinsEngineAPI.getCurrencyManager(); 
                coinsEngineApiAvailable = true;
                getLogger().info("เชื่อมต่อกับ CoinsEngine API โดยตรงเรียบร้อย!");
            } catch (NoClassDefFoundError e) {
                // เกิดขึ้นได้ถ้าเวอร์ชันไม่ตรง
                getLogger().severe("ไม่สามารถเชื่อมต่อ CoinsEngine API! (อาจจะเวอร์ชันไม่ตรง)");
                coinsEngineApiAvailable = false;
            }
        } else {
            coinsEngineApiAvailable = false;
            getLogger().info("ไม่พบ CoinsEngine, ระบบ 'COINS' ถูกปิดใช้งาน (ใช้ได้แค่ 'MONEY' ผ่าน Vault)");
        }
    }

    // (ลบ) ลบเมธอด setupPlayerPoints()
}