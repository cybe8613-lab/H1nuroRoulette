package ru.h1nuroroulette;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public final class H1nuroRoulette extends JavaPlugin implements TabExecutor {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();

    private final Random random = new Random();
    private BukkitTask task;
    private boolean running = false;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        var cmd = getCommand("droulette");
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }
        getLogger().info("H1nuroRoulette включен.");
    }

    @Override
    public void onDisable() {
        if (task != null) task.cancel();
    }

    // ---------------- Команды ----------------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("h1nuroroulette.admin")) {
            sender.sendMessage(Component.text("§cНет прав."));
            return true;
        }
        if (args.length == 0) {
            sender.sendMessage(Component.text("§e/" + label + " start [донат] §7| §e/" + label + " stop §7| §e/" + label + " reload"));
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "start" -> {
                if (running) {
                    sender.sendMessage(Component.text("§cРулетка уже идёт!"));
                    return true;
                }
                ConfigurationSection donates = getConfig().getConfigurationSection("donates");
                if (donates == null || donates.getKeys(false).isEmpty()) {
                    sender.sendMessage(Component.text("§cВ config.yml нет донатов."));
                    return true;
                }
                String key;
                if (args.length >= 2 && !args[1].equalsIgnoreCase("random")) {
                    key = args[1].toLowerCase(Locale.ROOT);
                    if (!donates.contains(key)) {
                        sender.sendMessage(Component.text("§cТакого доната нет: " + key));
                        return true;
                    }
                } else {
                    List<String> keys = new ArrayList<>(donates.getKeys(false));
                    key = keys.get(random.nextInt(keys.size()));
                }
                if (Bukkit.getOnlinePlayers().isEmpty()) {
                    sender.sendMessage(Component.text("§cНа сервере нет игроков."));
                    return true;
                }
                startRoulette(key);
            }
            case "stop" -> {
                if (task != null) task.cancel();
                running = false;
                sender.sendMessage(Component.text("§aРулетка остановлена."));
            }
            case "reload" -> {
                reloadConfig();
                sender.sendMessage(Component.text("§aКонфиг перезагружен."));
            }
            default -> sender.sendMessage(Component.text("§cНеизвестная подкоманда."));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission("h1nuroroulette.admin")) return out;
        if (args.length == 1) {
            for (String s : List.of("start", "stop", "reload")) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("start")) {
            out.add("random");
            ConfigurationSection donates = getConfig().getConfigurationSection("donates");
            if (donates != null) out.addAll(donates.getKeys(false));
            out.removeIf(s -> !s.startsWith(args[1].toLowerCase(Locale.ROOT)));
        }
        return out;
    }

    // ---------------- Рулетка ----------------

    private void startRoulette(String donateKey) {
        running = true;
        int total = Math.max(10, getConfig().getInt("spin.steps", 35));
        spin(0, total, donateKey);
    }

    private void spin(int step, int total, String donateKey) {
        if (!running) return;

        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        if (online.isEmpty()) {
            running = false;
            return;
        }

        ConfigurationSection d = getConfig().getConfigurationSection("donates." + donateKey);
        String donateName = d != null ? d.getString("name", donateKey) : donateKey;
        String group = d != null ? d.getString("group", donateKey) : donateKey;

        Component titleMain = LEGACY.deserialize(getConfig().getString("title", "&6&lРУЛЕТКА НА ДОНАТ") + " " + donateName);
        Player shown = online.get(random.nextInt(online.size()));
        boolean last = step >= total;

        if (!last) {
            int delay = 2 + (step * step) / 120;
            Title title = Title.title(
                    titleMain,
                    LEGACY.deserialize("&e" + shown.getName()),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(delay * 50L + 500), Duration.ZERO)
            );
            for (Player p : online) {
                p.showTitle(title);
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.0f);
            }
            task = Bukkit.getScheduler().runTaskLater(this, () -> spin(step + 1, total, donateKey), delay);
        } else {
            // Финал: победитель
            Title title = Title.title(
                    titleMain,
                    LEGACY.deserialize("&a&l" + shown.getName()),
                    Title.Times.times(Duration.ZERO, Duration.ofSeconds(5), Duration.ofSeconds(1))
            );
            for (Player p : online) {
                p.showTitle(title);
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);
            }

            String msg = getConfig().getString("broadcast", "&6[Рулетка] &fПобедитель: &e{player} &f- донат {donate}&f!")
                    .replace("{player}", shown.getName())
                    .replace("{donate}", donateName);
            Bukkit.broadcast(LEGACY.deserialize(msg));

            String command = getConfig().getString("command", "lp user {player} parent add {group}")
                    .replace("{player}", shown.getName())
                    .replace("{group}", group);
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);

            running = false;
        }
    }
                  }
            
