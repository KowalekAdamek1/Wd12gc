package pl.gencash;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** kasa = waluta z generatorów, portfel = vPLN na rangi. */
final class Economy implements TabExecutor {
    private final GenCash plugin;

    Economy(GenCash plugin) { this.plugin = plugin; }

    double get(UUID id, String key) { return plugin.data.player(id).getDouble(key); }

    void add(UUID id, String key, double v) {
        if (!Double.isFinite(v) || v == 0) return;
        var data = plugin.data.player(id);
        double before = get(id, key);
        double after = Math.max(0, before + v);
        double actual = after - before;
        data.set(key, after);
        if (actual != 0) {
            java.util.List<String> history = new java.util.ArrayList<>(data.getStringList("portfel.historia"));
            String currency = key.equals("portfel") ? "vPLN" : "PLN";
            String sign = actual > 0 ? "+" : "";
            history.add(0, java.time.LocalDateTime.now().format(
                    java.time.format.DateTimeFormatter.ofPattern("dd.MM HH:mm"))
                    + " | " + sign + String.format(java.util.Locale.US, "%.2f", actual) + " " + currency);
            if (history.size() > 25) history = new java.util.ArrayList<>(history.subList(0, 25));
            data.set("portfel.historia", history);
        }
    }

    boolean take(UUID id, String key, double v) {
        if (v < 0 || get(id, key) < v) return false;
        add(id, key, -v);
        return true;
    }

    /** Losowy drop vPLN z dziennym limitem na gracza. */
    void rollVpln(Player p, double chance, double amountPerDrop) {
        var cfg = plugin.getConfig();
        if (java.util.concurrent.ThreadLocalRandom.current().nextDouble()
                >= chance) return;
        var d = plugin.data.player(p.getUniqueId());
        String today = java.time.LocalDate.now().toString();
        if (!today.equals(d.getString("drop.dzien"))) {
            d.set("drop.dzien", today);
            d.set("drop.suma", 0.0);
        }
        double v = Math.min(amountPerDrop,
                cfg.getDouble("vpln-drop.limit-dzienny") - d.getDouble("drop.suma"));
        if (v < 0.001) return;
        d.set("drop.suma", d.getDouble("drop.suma") + v);
        add(p.getUniqueId(), "portfel", v);
        plugin.data.saveAll();
        String amount = String.format("%.2f", v);
        p.playSound(p.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.5f);
        Bukkit.broadcast(Txt.mm(Txt.PREFIX + "<gold><bold>DROP! <white>" + p.getName()
                + " <gray>znalazł <gold>" + amount + " vPLN"));
    }

    void walletMenu(Player p) {
        UUID id = p.getUniqueId();
        Menu menu = new Menu(4, "<gradient:#111111:#5b2a86><bold>GENCASH • PORTFEL</bold></gradient>")
                .set(10, Txt.icon(Material.EMERALD, "<green><bold>Portfel PLN",
                        "<gray>Saldo: <green>" + Txt.money(get(id, "kasa")) + " PLN",
                        "<dark_gray>Waluta z generatorów i farm",
                        "<yellow>▶ /przelej <gracz> <kwota>"), null)
                .set(12, Txt.icon(Material.AMETHYST_SHARD, "<light_purple><bold>Portfel vPLN",
                        "<gray>Saldo: <light_purple>" + String.format(java.util.Locale.US, "%.2f", get(id, "portfel")) + " vPLN",
                        "<dark_gray>Waluta premium",
                        "<yellow>Sklep: " + plugin.getConfig().getString("sklep-www", "sklep WWW")), null)
                .set(14, Txt.icon(Material.NETHER_STAR, "<gold><bold>Centrum rang",
                        "<gray>Twoja ranga: " + plugin.ranks.display(id),
                        "<gray>Sprawdź przywileje i dostępne pakiety",
                        "<yellow>▶ Otwórz sklep"), () -> plugin.ranks.shop(p))
                .set(16, Txt.icon(Material.SPAWNER, "<aqua><bold>Generatory",
                        "<gray>Kupuj i rozwijaj źródła zarobku",
                        "<yellow>▶ Otwórz sklep"), () -> plugin.gens.shop(p))
                .set(29, Txt.icon(Material.WRITABLE_BOOK, "<gold><bold>Historia transakcji",
                        "<gray>Ostatnie 25 operacji na koncie",
                        "<yellow>▶ Zobacz historię"), () -> historyMenu(p))
                .set(31, Txt.icon(Material.GOLD_INGOT, "<yellow><bold>Ranking majątku",
                        "<gray>Sprawdź najbogatszych graczy",
                        "<yellow>▶ /topka"), () -> topMenu(p))
                .set(33, Txt.icon(Material.CLOCK, "<light_purple><bold>Nagroda dzienna",
                        "<gray>Odbierz codzienny bonus",
                        "<yellow>▶ /dzienna"), () -> {
                    p.closeInventory();
                    p.performCommand("dzienna");
                });
        if (p.hasPermission("gencash.admin"))
            menu.set(35, Txt.icon(Material.COMMAND_BLOCK, "<red><bold>Panel admina",
                    "<gray>Zarządzanie saldami graczy"), () -> new AdminWallet(plugin).players(p, 0));
        menu.open(p);
    }

