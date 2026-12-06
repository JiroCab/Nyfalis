package olupis.world.entities.units;

import arc.*;
import arc.graphics.*;
import arc.graphics.g2d.*;
import arc.math.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import mindustry.*;
import mindustry.ai.*;
import mindustry.ai.types.*;
import mindustry.content.*;
import mindustry.ctype.*;
import mindustry.entities.abilities.*;
import mindustry.game.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.type.*;
import mindustry.ui.*;
import mindustry.world.*;
import mindustry.world.blocks.storage.*;
import mindustry.world.blocks.units.*;
import mindustry.world.consumers.*;
import mindustry.world.meta.*;
import olupis.content.*;
import olupis.input.*;
import olupis.input.NyfalisUnitCommands.*;
import olupis.world.*;
import olupis.world.ai.*;
import olupis.world.blocks.defence.*;
import olupis.world.blocks.unit.*;
import olupis.world.entities.*;

import java.util.*;

import static arc.Core.settings;
import static mindustry.Vars.*;

public class NyfalisUnitType extends UnitType {
    /*Custom RTS commands*/
    public boolean canCircleTarget = false, canHealUnits = false, canGuardUnits  = false, canMend = false, canDeploy = false, canDash = false, canCharge = false, canRetreat = false,
                            constructHideDefault = false, customMineAi = false, waveHunts = false, cantMove = false, AiCircleBomb = false;
    /*Makes (legged) units boost automatically regardless of Ai*/
    public boolean alwaysBoostOnSolid = false;
    /*Replace Move Command to a custom one*/
    public boolean customMoveCommand = false;
    /*Face targets when idle/not moving, assumes `customMoveCommand` = true  */
    public boolean idleFaceTargets = false;
    /*forces the unit to be landed on deploy*/
    public boolean deployLands = false, alwaysBoosts = false, deployHasEffect = false, inverseLanding = false;
    public StatusEffect deployEffect = StatusEffects.none;
    public float deployEffectTime = 20f;
    /*Reload cooldown on spawn (gant cheese fix)*/
    public boolean weaponsStartEmpty = false;
    /*Effects that a unit spawns with*/
    public StatusEffect spawnStatus = StatusEffects.none;
    public float spawnStatusDuration = 60f * 5f;
    public Seq<UnlockableContent> displayFactory = new Seq<>();
    /** Motion-blurred buzzing insect wings, mirrored to the other side.
     * Drawn on top of the body as soft, grainy blurred smears.
     * Each entry is {rootX, rootY, tipX, tipY, width} in world units for the LEFT wing, with the unit facing up. */
    public Seq<float[]> buzzWings = new Seq<>();
    /** Outer haze, middle and bright centre streak colours of the wing blur. */
    public Color buzzWingColor = Color.valueOf("2f6e45"), buzzWingMidColor = Color.valueOf("4f9a66"), buzzWingStreakColor = Color.valueOf("c8ecd0");
    /** Peak alpha of the smear, wing beat speed, and how far (degrees) a wing sweeps back and forth. */
    public float buzzWingAlpha = 0.9f, buzzWingSpeed = 0.875f, buzzWingSweep = 28f;
    public int buzzWingCopies = 7;
    /** Alpha of each haze copy, alpha and relative width of the thin moving wing. */
    public float buzzWingHazeAlpha = 0.24f, buzzWingThinAlpha = 0.72f, buzzWingThinWidth = 0.55f;
    /** Shading of the moving wing: lit leading edge, darker trailing edge and tip so it reads as angled down. */
    public Color buzzWingLightColor = Color.valueOf("8fd0a0");
    /*secondary light  parameters*/
    public boolean emitSecondaryLight = false,
                            generateDisplayFactory = true,
                            payloadUnitsUpdate = false,
                            payloadUpdateRequiresStatus = false,
                            pickupBlocks = true,  //Only used in LeggedPayloadUnit
                            payloadDisarms = false,
                            healingIgnoresMines = false,
                            attackRotationLock = false
    ;
    public Color secondaryLightColor = NyfalisColors.floodLightColor;
public float secondaryLightRadius = lightRadius  * 2, deathRegrowChance = 0.1f;
    public StatusEffect
        payloadUpdateSE = StatusEffects.none,
        payloadDisarmSE = StatusEffects.disarmed
        ;

