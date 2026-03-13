package saki4.skfireseries;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

public class SKFireSeries extends JavaPlugin implements Listener, CommandExecutor {

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
        if (getCommand("fire") != null) getCommand("fire").setExecutor(this);

        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new StreakExpansion(this).register();
        }

        // Обновление статусов раз в 5 минут
        new BukkitRunnable() {
            @Override
            public void run() {
                updateStatuses();
            }
        }.runTaskTimer(this, 20L, 6000L);
    }

    private void updateStatuses() {
        String today = LocalDate.now().toString();
        if (getConfig().getConfigurationSection("players") == null) return;
        for (String key : getConfig().getConfigurationSection("players").getKeys(false)) {
            if (!today.equals(getConfig().getString("players." + key + ".lastDate"))) {
                getConfig().set("players." + key + ".active", false);
            }
        }
        saveConfig();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        String uuid = player.getUniqueId().toString();
        String today = LocalDate.now().toString();

        // Сохраняем имя игрока в конфиг, чтобы топ всегда мог его прочитать
        getConfig().set("players." + uuid + ".name", player.getName());

        int streak = getConfig().getInt("players." + uuid + ".count", 0);
        String lastDateStr = getConfig().getString("players." + uuid + ".lastDate");

        if (lastDateStr == null) {
            save(player, 1, today, true);
            player.sendMessage(msg("messages.created"));
        } else {
            LocalDate lastDate = LocalDate.parse(lastDateStr);
            long days = ChronoUnit.DAYS.between(lastDate, LocalDate.now());

            if (days == 1) {
                streak++;
                save(player, streak, today, true);
                player.sendMessage(msg("messages.continued").replace("%streak%", String.valueOf(streak)));
                reward(player, streak);
            } else if (days > 1) {
                player.sendMessage(msg("messages.lost"));
                save(player, 1, today, true);
            } else if (days == 0) {
                getConfig().set("players." + uuid + ".active", true);
                saveConfig();
            }
        }
    }

    private void save(Player p, int c, String d, boolean a) {
        String path = "players." + p.getUniqueId().toString();
        getConfig().set(path + ".count", c);
        getConfig().set(path + ".lastDate", d);
        getConfig().set(path + ".active", a);
        getConfig().set(path + ".name", p.getName()); // Дублируем имя
        saveConfig();
    }

    private void reward(Player p, int s) {
        if (getConfig().contains("rewards." + s)) {
            String cmd = getConfig().getString("rewards." + s + ".command");
            String m = getConfig().getString("rewards." + s + ".message");
            if (cmd != null) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", p.getName()));
            if (m != null) p.sendMessage(m.replace("&", "§"));
        }
    }

    private String msg(String path) {
        return getConfig().getString(path, "").replace("&", "§");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0) return false;

        // Команда /fire set <player> <amount>
        if (args[0].equalsIgnoreCase("set") && sender.hasPermission("fire.admin")) {
            if (args.length < 3) {
                sender.sendMessage("§cИспользование: /fire set <игрок> <число>");
                return true;
            }
            OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
            int amount;
            try { amount = Integer.parseInt(args[2]); } catch (NumberFormatException e) { return true; }

            String uuid = target.getUniqueId().toString();
            getConfig().set("players." + uuid + ".count", amount);
            getConfig().set("players." + uuid + ".lastDate", LocalDate.now().toString());
            getConfig().set("players." + uuid + ".active", true);
            if (target.getName() != null) getConfig().set("players." + uuid + ".name", target.getName());
            saveConfig();
            sender.sendMessage("§aИгроку " + args[1] + " установлено значение: " + amount);
            return true;
        }

        if (args[0].equalsIgnoreCase("resetall") && sender.hasPermission("fire.admin")) {
            getConfig().set("players", null);
            saveConfig();
            sender.sendMessage(msg("messages.reset-all"));
            return true;
        }

        if (args[0].equalsIgnoreCase("info")) {
            Player t = (args.length > 1) ? Bukkit.getPlayer(args[1]) : (sender instanceof Player ? (Player) sender : null);
            if (t == null) { sender.sendMessage("§fИгрок не найден."); return true; }
            int count = getConfig().getInt("players." + t.getUniqueId() + ".count", 0);
            boolean active = getConfig().getBoolean("players." + t.getUniqueId() + ".active", false);
            sender.sendMessage("§fИгрок: §f" + t.getName() + (active ? " §6🔥" : " §7🔥") + " §f" + count);
            return true;
        }
        return true;
    }

    public class StreakExpansion extends PlaceholderExpansion {
        private final SKFireSeries plugin;
        public StreakExpansion(SKFireSeries plugin) { this.plugin = plugin; }

        @Override public String getIdentifier() { return "strik"; }
        @Override public String getAuthor() { return "saki4"; }
        @Override public String getVersion() { return "1.2"; }
        @Override public boolean persist() { return true; }

        @Override
        public String onRequest(OfflinePlayer p, String params) {
            if (p == null) return "";

            if (params.isEmpty()) {
                return String.valueOf(plugin.getConfig().getInt("players." + p.getUniqueId() + ".count", 0));
            }
            if (params.equalsIgnoreCase("status")) {
                int count = plugin.getConfig().getInt("players." + p.getUniqueId() + ".count", 0);
                boolean active = plugin.getConfig().getBoolean("players." + p.getUniqueId() + ".active", false);
                return (active ? "§6🔥" : "§7🔥") + " §f" + count;
            }
            if (params.startsWith("top")) {
                try { return getTop(Integer.parseInt(params.replace("top", "")) - 1, false); } catch (Exception e) { return "0"; }
            }
            if (params.startsWith("name_strik_")) {
                try { return getTop(Integer.parseInt(params.replace("name_strik_", "")) - 1, true); } catch (Exception e) { return "---"; }
            }
            return null;
        }

        private String getTop(int index, boolean name) {
            if (plugin.getConfig().getConfigurationSection("players") == null) return name ? "---" : "0";

            Map<String, Integer> map = new HashMap<>();
            for (String uuidKey : plugin.getConfig().getConfigurationSection("players").getKeys(false)) {
                // Берем ник прямо из конфига (мы его сохраняем при входе)
                String savedName = plugin.getConfig().getString("players." + uuidKey + ".name");
                if (savedName == null) {
                    OfflinePlayer op = Bukkit.getOfflinePlayer(UUID.fromString(uuidKey));
                    savedName = op.getName() != null ? op.getName() : "Unknown";
                }
                map.put(savedName, plugin.getConfig().getInt("players." + uuidKey + ".count"));
            }

            List<Map.Entry<String, Integer>> list = map.entrySet().stream()
                    .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
                    .collect(Collectors.toList());

            if (index < 0 || index >= list.size()) return name ? "---" : "0";
            return name ? list.get(index).getKey() : String.valueOf(list.get(index).getValue());
        }
    }
}