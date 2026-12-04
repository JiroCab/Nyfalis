package olupis.world.planets;

import arc.*;
import arc.graphics.*;
import arc.math.*;
import arc.math.geom.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import mindustry.*;
import mindustry.content.*;
import mindustry.game.*;
import arc.graphics.g3d.*;
import mindustry.game.EventType.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.graphics.g3d.*;
import mindustry.type.*;
import mindustry.ui.*;
import mindustry.world.*;
import mindustry.world.blocks.environment.*;
import olupis.content.*;
import olupis.world.blocks.calyx.*;
import olupis.world.blocks.calyx.ineternal.*;

import static mindustry.Vars.*;
import static olupis.NyfalisVars.nyfRule;

/**
 * Calyx infestation on the planet map. Every sector has a level from 0 (clean) to 3 (overgrown).
 * Levels grow and spread to neighbouring sectors each campaign turn, get seeded into the map when a sector is played,
 * and are read back from the map (hearts + coverage) whenever the sector saves. Killing every heart cleanses a sector.
 * The Calyx never starts by itself: a sector becomes infested when its map has Calyx hearts in it (a preset or a story event),
 * or when {@link #infest(Sector, int)} is called.
 */
public class CalyxSectors{
    public static final String setting = "nyfalis-calyx-sectors";
    public static final int maxLevel = 3;

    /** Planets the Calyx can spread on */
    public static final Seq<Planet> planets = new Seq<>();
    /** Chance per turn (2 minutes) that an infested sector nobody is playing grows a level. 0.04 = about 50 minutes a level */
    public static float growChance = 0.04f;
    /** Chance per turn that a level 3 sector seeds one of its clean neighbours. 0.035 = about an hour */
    public static float spreadChance = 0.035f;
    /** Minutes a sector must be held before the Calyx can reach it, same as vanilla invasions */
    public static float graceMinutes = 20f;
    /** Hearts placed when a sector is seeded, by level */
    public static int[] heartsForLevel = {0, 1, 3, 5};
    /** Map coverage needed for levels 2 and 3 when reading the level back from the map */
    public static float coverage2 = 0.04f, coverage3 = 0.15f;

    public static final Color
        calyxColor = Color.valueOf("4f8a2e"),
        pulseColor = Color.valueOf("a8233a");

    static final ObjectMap<Planet, IntIntMap> levels = new ObjectMap<>();
    /** Whether the current map has had Calyx hearts in it, so a fresh map isn't mistaken for a cleansed one */
    static boolean seenHearts = false;

    public static void load(){
        Events.on(TurnEvent.class, e -> runTurn());
        Events.on(WorldLoadBeginEvent.class, e -> seenHearts = false);
        Events.on(WorldLoadEvent.class, e -> Core.app.post(CalyxSectors::onSectorLoad));
        Events.on(SaveWriteEvent.class, e -> readFromMap(false));
        Events.on(BlockDestroyEvent.class, e -> {
            if(e.tile.build instanceof Calyxian c && c.isHeart()) Core.app.post(() -> readFromMap(true));
        });
        Events.on(ClientLoadEvent.class, e -> addPlanetDialogInfo());
    }

    public static boolean enabled(){
        return Core.settings.getBool(setting, true);
    }

    public static boolean tracked(@Nullable Planet planet){
        return planet != null && planets.contains(planet);
    }

    //region levels

    static IntIntMap map(Planet planet){
        IntIntMap out = levels.get(planet);
        if(out == null){
            out = new IntIntMap();
            String raw = Core.settings.getString(key(planet), "");
            for(String entry : raw.split(";")){
                String[] pair = entry.split(":");
                if(pair.length != 2) continue;
                try{
                    out.put(Integer.parseInt(pair[0]), Mathf.clamp(Integer.parseInt(pair[1]), 0, maxLevel));
                }catch(NumberFormatException ignored){}
            }
            levels.put(planet, out);
        }
        return out;
    }

    static String key(Planet planet){
        return "nyf-calyx-sectors-" + planet.name;
    }