    public TextureRegion bossRegion;

    //TODO: This is a mess, mostly a proof of concept please replace

    public NyfalisUnitType(String name){
        super(name);
        outlineColor = NyfalisColors.contentOutline;
        researchCostMultiplier = 0f;
        generateIcons = true;
        if(customMoveCommand) defaultCommand = NyfalisUnitCommands.nyfalisMoveCommand;
    }

    @Override
    public void init(){
        super.init();
        
            if (customMoveCommand || cantMove){
                if(customMoveCommand){
                    commands.replace(UnitCommand.moveCommand, NyfalisUnitCommands.nyfalisMoveCommand);
                    if(defaultCommand == UnitCommand.moveCommand) defaultCommand = NyfalisUnitCommands.nyfalisMoveCommand;
                }
                else commands.remove(UnitCommand.moveCommand);
            }
            if(canDeploy)commands.add(NyfalisUnitCommands.nyfalisDeployCommand);
            if(canCircleTarget) commands.add(NyfalisUnitCommands.circleCommand);
            if(canHealUnits) commands.add(NyfalisUnitCommands.healCommand);
            if(canMend) commands.add(NyfalisUnitCommands.nyfalisMendCommand);
            if (customMineAi){
                if(commands.contains(UnitCommand.mineCommand)) commands.remove(UnitCommand.mineCommand);
                commands.add(NyfalisUnitCommands.nyfalisMineCommand);
            }
            if (canGuardUnits) commands.add(NyfalisUnitCommands.nyfalisGuardCommand);
            if (canDash)commands.add(NyfalisUnitCommands.nyfalisDashCommand);
            if (canCharge) commands.add(NyfalisUnitCommands.nyfalisChargeCommand);
            //if (canBoost && alwaysBoosts) commands.remove(UnitCommand.boostCommand);
            if(canRetreat) commands.add(NyfalisUnitCommands.nyfalisRetreatCommand);
            //Move it to last
            if (commands.contains(UnitCommand.enterPayloadCommand)){
                commands.remove(UnitCommand.enterPayloadCommand);
                commands.add(UnitCommand.enterPayloadCommand);
            }



        if(generateDisplayFactory){
            var pwr = (PowerUnitTurret) Vars.content.blocks().find(b -> b instanceof PowerUnitTurret c && c.allUnitTypes().contains(this));
            if(pwr  != null)displayFactory.add(pwr);

            var cons = (ItemUnitTurret) Vars.content.blocks().find(b -> b instanceof ItemUnitTurret c && c.allUnitTypes().contains(this));
            if(cons != null && pwr == null){
                displayFactory.add(cons);
                if(cons.statArticulator != null && cons.possibleUnitTypes(true).contains(this)) displayFactory.add(cons.statArticulator);
            }

            var rec = (Reconstructor)content.blocks().find(b -> b instanceof Reconstructor re && re.upgrades.contains(u -> u[1] == this));
            if(rec != null) displayFactory.add(rec);

            var ufac = (UnitFactory)content.blocks().find(u -> u instanceof UnitFactory uf && uf.plans.contains(p -> p.unit == this));
            if(ufac != null) displayFactory.add(ufac);

            var aby = content.units().find(u -> u.abilities.contains(a -> a instanceof UnitSpawnAbility s && s.unit == this));
            if(aby != null) displayFactory.add(aby);

            var pad = (MechPad)content.blocks().find(b -> b instanceof MechPad p && p.type == this);
            if(pad != null) displayFactory.add(pad);

            var core = (CoreBlock)content.blocks().find(b -> (b instanceof CoreBlock c && c.unitType == this) || (b instanceof  PropellerCoreBlock p && p.spawns == this));
            if(core != null){
                displayFactory.add(core);
            }

        }

    }

