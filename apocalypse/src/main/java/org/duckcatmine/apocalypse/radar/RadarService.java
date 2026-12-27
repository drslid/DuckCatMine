package org.duckcatmine.apocalypse.radar;

import java.awt.Color;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import org.bukkit.Bukkit;
import org.duckcatmine.apocalypse.mobs.ResonantHunter;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.MapInitializeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.MapCanvas;
import org.bukkit.map.MapPalette;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;
import org.bukkit.map.MinecraftFont;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.perception.Footsteps;
import org.duckcatmine.apocalypse.radar.Gps.Icon;
import org.duckcatmine.apocalypse.scenario.city.CityLayout;
import org.duckcatmine.apocalypse.scenario.city.MetroNetwork;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.economy.FixtureService.Shop;
import org.duckcatmine.apocalypse.items.ItemRegistry;
import org.duckcatmine.apocalypse.loot.MetroMarket;

/** One contextual map ID. No private marks are saved on the world map. */
@SuppressWarnings("deprecation")
public final class RadarService implements Listener {
    private final DuckCatApocalypse plugin;
    private final Renderer renderer = new Renderer();
    private final CityMap atlas;
    private final Sheet gpsSheet, citySheet;

    public RadarService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        atlas = new CityMap(plugin);
        gpsSheet = new Sheet("radar-map-id.txt", renderer);
        citySheet = new Sheet("city-map-id.txt", atlas);
    }

    /** One persistent map ID per design, with separate canvases per viewer. */
    private final class Sheet {
        final Path file;
        final MapRenderer painter;
        int id = -1;
        MapView view;

        Sheet(String filename, MapRenderer painter) {
            file = plugin.getDataFolder().toPath().resolve(filename);
            this.painter = painter;
            try { if (Files.isRegularFile(file)) id = Integer.parseInt(Files.readString(file).trim()); }
            catch (Exception e) { plugin.getLogger().warning("Identifiant de carte illisible " + filename); }
        }

        void bind(MapView map) {
            for (var old : map.getRenderers()) map.removeRenderer(old);
            map.setTrackingPosition(false);
            map.setUnlimitedTracking(false);
            map.setLocked(true);
            map.addRenderer(painter);
            view = map;
        }

        void restore() {
            MapView old = id < 0 ? null : Bukkit.getMap(id);
            if (old != null) bind(old);
        }

        void configure(ItemStack item) {
            if (view == null && plugin.scenario().world() != null) {
                restore();
                if (view == null) {
                    bind(Bukkit.createMap(plugin.scenario().world()));
                    id = view.getId();
                    try { Files.writeString(file, String.valueOf(id)); }
                    catch (Exception e) { plugin.getLogger().severe("Carte non sauvegardée " + file + " " + e.getMessage()); }
                }
            }
            if (view != null && item.getItemMeta() instanceof MapMeta meta) {
                meta.setMapView(view);
                item.setItemMeta(meta);
            }
        }
    }

    @EventHandler public void onMap(MapInitializeEvent event) {
        var map = event.getMap();
        if (map.getId() == gpsSheet.id) gpsSheet.bind(map);
        if (map.getId() == citySheet.id) citySheet.bind(map);
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        renderer.states.remove(id);
        settings.remove(id);
        atlas.forget(id);
    }

    @EventHandler public void usePlan(org.bukkit.event.player.PlayerInteractEvent event) {
        atlas.use(event);
    }

    public void restore() {
        gpsSheet.restore();
        citySheet.restore();
    }

    public void configure(ItemStack item) {
        (plugin.items().is(item, ItemRegistry.CITY_MAP) ? citySheet : gpsSheet).configure(item);
    }

    public String verifyCityMap(World world) {
        var plan = plugin.items().create(ItemRegistry.CITY_MAP, 1);
        var gps = plugin.items().create(ItemRegistry.RADAR, 1);
        if (!(plan.getItemMeta() instanceof MapMeta p) || !(gps.getItemMeta() instanceof MapMeta g)
                || !p.hasMapView() || !g.hasMapView() || p.getMapView().getId() == g.getMapView().getId()
                || !p.getMapView().getRenderers().contains(atlas))
            throw new IllegalStateException("Plan urbain et GPS non séparés");
        return CityMap.verify(world);
    }

    public static final int SHOP_RADIUS = 128;
    private static final int PAGE_SIZE = 6;
    public static final List<String> COMMANDS = List.of("carte", "zoom", "bruit", "services", "soins", "vivres", "eau", "marche", "revente", "habits", "essence", "metro", "egout",
            "police", "caserne", "barrage", "labo", "chasse", "bibliotheque", "serre", "usine", "camp", "abri",
            "sac", "lit", "largage", "extraction", "route", "direct", "stop");
    public static final List<String> METRO_LINES = MetroNetwork.STOPS.stream().map(MetroNetwork.Stop::line).distinct().toList();
    private static final List<String> ALL_LINES = MetroNetwork.ALL_STOPS.stream().map(MetroNetwork.Stop::line).distinct().toList();
    public static List<String> lines(Player p) {
        return org.duckcatmine.apocalypse.scenario.city.CityLayout.of(p.getWorld()).regionalMetro() ? ALL_LINES : METRO_LINES;
    }
    private static final class Settings {
        final String run;
        Icon goal;
        org.duckcatmine.apocalypse.scenario.city.CityDirectory.Address destination;
        String metroLine;
        Offer vending;
        long nextShopScan;
        final RoadGuide guide = new RoadGuide();
        boolean byRoad = true;
        double scale = 1;
        long issued = -60_000;
        Settings(String run) { this.run = run; }
    }
    private final Map<UUID, Settings> settings = new HashMap<>();
    private final GpsTerrain terrain = new GpsTerrain();
    private final Semaphore planning = new Semaphore(2);

    /** Bound worker and queue usage together. A busy planner retries on the next HUD refresh. */
    private boolean submit(Runnable calculation) {
        if (!planning.tryAcquire()) return false;
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try { calculation.run(); }
            finally { planning.release(); }
        });
        return true;
    }

    private Settings settings(Player player) {
        String run = plugin.sessions().runOf(player);
        return settings.compute(player.getUniqueId(), (id, old) ->
                old != null && old.run.equals(run) ? old : new Settings(run));
    }

    public void tick() {
        World world = plugin.scenario().isEnabled() && plugin.clock().running() ? plugin.scenario().world() : null;
        terrain.begin(world, plugin.scenario().epoch(), plugin.clock().now(), world == null ? 0 : world.getPlayers().size());
        renderer.frame++;
        if (world == null) atlas.clear();
        if (world == null) settings.clear();
    }

    void navigate(Player player, org.duckcatmine.apocalypse.scenario.city.CityDirectory.Address place) {
        Settings pref = settings(player);
        pref.goal = Icon.PLAN;
        pref.destination = place;
        pref.byRoad = true;
        pref.vending = null;
        pref.metroLine = null;
        Text.info(player, "GPS · " + place.label() + " · X " + place.x() + " Z " + place.z()
                + " · Suis la flèche jaune. /apoc gps stop pour arrêter.");
    }

    Gps read(Player player) { return read(player, null, false); }

    /** Vendors in a generated city follow the GPS layer. Galleries retain street guidance. */
    public static boolean metroLevel(Location at) {
        var level = GpsTerrain.Level.at(at, true);
        return level == GpsTerrain.Level.METRO || level == GpsTerrain.Level.PASSAGE;
    }

    /** The dial and handheld map share one scan per second, only while guiding to a dispenser. */
    private Gps read(Player player, Icon requested, boolean handheld) {
        Settings pref = settings(player);
        Icon goal = requested == null ? pref.goal : requested;
        Gps.Pin pin = null;
        if ((goal == Icon.EAU || goal == Icon.MARCHE && pref.vending != null) && plugin.settings().economy().enabled()) {
            long now = plugin.clock().now();
            if (requested != null || now >= pref.nextShopScan) {
                var shops = plugin.fixtures().shopsFor(player, SHOP_RADIUS);
                Offer selected = goal == Icon.EAU ? nearestWater(shops) : find(shops, pref.vending.key());
                if (requested != null && selected == null) return Gps.read(plugin, player, goal, handheld, null, null);
                pref.vending = selected;
                pref.nextShopScan = now + 1000;
                if (goal == Icon.MARCHE && selected == null) {
                    pref.goal = null;
                    Text.info(player, "Offre indisponible ou hors de portée. Compare les distributeurs avec /apoc gps marché.");
                }
            }
            if (pref.vending != null) {
                Location at = pref.vending.shop().at();
                if (at.getWorld() == player.getWorld() && player.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4))
                    pin = Gps.shopPin(goal, player.getLocation(), at, pref.vending.price() + " $ · " + productName(pref.vending.product()));
            }
        }
        if (goal == Icon.PLAN && pref.destination != null) {
            var at = player.getLocation();
            var place = pref.destination;
            pin = new Gps.Pin(Icon.PLAN, place.label(), place.x() + .5 - at.getX(), place.z() + .5 - at.getZ());
            if (pin.squared() <= 16 && GpsTerrain.Level.at(at, true) == GpsTerrain.Level.SURFACE) {
                Text.info(player, "Arrivée · " + place.label());
                pref.destination = null;
                pref.goal = goal = null;
                pin = null;
            }
        }
        Gps gps = Gps.read(plugin, player, goal, handheld, pin, pref.metroLine);
        if (!pref.byRoad || gps.target() == null || !plugin.scenario().generatedCity()) return gps;
        Location at = player.getLocation();
        if (GpsTerrain.Level.at(at, true) != GpsTerrain.Level.SURFACE) return gps;
        return gps.following(pref.guide.follow(CityLayout.of(at.getWorld()), at.getX(), at.getZ(),
                gps.target(), plugin.clock().now(), this::submit));
    }

    record Offer(Shop shop, String product) {
        int price() { return shop.prices().get(product); }

        String key() {
            Location at = shop.at();
            return "marche@" + product + ":" + at.getBlockX() + ":" + at.getBlockY() + ":" + at.getBlockZ();
        }
    }

    record Comparison(Offer nearest, Offer best) {}

    /** Input is ordered by distance. A price tie therefore always keeps the closer machine. */
    static List<Comparison> compare(List<Shop> shops) {
        var offers = new HashMap<String, Comparison>();
        for (Shop shop : shops) for (String id : shop.prices().keySet()) {
            var offer = new Offer(shop, id);
            Comparison previous = offers.get(id);
            if (previous == null) offers.put(id, new Comparison(offer, offer));
            else if (offer.price() < previous.best().price()) offers.put(id, new Comparison(previous.nearest(), offer));
        }
        // Moving between pages must not reshuffle the same products as distances change.
        return offers.values().stream().sorted(Comparator.comparingInt((Comparison c) -> switch (c.best().shop().color()) {
            case RED_CONCRETE, LIGHT_BLUE_CONCRETE -> 0;
            case CYAN_CONCRETE, LIME_CONCRETE -> 1;
            case PURPLE_CONCRETE, PINK_CONCRETE -> 2;
            default -> 3;
        }).thenComparing(c -> c.best().product())).toList();
    }

    /** Never treat a link as coordinates to load. Resolve it against current, powered, stocked machines. */
    static Offer find(List<Shop> shops, String key) {
        for (Shop shop : shops) for (String id : shop.prices().keySet()) {
            Offer offer = new Offer(shop, id);
            if (offer.key().equals(key)) return offer;
        }
        return null;
    }

    static Offer nearestWater(List<Shop> shops) {
        for (Shop shop : shops) if (shop.prices().containsKey(ItemRegistry.WATER)) return new Offer(shop, ItemRegistry.WATER);
        return null;
    }

    private String productName(String product) {
        return switch (product) {
            case ItemRegistry.WATER -> "Eau";
            case ItemRegistry.RATION -> "Ration";
            default -> plugin.items().label(product);
        };
    }

    private static Component route(Offer offer, Location origin) {
        Shop shop = offer.shop();
        long metres = Math.round(Math.hypot(shop.at().getX() - origin.getX(), shop.at().getZ() - origin.getZ()));
        TextColor color = switch (shop.color()) {
            case RED_CONCRETE -> NamedTextColor.RED;
            case CYAN_CONCRETE -> NamedTextColor.AQUA;
            case PURPLE_CONCRETE -> NamedTextColor.LIGHT_PURPLE;
            case YELLOW_CONCRETE -> NamedTextColor.GOLD;
            case LIGHT_BLUE_CONCRETE -> TextColor.color(MetroMarket.WATER.rgb());
            case LIME_CONCRETE -> TextColor.color(MetroMarket.FOOD.rgb());
            case PINK_CONCRETE -> TextColor.color(MetroMarket.AID.rgb());
            default -> NamedTextColor.WHITE;
        };
        return Component.text(" [" + offer.price() + " $ · " + metres + " m]", color)
                .hoverEvent(Component.text(shop.name() + " · Guider vers ce distributeur"))
                .clickEvent(ClickEvent.runCommand("/apoc gps " + offer.key()));
    }

    private void market(Player player, Settings pref, String action) {
        if (!plugin.settings().economy().enabled()) {
            Text.info(player, "Les distributeurs sont désactivés.");
            return;
        }
        Location at = player.getLocation();
        var shops = plugin.fixtures().shopsFor(player, SHOP_RADIUS);
        if (action.startsWith("marche@")) {
            Offer offer = find(shops, action);
            if (offer == null) {
                Text.info(player, "Offre indisponible ou hors de portée. Relance /apoc gps marché.");
                return;
            }
            pref.vending = offer;
            pref.destination = null;
            pref.goal = Icon.MARCHE;
            pref.nextShopScan = plugin.clock().now() + 1000;
            player.sendMessage(read(player).text(false));
            return;
        }
        var offers = compare(shops);
        if (offers.isEmpty()) {
            Text.info(player, "Aucun distributeur en service et en stock dans les " + SHOP_RADIUS + " m alentour.");
            return;
        }
        int pages = Math.ceilDiv(offers.size(), PAGE_SIZE);
        int page = 1;
        if (action.startsWith("marche+")) {
            try { page = Math.clamp(Integer.parseInt(action.substring(7)), 1, pages); }
            catch (NumberFormatException ignored) { /* Default to the first page. */ }
        }
        boolean metro = metroLevel(at);
        Text.info(player, (metro ? "Marché du métro" : "Marché") + " · " + SHOP_RADIUS + " m · "
                + plugin.fixtures().trade().balance(player.getInventory()) + " $ en poche");
        Text.info(player, metro ? "Clique sur un prix pour rejoindre le distributeur le plus proche qui a cet article en stock."
                : "Meilleur prix à gauche, offre plus proche à droite si disponible. Clique sur un prix pour le guidage.");
        for (var row : offers.subList((page - 1) * PAGE_SIZE, Math.min(offers.size(), page * PAGE_SIZE))) {
            Component line = Component.text(productName(row.best().product()), NamedTextColor.WHITE).append(route(row.best(), at));
            if (row.nearest().price() > row.best().price()) line = line.append(route(row.nearest(), at));
            player.sendMessage(line);
        }
        if (pages > 1) {
            var nav = Component.text();
            if (page > 1) nav.append(Component.text("[Précédent] ", NamedTextColor.YELLOW)
                    .clickEvent(ClickEvent.runCommand("/apoc gps marche+" + (page - 1))));
            nav.append(Component.text(page + "/" + pages, NamedTextColor.GRAY));
            if (page < pages) nav.append(Component.text(" [Suivant]", NamedTextColor.YELLOW)
                    .clickEvent(ClickEvent.runCommand("/apoc gps marche+" + (page + 1))));
            player.sendMessage(nav.build());
        }
    }

    GpsChart chart(Player player, Gps gps, boolean handheld) {
        Location at = player.getLocation();
        CityLayout city = plugin.scenario().generatedCity() ? CityLayout.of(at.getWorld()) : null;
        var level = GpsTerrain.Level.at(at, city != null);
        double scale = handheld ? settings(player).scale : 2;
        var chart = new GpsChart(handheld ? 128 : HudRadarService.DIAMETER, scale, handheld ? 180 : gps.yaw());
        chart.draw(gps, at.getX(), at.getZ(), terrain.window(at, level, handheld ? (int) (64 * scale) : 56, city));
        if (handheld) {
            var sector = city == null ? null : city.sectorAt(at.getBlockX(), at.getBlockZ());
            String bottom = gps.target() == null ? "X " + at.getBlockX() + "  Z " + at.getBlockZ()
                    : (gps.road() == null ? "" : "Route ") + gps.metres() + "m " + gps.target().name();
            String shortName = sector == null || level != GpsTerrain.Level.SURFACE ? level.label : switch (sector) {
                case RESIDENTIAL -> "Residences";
                case INDUSTRIAL -> "Industrie";
                case MEDICAL -> "Hopital";
                case LAB -> "NEXUS";
                default -> sector.label();
            };
            if (city != null && level != GpsTerrain.Level.SURFACE
                    && city.inSewer(at.getBlockX(), at.getBlockY(), at.getBlockZ())) shortName = "Égouts";
            strip(chart, 0, "N  " + (int) (128 * scale) + "m  " + shortName, 0xb8ede7);
            strip(chart, 117, bottom, gps.target() == null ? 0xc3e6ee : Gps.GUIDE);
            if (gps.target() != null) chart.icon(121, 122, gps.target());
        }
        return chart;
    }

    static void strip(GpsChart chart, int top, String label, int color) {
        for (int i = top; i < top + 11; i++) java.util.Arrays.fill(chart.pixels[i], 0x09161E);
        int start = 3;
        // MinecraftFont indexes its built-in bitmap by byte. Accented Unicode can render as unrelated symbols.
        String plain = java.text.Normalizer.normalize(label, java.text.Normalizer.Form.NFD);
        for (char c : plain.toCharArray()) {
            if (c < 32 || c > 126) continue;
            var glyph = MinecraftFont.Font.getChar(c);
            if (glyph == null) continue;
            if (start + glyph.getWidth() > 116) break;
            for (int y = 0; y < Math.min(9, glyph.getHeight()); y++)
                for (int x = 0; x < glyph.getWidth(); x++)
                    if (glyph.get(y, x)) chart.pixels[top + y + 1][start + x] = color;
            start += glyph.getWidth() + 1;
        }
    }

    static String action(String option) {
        String key = option.toLowerCase(Locale.ROOT);
        return switch (key) {
            case "métro" -> "metro";
            case "égout", "egouts", "égouts" -> "egout";
            case "marché" -> "marche";
            case "vêtements", "vetements", "friperie" -> "habits";
            case "bibliothèque", "biblio" -> "bibliotheque";
            case "bunker" -> "abri";
            case "pillards" -> "camp";
            case "vendre", "receleur", "vente" -> "revente";
            default -> key;
        };
    }

    private void noiseGuide(Player player) {
        var detection = plugin.mobs().awareness(player);
        var noise = plugin.noise();
        player.sendMessage(DetectionGauge.text(detection, noise.personal(player)));
        Text.info(player, switch (detection.state()) {
            case SEEN -> "Coupe la ligne de vue, puis déplace-toi accroupi.";
            case HEARD, SEARCHING -> "Reste caché. Même en silence, ta dernière piste peut encore être suivie.";
            case CALM -> detection.footsteps() ? "Si tu marches debout, un infecté peut t’entendre. Avance accroupi."
                    : "Aucune piste active. Reste hors de vue.";
        });
        if (player.isOnGround() && !player.isInsideVehicle() && !plugin.metro().aboard(player)) {
            double walk = noise.stepReach(player, Footsteps.Sound.WALK);
            double sprint = noise.stepReach(player, Footsteps.Sound.SPRINT);
            Text.info(player, "Infectés ordinaires · Accroupi 0 m · Marche " + (int) Math.ceil(walk)
                    + " m · Course " + (int) Math.ceil(sprint) + " m");
            Text.info(player, "Résonant · Accroupi < 10 m · Marche " + (int) Math.ceil(ResonantHunter.stepReach(walk))
                    + " m · Course " + (int) Math.ceil(ResonantHunter.stepReach(sprint)) + " m · À proximité, reste immobile.");
        }
        var rules = plugin.settings().play().noise();
        Text.info(player, "Portées · Coffre " + (int) Math.ceil(rules.container()) + " m · Verre "
                + (int) Math.ceil(rules.glass()) + " m · Tir " + (int) Math.ceil(rules.gunshot()) + " m · Explosion "
                + (int) Math.ceil(rules.explosion()) + " m");
        Text.info(player, "1 m = 1 bloc. Les secondes indiquent combien de temps les infectés peuvent encore te chercher.");
    }

    public void command(Player player, String option, String line) {
        if (!plugin.sessions().canAssist(player)) {
            Text.error(player, "GPS indisponible pendant cette transition.");
            return;
        }
        Settings pref = settings(player);
        String action = action(option);
        if (action.equals("marche") || action.startsWith("marche@") || action.startsWith("marche+")) {
            market(player, pref, action);
            return;
        }
        switch (action) {
            case "bruit" -> noiseGuide(player);
            case "services" -> {
                if(!plugin.scenario().generatedCity()) {
                    Text.info(player,"Services indisponibles dans ce monde.");
                    return;
                }
                var at=player.getLocation();
                var places=CityLayout.of(player.getWorld()).services().nearest(at.getBlockX(),at.getBlockZ());
                if(places.isEmpty()) { Text.info(player,"Cette ville ne possède pas de relais régionaux."); return; }
                if(line!=null) {
                    for(var place:places) if(place.kind().equalsIgnoreCase(line)) {
                        navigate(player,new org.duckcatmine.apocalypse.scenario.city.CityDirectory.Address(
                                place.kind(),place.label(),place.x(),place.z()));
                        return;
                    }
                    Text.info(player,"Service inconnu. Choisis une enseigne ci-dessous.");
                }
                Text.info(player,"Vallée · Clique sur une enseigne pour rejoindre la plus proche. Distances à vol d’oiseau.");
                var buttons=Component.text();
                for(var place:places) {
                    long distance=Math.round(Math.hypot(place.x()-at.getX(),place.z()-at.getZ()));
                    buttons.append(Component.text("["+place.label()+" "+distance+" m] ",NamedTextColor.YELLOW)
                            .clickEvent(ClickEvent.runCommand("/apoc gps services "+place.kind())));
                }
                player.sendMessage(buttons.build());
            }
            case "carte" -> give(player, pref);
            case "zoom" -> {
                pref.scale = pref.scale == 1 ? .5 : pref.scale == .5 ? 2 : 1;
                Text.info(player, "Carte en main · largeur " + (int) (128 * pref.scale) + " m · nord en haut.");
            }
            case "route", "direct" -> {
                pref.byRoad = action.equals("route");
                Text.info(player, pref.byRoad
                        ? "Guidage par les rues activé. La flèche jaune suit le trajet en surface, puis le cap final."
                        : "Cap direct vers la destination. /apoc gps route pour suivre les rues.");
            }
            case "stop" -> {
                pref.destination = null;
                pref.goal = null;
                pref.metroLine = null;
                pref.vending = null;
                Text.info(player, "Guidage désactivé.");
            }
            case "" -> {
                player.sendMessage(plugin.hudRadar().directions(player));
                Text.info(player, "Orange · lit    Bleu · survivants    Points rouges · infectés en vue");
                Text.info(player, "Bruit récent · source et portée en blocs. /apoc gps bruit pour connaître la portée de tes pas ici.");
                Text.info(player, "Discrétion · ! un pas peut alerter. BRUIT · entendu. PISTE · reste caché. VU · coupe la vue. OK · fin de recherche.");
                Text.info(player, pref.byRoad
                        ? "La flèche jaune suit les rues en surface. Garde un œil sur les obstacles. [direct] pour le cap à vol d’oiseau."
                        : "La flèche jaune indique le cap direct. [route] pour suivre les rues en surface.");
                Text.info(player, "Égouts · Jaune pour les accès, bleu pour les canaux. Suis la couleur de ta ligne de métro.");
                Text.info(player, "M1 orange · M2 cyan · M3 verte · M4 violette · M5 rose");
                if (lines(player)==ALL_LINES) Text.info(player,"M6 rouge · M7 bleue · M8 jaune · M9 blanche");
                var buttons = Component.text();
                for (String name : COMMANDS) {
                    var color = switch (name) {
                        case "carte", "zoom", "route", "direct" -> NamedTextColor.AQUA;
                        case "stop" -> NamedTextColor.GRAY;
                        default -> NamedTextColor.YELLOW;
                    };
                    buttons.append(Component.text("[" + (name.equals("marche") ? "marché" : name) + "] ", color)
                            .clickEvent(ClickEvent.runCommand("/apoc gps " + name)));
                }
                player.sendMessage(buttons.build());
            }
            default -> {
                if (!COMMANDS.contains(action)) { Text.error(player, "Ouvre /apoc gps pour choisir une destination."); return; }
                Icon goal = Icon.valueOf(action.toUpperCase(Locale.ROOT));
                if (goal == Icon.METRO) {
                    if (line != null && !lines(player).contains(line.toUpperCase(Locale.ROOT))) {
                        Text.error(player, "Choisis une ligne disponible ou tape /apoc gps metro pour l’entrée la plus proche.");
                        return;
                    }
                    pref.metroLine = line == null ? null : line.toUpperCase(Locale.ROOT);
                }
                if ((goal == Icon.EAU || goal == Icon.REVENTE) && !plugin.settings().economy().enabled()) {
                    Text.info(player, "Les commerces sont désactivés.");
                    return;
                }
                Gps gps = read(player, goal, false);
                if (gps.target() == null) {
                    Text.info(player, switch (goal) {
                        case EAU -> "Aucun distributeur d’eau disponible dans un rayon de " + SHOP_RADIUS + " m. "
                                + (metroLevel(player.getLocation()) ? "Essaie à la prochaine station." : "Essaie dans une autre rue.");
                        case EGOUT -> "Aucune bouche d’égout accessible dans les secteurs chargés. Essaie dans une autre rue.";
                        case REVENTE -> "Aucun guichet de revente accessible. Vérifie le courant dans le quartier.";
                        default -> "Aucun signal disponible pour cette destination.";
                    });
                    return;
                }
                pref.destination = null;
                pref.goal = goal;
                if (goal == Icon.HABITS) {
                    Text.info(player, "Fouille libre · Deux tonneaux et un coffre. Repère le t-shirt rose à l’entrée.");
                    if (plugin.settings().economy().enabled())
                        Text.info(player, "Atelier · Clic droit sur le métier à tisser près de la vitrine pour acheter une pièce renforcée.");
                }
                if (goal == Icon.REVENTE) {
                    Text.info(player, "Le Receleur · Cherche le guichet vert dans une banque ou sur le quai du butin rare.");
                    Text.info(player, "Clic droit sur la borne. Dans ton sac, choisis un lot avec le clic gauche ou la pile avec le clic droit.");
                }
                player.sendMessage(gps.text(false));
                return;
            }
        }
        player.sendMessage(read(player).text(false));
    }

    private void give(Player player, Settings pref) {
        var inv = player.getInventory();
        for (int slot = 0; slot < inv.getSize(); slot++) {
            ItemStack item = inv.getItem(slot);
            if (plugin.items().is(item, ItemRegistry.RADAR)) {
                configure(item);
                inv.setItem(slot, item);
                Text.info(player, "Ta carte est déjà dans ton inventaire. Tiens-la en main pour la lire.");
                return;
            }
        }
        boolean freeHand = inv.getItemInOffHand().isEmpty();
        if (!freeHand && inv.firstEmpty() < 0) { Text.error(player, "Libère une case pour la carte."); return; }
        long now = plugin.clock().now();
        if (now - pref.issued < 60_000) { Text.info(player, "Attends une minute entre deux cartes."); return; }
        ItemStack radar = plugin.items().create(ItemRegistry.RADAR, 1);
        if (freeHand) inv.setItemInOffHand(radar);
        else inv.setItem(inv.firstEmpty(), radar);
        pref.issued = now;
        Text.info(player, "Carte GPS reçue · tiens-la en main. /apoc gps zoom change l’échelle.");
    }

    private static final Map<Integer, Byte> PALETTE = new HashMap<>();
    static byte color(int rgb) { return PALETTE.computeIfAbsent(rgb, value -> MapPalette.matchColor(new Color(value))); }
    private static final class State { long frame = -1; boolean contacts; byte[] last; }
    private final class Renderer extends MapRenderer {
        final Map<UUID, State> states = new HashMap<>();
        private long frame;
        Renderer() { super(true); }
        @Override public void render(MapView map, MapCanvas canvas, Player viewer) {
            boolean active = plugin.sessions().canAssist(viewer);
            State state = states.computeIfAbsent(viewer.getUniqueId(), ignored -> new State());
            if (!active && state.frame < 0 && state.last != null) return;
            if (active && state.frame >= 0) {
                if (state.frame == frame) return;
                // Keep the ten-tick terrain cadence in quiet areas. Show or erase contacts on the next scan.
                if (frame == state.frame + 1 && !state.contacts && plugin.sightings().snapshot(viewer).isEmpty()) return;
            }
            state.frame = active ? frame : -1;
            byte[] pixels = new byte[128 * 128];
            if (active) {
                Gps gps = read(viewer, null, true);
                state.contacts = gps.pins().stream().anyMatch(pin -> pin.icon() == Icon.INFECTE);
                GpsChart chart = chart(viewer, gps, true);
                for (int i = 0; i < pixels.length; i++) pixels[i] = color(chart.pixels[i / 128][i % 128]);
            } else java.util.Arrays.fill(pixels, color(GpsTerrain.UNKNOWN));
            for (int i = 0; i < pixels.length; i++)
                if (state.last == null || state.last[i] != pixels[i]) canvas.setPixel(i % 128, i / 128, pixels[i]);
            state.last = pixels;
        }
    }

    public String selfTest(Location street) {
        World world = street.getWorld();
        if (!plugin.scenario().isScenarioWorld(world) || !world.getPlayers().isEmpty())
            throw new IllegalStateException("Test GPS réservé à une ville vide");
        var test = new GpsTerrain();
        test.begin(world, plugin.scenario().epoch(), 1, 1);
        CityLayout city = CityLayout.of(world);
        int count = world.getLoadedChunks().length;
        Gps.sewerPin(street, city);
        var surface = test.window(street, GpsTerrain.Level.SURFACE, 128, city);
        int x = street.getBlockX(), z = street.getBlockZ();
        if (surface.color(x, z) == GpsTerrain.UNKNOWN || surface.color(x + 512, z) != GpsTerrain.UNKNOWN
                || world.getLoadedChunks().length != count) throw new IllegalStateException("Relevé de surface GPS incorrect");
        var chart = new GpsChart(128, 1, 180);
        chart.draw(new Gps(null, List.of()), x + .5, z + .5, surface);
        strip(chart, 0, "N  128m  Métro", 0xb8ede7);
        if (color(chart.pixels[64][64]) == color(GpsTerrain.UNKNOWN)) throw new IllegalStateException("Position GPS absente");
        if (java.util.stream.IntStream.of(GpsTerrain.STREET, GpsTerrain.CURB, GpsTerrain.FOOTPATH, GpsTerrain.GREEN)
                .map(rgb -> color(rgb)).distinct().count() != 4)
            throw new IllegalStateException("Sol, trottoir, sentier et verdure confondus sur la carte en main");
        if (java.util.stream.IntStream.of(GpsTerrain.FLOOR, GpsTerrain.WATER, GpsTerrain.LADDER, GpsTerrain.EXIT,
                GpsTerrain.M1, GpsTerrain.M2, GpsTerrain.M3, GpsTerrain.M4, GpsTerrain.M5, GpsTerrain.GRATE,
                GpsTerrain.RAIL).map(rgb -> color(rgb)).distinct().count() != 11)
            throw new IllegalStateException("Repères des égouts confondus sur la carte en main");
        return "surface, égouts, carte en main et palette des rues vérifiées sans charger de chunk";
    }
}