    static void save(Planet planet){
        StringBuilder out = new StringBuilder();
        for(var e : map(planet)){
            if(e.value <= 0) continue;
            out.append(e.key).append(':').append(e.value).append(';');
        }
        Core.settings.put(key(planet), out.toString());
    }

    public static int level(@Nullable Sector sector){
        if(sector == null || !tracked(sector.planet)) return 0;
        return map(sector.planet).get(sector.id, 0);
    }

    public static void setLevel(Sector sector, int level){
        if(!tracked(sector.planet)) return;
        level = Mathf.clamp(level, 0, maxLevel);
        if(level(sector) == level) return;
        map(sector.planet).put(sector.id, level);
        save(sector.planet);
    }

    /** Starts or raises an infestation, for story events and presets. Seeds the map right away if that sector is being played. */
    public static void infest(Sector sector, int level){
        if(!tracked(sector.planet) || level <= level(sector)) return;
        setLevel(sector, level);
        if(sector.isBeingPlayed()) seed(sector, level);
    }

    public static String levelName(int level){
        return Core.bundle.get("nyf-calyx-level." + level, "Calyx " + level);
    }

    //endregion
    //region turns

    public static void runTurn(){
        if(!enabled() || net.client()) return;

        for(Planet planet : planets){
            IntIntMap map = map(planet);
            if(map.size == 0) continue;
            boolean changed = false;

            //grow sectors nobody is looking at; the played sector's level comes from its map
            for(Sector sector : planet.sectors){
                int level = map.get(sector.id, 0);
                if(level > 0 && level < maxLevel && !sector.isBeingPlayed() && Mathf.chance(growChance)){
                    map.put(sector.id, level + 1);
                    changed = true;
                }
            }

            //each level 3 sector may seed one clean neighbour; sectors seeded this turn can't spread yet
            Seq<Sector> sources = planet.sectors.select(s -> map.get(s.id, 0) >= maxLevel);
            for(Sector source : sources){
                if(!Mathf.chance(spreadChance)) continue;
                Seq<Sector> targets = source.near().select(s -> map.get(s.id, 0) <= 0 && (!s.hasBase() || s.info.minutesCaptured > graceMinutes));
                if(targets.isEmpty()) continue;
                Sector sector = targets.random();

                map.put(sector.id, 1);
                changed = true;

                if(sector.hasBase()) warn(sector);
                if(sector.isBeingPlayed()) seed(sector, 1);
            }

            if(changed) save(planet);
        }
    }

    static void warn(Sector sector){
        if(headless) return;
        String text = Core.bundle.format("nyf-calyx-reached", sector.name());
        Log.info("(Nyfalis) " + text);
        if(state.isGame() && ui.hudfrag != null) ui.hudfrag.showToast(Icon.warning, text);
    }

    //endregion
    //region map

    static void onSectorLoad(){
        if(!enabled() || net.client() || !state.isCampaign()) return;
        Sector sector = state.getSector();
        if(sector == null || !tracked(sector.planet)) return;

        int level = level(sector);
        if(level > 0){
            seed(sector, level);
        }else{
            //a map that already has Calyx in it (a preset, or a story event) starts the infestation
            readFromMap(false);
        }
    }

    /** Sets the played sector's level from its map: 0 with no hearts, otherwise the higher of the heart count and coverage levels */
    public static void readFromMap(boolean onlyCleanse){
        if(!enabled() || net.client() || !state.isCampaign() || world.isGenerating()) return;
        Sector sector = state.getSector();
        if(sector == null || !tracked(sector.planet)) return;

        int hearts = countHearts();
        int old = level(sector);
        if(hearts > 0) seenHearts = true;
        if(hearts == 0){
            if(old > 0 && seenHearts){
                setLevel(sector, 0);
                if(!headless && ui.hudfrag != null) ui.hudfrag.showToast(Icon.ok, Core.bundle.format("nyf-calyx-cleansed", sector.name()));
            }
            return;
        }
        if(onlyCleanse) return;

        int calyx = 0, land = 0;
        for(Tile tile : world.tiles){
            if(tile.floor().isLiquid || tile.solid() && tile.build == null) continue;
            land++;
            if(SpreadingOverlay.calyxStage(tile) > 0) calyx++;
        }
        float cover = land == 0 ? 0f : calyx / (float)land;

        int byHearts = hearts >= heartsForLevel[3] - 1 ? 3 : hearts >= 2 ? 2 : 1;
        int byCover = cover >= coverage3 ? 3 : cover >= coverage2 ? 2 : 1;
        setLevel(sector, Math.max(byHearts, byCover));
    }

