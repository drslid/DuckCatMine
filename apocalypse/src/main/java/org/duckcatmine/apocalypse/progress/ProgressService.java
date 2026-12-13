package org.duckcatmine.apocalypse.progress;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.Text;
import org.duckcatmine.apocalypse.config.ApocalypseConfig;
import org.duckcatmine.apocalypse.core.Durations;
import org.duckcatmine.apocalypse.persistence.PersistenceException;
import org.duckcatmine.apocalypse.persistence.Store;
import org.duckcatmine.apocalypse.scenario.ProtectionListener;
import org.duckcatmine.apocalypse.session.ProfileCodec;
import org.duckcatmine.apocalypse.items.SpeedBoots;
import org.duckcatmine.apocalypse.survival.RadioMission;

/**
 * Points and skills of a life (spec §17). Points are shared by valid damage contributions within a bounded window (no
 * overkill, no cancelled hits); skills are bounded attribute modifiers that exist only in Ground Zero and vanish with the
 * life. Successful extractions also grant permanent crafting schematics across lives.
 */
public final class ProgressService implements Listener {
    public enum Skill {
        VITALITY("vitality", "Vitalité", "PV max"),
        STRENGTH("strength", "Force", "dégâts contre les infectés"),
        ENDURANCE("endurance", "Endurance", "vitesse de déplacement"),
        MELEE("melee", "Mêlée", "dégâts au corps à corps"),
        BREATH("breath", "Souffle", "respiration sous l'eau");

        final String id;
        final String label;
        final String effect;

        Skill(String id, String label, String effect) {
            this.id = id;
            this.label = label;
            this.effect = effect;
        }

        static Skill byId(String id) {
            if ("vitalite".equalsIgnoreCase(id) || "vitalité".equalsIgnoreCase(id)) return VITALITY;
            if ("force".equalsIgnoreCase(id)) return STRENGTH;
            for (Skill skill : values()) if (skill.id.equalsIgnoreCase(id)) return skill;
            return null;
        }
    }

    private static final class Life {
        final String run;
        final int extractions;
        int points;
        long startedAt;
        final Map<Skill, Integer> ranks = new LinkedHashMap<>();

        Life(String run, int extractions) {
            this.run = run;
            this.extractions = extractions;
        }
    }

    private record Hit(double damage, long at, String run) {
    }

    private final DuckCatApocalypse plugin;
    private final Map<UUID, Life> lives = new HashMap<>();
    private final Map<UUID, Map<UUID, Hit>> contributions = new HashMap<>();
    private final NamespacedKey vitalityKey;
    private final NamespacedKey enduranceKey;
    private final NamespacedKey meleeKey;
    private final NamespacedKey breathKey;

    public ProgressService(DuckCatApocalypse plugin) {
        this.plugin = plugin;
        vitalityKey = new NamespacedKey(plugin, "skill_vitality");
        enduranceKey = new NamespacedKey(plugin, "skill_endurance");
        meleeKey = new NamespacedKey(plugin, "skill_melee");
        breathKey = new NamespacedKey(plugin, "skill_breath");
    }

    static String encode(Map<Skill, Integer> ranks) {
        StringBuilder out = new StringBuilder();
        for (Map.Entry<Skill, Integer> entry : ranks.entrySet()) {
            if (entry.getValue() <= 0) continue;
            if (!out.isEmpty()) out.append(',');
            out.append(entry.getKey().id).append('=').append(entry.getValue());
        }
        return out.toString();
    }

    static Map<Skill, Integer> decode(String text, int maxRank) {
        Map<Skill, Integer> ranks = new LinkedHashMap<>();
        for (Skill skill : Skill.values()) ranks.put(skill, 0);
        if (text == null || text.isBlank()) return ranks;
        for (String part : text.split(",")) {
            String[] pair = part.split("=", 2);
            Skill skill = pair.length == 2 ? Skill.byId(pair[0].trim()) : null;
            if (skill == null) continue;
            try {
                ranks.put(skill, Math.max(0, Math.min(maxRank, Integer.parseInt(pair[1].trim()))));
            } catch (NumberFormatException ignored) {
                // a damaged value counts as rank 0
            }
        }
        return ranks;
    }

