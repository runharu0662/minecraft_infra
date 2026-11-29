package net.runharu.rankings;
import com.google.gson.JsonParser;
import org.junit.Test;
import static org.junit.Assert.*;
public class RankTotalsTest {
    @Test public void historyIncludesModdedMiningAndVehiclesButNotFalling() {
        var totals = RankTotals.fromJson(JsonParser.parseString("""
            {"stats":{"minecraft:mined":{"minecraft:stone":100,"mekanism:osmium_ore":23},
            "minecraft:custom":{"minecraft:mob_kills":42,"minecraft:player_kills":7,"minecraft:deaths":9,
            "minecraft:walk_one_cm":1250,"minecraft:sprint_one_cm":2750,
            "minecraft:boat_one_cm":10000,"minecraft:fall_one_cm":9000}}}
            """).getAsJsonObject());
        assertEquals(new RankTotals.Totals(42,123,14000,9), totals);
    }
    @Test public void sumsUseLongAndOnlyScoreboardOutputIsClamped() {
        var totals = RankTotals.fromJson(JsonParser.parseString("""
            {"stats":{"minecraft:mined":{"minecraft:stone":2147483647,"minecraft:dirt":20},
            "minecraft:custom":{"minecraft:walk_one_cm":2147483647,"minecraft:boat_one_cm":2147483647}}}
            """).getAsJsonObject());
        assertEquals(2147483667L, totals.mined());
        assertEquals(4294967294L, totals.cm());
        assertEquals(Integer.MAX_VALUE, RankTotals.score(totals.mined()));
        assertEquals(42949672, RankTotals.score(totals.cm()/100));
    }
    @Test public void malformedOptionalCountersAreIgnored() {
        var totals = RankTotals.fromJson(JsonParser.parseString("""
            {"stats":{"minecraft:mined":{"minecraft:stone":null,"minecraft:dirt":"bad","minecraft:sand":-3}}}
            """).getAsJsonObject());
        assertEquals(new RankTotals.Totals(0,0,0,0), totals);
    }
}