    static int countHearts(){
        int[] out = {0};
        Groups.build.each(b -> {
            if(!b.dead && b instanceof Calyxian c && c.isHeart()) out[0]++;
        });
        return out[0];
    }

    /** Places hearts and a Calyx patch around each one, until the map has as many hearts as the level asks for */
    public static void seed(Sector sector, int level){
        if(net.client() || world.width() <= 0) return;
        int missing = heartsForLevel[Mathf.clamp(level, 0, maxLevel)] - countHearts();
        if(missing <= 0) return;

        Rand rand = new Rand(sector.id * 31L + Vars.universe.turn() * 7L + level);
        float angle = directionTo(sector, rand);
        Block heart = NyfalisBlocks.calyxHeart;
        String species = olupis.world.EnvUpdater.calyxSpeciesNames.first();

        Seq<Tile> patched = new Seq<>();
        for(int i = 0; i < missing; i++){
            Tile spot = findSpot(angle + rand.range(40f), heart.size, rand);
            if(spot == null) continue;

            patch(spot, 3 + level * 2, level, rand, patched);
            spot.setNet(heart, nyfRule.calyxTeam, 0);
            if(spot.build instanceof GrowingHeart.GrowingHeartBuilding hb) hb.configureAny(species);
            seenHearts = true;
        }

        //the floor cache drew the new Calyx before the hearts existed, so it looks dead; redraw it now that it is alive
        CalyxAliveMap.rebuild();
        if(!headless) for(Tile t : patched) renderer.blocks.floor.recacheTile(t);
    }

    /** Angle on the map (degrees) towards the infested neighbours, or a random one when there are none */
    static float directionTo(Sector sector, Rand rand){
        Vec2 sum = new Vec2();
        for(Sector other : sector.near()){
            if(level(other) <= 0) continue;
            Vec3 d = Tmp.v31.set(other.tile.v).sub(sector.tile.v);
            sum.add(d.dot(sector.rect.right), d.dot(sector.rect.top));
        }
        return sum.isZero() ? rand.random(360f) : sum.angle();
    }

    /** Finds an open spot for a block of the given size, inset from the map edge in the given direction and away from cores */
    static @Nullable Tile findSpot(float angle, int size, Rand rand){
        float cx = world.width() / 2f, cy = world.height() / 2f;
        //walk out from the centre to the edge, then back in a little
        Vec2 dir = Tmp.v1.trns(angle, 1f);
        float reach = Math.min(Math.abs(dir.x) < 0.001f ? Float.MAX_VALUE : cx / Math.abs(dir.x), Math.abs(dir.y) < 0.001f ? Float.MAX_VALUE : cy / Math.abs(dir.y));
        float dist = reach * rand.random(0.6f, 0.78f);
        int tx = (int)(cx + dir.x * dist), ty = (int)(cy + dir.y * dist);

        for(int r = 0; r < 40; r++){
            for(int a = 0; a < 16; a++){
                int x = tx + (int)Angles.trnsx(a * 22.5f, r), y = ty + (int)Angles.trnsy(a * 22.5f, r);
                Tile tile = world.tile(x, y);
                if(tile != null && open(tile, size)) return tile;
            }
        }
        return null;
    }

    static boolean open(Tile center, int size){
        int off = -(size - 1) / 2;
        for(int dx = 0; dx < size; dx++){
            for(int dy = 0; dy < size; dy++){
                Tile t = world.tile(center.x + off + dx, center.y + off + dy);
                if(t == null || t.block() != Blocks.air || t.floor().isLiquid || t.floor().isDeep() || t.floor().solid) return false;
                if(t.x < 4 || t.y < 4 || t.x >= world.width() - 4 || t.y >= world.height() - 4) return false;
            }
        }
        //keep away from cores and the player's buildings
        for(var team : state.teams.present){
            if(team.team == nyfRule.calyxTeam) continue;
            for(var core : team.cores){
                if(core.within(center.worldx(), center.worldy(), 35f * tilesize)) return false;
            }
        }
        return !indexer.eachBlock(null, center.worldx(), center.worldy(), 10f * tilesize, b -> b.team != nyfRule.calyxTeam && b.team != Team.derelict, b -> {});
    }