    /** Points spent on the ranks a life already has. */
    static int spent(Map<Skill, Integer> ranks, java.util.List<Integer> costs) {
        int total = 0;
        for (int rank : ranks.values()) for (int k = 0; k < Math.min(rank, costs.size()); k++) total += costs.get(k);
        return total;
    }

    private ApocalypseConfig.Progression rules() {
        return plugin.settings().play().progression();
    }

    private Life life(Player player) {
        String run = plugin.sessions().runOf(player);
        if (run == null) return null;
        UUID id = player.getUniqueId();
        Life life = lives.get(id);
        if (life != null && life.run.equals(run)) return life;
        record Snapshot(Store.Progress progress, int extractions) {}
        Snapshot saved = plugin.database().call(c -> new Snapshot(Store.progress(c, run), Store.extractionCount(c, id)));
        Store.Progress stored = saved.progress();
        life = new Life(run, saved.extractions());
        if (stored != null && stored.alive()) {
            life.points = stored.points();
            life.startedAt = stored.startedAt();
            life.ranks.putAll(decode(stored.skills(), rules().maxRank()));
        } else {
            life.startedAt = plugin.clock().now();
            for (Skill skill : Skill.values()) life.ranks.put(skill, 0);
        }
        lives.put(id, life);
        return life;
    }

    /** Invalidate both the points and schematics after the extraction transaction commits, including on recovery. */
    public void extracted(UUID player) {
        lives.remove(player);
    }

    /** Personal career count. The read-only recipe catalogue is also available outside Ground Zero. */
    public int extractions(Player player) {
        Life life = plugin.sessions().isSurvivor(player) ? life(player) : null;
        if (life != null) return life.extractions;
        UUID id = player.getUniqueId();
        return plugin.database().call(c -> Store.extractionCount(c, id));
    }

    /** Points of the current life (for the panel), or 0 outside Ground Zero. */
    public int points(Player player) {
        Life life = plugin.sessions().isSurvivor(player) ? life(player) : null;
        return life == null ? 0 : life.points;
    }

    /** How long the current life has lasted, in scenario time. */
    public long lifeMillis(Player player) {
        Life life = plugin.sessions().isSurvivor(player) ? life(player) : null;
        return life == null ? 0 : Math.max(0, plugin.clock().now() - life.startedAt);
    }

    /** Skill ranks of the current life by skill id (for the panel). */
    public Map<String, Integer> ranks(Player player) {
        Map<String, Integer> result = new LinkedHashMap<>();
        Life life = plugin.sessions().isSurvivor(player) ? life(player) : null;
        if (life != null) life.ranks.forEach((skill, rank) -> result.put(skill.id, rank));
        return result;
    }

    static double bonusHealth(int tier, int rank, double perRank) {
        return 2 * tier + rank * perRank;
    }

    static double strength(int tier, int rank, double perRank) {
        return 1 + .10 * tier + rank * perRank;
    }