    @Override
    public @Nullable ItemStack[] getRequirements(@Nullable UnitType[] prevReturn, @Nullable float[] timeReturn){

        //Find a constructor
        var cons = (ItemUnitTurret) Vars.content.blocks().find(b -> b instanceof ItemUnitTurret c && c.allUnitTypes().contains(this));
        if(cons != null){
            boolean alt = cons.possibleUnitTypes(false).contains(this);
            if(timeReturn != null){
                float mul = cons.ammoTypes.values().toSeq().find(b -> b.spawnUnit == this).reloadMultiplier;
                timeReturn[0] = cons.reload * mul;
            }

           //idk
            Item modifier = cons.unitTypeToAmmo(this);
            if(!modifier.isHidden()){
                ItemStack[] cost = alt  ? cons.requiredItems : cons.requiredAlternate;
                ItemStack[] out = new ItemStack[cost.length + 1];
                for(int i = 0; i < cost.length; i++){
                    out[i] = cost[i];
                }

                out[cost.length] = new ItemStack(modifier, 1);
                return out;
            } else  return  alt  ? cons.requiredItems : cons.requiredAlternate;
        }

        //find Fabricator
        // only the 3rd real entry is considered a
        var rec = (Fabricator)content.blocks().find(b -> b instanceof Fabricator re && re.upgrades.contains(u -> u[1] == this));

        if(rec != null && rec.findConsumer(i -> i instanceof ConsumeItems) instanceof ConsumeItems ci){
            ItemSeq reqs = new ItemSeq();
            reqs.add(ci.items);

            if(prevReturn != null){
                //3rd entry is the real upgrade from, not the inputted
                var up = rec.upgrades.find(u -> u[1] == this);
                if(up.length >= 3){
                    prevReturn[0] = rec.upgrades.find(u -> u[1] == this)[3];
                    for(var stack : rec.upgrades.find(u -> u[1] == this)[0].getTotalRequirements()){
                        reqs.add(stack.item, stack.amount);
                    }
                } else prevReturn[0] =  rec.upgrades.find(u -> u[1] == this)[0];
            }
            if(timeReturn != null){
                timeReturn[0] = rec.constructTime;
            }
            return reqs.toArray();
        }

        return super.getRequirements(prevReturn, timeReturn);
    };

    @Override
    public void display(Unit unit, Table table){
        super.display(unit, table);
        if(unit.controller() instanceof NyfalisMiningAi ai && ai.targetItem != null) table.table(t -> {
            table.row();
            t.table(i ->  {
                i.image(ai.ore != null ? ai.ore.overlay().fullIcon : ai.targetItem.fullIcon).scaling(Scaling.bounded).left().pad(5);
                i.add(ai.targetItem.localizedName).pad(5).wrap().center();
            }).left();
            if (ai.ore != null && (Core.settings.getBool("mouseposition") || Core.settings.getBool("position"))) {
                t.row();
                t.add("[lightgray](" + Math.round(ai.ore.x) + ", " + Math.round(ai.ore.y) + ")").growX().wrap().center();
            }
        }).grow();
    }

    @Override
    public void setStats(){
        super.setStats();

        /*We have a weird tech tree, this just makes it easier for the player's end*/
        if(displayFactory.size >= 1){
            stats.add(new Stat("olupis-relevant", StatCat.optional), table -> displayFactory.each(fac -> {
                table.row();
                table.table(NyfalisColors.infoPanel, t -> {
                    boolean show = (fac instanceof Block b && b.isVisible()) || (fac instanceof  UnitType u && !u.isBanned());
                    if(!fac.unlocked() && (Vars.state.isCampaign() || !Vars.state.isPlaying())) t.image(Icon.lock.getRegion()).tooltip(fac.localizedName).size(25).pad(10f).left().scaling(Scaling.fit);
                    else {
                        if(show) t.image(fac.uiIcon).size(40).pad(10f).left().scaling(Scaling.fit).get().clicked(()-> ui.content.show(fac));
                        else t.image(Icon.cancel.getRegion()).color(Pal.remove).size(40).pad(10f).left().scaling(Scaling.fit);
                        t.table(info -> {
                            info.add(fac.localizedName).left();
                            if (Core.settings.getBool("console")) {
                                info.row();
                                info.add(fac.name).left().color(Color.lightGray);
                            }
                        });
                        t.button("?", Styles.flatBordert, () -> ui.content.show(fac)).size(40f).pad(10).right().grow().visible(fac::unlockedNow);
                    }
                }).growX().padBottom(5f).padLeft(10f).padRight(10f).row();
            }));
        }

        if(weapons.any()){
            stats.remove(Stat.weapons);
            stats.add(Stat.weapons, NyfalisStats.weapons(this, weapons));
        }

        if(settings.getBool("nyfalis-debug")){
            stats.add(new Stat("olupis-id", StatCat.function), this.id);
        }

    }

