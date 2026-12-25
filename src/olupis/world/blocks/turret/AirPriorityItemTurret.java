package olupis.world.blocks.turret;

import arc.func.*;
import arc.math.*;
import arc.scene.style.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import arc.util.io.*;
import mindustry.*;
import mindustry.entities.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.ui.*;
import olupis.world.*;
import olupis.world.blocks.turret.LineOfSightItemTurret.*;
import olupis.world.blocks.turret.TurretModes.*;
import olupis.world.interfaces.*;

import java.util.*;

import static mindustry.Vars.*;

public class AirPriorityItemTurret extends NyfalisItemTurret implements TurretModeable{
    public float discoveryTime = 60f * 60f * 1f;
    public float illuminateTime = 30f;
    public boolean slowFogOfWar = false;

    public AirPriorityItemTurret(String name){
        super(name);

        configurable = copyConfig = saveConfig = clearOnDoubleTap =  true;
        config(TurretMode.class, (AirPriorityTurretItemBuild build, TurretMode b )-> build.mode = b);
        configClear((AirPriorityTurretItemBuild build) -> build.mode = modes().first());
    }

    @Override
    public Seq<TurretMode> modes(){
        return TurretModes.modeTypes[0];
    }

    @Override
    public void setMode(Building build, TurretMode mode){
        if(build instanceof AirPriorityTurretItemBuild a) a.mode = mode;
    }

    @Override
    public void load(){
        super.load();
    }

    public class AirPriorityTurretItemBuild extends ItemTurretBuild {

        public float progressFog;
        public float progressLight;
        public float lastRadius = 0f;
        public float smoothEfficiency = 1f;
        public TurretMode mode = modes().first();


        @Override
        public void placed(){
            super.placed();
        }

        @Override
        public float fogRadius(){
            if(!slowFogOfWar) return super.fogRadius();
            return fogRadius * progressFog * smoothEfficiency;
        }

        @Override
        public void updateTile(){
            if(slowFogOfWar && state.rules.fog){
                smoothEfficiency = Mathf.lerpDelta(smoothEfficiency, 1, 0.05f);

                if(Math.abs(fogRadius() - lastRadius) >= 0.5f){
                    Vars.fogControl.forceUpdate(team, this);
                    lastRadius = fogRadius();
                }

                progressFog += this.delta() / discoveryTime;
                progressFog = Mathf.clamp(progressFog);

            }
            super.updateTile();
        }

        @Override
        public void drawSelect(){
            if(slowFogOfWar && state.rules.fog) Drawf.dashCircle(x, y, fogRadius() * tilesize, Pal.metalGrayDark);
            super.drawSelect();
        }


        @Override
        public void write(Writes write){
            super.write(write);

            if(slowFogOfWar) write.f(progressFog);
            write.str(mode !=null ? mode.name : "");
        }

        @Override
        public void drawLight(){
            boolean check = (!hasPower || power.status >= 0.5f) && (hasAmmo());
            if(emitLight){
                progressLight = Mathf.lerpDelta(progressLight, check ? lightRadius : 0, this.delta() / illuminateTime);
                if(progressLight >= 0) Drawf.light(x, y, progressLight, lightColor, lightColor.a);
            }
            super.drawLight();
        }

        @Override
        public byte version(){
            return 6;
        }

        @Override
        public void read(Reads read, byte revision){
            super.read(read, revision);

            if(revision >= 3 && slowFogOfWar) progressFog = read.f();


            if(revision <= 5){
                if(revision == 4) read.b();
                if(revision == 5){
                    mode = modes().get(Mathf.clamp(read.i(), 0, modes().size -1));
                }
            } else{
                mode = TurretModes.findMode(read.str(), modes());
            }
        }

        @Override
        protected void findTarget(){
            float range = range();

            Boolf<Unit> uwu = u -> true;
            if(mode != null) uwu = mode.unitFilter;
            Boolf<Unit> owo = uwu;

            target = Units.bestEnemy(team, x, y, range, e -> !e.dead() && !e.isGrounded() && unitFilter.get(e) && owo.get(e), unitSort);
            //hit air 1st before doing ground
            if(target == null) target = Units.bestTarget(team, x, y, range, e -> !e.dead() && unitFilter.get(e) && owo.get(e) && (e.isGrounded() || targetAir) && (!e.isGrounded() || targetGround), b -> targetGround && buildingFilter.get(b), unitSort);


            if(target == null && canHeal()){
                target = Units.findAllyTile(team, x, y, range, b -> b.damaged() && b != this);
            }
        }


        @Override
        public void buildConfiguration(Table table){
            TurretModes.drawTables(table, modes(), this, mode);
        }

        @Override
        public Object config(){
            return mode.name;
        }

        @Override
        public void draw(){
            super.draw();

            if(mode != null && mode.icon !=null) NyfWorldFuckingHelper.renderConfigIndicator(this, mode.icon.getRegion());
        }


    }
}