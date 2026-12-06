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
     * Drawn under the body so the sprite stays crisp.
     * Each entry is {rootX, rootY, tipX, tipY, width} in world units for the LEFT wing, with the unit facing up. */
    public Seq<float[]> buzzWings = new Seq<>();
    /** Outer haze, middle and bright centre streak colours of the wing blur. */
    public Color buzzWingColor = Color.valueOf("2e6b3a"), buzzWingMidColor = Color.valueOf("4c9a55"), buzzWingStreakColor = Color.valueOf("9fd89a");
    /** Alpha of each blur copy, wing beat speed, and how far (degrees) a wing sweeps back and forth. */
    public float buzzWingAlpha = 0.09f, buzzWingSpeed = 1.9f, buzzWingSweep = 24f;
    public int buzzWingCopies = 10;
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
        drawBuzzWings(unit);
        applyColor(unit);
        TextureRegion e = !unit.hasEffect(StatusEffects.boss) || bossRegion == null ? region : bossRegion;
        Draw.rect(e, unit.x, unit.y, unit.rotation - 90);

        Draw.reset();
    }

    private static final float[] wingPoly = new float[32];

    public void drawBuzzWings(Unit unit){
        if(buzzWings.isEmpty()) return;
        float rot = unit.rotation - 90f, t = Time.time * buzzWingSpeed * 0.35f + unit.id * 13f;
        for(int i = 0; i < buzzWings.size; i++){
            float[] w = buzzWings.get(i);
            for(int side = -1; side <= 1; side += 2){
                float rx = w[0] * -side, ry = w[1], tx = w[2] * -side, ty = w[3];
                float len = Mathf.dst(rx, ry, tx, ty), base = Angles.angle(rx, ry, tx, ty);
                float beat = Mathf.sin(t + i * 1.3f);
                Tmp.v1.set(rx, ry).rotate(rot).add(unit.x, unit.y);
                float ox = Tmp.v1.x, oy = Tmp.v1.y;
                for(int c = 0; c < buzzWingCopies; c++){
                    //copies spread over the sweep plus a fast beat read as motion blur
                    float spread = buzzWingCopies <= 1 ? 0f : (c / (buzzWingCopies - 1f) - 0.5f) * 2f;
                    float ang = base + side * buzzWingSweep * (spread * 0.7f + beat * 0.3f) + rot;
                    float flicker = 0.85f + Mathf.absin(Time.time + c * 3f + i, 2f, 0.3f);
                    //soft edge: wide faint outer layer, then narrower brighter layers towards the centre streak
                    for(int l = 0; l < 3; l++){
                        float widthScl = l == 0 ? 1f : l == 1 ? 0.62f : 0.28f;
                        float lenScl = l == 0 ? 1f : l == 1 ? 0.9f : 0.75f;
                        Draw.color(l == 0 ? buzzWingColor : l == 1 ? buzzWingMidColor : buzzWingStreakColor, buzzWingAlpha * flicker * (l == 2 ? 1.6f : 1f));
                        softWing(ox, oy, ang, len * lenScl, w[4] * widthScl);
                    }
                }
            }
        }
        Draw.reset();
    }

    /** One teardrop wing blade from its root along an angle. */
    private static void softWing(float ox, float oy, float ang, float len, float width){
        float cx = ox + Angles.trnsx(ang, len / 2f), cy = oy + Angles.trnsy(ang, len / 2f);
        for(int p = 0; p < 16; p++){
            float a = p / 16f * 360f;
            //narrow at the root, widest past the middle, rounded tip
            float along = Mathf.cosDeg(a) * len / 2f, across = Mathf.sinDeg(a) * width / 2f * (1f + 0.35f * Mathf.cosDeg(a));
            wingPoly[p * 2] = cx + Angles.trnsx(ang, along) + Angles.trnsx(ang + 90f, across);
            wingPoly[p * 2 + 1] = cy + Angles.trnsy(ang, along) + Angles.trnsy(ang + 90f, across);
        }
        Fill.poly(wingPoly, 32);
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