    @Override
    public Unit create(Team team){
        Unit unit =  super.create(team);

        unit.elevation = flying || alwaysBoosts ? 1f : 0;
        unit.apply(spawnStatus, spawnStatusDuration);
        if(weaponsStartEmpty)unit.apply(NyfalisStatusEffects.unloaded, 60f); //is now a second bc it won't get synced properly
        return unit;
    }

    @Override
    public void draw(Unit unit){
        if(parts.size > 0) NyfPartParms.nyfparams.set(unit);

        super.draw(unit);
    }

    @Override
    public void drawBody(Unit unit){
        applyColor(unit);
        TextureRegion e = !unit.hasEffect(StatusEffects.boss) || bossRegion == null ? region : bossRegion;
        Draw.rect(e, unit.x, unit.y, unit.rotation - 90);

        Draw.reset();
        drawBuzzWings(unit);
    }

    /** Baked soft, grainy wing smears (a few noise variants that flicker), made on first draw. */
    protected TextureRegion[] buzzWingRegions, buzzHazeRegions;

    protected void makeBuzzWingRegions(){
        buzzWingRegions = makeWingShapes();
        //the haze has no bright streak, so the only streak on screen is the moving wing
        buzzHazeRegions = makeWingSmears(false);
    }

    protected TextureRegion[] makeWingSmears(boolean streak){
        int w = 96, h = 40, variants = 3;
        TextureRegion[] out = new TextureRegion[variants];
        Rand rand = new Rand(id * 31L + 7);
        Color c = new Color();
        for(int v = 0; v < variants; v++){
            Pixmap pix = new Pixmap(w, h);
            for(int x = 0; x < w; x++){
                float fx = x / (w - 1f);
                //fade in at the root, soft rounded tip
                float along = Mathf.clamp(fx / 0.18f) * Mathf.clamp((1f - fx) / 0.3f);
                along = along * along * (3f - 2f * along);
                //the smear is a little wider towards the tip
                float halfW = 0.55f + 0.45f * fx;
                for(int y = 0; y < h; y++){
                    float fy = (y - (h - 1) / 2f) / ((h - 1) / 2f) / halfW;
                    float gauss = Mathf.pow(2.718f, -fy * fy * 2.6f);
                    float core = !streak ? 0f : 1.3f * Mathf.pow(2.718f, -fy * fy * 9f) * Mathf.clamp((fx - 0.1f) / 0.3f) * Mathf.clamp((0.95f - fx) / 0.35f);
                    float grain = 0.7f + rand.random(0.55f);
                    float alpha = Mathf.clamp(along * gauss * grain * buzzWingAlpha);
                    if(alpha < 0.02f) continue;
                    c.set(buzzWingColor).lerp(buzzWingMidColor, Mathf.clamp(gauss * 1.2f)).lerp(buzzWingStreakColor, Mathf.clamp(core * grain));
                    c.a = alpha;
                    pix.set(x, y, c.rgba8888());
                }
            }
            Texture tex = new Texture(pix);
            tex.setFilter(Texture.TextureFilter.nearest);
            pix.dispose();
            out[v] = new TextureRegion(tex);
        }
        return out;
    }