    private void historyMenu(Player p) {
        UUID id = p.getUniqueId();
        List<String> history = plugin.data.player(id).getStringList("portfel.historia");
        Menu menu = new Menu(6, "<dark_gray>PORTFEL <gray>» <gold>Historia");
        menu.set(4, Txt.icon(Material.WRITABLE_BOOK, "<gold><bold>Ostatnie transakcje",
                "<gray>Łącznie zapisanych: <white>" + history.size(),
                "<dark_gray>Historia przechowuje maksymalnie 25 wpisów"), null);
        int slot = 10;
        for (String line : history) {
            if (slot > 43) break;
            menu.set(slot++, Txt.icon(Material.PAPER, "<white>" + line,
                    "<dark_gray>Operacja na Twoim koncie"), null);
        }
        if (history.isEmpty())
            menu.set(22, Txt.icon(Material.BARRIER, "<red>Brak transakcji",
                    "<gray>Operacje pojawią się tutaj automatycznie."), null);
        menu.set(49, Txt.icon(Material.ARROW, "<yellow>Powrót do portfela"), () -> walletMenu(p));
        menu.open(p);
    }

    private void topMenu(Player p) {
        List<String> top = plugin.data.players.getKeys(false).stream()
                .sorted(Comparator.comparingDouble((String k) ->
                        plugin.data.players.getDouble(k + ".kasa")
                                + plugin.data.players.getDouble(k + ".portfel")).reversed())
                .limit(10).toList();
        Menu menu = new Menu(3, "<dark_gray>GENCASH <gray>» <gold>Ranking majątku");
        int slot = 10, place = 1;
        for (String key : top) {
            UUID uuid = UUID.fromString(key);
            double total = plugin.data.players.getDouble(key + ".kasa")
                    + plugin.data.players.getDouble(key + ".portfel");
            menu.set(slot++, Txt.icon(place == 1 ? Material.GOLD_BLOCK :
                            place == 2 ? Material.IRON_BLOCK : place == 3 ? Material.COPPER_BLOCK : Material.PLAYER_HEAD,
                    "<gold>#" + place++ + " <white>" + plugin.data.name(uuid),
                    "<gray>Łączny majątek: <green>" + Txt.money(total) + " PLN",
                    "<dark_gray>PLN + vPLN (wartość nominalna)"), null);
        }
        menu.set(22, Txt.icon(Material.ARROW, "<yellow>Powrót"), () -> walletMenu(p));
        menu.open(p);
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        switch (c.getName()) {
            case "portfel" -> {
                if (s instanceof Player p) walletMenu(p);
                else Txt.error(s, "Tylko dla graczy.");
            }
            case "kasa" -> {
                UUID id = a.length > 0 ? plugin.data.find(a[0]) : s instanceof Player p ? p.getUniqueId() : null;
                if (id == null) Txt.error(s, "Nie znaleziono gracza.");
                else Txt.send(s, "Kasa gracza <white>" + plugin.data.name(id) + "<gray>: <green>"
                        + Txt.money(get(id, "kasa")) + "$");
            }
            case "przelej" -> {
                if (!(s instanceof Player p)) return true;
                if (a.length != 2) return false;
                Player t = Bukkit.getPlayerExact(a[0]);
                double v = Txt.amount(a[1]);
                if (t == null || t == p) Txt.error(p, "Zły odbiorca.");
                else if (v < 1) Txt.error(p, "Zła kwota (minimum 1).");
                else if (!take(p.getUniqueId(), "kasa", v)) Txt.error(p, "Nie masz tyle kasy.");
                else {
                    add(t.getUniqueId(), "kasa", v);
                    plugin.data.saveAll();
                    Txt.send(p, "Przelano <green>" + Txt.money(v) + "$ <gray>do " + t.getName());
                    Txt.send(t, p.getName() + " przelał ci <green>" + Txt.money(v) + "$");
                }
            }
            case "topka" -> {
                Txt.send(s, "<gold><bold>Najbogatsi gracze:");
                List<String> top = plugin.data.players.getKeys(false).stream()
                        .sorted(Comparator.comparingDouble((String k) ->
                                plugin.data.players.getDouble(k + ".kasa")
                                        + plugin.data.players.getDouble(k + ".portfel")).reversed())
                        .limit(10).toList();
                int i = 1;
                for (String k : top) {
                    double pln = plugin.data.players.getDouble(k + ".kasa");
                    double vpln = plugin.data.players.getDouble(k + ".portfel");
                    s.sendMessage(Txt.mm("<yellow>" + i++ + ". <white>" + plugin.data.name(UUID.fromString(k))
                            + " <green>" + Txt.money(pln) + " PLN <dark_gray>+ <light_purple>"
                            + String.format(java.util.Locale.US, "%.2f", vpln) + " vPLN"));
                }
            }
            case "portfeladm", "ekoadm" -> {
                String key = c.getName().equals("ekoadm") ? "kasa" : "portfel";
                if (a.length != 3) return false;
                UUID id = plugin.data.find(a[1]);
                double v = a[2].equals("0") ? 0 : Txt.amount(a[2]);
                if (id == null) { Txt.error(s, "Ten gracz nigdy nie był na serwerze."); return true; }
                if (v < 0) { Txt.error(s, "Zła kwota."); return true; }
                switch (a[0].toLowerCase()) {
                    case "dodaj" -> add(id, key, v);
                    case "zabierz" -> add(id, key, -v);
                    case "ustaw" -> {
                        plugin.data.player(id).set(key, v);
                        java.util.List<String> history = new java.util.ArrayList<>(
                                plugin.data.player(id).getStringList("portfel.historia"));
                        history.add(0, "ADMIN | ustawiono saldo na " + String.format(java.util.Locale.US, "%.2f", v)
                                + (key.equals("portfel") ? " vPLN" : " PLN"));
                        if (history.size() > 25) history = new java.util.ArrayList<>(history.subList(0, 25));
                        plugin.data.player(id).set("portfel.historia", history);
                    }
                    default -> { return false; }
                }
                plugin.data.saveAll();
                plugin.getLogger().info(s.getName() + ": " + c.getName() + " " + String.join(" ", a));
                Txt.send(s, "Nowy stan (" + key + "): <white>" + Txt.money(get(id, key)));
                Player t = Bukkit.getPlayer(id);
                if (t != null) Txt.send(t, "Twój stan konta (" + key + ") został zaktualizowany.");
            }
            default -> { return false; }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        if (c.getName().endsWith("adm")) {
            if (a.length == 1) return Txt.filter(List.of("dodaj", "zabierz", "ustaw"), a[0]);
            if (a.length == 2) return Txt.online(a[1]);
            return List.of();
        }
        return a.length == 1 ? Txt.online(a[0]) : List.of();
    }
}