    /** Apply once, before resistances and the final contribution calculation. Never increase PvP or animal damage. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onStrength(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity mob) || !plugin.mobs().isScenarioMob(mob)
                || !plugin.scenario().isEnabled() || !plugin.scenario().isScenarioWorld(mob.getWorld())) return;
        Player attacker = event.getDamageSource().getCausingEntity() instanceof Player p ? p : ProtectionListener.attacker(event.getDamager());
        if (attacker == null || attacker.isDead() || !plugin.sessions().isSurvivor(attacker)) return;
        Life life = life(attacker);
        if (life == null) return;
        double factor = strength(plugin.threat().tier(), life.ranks.getOrDefault(Skill.STRENGTH, 0), rules().strengthPerRank());
        if (factor > 1) event.setDamage(event.getDamage() * factor);
    }

    // ------------------------------------------------------------------ points

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity mob) || !plugin.mobs().isScenarioMob(mob)) return;
        Player attacker = event.getDamageSource().getCausingEntity() instanceof Player player ? player : ProtectionListener.attacker(event.getDamager());
        if (attacker == null || !plugin.sessions().isSurvivor(attacker)) return;
        String run = plugin.sessions().runOf(attacker);
        if (run == null) return;
        double dealt = Math.min(event.getFinalDamage(), Math.max(0, mob.getHealth()));
        if (dealt <= 0) return;
        long now = plugin.clock().now();
        contributions.computeIfAbsent(mob.getUniqueId(), id -> new HashMap<>())
                .merge(attacker.getUniqueId(), new Hit(dealt, now, run), (old, add) -> new Hit(old.run.equals(add.run) ? old.damage + add.damage : add.damage, now, add.run));
    }

    public void forget(UUID mob) {
        contributions.remove(mob);
    }

    /** The infected died: its points are shared by recent contributions of survivors still in the same life. */
    public void onKill(LivingEntity mob, ApocalypseConfig.Archetype archetype) {
        Map<UUID, Hit> hits = contributions.remove(mob.getUniqueId());
        if (hits == null || archetype == null || archetype.points() <= 0) return;
        long now = plugin.clock().now();
        long window = rules().contributionWindowSeconds() * 1000L;
        Map<Player, Double> valid = new LinkedHashMap<>();
        double total = 0;
        for (Map.Entry<UUID, Hit> entry : hits.entrySet()) {
            Player player = plugin.getServer().getPlayer(entry.getKey());
            Hit hit = entry.getValue();
            if (player == null || player.isDead() || !plugin.sessions().isSurvivor(player) || now - hit.at > window
                    || !hit.run.equals(plugin.sessions().runOf(player))) continue;
            valid.put(player, hit.damage);
            total += hit.damage;
        }
        if (total <= 0) return;
        for (Map.Entry<Player, Double> entry : valid.entrySet()) {
            int share = (int) Math.round(archetype.points() * plugin.threat().rewardMultiplier() * entry.getValue() / total);
            if (share > 0) award(entry.getKey(), share, archetype.name());
        }
    }

    private void award(Player player, int points, String what) {
        Life life = life(player);
        if (life == null) return;
        life.points += points;
        UUID id = player.getUniqueId();
        String run = life.run;
        plugin.database().submit(c -> {
            Store.addPoints(c, run, id, points);
            return null;
        });
        int available = life.points - spent(life.ranks, rules().skillCosts());
        Skill next = cheapest(life);
        String hint = next != null && available >= cost(life, next) ? " — compétence disponible : /apocalypse skills" : "";
        player.sendActionBar(Component.text("+" + points + " points (" + what + ")" + hint, NamedTextColor.YELLOW));
    }

    /** Reflect the mission reward in the skills view only after SQLite has committed it. */
    public boolean recordRadio(Player player, String run, int step) {
        Life life = life(player);
        if (life == null || !life.run.equals(run)) return false;
        UUID id = player.getUniqueId();
        if (!plugin.database().call(c -> RadioMission.record(c, id, run, step))) return false;
        if (step + 1 == RadioMission.STEPS) life.points += RadioMission.REWARD;
        return true;
    }

    private Skill cheapest(Life life) {
        Skill best = null;
        for (Skill skill : Skill.values()) {
            if (life.ranks.getOrDefault(skill, 0) >= rules().maxRank()) continue;
            if (best == null || cost(life, skill) < cost(life, best)) best = skill;
        }
        return best;
    }

    private int cost(Life life, Skill skill) {
        int rank = life.ranks.getOrDefault(skill, 0);
        return rank >= rules().maxRank() ? Integer.MAX_VALUE : rules().skillCosts().get(rank);
    }

    // ------------------------------------------------------------------ skills

