package olupis.world.blocks.defence;

import arc.*;
import arc.struct.*;
import arc.util.*;
import mindustry.gen.*;
import mindustry.world.blocks.defense.*;
import mindustry.world.meta.*;
import olupis.content.*;
import olupis.world.entities.*;

public class GenericMine extends ShockMine{

    public GenericMine(String name){
        super(name);
    }

    @Override
    public void setStats(){
        super.setStats();
        stats.remove(Stat.damage);

        stats.add(Stat.damage, NyfalisStats.ammoWithInfo(ObjectMap.of(this, bullet), this));

    }

    public class ShockMineBuild extends Building{

    }

}
