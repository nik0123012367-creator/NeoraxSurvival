package me.neorax.survival;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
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

import java.util.*;

public final class NeoraxSurvival extends JavaPlugin implements Listener, CommandExecutor {

    private final Map<UUID, Double> kasa = new HashMap<>();
    private final Map<UUID, String> praca = new HashMap<>();
    private final Set<UUID> pvpWlaczone = new HashSet<>();
    private final Map<UUID, UUID> tpaZaproszenia = new HashMap<>();
    private final Map<UUID, Location> dzialkiSrodek = new HashMap<>();
    private final Map<UUID, Set<UUID>> dzialkiCzlonkowie = new HashMap<>();
    private final Map<UUID, Map<String, Location>> domy = new HashMap<>();
    private final Map<String, Location> warpy = new HashMap<>();
    private final Map<UUID, Long> kitCooldown = new HashMap<>();
    private Location spawnLoc;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
        String[] cmds = {"dzialka", "sethome", "home", "delhome", "tpa", "tpaccept", "tpdeny",
                "kasa", "przelej", "eco", "sklep", "skup", "praca", "rtp", "spawn", "setspawn",
                "warp", "setwarp", "pvp", "kit", "ec", "craft", "kosz", "pomoc"};
        for (String c : cmds) {
            if (getCommand(c) != null) getCommand(c).setExecutor(this);
        }
        getLogger().info("NeoraxSurvival 1.2.0 zaladowany pomyslnie! (neoraxMC.aternos.me)");
    }

    private String msg(String text) {
        return ChatColor.translateAlternateColorCodes('&', getConfig().getString("prefix", "&8[&2&lSURVIVAL&8] ") + text);
    }

    private String c(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    private ItemStack item(Material mat, String name, String... lore) {
        ItemStack is = new ItemStack(mat);
        ItemMeta im = is.getItemMeta();
        if (im != null) {
            im.setDisplayName(c(name));
            List<String> l = new ArrayList<>();
            for (String s : lore) l.add(c(s));
            im.setLore(l);
            is.setItemMeta(im);
        }
        return is;
    }

    private UUID getWlasicielDzialki(Location loc) {
        int r = getConfig().getInt("dzialka-promien", 25);
        for (Map.Entry<UUID, Location> e : dzialkiSrodek.entrySet()) {
            Location center = e.getValue();
            if (center.getWorld() != null && center.getWorld().equals(loc.getWorld())) {
                if (Math.abs(center.getBlockX() - loc.getBlockX()) <= r &&
                    Math.abs(center.getBlockZ() - loc.getBlockZ()) <= r) {
                    return e.getKey();
                }
            }
        }
        return null;
    }

    private boolean maDostepDzialka(Player p, Location loc) {
        if (p.hasPermission("neorax.dzialka.admin")) return true;
        UUID owner = getWlasicielDzialki(loc);
        if (owner == null) return true;
        if (owner.equals(p.getUniqueId())) return true;
        Set<UUID> members = dzialkiCzlonkowie.get(owner);
        return members != null && members.contains(p.getUniqueId());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Komenda tylko dla graczy!");
            return true;
        }
        String name = cmd.getName().toLowerCase();

        switch (name) {
            case "dzialka" -> {
                if (args.length == 0) {
                    p.sendMessage(msg("&aKomendy dzialki:"));
                    p.sendMessage(c(" &7/dzialka blok &8- &fDaje blok dzialki (Gabka 51x51)"));
                    p.sendMessage(c(" &7/dzialka dom &8- &fTeleportuje na Twoja dzialke"));
                    p.sendMessage(c(" &7/dzialka dodaj <nick> &8- &fDodaje gracza do dzialki"));
                    p.sendMessage(c(" &7/dzialka wyrzuc <nick> &8- &fWyrzuca gracza z dzialki"));
                    p.sendMessage(c(" &7/dzialka usun &8- &fUsuwa Twoja dzialke"));
                    return true;
                }
                switch (args[0].toLowerCase()) {
                    case "blok" -> {
                        if (!p.hasPermission("neorax.dzialka.admin") && dzialkiSrodek.containsKey(p.getUniqueId())) {
                            p.sendMessage(msg("&cPosiadasz juz swoja dzialke!"));
                            return true;
                        }
                        p.getInventory().addItem(item(Material.SPONGE, "&a&lBLOK DZIALKI (51x51)", "&7Postaw na ziemi, aby zabezpieczyc teren!"));
                        p.sendMessage(msg("&aOtrzymales Blok Dzialki!"));
                    }
                    case "dom" -> {
                        Location l = dzialkiSrodek.get(p.getUniqueId());
                        if (l == null) { p.sendMessage(msg("&cNie masz jeszcze dzialki!")); return true; }
                        p.teleport(l.clone().add(0.5, 1, 0.5));
                        p.sendMessage(msg("&aPrzeteleportowano na Twoja dzialke!"));
                    }
                    case "dodaj" -> {
                        if (!dzialkiSrodek.containsKey(p.getUniqueId())) { p.sendMessage(msg("&cNie masz dzialki!")); return true; }
                        if (args.length < 2) { p.sendMessage(msg("&7Uzycie: &e/dzialka dodaj <nick>")); return true; }
                        Player t = Bukkit.getPlayer(args[1]);
                        if (t == null) { p.sendMessage(msg("&cGracz jest offline!")); return true; }
                        dzialkiCzlonkowie.computeIfAbsent(p.getUniqueId(), k -> new HashSet<>()).add(t.getUniqueId());
                        p.sendMessage(msg("&aDodano &e" + t.getName() + " &ado Twojej dzialki!"));
                    }
                    case "wyrzuc" -> {
                        if (!dzialkiSrodek.containsKey(p.getUniqueId())) { p.sendMessage(msg("&cNie masz dzialki!")); return true; }
                        if (args.length < 2) { p.sendMessage(msg("&7Uzycie: &e/dzialka wyrzuc <nick>")); return true; }
                        OfflinePlayer t = Bukkit.getOfflinePlayer(args[1]);
                        Set<UUID> set = dzialkiCzlonkowie.get(p.getUniqueId());
                        if (set != null) set.remove(t.getUniqueId());
                        p.sendMessage(msg("&cUsunieto &e" + args[1] + " &cz Twojej dzialki!"));
                    }
                    case "usun" -> {
                        Location l = dzialkiSrodek.remove(p.getUniqueId());
                        if (l == null) { p.sendMessage(msg("&cNie masz dzialki!")); return true; }
                        l.getBlock().setType(Material.AIR);
                        dzialkiCzlonkowie.remove(p.getUniqueId());
                        p.sendMessage(msg("&cTwoja dzialka zostala usunieta!"));
                    }
                }
            }
            case "sethome" -> {
                String homeName = args.length > 0 ? args[0].toLowerCase() : "dom";
                Map<String, Location> userHomes = domy.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>());
                int limit = p.hasPermission("neorax.home.5") ? 5 : (p.hasPermission("neorax.home.3") ? 3 : 1);
                if (!userHomes.containsKey(homeName) && userHomes.size() >= limit) {
                    p.sendMessage(msg("&cOsiagnales limit domow (&e" + limit + "&c)!"));
                    return true;
                }
                userHomes.put(homeName, p.getLocation());
                p.sendMessage(msg("&aUstawiono dom &e" + homeName + "&a!"));
            }
            case "home" -> {
                String homeName = args.length > 0 ? args[0].toLowerCase() : "dom";
                Map<String, Location> userHomes = domy.get(p.getUniqueId());
                if (userHomes == null || !userHomes.containsKey(homeName)) {
                    p.sendMessage(msg("&cNie znaleziono domu o nazwie &e" + homeName + "&c!"));
                    return true;
                }
                p.teleport(userHomes.get(homeName));
                p.sendMessage(msg("&aPrzeteleportowano do domu &e" + homeName + "&a!"));
            }
            case "delhome" -> {
                String homeName = args.length > 0 ? args[0].toLowerCase() : "dom";
                Map<String, Location> userHomes = domy.get(p.getUniqueId());
                if (userHomes != null && userHomes.remove(homeName) != null) {
                    p.sendMessage(msg("&cUsunieto dom &e" + homeName + "&c!"));
                } else {
                    p.sendMessage(msg("&cNie masz takiego domu!"));
                }
            }
            case "tpa" -> {
                if (args.length < 1) { p.sendMessage(msg("&7Uzycie: &e/tpa <nick>")); return true; }
                Player t = Bukkit.getPlayer(args[0]);
                if (t == null || t.equals(p)) { p.sendMessage(msg("&cNieprawidlowy gracz!")); return true; }
                tpaZaproszenia.put(t.getUniqueId(), p.getUniqueId());
                p.sendMessage(msg("&aWyslano prosbe o teleportacje do &e" + t.getName() + "&a!"));
                t.sendMessage(msg("&e" + p.getName() + " &7chce sie do Ciebie przeteleportowac! Wpisz &a/tpaccept &7lub &c/tpdeny"));
            }
            case "tpaccept" -> {
                UUID reqId = tpaZaproszenia.remove(p.getUniqueId());
                Player req = reqId != null ? Bukkit.getPlayer(reqId) : null;
                if (req == null) { p.sendMessage(msg("&cBrak aktywnych zaproszen!")); return true; }
                req.teleport(p.getLocation());
                req.sendMessage(msg("&aZaakceptowano prosbe! Przeteleportowano do &e" + p.getName() + "&a."));
                p.sendMessage(msg("&aPrzeteleportowano gracza &e" + req.getName() + "&a!"));
            }
            case "tpdeny" -> {
                if (tpaZaproszenia.remove(p.getUniqueId()) != null) {
                    p.sendMessage(msg("&cOdrzucono prosbe o teleportacje."));
                } else {
                    p.sendMessage(msg("&cBrak aktywnych zaproszen!"));
                }
            }
            case "kasa" -> {
                Player target = (args.length > 0 && Bukkit.getPlayer(args[0]) != null) ? Bukkit.getPlayer(args[0]) : p;
                double bal = kasa.getOrDefault(target.getUniqueId(), getConfig().getDouble("startowa-kasa", 100.0));
                p.sendMessage(msg("&7Stan konta gracza &e" + target.getName() + "&7: &a&l" + String.format("%.2f", bal) + " $"));
            }
            case "przelej" -> {
                if (args.length < 2) { p.sendMessage(msg("&7Uzycie: &e/przelej <nick> <kwota>")); return true; }
                Player t = Bukkit.getPlayer(args[0]);
                if (t == null || t.equals(p)) { p.sendMessage(msg("&cNieprawidlowy gracz!")); return true; }
                try {
                    double amount = Double.parseDouble(args[1]);
                    double myBal = kasa.getOrDefault(p.getUniqueId(), getConfig().getDouble("startowa-kasa", 100.0));
                    if (amount <= 0 || myBal < amount) { p.sendMessage(msg("&cNie masz wystarczajacej ilosci pieniedzy!")); return true; }
                    kasa.put(p.getUniqueId(), myBal - amount);
                    kasa.put(t.getUniqueId(), kasa.getOrDefault(t.getUniqueId(), getConfig().getDouble("startowa-kasa", 100.0)) + amount);
                    p.sendMessage(msg("&aPrzelano &e" + amount + " $ &adla &e" + t.getName() + "&a!"));
                    t.sendMessage(msg("&aOtrzymales przelew &e" + amount + " $ &aod &e" + p.getName() + "&a!"));
                } catch (NumberFormatException ex) {
                    p.sendMessage(msg("&cPodaj poprawna kwote!"));
                }
            }
            case "eco" -> {
                if (!p.hasPermission("neorax.eco.admin")) { p.sendMessage(msg("&cBrak uprawnien!")); return true; }
                if (args.length < 3) { p.sendMessage(msg("&7Uzycie: &e/eco <daj|ustaw> <nick> <kwota>")); return true; }
                Player t = Bukkit.getPlayer(args[1]);
                if (t == null) { p.sendMessage(msg("&cGracz offline!")); return true; }
                double amount = Double.parseDouble(args[2]);
                double cur = kasa.getOrDefault(t.getUniqueId(), getConfig().getDouble("startowa-kasa", 100.0));
                if (args[0].equalsIgnoreCase("daj")) kasa.put(t.getUniqueId(), cur + amount);
                else kasa.put(t.getUniqueId(), amount);
                p.sendMessage(msg("&aZaktualizowano saldo gracza &e" + t.getName() + "&a!"));
            }
            case "sklep" -> {
                Inventory inv = Bukkit.createInventory(null, 27, c("&2&lSKLEP SURVIVAL"));
                inv.setItem(11, item(Material.GOLDEN_APPLE, "&6Złote Jabłko (x4)", "&7Cena: &a150 $", "&eKliknij, aby kupic!"));
                inv.setItem(13, item(Material.DIAMOND, "&bDiament (x2)", "&7Cena: &a300 $", "&eKliknij, aby kupic!"));
                inv.setItem(15, item(Material.EXPERIENCE_BOTTLE, "&aButelka EXP (x16)", "&7Cena: &a200 $", "&eKliknij, aby kupic!"));
                p.openInventory(inv);
            }
            case "skup" -> {
                Inventory inv = Bukkit.createInventory(null, 27, c("&6&lSKUP SUROWCOW"));
                inv.setItem(11, item(Material.COBBLESTONE, "&7Sprzedaj Bruk (x64)", "&7Zysk: &a20 $", "&eKliknij, aby sprzedac!"));
                inv.setItem(13, item(Material.RAW_IRON, "&fSprzedaj Surowe Zelazo (x16)", "&7Zysk: &a80 $", "&eKliknij, aby sprzedac!"));
                inv.setItem(15, item(Material.WHEAT, "&eSprzedaj Pszenice (x32)", "&7Zysk: &a40 $", "&eKliknij, aby sprzedac!"));
                p.openInventory(inv);
            }
            case "praca" -> {
                Inventory inv = Bukkit.createInventory(null, 27, c("&2&lWYBIERZ PRACE"));
                inv.setItem(11, item(Material.IRON_PICKAXE, "&b&lGORNIK", "&7Zarabiaj &a2 $ &7za kazdy wykopany kamien/rude!", "&eKliknij, aby wybrac!"));
                inv.setItem(13, item(Material.IRON_AXE, "&6&lDRWAL", "&7Zarabiaj &a3 $ &7za kazdy sciety pien drzewa!", "&eKliknij, aby wybrac!"));
                inv.setItem(15, item(Material.IRON_SWORD, "&c&lLOWCA", "&7Zarabiaj &a5 $ &7za kazdego zabitego potwora!", "&eKliknij, aby wybrac!"));
                p.openInventory(inv);
            }
            case "rtp" -> {
                int range = getConfig().getInt("rtp-zasieg", 3500);
                Random r = new Random();
                World w = p.getWorld();
                int x = r.nextInt(range * 2) - range;
                int z = r.nextInt(range * 2) - range;
                int y = w.getHighestBlockYAt(x, z);
                p.teleport(new Location(w, x + 0.5, y + 1, z + 0.5));
                p.sendMessage(msg("&aPrzeteleportowano w losowe miejsce (&eX: " + x + " Z: " + z + "&a)!"));
            }
            case "setspawn" -> {
                if (!p.hasPermission("neorax.spawn.admin")) { p.sendMessage(msg("&cBrak uprawnien!")); return true; }
                spawnLoc = p.getLocation();
                p.sendMessage(msg("&aUstawiono punkt Spawnu!"));
            }
            case "spawn" -> {
                Location target = spawnLoc != null ? spawnLoc : p.getWorld().getSpawnLocation();
                p.teleport(target);
                p.sendMessage(msg("&aPrzeteleportowano na Spawn!"));
            }
            case "setwarp" -> {
                if (!p.hasPermission("neorax.warp.admin") || args.length < 1) return true;
                warpy.put(args[0].toLowerCase(), p.getLocation());
                p.sendMessage(msg("&aUstawiono warp &e" + args[0] + "&a!"));
            }
            case "warp" -> {
                if (args.length < 1) {
                    p.sendMessage(msg("&7Dostepne warpy: &e" + String.join(", ", warpy.keySet())));
                    return true;
                }
                Location wLoc = warpy.get(args[0].toLowerCase());
                if (wLoc == null) { p.sendMessage(msg("&cNie ma takiego warpa!")); return true; }
                p.teleport(wLoc);
                p.sendMessage(msg("&aPrzeteleportowano na warp &e" + args[0] + "&a!"));
            }
            case "pvp" -> {
                if (pvpWlaczone.remove(p.getUniqueId())) {
                    p.sendMessage(msg("&cTryb PvP zostal WYLACZONY!"));
                } else {
                    pvpWlaczone.add(p.getUniqueId());
                    p.sendMessage(msg("&aTryb PvP zostal WLACZONY!"));
                }
            }
            case "kit" -> {
                long now = System.currentTimeMillis();
                long last = kitCooldown.getOrDefault(p.getUniqueId(), 0L);
                if (now - last < 3600_000L) {
                    p.sendMessage(msg("&cZestaw mozesz odebrac raz na godzine!"));
                    return true;
                }
                kitCooldown.put(p.getUniqueId(), now);
                p.getInventory().addItem(new ItemStack(Material.STONE_SWORD), new ItemStack(Material.STONE_PICKAXE),
                        new ItemStack(Material.STONE_AXE), new ItemStack(Material.COOKED_BEEF, 16));
                p.sendMessage(msg("&aOdebrano zestaw startowy Survival!"));
            }
            case "ec" -> {
                if (!p.hasPermission("neorax.ec")) { p.sendMessage(msg("&cKomenda dostepna dla rangi VIP+!")); return true; }
                p.openInventory(p.getEnderChest());
            }
            case "craft" -> {
                if (!p.hasPermission("neorax.craft")) { p.sendMessage(msg("&cKomenda dostepna dla rangi VIP+!")); return true; }
                p.openWorkbench(null, true);
            }
            case "kosz" -> p.openInventory(Bukkit.createInventory(null, 36, c("&4&lKOSZ SERWEROWY")));
            case "pomoc" -> {
                p.sendMessage(c("&8&m----------------------------------------"));
                p.sendMessage(c(" &2&lPOMOC SURVIVAL — NEORAXMC.ATERNOS.ME"));
                p.sendMessage(c(" &a/dzialka &8- &7Ochrona terenu 51x51"));
                p.sendMessage(c(" &a/sethome, /home &8- &7Zarzadzanie domami"));
                p.sendMessage(c(" &a/tpa <nick> &8- &7Teleportacja do gracza"));
                p.sendMessage(c(" &a/kasa, /sklep, /skup, /praca &8- &7Ekonomia i zarabianie"));
                p.sendMessage(c(" &a/rtp, /spawn, /warp, /pvp &8- &7Swiat i walka"));
                p.sendMessage(c("&8&m----------------------------------------"));
            }
        }
        return true;
    }

    @EventHandler
    public void onBlockPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        Block b = e.getBlockPlaced();
        if (!maDostepDzialka(p, b.getLocation())) {
            e.setCancelled(true);
            p.sendMessage(msg("&cTen teren nalezy do innego gracza!"));
            return;
        }
        if (b.getType() == Material.SPONGE && b.getItemInHand().hasItemMeta()
                && b.getItemInHand().getItemMeta().getDisplayName().contains("BLOK DZIALKI")) {
            if (getWlasicielDzialki(b.getLocation()) != null) {
                e.setCancelled(true);
                p.sendMessage(msg("&cJestes zbyt blisko innej dzialki!"));
                return;
            }
            dzialkiSrodek.put(p.getUniqueId(), b.getLocation());
            p.sendMessage(msg("&a&lUTWORZONO DZIALKE! &7Teren 51x51 wokol bloku jest teraz chroniony."));
        }
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        Block b = e.getBlock();
        if (!maDostepDzialka(p, b.getLocation())) {
            e.setCancelled(true);
            p.sendMessage(msg("&cTen teren nalezy do innego gracza!"));
            return;
        }
        UUID owner = getWlasicielDzialki(b.getLocation());
        if (owner != null && dzialkiSrodek.get(owner).equals(b.getLocation())) {
            e.setCancelled(true);
            p.sendMessage(msg("&cAby usunac dzialke, wpisz &e/dzialka usun&c!"));
            return;
        }
        // Timber (scinanie calego drzewa na Shift)
        if (p.isSneaking() && p.getInventory().getItemInMainHand().getType().name().endsWith("_AXE")
                && b.getType().name().endsWith("_LOG")) {
            Block up = b.getRelative(BlockFace.UP);
            int count = 0;
            while (up.getType().name().endsWith("_LOG") && count < 20) {
                up.breakNaturally(p.getInventory().getItemInMainHand());
                up = up.getRelative(BlockFace.UP);
                count++;
            }
        }
        // Praca Gornik / Drwal
        String job = praca.get(p.getUniqueId());
        if ("GORNIK".equals(job) && (b.getType() == Material.STONE || b.getType().name().endsWith("_ORE"))) {
            kasa.put(p.getUniqueId(), kasa.getOrDefault(p.getUniqueId(), 100.0) + 2.0);
        } else if ("DRWAL".equals(job) && b.getType().name().endsWith("_LOG")) {
            kasa.put(p.getUniqueId(), kasa.getOrDefault(p.getUniqueId(), 100.0) + 3.0);
        }
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getClickedBlock() != null && !maDostepDzialka(e.getPlayer(), e.getClickedBlock().getLocation())) {
            if (e.getClickedBlock().getType().isInteractable()) {
                e.setCancelled(true);
                e.getPlayer().sendMessage(msg("&cNie mozesz uzywac tego na cudzej dzialce!"));
            }
        }
    }

    @EventHandler
    public void onPvP(EntityDamageByEntityEvent e) {
        if (e.getEntity() instanceof Player victim && e.getDamager() instanceof Player attacker) {
            if (!pvpWlaczone.contains(victim.getUniqueId()) || !pvpWlaczone.contains(attacker.getUniqueId())) {
                e.setCancelled(true);
                attacker.sendMessage(msg("&cJeden z graczy ma wylaczony tryb PvP (&e/pvp&c)!"));
            }
        }
    }

    @EventHandler
    public void onMobKill(EntityDeathEvent e) {
        Player killer = e.getEntity().getKiller();
        if (killer != null && e.getEntity() instanceof Monster) {
            if ("LOWCA".equals(praca.get(killer.getUniqueId()))) {
                kasa.put(killer.getUniqueId(), kasa.getOrDefault(killer.getUniqueId(), 100.0) + 5.0);
            }
        }
    }

    @EventHandler
    public void onExplode(EntityExplodeEvent e) {
        if (getConfig().getBoolean("anty-grief-powierzchnia", true) && e.getLocation().getY() > 60) {
            e.blockList().clear();
        }
    }

    @EventHandler
    public void onInvClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || e.getCurrentItem() == null) return;
        String title = e.getView().getTitle();
        if (title.equals(c("&2&lSKLEP SURVIVAL"))) {
            e.setCancelled(true);
            double bal = kasa.getOrDefault(p.getUniqueId(), 100.0);
            if (e.getSlot() == 11 && bal >= 150) { kasa.put(p.getUniqueId(), bal - 150); p.getInventory().addItem(new ItemStack(Material.GOLDEN_APPLE, 4)); p.sendMessage(msg("&aKupiono Zlote Jablka!")); }
            else if (e.getSlot() == 13 && bal >= 300) { kasa.put(p.getUniqueId(), bal - 300); p.getInventory().addItem(new ItemStack(Material.DIAMOND, 2)); p.sendMessage(msg("&aKupiono Diamenty!")); }
            else if (e.getSlot() == 15 && bal >= 200) { kasa.put(p.getUniqueId(), bal - 200); p.getInventory().addItem(new ItemStack(Material.EXPERIENCE_BOTTLE, 16)); p.sendMessage(msg("&aKupiono Butelki EXP!")); }
            else p.sendMessage(msg("&cZa malo pieniedzy!"));
        } else if (title.equals(c("&6&lSKUP SUROWCOW"))) {
            e.setCancelled(true);
            double bal = kasa.getOrDefault(p.getUniqueId(), 100.0);
            if (e.getSlot() == 11 && p.getInventory().containsAtLeast(new ItemStack(Material.COBBLESTONE), 64)) {
                p.getInventory().removeItem(new ItemStack(Material.COBBLESTONE, 64)); kasa.put(p.getUniqueId(), bal + 20); p.sendMessage(msg("&aSprzedano Bruk (+20 $)!"));
            } else if (e.getSlot() == 13 && p.getInventory().containsAtLeast(new ItemStack(Material.RAW_IRON), 16)) {
                p.getInventory().removeItem(new ItemStack(Material.RAW_IRON, 16)); kasa.put(p.getUniqueId(), bal + 80); p.sendMessage(msg("&aSprzedano Surowe Zelazo (+80 $)!"));
            } else if (e.getSlot() == 15 && p.getInventory().containsAtLeast(new ItemStack(Material.WHEAT), 32)) {
                p.getInventory().removeItem(new ItemStack(Material.WHEAT, 32)); kasa.put(p.getUniqueId(), bal + 40); p.sendMessage(msg("&aSprzedano Pszenice (+40 $)!"));
            } else p.sendMessage(msg("&cNie masz wystarczajacej ilosci surowcow!"));
        } else if (title.equals(c("&2&lWYBIERZ PRACE"))) {
            e.setCancelled(true);
            if (e.getSlot() == 11) { praca.put(p.getUniqueId(), "GORNIK"); p.sendMessage(msg("&aWybrales prace: &bGORNIK&a!")); p.closeInventory(); }
            else if (e.getSlot() == 13) { praca.put(p.getUniqueId(), "DRWAL"); p.sendMessage(msg("&aWybrales prace: &6DRWAL&a!")); p.closeInventory(); }
            else if (e.getSlot() == 15) { praca.put(p.getUniqueId(), "LOWCA"); p.sendMessage(msg("&aWybrales prace: &cLOWCA&a!")); p.closeInventory(); }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        kasa.putIfAbsent(p.getUniqueId(), getConfig().getDouble("startowa-kasa", 100.0));
        e.setJoinMessage(c("&8[&a+&8] &7" + p.getName()));
        if (!p.hasPlayedBefore()) {
            Bukkit.broadcastMessage(msg("&aPowitajmy nowego gracza &e" + p.getName() + " &ana serwerze!"));
            p.getInventory().addItem(new ItemStack(Material.STONE_PICKAXE), new ItemStack(Material.COOKED_BEEF, 16));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        e.setQuitMessage(c("&8[&c-&8] &7" + e.getPlayer().getName()));
    }
}
