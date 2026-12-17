package org.duckcatmine.apocalypse.scenario.city;

import java.util.Locale;

/** Kind of searchable place; each has its own loot table in config.yml. */
public enum PlaceType {
    HOUSE("Logement"),
    KITCHEN("Cuisine"),
    BATHROOM("Salle de bains"),
    BEDROOM("Chambre"),
    CELLAR("Cave"),
    SURVIVOR("Réserve barricadée"),
    FIRESTATION("Caserne de pompiers"),
    HARDWARE("Quincaillerie"),
    TRIAGE("Soins d’urgence"),
    PATROL("Poste de garde"),
    QUARANTINE("Quarantaine"),
    RESERVE("Armurerie sécurisée"),
    MARKET("Rayon du supermarché"),
    MOTORPOOL("Atelier mécanique"),
    SHOP("Commerce"),
    CAFE("Café"),
    BAR("Bar"),
    SALON("Salon de coiffure"),
    REPAIR_SHOP("Atelier de réparation"),
    CLOTHING("Boutique de vêtements"),
    RESTAURANT("Restaurant"),
    SCHOOL("École"),
    TOWN_HALL("Mairie"),
    BANK("Banque"),
    CHURCH("Église catholique"),
    STOCKPILE("Réserve de cave"),
    SUPERMARKET("Supermarché"),
    PHARMACY("Pharmacie"),
    HOSPITAL("Hôpital"),
    POLICE("Poste de police"),
    GARAGE("Garage"),
    WAREHOUSE("Entrepôt"),
    GAS_STATION("Station-service"),
    FARM("Ferme"),
    LAB("Laboratoire NEXUS"),
    MILITARY("Barrage militaire"),
    ARMORY("Armurerie"),
    AIRDROP("Caisse de ravitaillement"),
    CACHE("Cache au trésor"),
    SUBLEVEL("Réserve souterraine"),
    HUNTING("Chasse et plein air"),
    LIBRARY("Bibliothèque"),
    GREENHOUSE("Serre maraîchère"),
    FACTORY("Usine de pièces"),
    RAIDER_CAMP("Camp de pillards"),
    BUNKER("Abri de défense civile");

    private final String label;

    PlaceType(String label) {
        this.label = label;
    }

    /** Keep historical loot ids for existing worlds and their custom tables. */
    PlaceType inModule() {
        return switch (this) {
            case POLICE -> PATROL;
            case HOSPITAL, PHARMACY -> TRIAGE;
            case MILITARY -> QUARANTINE;
            case ARMORY -> RESERVE;
            case SUPERMARKET -> MARKET;
            case GARAGE, GAS_STATION -> MOTORPOOL;
            default -> this;
        };
    }

    public String label() {
        return label;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static PlaceType byId(String id) {
        for (PlaceType type : values()) if (type.id().equals(id)) return type;
        return null;
    }
}
