package me.neorax.survival;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;

public class NeoraxSurvival extends JavaPlugin implements Listener, CommandExecutor {

    private final Map<String, Location> claims = new HashMap<>();
    private final Map<String, Set<UUID>> claimMembers = new HashMap<>();
    private final Map<UUID, String> playerClaimId = new HashMap<>();

    private final Map<UUID, Map<String, Location>> homes = new HashMap<>();
    private final Map<UUID, UUID> tpaRequests = new HashMap<>();
    private final Map<UUID, Double> money = new HashMap<>();
    private final Map<UUID, String> jobs = new HashMap<>();
    private final Map<String, Location> warps = new HashMap<>();
    private final Set<UUID> pvpDisabled = new HashSet<>();
    private final Map<UUID, Long> kitCooldown = new HashMap<>();
    private Location spawnLoc;

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        String[] cmds = {
            "dzialka", "sethome", "home", "delhome", "tpa", "tpaccept", "tpdeny",
            "kasa", "przelej", "eco", "sklep", "skup", "praca", "rtp",
            "spawn", "setspawn", "warp", "setwarp", "pvp", "kit",
            "ec", "craft", "kosz", "pomoc"
        };
        for (String c : cmds) {
            if (getCommand(c) != null) getCommand(c).setExecutor(this);
        }
        getLogger().info("NeoraxSurvival v1.2.0 zostal uruchomiony!");
    }

    private String msg(String text) {
        return ChatColor.translateAlternateColorCodes('&', "&8[&2&lSURVIVAL&8] " + text);
    }

    private double getBal(UUID u) {
        return money.getOrDefault(u, 100.0);
    }

    private void addBal(UUID u, double amount) {
        money.put(u, getBal(u) + amount);
    }

    private boolean takeBal(UUID u, double amount) {
        if (getBal(u) < amount) return false;
        money.put(u, getBal(u) - amount);
        return true;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        String name = cmd.getName().toLowerCase();
        UUID u = p.getUniqueId();

        switch (name) {
            case "dzialka" -> {
                if (args.length == 0) {
                    p.sendMessage(msg("&7Komendy: &a/dzialka blok&7, &adodaj <nick>&7, &awyrzuc <nick>&7, &adom&7, &ausun"));
                    return true;
                }
                switch (args[0].toLowerCase()) {
                    case "blok" -> {
                        if (!takeBal(u, 500)) {
                            p.sendMessage(msg("&cPotrzebujesz &e500$ &cna zakup bloku dzialki!"));
                            return true;
                        }
                        ItemStack sponge = new ItemStack(Material.SPONGE);
                        ItemMeta im = sponge.getItemMeta();
                        im.setDisplayName(ChatColor.translateAlternateColorCodes('&', "&2&lBLOK DZIALKI (51x51)"));
                        im.setLore(List.of(ChatColor.GRAY + "Postaw na ziemi, aby zalozyc dzialke!"));
                        sponge.setItemMeta(im);
                        p.getInventory().addItem(sponge);
                        p.sendMessage(msg("&aKupiles Blok Dzialki za &e500$&a!"));
                    }
                    case "dodaj" -> {
                        String cid = playerClaimId.get(u);
                        if (cid == null) { p.sendMessage(msg("&cNie posiadasz wlasnej dzialki!")); return true; }
                        if (args.length < 2) { p.sendMessage(msg("&cPodaj nick gracza!")); return true; }
                        Player target = Bukkit.getPlayer(args[1]);
                        if (target == null) { p.sendMessage(msg("&cGracz jest offline!")); return true; }
                        claimMembers.computeIfAbsent(cid, k -> new HashSet<>()).add(target.getUniqueId());
                        p.sendMessage(msg("&aDodano gracza &e" + target.getName() + " &ado Twojej dzialki!"));
                    }
                    case "wyrzuc" -> {
                        String cid = playerClaimId.get(u);
                        if (cid == null) { p.sendMessage(msg("&cNie posiadasz wlasnej dzialki!")); return true; }
                        if (args.length < 2) { p.sendMessage(msg("&cPodaj nick gracza!")); return true; }
                        OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
                        if (claimMembers.containsKey(cid)) claimMembers.get(cid).remove(target.getUniqueId());
                        p.sendMessage(msg("&cWyrzucono gracza &e" + args[1] + " &cz dzialki!"));
                    }
                    case "dom" -> {
                        String cid = playerClaimId.get(u);
                        if (cid == null || !claims.containsKey(cid)) { p.sendMessage(msg("&cNie masz dzialki!")); return true; }
                        p.teleport(claims.get(cid).clone().add(0.5, 1, 0.5));
                        p.sendMessage(msg("&aPrzeteleportowano na Twoja dzialke!"));
                    }
                    case "usun" -> {
                        String cid = playerClaimId.remove(u);
                        if (cid == null) { p.sendMessage(msg("&cNie masz dzialki!")); return true; }
                        Location loc = claims.remove(cid);
                        if (loc != null) loc.getBlock().setType(Material.AIR);
                        claimMembers.remove(cid);
                        p.sendMessage(msg("&cTwoja dzialka zostala usunieta!"));
                    }
                }
            }
            case "sethome" -> {
                String hName = args.length > 0 ? args[0].toLowerCase() : "dom";
                Map<String, Location> pHomes = homes.computeIfAbsent(u, k -> new HashMap<>());
                int limit = p.hasPermission("neorax.sponsor") ? 5 : (p.hasPermission("neorax.vip") ? 3 : 1);
                if (!pHomes.containsKey(hName) && pHomes.size() >= limit) {
                    p.sendMessage(msg("&cOsiagnales limit domow (&e" + limit + "&c)!"));
                    return true;
                }
                pHomes.put(hName, p.getLocation());
                p.sendMessage(msg("&aUstawiono dom &e" + hName + "&a!"));
            }
            case "home" -> {
                String hName = args.length > 0 ? args[0].toLowerCase() : "dom";
                Map<String, Location> pHomes = homes.get(u);
                if (pHomes == null || !pHomes.containsKey(hName)) {
                    p.sendMessage(msg("&cNie masz domu o nazwie &e" + hName + "&c!"));
                    return true;
                }
                p.teleport(pHomes.get(hName));
                p.sendMessage(msg("&aPrzeteleportowano do domu &e" + hName + "&a!"));
            }
            case "delhome" -> {
                String hName = args.length > 0 ? args[0].toLowerCase() : "dom";
                if (homes.containsKey(u) && homes.get(u).remove(hName) != null) {
                    p.sendMessage(msg("&cUsunieto dom &e" + hName + "&c!"));
                } else {
                    p.sendMessage(msg("&cNie znaleziono takiego domu!"));
                }
            }
            case "tpa" -> {
                if (args.length < 1) { p.sendMessage(msg("&cUzycie: /tpa <nick>")); return true; }
                Player target = Bukkit.getPlayer(args[0]);
                if (target == null || target.equals(p)) { p.sendMessage(msg("&cNieprawidlowy gracz!")); return true; }
                tpaRequests.put(target.getUniqueId(), u);
                p.sendMessage(msg("&aWyslano prosbe o teleportacje do &e" + target.getName() + "&a!"));
                target.sendMessage(msg("&e" + p.getName() + " &7chce sie do Ciebie przeteleportowac. Wpisz &a/tpaccept &7lub &c/tpdeny&7!"));
            }
            case "tpaccept" -> {
                UUID req = tpaRequests.remove(u);
                if (req == null || Bukkit.getPlayer(req) == null) { p.sendMessage(msg("&cBrak aktywnej prosby o teleportacje!")); return true; }
                Player requester = Bukkit.getPlayer(req);
                requester.teleport(p.getLocation());
                requester.sendMessage(msg("&aPrzeteleportowano do &e" + p.getName() + "&a!"));
                p.sendMessage(msg("&aZaakceptowales teleportacje gracza &e" + requester.getName() + "&a!"));
            }
            case "tpdeny" -> {
                UUID req = tpaRequests.remove(u);
                if (req != null) p.sendMessage(msg("&cOdrzucono prosbe o teleportacje."));
                else p.sendMessage(msg("&cBrak aktywnej prosby."));
            }
            case "kasa" -> {
                p.sendMessage(msg("&7Twoj stan konta: &a&l" + String.format("%.2f", getBal(u)) + "$"));
            }
            case "przelej" -> {
                if (args.length < 2) { p.sendMessage(msg("&cUzycie: /przelej <nick> <kwota>")); return true; }
                Player target = Bukkit.getPlayer(args[0]);
                if (target == null) { p.sendMessage(msg("&cGracz jest offline!")); return true; }
                try {
                    double amt = Double.parseDouble(args[1]);
                    if (amt <= 0 || !takeBal(u, amt)) { p.sendMessage(msg("&cNie masz wystarczajaco pieniedzy!")); return true; }
                    addBal(target.getUniqueId(), amt);
                    p.sendMessage(msg("&aPrzelales &e" + amt + "$ &agraczowi &e" + target.getName() + "&a!"));