    /** The moving wing: a dragonfly-wing silhouette (narrow stalk, straight leading edge, bulging trailing edge,
     * rounded tip). Shaded lit at the leading edge, dark at the trailing edge and the outer wing, so it reads as
     * tilted a little downwards. Dark leading vein and a small wing spot near the tip. */
    protected TextureRegion[] makeWingShapes(){
        int w = 128, h = 48, variants = 3;
        TextureRegion[] out = new TextureRegion[variants];
        Rand rand = new Rand(id * 17L + 3);
        Color c = new Color();
        for(int v = 0; v < variants; v++){
            Pixmap pix = new Pixmap(w, h);
            for(int x = 0; x < w; x++){
                float fx = x / (w - 1f);
                float tipr = Mathf.clamp((1f - fx) / 0.16f), tipRound = Mathf.sqrt(Math.max(0f, 1f - Mathf.sqr(1f - tipr)));
                float lead = (0.18f + 0.22f * smooth(fx / 0.2f)) * tipRound;
                float trail = -(0.15f + 0.75f * smooth((fx - 0.04f) / 0.4f) - 0.25f * smooth((fx - 0.5f) / 0.4f)) * tipRound;
                float rootFade = Mathf.clamp(fx / 0.05f);
                for(int y = 0; y < h; y++){
                    float fy = -(y - (h - 1) / 2f) / ((h - 1) / 2f) + 0.15f; //+ = leading side
                    float soft = Mathf.clamp(Math.min(lead - fy, fy - trail) / 0.07f);
                    if(soft <= 0f) continue;
                    float grain = 0.88f + rand.random(0.24f);
                    float across = Mathf.clamp((fy - trail) / Math.max(lead - trail, 0.001f)); //1 = leading edge
                    float light = across - 0.35f * smooth((fx - 0.45f) / 0.5f); //outer wing tips down, so darker
                    if(light > 0.62f) c.set(buzzWingMidColor).lerp(buzzWingLightColor, Mathf.clamp((light - 0.62f) / 0.15f));
                    else if(light > 0.3f) c.set(buzzWingMidColor);
                    else c.set(buzzWingColor).lerp(buzzWingMidColor, Mathf.clamp((light - 0.15f) / 0.15f));
                    float costa = Mathf.clamp(1f - Math.abs(lead - fy - 0.03f) / 0.04f);
                    float stigma = Mathf.clamp(2f * (1f - Mathf.len((fx - 0.86f) / 0.05f, (lead - fy - 0.09f) / 0.07f)));
                    c.lerp(buzzWingColor, Math.max(costa * 0.8f, stigma));
                    c.a = Mathf.clamp(soft * rootFade * grain);
                    pix.set(x, y, c.rgba8888());
                }
            }
            Texture tex = new Texture(pix);
            tex.setFilter(Texture.TextureFilter.nearest);
            pix.dispose();
            out[v] = new TextureRegion(tex);
        }
        return out;
    }

    static float smooth(float t){
        t = Mathf.clamp(t);
        return t * t * (3f - 2f * t);
    }

    public void drawBuzzWings(Unit unit){
        if(buzzWings.isEmpty() || headless) return;
        if(buzzWingRegions == null) makeBuzzWingRegions();
        //keep the phase small: unit ids climb into the millions in long games (bullets and effects use ids too),
        //and adding id * 13 to the clock made float precision round each frame's step to 0, freezing the wing
        float rot = unit.rotation - 90f, t = (Time.time * buzzWingSpeed * 0.35f) % (Mathf.PI2 * 100f) + Mathf.randomSeed(unit.id, 0f, Mathf.PI2);
        float z = Draw.z();
        Draw.z(z + 0.0015f);
        int variant = (int)(((long)(Time.time / 5f) + unit.id) % buzzWingRegions.length);
        TextureRegion region = buzzWingRegions[variant], haze = buzzHazeRegions[variant];
        for(int i = 0; i < buzzWings.size; i++){
            float[] w = buzzWings.get(i);
            for(int side = -1; side <= 1; side += 2){
                float rx = w[0] * -side, ry = w[1], tx = w[2] * -side, ty = w[3];
                float len = Mathf.dst(rx, ry, tx, ty), base = Angles.angle(rx, ry, tx, ty);
                float beat = Mathf.sin(t + i * 1.3f);
                Tmp.v1.set(rx, ry).rotate(rot).add(unit.x, unit.y);
                float ox = Tmp.v1.x, oy = Tmp.v1.y;
                //1: soft blur filling the whole arc the wing travels through
                for(int c = 0; c < buzzWingCopies; c++){
                    float spread = buzzWingCopies <= 1 ? 0f : (c / (buzzWingCopies - 1f) - 0.5f) * 2f;
                    float ang = base + side * buzzWingSweep * spread + rot;
                    Draw.color(1f, 1f, 1f, buzzWingHazeAlpha);
                    Draw.mixcol(buzzWingMidColor, 0.45f);
                    Draw.rect(haze, ox + Angles.trnsx(ang, len / 2f), oy + Angles.trnsy(ang, len / 2f), len, w[4], ang);
                }
                //2: the thin wing itself, sweeping back and forth inside the blur
                float ang = base + side * buzzWingSweep * beat + rot;
                Draw.mixcol();
                Draw.color(1f, 1f, 1f, buzzWingThinAlpha);
                //flip the texture on one side so the lit leading edge always faces the head
                Draw.rect(region, ox + Angles.trnsx(ang, len / 2f), oy + Angles.trnsy(ang, len / 2f), len, w[4] * buzzWingThinWidth * side, ang);
            }
        }
        Draw.mixcol();
        Draw.reset();
        Draw.z(z);
    }

