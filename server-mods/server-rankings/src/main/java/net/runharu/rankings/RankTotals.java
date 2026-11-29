package net.runharu.rankings;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;

public final class RankTotals {
    private RankTotals() {}
    public static final List<String> DISTANCES = List.of(
        "walk_one_cm", "crouch_one_cm", "sprint_one_cm", "walk_on_water_one_cm",
        "walk_under_water_one_cm", "swim_one_cm", "fly_one_cm", "aviate_one_cm",
        "boat_one_cm", "minecart_one_cm", "horse_one_cm", "pig_one_cm",
        "strider_one_cm", "climb_one_cm");
    public record Totals(long kills, long mined, long cm, long deaths) {}
    public static Totals fromJson(JsonObject root) {
        JsonObject stats = object(root, "stats"), custom = object(stats, "minecraft:custom");
        long mined = 0, cm = 0;
        for (JsonElement value : object(stats, "minecraft:mined").asMap().values()) mined += count(value);
        for (String key : DISTANCES) cm += count(custom.get("minecraft:" + key));
        return new Totals(count(custom.get("minecraft:mob_kills")), mined, cm, count(custom.get("minecraft:deaths")));
    }
    private static JsonObject object(JsonObject parent, String key) {
        JsonElement value = parent.get(key);
        return value != null && value.isJsonObject() ? value.getAsJsonObject() : new JsonObject();
    }
    private static long count(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return 0;
        try { return Math.max(0, Math.min(Integer.MAX_VALUE, value.getAsLong())); }
        catch (NumberFormatException ex) { return 0; }
    }
    public static int score(long value) { return (int) Math.max(0, Math.min(Integer.MAX_VALUE, value)); }
}
