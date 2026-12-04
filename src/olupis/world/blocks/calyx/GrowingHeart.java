package olupis.world.blocks.calyx;

import arc.math.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import arc.util.io.*;
import mindustry.*;
import mindustry.game.*;
import mindustry.gen.*;
import mindustry.world.*;
import olupis.content.*;
import olupis.world.blocks.calyx.ineternal.*;

import static olupis.NyfalisVars.nyfRule;
import static olupis.world.EnvUpdater.*;

public class GrowingHeart extends Block{
    public double rootChance = 0.010 / 60f;
    public Seq<Block> roots = new Seq<>();

    public GrowingHeart(String name){
        super(name);
        update = solid = destructible = configurable = true;

        config(String.class, (GrowingHeartBuilding build, String i) -> {
            if(!configurable) return;
            build.calyxSpecies = i;
            if (build.module() != null){
                build.module().species = i;
                build.module().graph.species = i;
                build.module().graph.reflow(build);
            }
        });
    }

    public class GrowingHeartBuilding extends Building implements Calyxian{
        /** Thin, light sprite-shaped shadow instead of the big default block shadow */
        public void drawThinShadow(){
            arc.graphics.g2d.Draw.z(mindustry.graphics.Layer.block - 0.01f);
            //soft blurred shadow: many faint copies of the sprite in rings around a point slightly to the lower left
            arc.graphics.g2d.Draw.color(0f, 0f, 0f, 0.016f);
            float cx = x - 0.5f, cy = y - 0.5f;
            for(int r = 1; r <= 5; r++){
                for(int i = 0; i < 12; i++){
                    float ang = i * 30f + r * 15f, len = r * 0.4f;
                    arc.graphics.g2d.Draw.rect(block.region, cx + arc.math.Angles.trnsx(ang, len), cy + arc.math.Angles.trnsy(ang, len));
                }
            }
            arc.graphics.g2d.Draw.reset();
            arc.graphics.g2d.Draw.z(mindustry.graphics.Layer.block);
        }

        @Override
        public void draw(){
            drawThinShadow();
            super.draw();
        }

        public int laziness = 0;

        @Override
        public void update(){
            super.update();
            if(laziness >= 60){
                laziness = 0;
            } else laziness += Mathf.random(1, 5);

            if(roots.any() && !NyfalisBlocks.spreadingTiles.contains(tileOn().overlay()) && Mathf.chance(rootChance * nyfRule.calyxSpreadingFactor)){
                queue(roots.random()).add(tileOn().pos());
            }
        }

        @Nullable
        public CalyxModule calyxModule;
        public String calyxSpecies;

        @Override
        public CalyxModule module(){
            return calyxModule;
        }

        @Override
        public Building init(Tile tile, Team team, boolean shouldAdd, int rotation){
            @Nullable Building out =  super.init(tile, team, shouldAdd, rotation);
            if(initialized) {
                //reinit calyx graph like power one bc idk
                calyxModule.init = false;
                new CalyxGraph(calyxSpecies).add(self());
            }

            return out;
        }

        @Override
        public Building create(Block block, Team team){
            calyxModule = new CalyxModule(calyxSpecies);
            calyxModule.graph.add(self());

            return super.create(block, team);

        }

        @Override
        public void add(){
            super.add();
            module().graph.checkAdd();
        }

        @Override
        public void onProximityUpdate(){
            super.onProximityUpdate();
            updateCalyxianModule();
        }

        @Override
        public void onProximityRemoved(){
            super.onProximityRemoved();
            removedCalyxianModule();
        }

        @Override
        public void onRemoved(){
            super.onRemoved();
            removedCalyxianModule();
        }

        @Override
        public void changeTeam(Team next){
            Team last = this.team;
            super.changeTeam(next);

            if (last == next) return;

            if(module() != null)  {
                for(int i = 0; i < module().links.size; i++){
                    Building other = Vars.world.build(module().links.get(i));
                    if(other instanceof Calyxian cal){
                        module().links.removeIndex(i);
                        cal.module().links.removeValue(this.pos());
                        (new CalyxGraph(calyxSpecies)).remove(other);
                        --i;
                    }
                }
            }
        }

        @Override
        public void buildConfiguration(Table table){

            calyxBuildConfiguration(table);
        }

        @Override
        public String calyxSpeciesConfig(){
            return calyxSpecies;
        }
        @Override
        public void calyxSpeciesConfig(String species){
            this.calyxSpecies = species;
        }

        @Override
        public void afterPickedUp(){
            if(calyxModule != null){
                this.calyxModule = new CalyxModule(calyxSpecies);
                this.calyxModule.graph.species = calyxSpecies;
                this.calyxModule.graph.clear();
            }
        }


        @Override
        public byte version(){
            return 2;
        }

        @Override
        public void write(Writes write){
            super.write(write);
            write.str(calyxSpecies);
        }

        @Override
        public void read(Reads read, byte revision) {
            super.read(read, revision);
            if(revision >= 2) calyxSpecies = read.str();
            if(revision <= 1) calyxSpecies = calyxSpeciesNames.get(read.i());
        }


        @Override
        public void placed(){
            super.placed();
        }

        @Override
        public Building build(){
            return this;
        }

        @Override
        public Building getHeart(){
            return this;
        }

        @Override
        public boolean isAlive(){
            return true;
        }

        @Override
        public boolean isHeart(){
            return true;
        }

    }
}