    public void skills(Player player, String[] args) {
        if (!plugin.sessions().isSurvivor(player) || player.isDead() || plugin.sessions().isTransitioning(player)) {
            Text.info(player, "Les compétences n'existent que dans Ground Zero.");
            return;
        }
        Life life = life(player);
        if (life == null) return;
        if (args.length >= 3 && args[1].equalsIgnoreCase("up")) {
            Skill skill = Skill.byId(args[2]);
            if (skill == null) {
                Text.error(player, "Utilise vitalite, force, endurance, melee ou breath.");
                return;
            }
            upgrade(player, life, skill);
            return;
        }
        int available = life.points - spent(life.ranks, rules().skillCosts());
        Text.info(player, "Cette vie · " + available + " points disponibles sur " + life.points + " · Rangs perdus à la mort.");
        Text.info(player, waveBonus());
        Text.info(player, "Bottes de rapidité " + SpeedBoots.forRank(plugin.threat().rank()).name()
                + " · Fouille les commerces ou traque un Sprinteur.");
        for (Skill skill : Skill.values()) {
            int rank = life.ranks.getOrDefault(skill, 0);
            String bonus = switch (skill) {
                case VITALITY -> number(rules().vitalityPerRank());
                case STRENGTH -> number(100 * rules().strengthPerRank()) + " %";
                case ENDURANCE -> number(100 * rules().endurancePerRank()) + " %";
                case MELEE -> number(100 * rules().meleePerRank()) + " %";
                case BREATH -> number(rules().breathPerRank());
            };
            Component line = Component.text("• " + skill.label + " " + rank + "/" + rules().maxRank() + " · +" + bonus
                    + " " + skill.effect + " par rang ", NamedTextColor.GRAY);
            if (rank < rules().maxRank()) {
                int cost = cost(life, skill);
                line = line.append(Component.text("[+1 : " + cost + " pts]", available >= cost ? NamedTextColor.GREEN : NamedTextColor.DARK_GRAY)
                        .clickEvent(ClickEvent.runCommand("/apocalypse skills up " + skill.id)));
            }
            player.sendMessage(line);
        }
    }