    @Override
    public void load() {
        super.load();
        bossRegion = Core.atlas.find(name + "-boss", name);
    }

    public float partAmmo(Unit unit){
        return 0.369f;
//        return unit.ammo/ ammoCapacity;
    }

    @Override
    public void drawLight(Unit unit){
        if(lightRadius > 0) Drawf.light(unit.x, unit.y, lightRadius, lightColor, lightOpacity);
        if(secondaryLightRadius > 0) Drawf.light(unit.x, unit.y, secondaryLightRadius, secondaryLightColor, secondaryLightColor.a);
    }

    @Override
    public void killed(Unit unit){
        super.killed(unit);
        if(deathRegrowChance > 0 &&  Mathf.randomBoolean(deathRegrowChance) &&unit.team ==  state.rules.waveTeam) NyfWorldFuckingHelper.growSprigs(unit.tileOn());
    }

    @Override
    public void update(Unit unit){
        super.update(unit);

        if(deployHasEffect && (!deployLands || unit.isGrounded())) unit.apply(deployEffect, deployEffectTime);
        if(unit.type instanceof  NyfalisUnitType nyf && nyf.canDeploy) {
            if (!unit.isPlayer() && !(unit.controller() instanceof LogicAI)) {
                boolean deployed = (unit.isCommandable() && unit.command().command == NyfalisUnitCommands.nyfalisDeployCommand);
                if(deployed && unit.isGrounded())unit.apply(deployEffect, deployEffectTime);

                //let the ai handle boosting
                if (!deployed && alwaysBoosts) {
                    unit.unapply(deployEffect);
                } else if (deployLands) unit.updateBoosting(!(deployed && unit.canLand()));
            }
        }

        if(alwaysBoostOnSolid && canBoost && (unit.controller() instanceof CommandAI c && !c.hasStance(UnitStance.boost))){
            unit.updateBoosting(unit.onSolid());
        }

        if(payloadDisarms && unit instanceof  Payloadc p && p.hasPayload()){
            unit.apply(payloadDisarmSE, Time.toSeconds);
        }

    }

    public static boolean onWater(Unit unit){
        return unit.floorOn().isLiquid;
    }

    public boolean onDeepWater(Unit unit){
        return onWater(unit) && unit.floorOn().drownTime > 0;
    }

    public boolean canUpdatePayload(Unit unit){
        return payloadUnitsUpdate || (payloadUpdateRequiresStatus && unit.hasEffect(payloadUpdateSE));
    }

    public void updatePayload(Unit unit){

    }


    @Override
    public void getUnitStances(Unit unit, Seq<UnitStance> out){
        if(!(unit.controller() instanceof CommandAI ai)) return;

        var current = ai.currentCommand();
        if(current == NyfalisUnitCommands.nyfalisMineCommand){
            out.add(UnitStance.mineAuto);
            for(Item item : indexer.getAllPresentOres()){
                if(unit.canMine(item) && ((mineFloor && indexer.hasOre(item)) || (mineWalls && indexer.hasWallOre(item)))){
                    var itemStance = ItemUnitStance.getByItem(item);
                    if(itemStance != null){
                        out.add(itemStance);
                    }
                }
            }
        }
        else super.getUnitStances(unit, out);
    }
}
