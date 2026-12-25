package olupis.world.blocks.turret;

import arc.func.*;
import arc.scene.style.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import mindustry.*;
import mindustry.gen.*;
import mindustry.ui.*;
import mindustry.world.*;
import mindustry.world.blocks.defense.turrets.*;
import olupis.world.entities.packets.*;
import olupis.world.interfaces.*;

//Generic Class Used for all Kinds of modes for simplicty sake
public class TurretModes{
    public static TurretMode
        modeNormal = new TurretMode("mode-normal"),
        modeAirOnly = new TurretMode("mode-airOnly", u ->  u.isFlying() && !u.dead, b -> false),
        modeGroundOnly = new TurretMode("mode-groundOnly", u ->  !u.isFlying() && !u.dead, b -> false),

        //Line of sight  Modes
        modeLineOfSight = new TurretMode("mode-lineOfSight"),

        //Core Modes, just to handle net stuff
        modeCoreStorage= new TurretMode("mode-core-storage"),
        modeCoreFactory = new TurretMode("mode-core-factory"),
        modeCoreTurret= new TurretMode("mode-core-turret")


    ;

    public static void loadIcons(){
        modeNormal.icon = Icon.modeAttack;
        modeAirOnly.icon = Icon.planeOutline;
        modeGroundOnly.icon = Icon.units;
        modeLineOfSight.icon = Icon.line;
    }


    public static final Seq<TurretMode>[] modeTypes = new Seq[]{
        Seq.with(modeNormal, modeAirOnly, modeGroundOnly),
        Seq.with(modeLineOfSight, modeNormal),
        Seq.with(modeCoreStorage, modeCoreFactory),
        Seq.with(modeLineOfSight, modeCoreFactory, modeCoreTurret)
    };

    public static final Seq<TurretMode> allModes = new Seq<>();

    public static TurretMode findMode(String read, Seq<TurretMode> modes){
        TurretMode out = modes.find(b->b.name.equals(read));
        if(out == null) out = modes.first();
        return out;
    }

    public static void drawTables(Table parent, Seq<TurretMode>  m, Building build, TurretMode mode){
        parent.table(par -> {
            Runnable[] rebuild = {null};
            rebuild[0] = () -> {
                par.clear();
                par.table(t -> {
                    t.background(Styles.black6);
                    var group = new ButtonGroup<ImageButton>();
                    group.setMinCheckCount(0);

                    for(int i= 0; i < m.size; i++){
                        TurretMode ii = m.get(i);
                        ImageButton button = t.button(ii.icon, Styles.clearNoneTogglei, 45f, () -> {
                            handleMode(build, ii);
                            rebuild[0].run();

                        }).scaling(Scaling.bounded).group(group).get();

                        button.update(() -> button.setChecked(mode == ii));
                    }

                });
            };
            rebuild[0].run();
        });
    }

    public static void handleMode(Building build, TurretMode tm){
        if(build.block instanceof TurretModeable a){
            a.setMode(build, tm);

            TurretMode ii = tm == null ? a.modes().first() : tm;
            Vars.net.send(new SetTurretModePacket(build, ii.name), true);

            build.configure(ii.name);
        }

        build.deselect();
    }

    public static class TurretMode{
        public String name = "";

        /** Filter for types of units to attack. */
        public Boolf<Unit> unitFilter = u -> true;
        /** Filter for types of buildings to attack. */
        public Boolf<Building> buildingFilter = b -> true;
        public TextureRegionDrawable icon = Icon.cancel;

        public TurretMode(String name, TextureRegionDrawable icon , Boolf<Unit> un, Boolf<Building> bu){
            this.buildingFilter = bu;
            this.unitFilter = un;
            this.name = name;
            this.icon = icon;
        }

        public TurretMode(String name, Boolf<Unit> un, Boolf<Building> bu){
            this(name, Icon.redo ,un,bu);
        }

        public TurretMode(String name){
            this.name = name;
        }


        public TurretMode(String name, TextureRegionDrawable icon){
            this.name = name;
            this.icon = icon;
        }

        public String String(){
            return name;
        }

        TurretMode(){
            allModes.add(this);
        }


    }
}
