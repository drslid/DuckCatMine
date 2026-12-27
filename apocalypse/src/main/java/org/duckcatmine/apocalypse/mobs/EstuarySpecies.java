package org.duckcatmine.apocalypse.mobs;

import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.*;
import org.duckcatmine.apocalypse.DuckCatApocalypse;
import org.duckcatmine.apocalypse.scenario.city.Estuary;

/** Native animated bodies inherit the director's reservation, wave, vision and noise rules. */
enum EstuarySpecies {
    SILT("Dévoreur de vase",Guardian.class,1.3,Sound.ENTITY_GUARDIAN_ATTACK,"thermal"),
    ABYSS("Sonde des abysses",Guardian.class,1.95,Sound.ENTITY_ELDER_GUARDIAN_CURSE,"marksman"),
    RAT("Rat des drains",Silverfish.class,1.55,Sound.ENTITY_SILVERFISH_HURT,"silent_boots"),
    ASH("Veilleur des cendres",Husk.class,1.04,Sound.ENTITY_HUSK_HURT,"carbine"),
    FROST("Naufragé du gel",Stray.class,1.02,Sound.ENTITY_STRAY_AMBIENT,"backpack");

    private final String label;
    private final Class<? extends Mob> body;
    private final double scale;
    final Sound cry;
    final String reward;
    EstuarySpecies(String label,Class<? extends Mob> body,double scale,Sound cry,String reward) {
        this.label=label; this.body=body; this.scale=scale; this.cry=cry; this.reward=reward;
    }

    private static final NamespacedKey KEY=NamespacedKey.fromString("duckcatmine:estuary_species");
    static EstuarySpecies of(Entity e) {
        String name=e.getPersistentDataContainer().get(KEY,PersistentDataType.STRING);
        if(name!=null) for(var type:values()) if(type.name().equals(name)) return type;
        return null;
    }
    static EstuarySpecies land(Location at,int roll) {
        if(roll>=12) return null;
        return switch(org.duckcatmine.apocalypse.scenario.city.CityLayout.of(at.getWorld()).district(at.getBlockX(),at.getBlockZ())) {
            case "Hauts de givre" -> FROST;
            case "Salines rouges","Forges mortes" -> ASH;
            default -> null;
        };
    }

    Mob spawn(DuckCatApocalypse plugin,String kind,Location at) {
        var mob=at.getWorld().spawn(at,body,m->{
            m.setPersistent(false);
            m.setSilent(true);
            m.setRemoveWhenFarAway(false);
            m.customName(Component.text(label));
            m.getAttribute(Attribute.SCALE).setBaseValue(scale);
            m.getPersistentDataContainer().set(KEY,PersistentDataType.STRING,name());
            m.getPersistentDataContainer().set(plugin.keys().spawned,PersistentDataType.BYTE,(byte)1);
            if(m instanceof Stray) m.getEquipment().clear();
            if(m instanceof Zombie zombie) zombie.setAdult();
        });
        if(!mob.isValid()) return null;
        plugin.mobs().adopt(mob,kind);
        if(this==ABYSS) {
            var max=mob.getAttribute(Attribute.MAX_HEALTH);
            max.setBaseValue(Math.min(1024,max.getBaseValue()*3));
            mob.setHealth(max.getValue());
        }
        InfectedAudio.CRY.play(mob.getEyeLocation(),cry,.6f,this==ABYSS?.58f:1.15f);
        return mob;
    }

    void attack(Player player) {
        var effect=switch(this) {
            case RAT -> PotionEffectType.POISON;
            case ASH -> PotionEffectType.HUNGER;
            case FROST -> PotionEffectType.SLOWNESS;
            case ABYSS -> PotionEffectType.DARKNESS;
            case SILT -> PotionEffectType.WEAKNESS;
        };
        player.addPotionEffect(new PotionEffect(effect,60,0));
    }
}
