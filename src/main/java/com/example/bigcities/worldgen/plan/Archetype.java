package com.example.bigcities.worldgen.plan;

import com.example.bigcities.worldgen.plan.LandmarkDef.District;

import java.util.List;

/**
 * Personality of one tile of a capital, so the nine tiles are nine different quarters instead of nine copies:
 * each one gets its own dominant district type, landmark mix, central square style and street layout.
 * A stand-alone city (and the centre tile of a capital) uses CENTER, which changes nothing compared to the classic layout.
 */
public enum Archetype {
    CENTER(0, District.CENTER), MARKET(4, District.CENTER), ARTISAN(2, District.ARTISAN), RESIDENTIAL(0, District.RESIDENTIAL),
    GARDENS(5, District.RESIDENTIAL), INN(6, District.INN), TEMPLE(2, District.PLAZA), SCHOLARS(1, District.CENTER), GARRISON(3, District.ARTISAN);

    /** The eight archetypes handed out to the non-central tiles. */
    public static final List<Archetype> OUTER = List.of(MARKET, ARTISAN, RESIDENTIAL, GARDENS, INN, TEMPLE, SCHOLARS, GARRISON);

    /** Central square style, see PlazaPainter (0 = market square with fountain). */
    public final int plazaStyle;
    private final District role;

    Archetype(int plazaStyle, District role) { this.plazaStyle = plazaStyle; this.role = role; }

    public District role() { return role; }

    /** Multiplier of a landmark group's weight; 1 for CENTER (classic city), 0.8 for groups the quarter does not care about. */
    public double landmarkMult(String group) {
        if (this == CENTER) return 1.0;
        double m = switch (this) {
            case MARKET -> switch (group) { case "covered_market" -> 6; case "fishmonger" -> 3; case "bakery" -> 2.2; case "warehouse" -> 2; case "tavern" -> 1.4; default -> 0.8; };
            case ARTISAN -> switch (group) { case "forge" -> 4; case "butcher" -> 2.2; case "library" -> 1.5; case "warehouse" -> 1.6; case "bakery" -> 1.3; default -> 0.7; };
            case RESIDENTIAL -> switch (group) { case "tenement" -> 2.6; case "well_fountain" -> 2; case "bakery" -> 1.6; case "church" -> 1.5; case "kitchen" -> 1.2; default -> 0.7; };
            case GARDENS -> switch (group) { case "mill" -> 4; case "stables" -> 2.4; case "well_fountain" -> 2; case "bakery" -> 1.5; case "butcher" -> 1.4; default -> 0.6; };
            case INN -> switch (group) { case "tavern" -> 4.5; case "kitchen" -> 4; case "bakery" -> 1.6; case "fishmonger" -> 1.5; case "tenement" -> 1.3; default -> 0.6; };
            case TEMPLE -> switch (group) { case "church" -> 8; case "library" -> 2.5; case "well_fountain" -> 2.2; case "bakery" -> 1.4; default -> 0.6; };
            case SCHOLARS -> switch (group) { case "library" -> 7; case "church" -> 2; case "kitchen" -> 1.5; case "town_hall" -> 1.0; default -> 0.6; };
            case GARRISON -> switch (group) { case "forge" -> 3.2; case "stables" -> 5; case "warehouse" -> 3; case "tavern" -> 1.4; case "butcher" -> 1.6; default -> 0.5; };
            default -> 1.0;
        };
        return m;
    }

    public double workshopMult() {
        return switch (this) { case ARTISAN, GARRISON -> 1.6; case MARKET -> 1.3; case RESIDENTIAL -> 0.6; case GARDENS -> 0.7; default -> 1.0; };
    }

    public double enclaveMult() {
        return switch (this) { case GARDENS -> 3.2; case RESIDENTIAL -> 1.4; case SCHOLARS -> 1.5; case GARRISON, MARKET -> 0.3; default -> 1.0; };
    }
}