    /** A rough round Calyx patch: older stages in the middle, youngest at the edge */
    static void patch(Tile center, int radius, int level, Rand rand, Seq<Tile> patched){
        Block[] stages = {NyfalisBlocks.mycelium, NyfalisBlocks.yourcelium, NyfalisBlocks.ourcelium};
        for(int dx = -radius; dx <= radius; dx++){
            for(int dy = -radius; dy <= radius; dy++){
                float d = Mathf.dst(dx, dy) / radius + rand.range(0.25f);
                if(d > 1f) continue;
                Tile t = world.tile(center.x + dx, center.y + dy);
                if(t == null || t.floor().isLiquid || t.floor() instanceof GrownFloor || t.overlay() != Blocks.air || t.block().isStatic()) continue;
                int stage = Mathf.clamp((int)((1f - d) * level), 0, Math.min(level, stages.length) - 1);
                t.setOverlayNet(stages[stage]);
                patched.add(t);
            }
        }
    }

    //endregion
    //region planet map

    /** Draws the Calyx outline over infested sectors; called from {@link NyfalisPlanets.NyfPlanet#renderSectors} */
    public static void render(Planet planet, VertexBatch3D batch, PlanetParams params){
        if(!enabled() || !tracked(planet) || params.uiAlpha <= 0.01f) return;
        IntIntMap map = map(planet);
        if(map.size == 0) return;

        boolean debug = ui.planet != null && ui.planet.debugSelect;
        for(Sector sec : planet.sectors){
            int level = map.get(sec.id, 0);
            if(level <= 0) continue;
            if(!debug && !sec.unlocked() && !sec.hasBase() && !sec.near().contains(Sector::hasBase)) continue;

            //overgrown sectors pulse blood red underneath the green outline
            if(level >= maxLevel){
                planet.fill(batch, sec, Tmp.c2.set(pulseColor).a(params.uiAlpha * (0.12f + Mathf.absin(Time.globalTime, 18f, 0.28f))), -0.0015f);
            }

            Color c = Tmp.c1.set(calyxColor);
            if(sec.hasEnemyBase()) c.lerp(Team.crux.color, 0.3f);
            c.a(params.uiAlpha * Math.min(0.4f + 0.3f * level, 1f));

            float stroke = 0.014f + 0.008f * level;
            planet.drawSelection(batch, sec, c, stroke, -0.0005f);
            if(batch.getNumVertices() >= batch.getMaxVertices() - 6 * 6 * 6) batch.flush(Gl.triangles);
        }
        batch.flush(Gl.triangles);
    }

    /** A "Calyx: Spreading" line above the vanilla planet dialog's sector panel */
    static void addPlanetDialogInfo(){
        Label label = new Label("");
        label.setStyle(Styles.outlineLabel);
        Table box = new Table(Styles.black6);
        box.add(label).pad(4f, 8f, 4f, 8f);
        box.touchable = arc.scene.event.Touchable.disabled;
        box.update(() -> {
            Sector sec = ui.planet.selected;
            int level = sec == null ? 0 : level(sec);
            Table top = ui.planet.sectorTop;
            boolean show = enabled() && level > 0 && top.visible && top.hasParent() && top.getChildren().any();
            box.color.a = show ? 1f : 0f;
            if(!show) return;
            label.setText(infoText(level));
            box.pack();
            box.setPosition(top.x + top.getWidth() / 2f, top.y + top.getHeight() + 4f, Align.bottom);
            box.toFront();
        });
        ui.planet.shown(() -> {
            box.remove();
            ui.planet.addChild(box);
        });
    }

    public static String infoText(int level){
        return "[#" + calyxColor + "]" + Core.bundle.get("nyf-calyx") + ":[] " + levelName(level);
    }

    //endregion
}