    private void upgrade(Player player, Life life, Skill skill) {
        int rank = life.ranks.getOrDefault(skill, 0);
        if (rank >= rules().maxRank()) {
            Text.info(player, skill.label + " est déjà au maximum.");
            return;
        }
        int available = life.points - spent(life.ranks, rules().skillCosts());
        int cost = cost(life, skill);
        if (available < cost) {
            Text.error(player, "Il manque " + (cost - available) + " points pour " + skill.label + " " + (rank + 1) + ".");
            return;
        }
        Map<Skill, Integer> next = new LinkedHashMap<>(life.ranks);
        next.put(skill, rank + 1);
        String encoded = encode(next);
        String run = life.run;
        boolean saved;
        try {
            saved = plugin.database().call(c -> Store.setSkills(c, run, encoded));
        } catch (PersistenceException e) {
            saved = false;
        }
        if (!saved) {
            Text.error(player, "Sauvegarde indisponible : compétence non attribuée.");
            return;
        }
        life.ranks.put(skill, rank + 1);
        applyProfile(player, player.getHealth() + (skill == Skill.VITALITY ? rules().vitalityPerRank() : 0));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.2f);
        Text.good(player, skill.label + " passe au rang " + (rank + 1) + ".");
    }

    private static String number(double value) {
        return java.text.NumberFormat.getNumberInstance(java.util.Locale.FRANCE).format(value);
    }

    public String waveBonus() {
        int tier = plugin.threat().tier();
        return "Renfort collectif · +" + (2 * tier) + " PV max · +" + (10 * tier) + " % contre les infectés"
                + (tier < 10 ? " · Prochain palier à la vague " + (20 * (tier + 1)) : " · Maximum atteint");
    }

    public void refreshTier() {
        var world = plugin.scenario().world();
        if (world == null) return;
        for (Player player : world.getPlayers()) {
            if (plugin.sessions().isSurvivor(player) && !plugin.sessions().isTransitioning(player)) apply(player);
        }
    }

    /** Reapplication never heals a wound or stacks a second bonus. */
    public void apply(Player player) {
        applyProfile(player, player.getHealth());
    }

    /** A fresh life gets its whole collective health pool, even when joining a late wave. */
    public void startLife(Player player) {
        apply(player);
        if (plugin.sessions().isSurvivor(player) && !player.isDead()) player.setHealth(ProfileCodec.maxHealth(player));
    }

    /** Inventory restoration can clamp HP to 20 before the survivor's transient modifiers have been installed. */
    public void applyProfile(Player player, double health) {
        clear(player);
        if (!plugin.sessions().isSurvivor(player) || player.isDead()) return;
        Life life = life(player);
        if (life == null) return;
        ApocalypseConfig.Progression rules = rules();
        double extra = bonusHealth(plugin.threat().tier(), life.ranks.getOrDefault(Skill.VITALITY, 0), rules.vitalityPerRank());
        modifier(player, Attribute.MAX_HEALTH, vitalityKey, extra, AttributeModifier.Operation.ADD_NUMBER);
        double restored = Math.min(ProfileCodec.maxHealth(player), health);
        if (restored > 0 && player.getHealth() != restored) player.setHealth(restored);
        modifier(player, Attribute.MOVEMENT_SPEED, enduranceKey, life.ranks.getOrDefault(Skill.ENDURANCE, 0) * rules.endurancePerRank(),
                AttributeModifier.Operation.MULTIPLY_SCALAR_1);
        modifier(player, Attribute.ATTACK_DAMAGE, meleeKey, life.ranks.getOrDefault(Skill.MELEE, 0) * rules.meleePerRank(),
                AttributeModifier.Operation.MULTIPLY_SCALAR_1);
        modifier(player, Attribute.OXYGEN_BONUS, breathKey, life.ranks.getOrDefault(Skill.BREATH, 0) * rules.breathPerRank(),
                AttributeModifier.Operation.ADD_NUMBER);
    }

    public void clear(Player player) {
        remove(player, Attribute.MAX_HEALTH, vitalityKey);
        remove(player, Attribute.MOVEMENT_SPEED, enduranceKey);
        remove(player, Attribute.ATTACK_DAMAGE, meleeKey);
        remove(player, Attribute.OXYGEN_BONUS, breathKey);
    }

    private static void remove(Player player, Attribute attribute, NamespacedKey key) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null) instance.removeModifier(key);
    }

    /** The life ended: progression is gone. */
    public void endLife(Player player) {
        clear(player);
        lives.remove(player.getUniqueId());
    }

    private static void modifier(Player player, Attribute attribute, NamespacedKey key, double amount, AttributeModifier.Operation operation) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null || amount <= 0) return;
        instance.addTransientModifier(new AttributeModifier(key, amount, operation));
    }

    // ------------------------------------------------------------------ statistics

    public void stats(Player player) {
        UUID id = player.getUniqueId();
        Store.Career career = plugin.database().call(c -> Store.career(c, id));
        if (plugin.sessions().isSurvivor(player)) {
            Life life = life(player);
            String run = plugin.sessions().runOf(player);
            Store.Progress stored = run == null ? null : plugin.database().call(c -> Store.progress(c, run));
            if (life != null && stored != null) {
                long alive = Math.max(0, plugin.clock().now() - stored.startedAt());
                Text.info(player, "Vie en cours : " + Durations.clock(alive) + " | éliminations : " + stored.kills() + " | points : " + life.points
                        + " (disponibles : " + (life.points - spent(life.ranks, rules().skillCosts())) + ")");
                StringBuilder skills = new StringBuilder("Compétences :");
                for (Skill skill : Skill.values()) skills.append(' ').append(skill.label).append(' ').append(life.ranks.getOrDefault(skill, 0)).append('/').append(rules().maxRank());
                Text.info(player, skills + " — /apocalypse skills");
            }
        }
        Text.info(player, "Carrière : " + career.lives() + " vie(s) | meilleure survie " + Durations.clock(career.bestSurvivalMs())
                + " | points cumulés " + career.careerPoints());
        int completed = extractions(player);
        String plans = switch (completed) {
            case 0 -> "Turbine à la première extraction, jetpack à la deuxième.";
            case 1 -> "Turbine débloquée. Encore une extraction pour le jetpack.";
            default -> "Turbine et jetpack débloqués.";
        };
        Text.info(player, "Extractions réussies " + completed + " | Schémas permanents · " + plans + " /apoc recipes jetpack");
    }
}
