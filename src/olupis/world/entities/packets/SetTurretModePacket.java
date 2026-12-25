package olupis.world.entities.packets;

import arc.util.io.*;
import mindustry.*;
import mindustry.gen.*;
import mindustry.io.*;
import mindustry.net.*;
import olupis.world.interfaces.*;

public class SetTurretModePacket extends Packet{
    public Building build;
    public String conf;

    private byte[] DATA;

    public SetTurretModePacket(Building build, String conf) {
        this.build = build;
        this.conf = conf;
    }
    public SetTurretModePacket() {
        this.DATA = NODATA;
    }

    public void write(Writes WRITE) {
        TypeIO.writeObject(WRITE, build);
        TypeIO.writeObject(WRITE, conf);
    }

    public void read(Reads READ, int LENGTH) {
        this.DATA = READ.b(LENGTH);
    }

    public void handled() {
        BAIS.setBytes(this.DATA);
        this.build = (Building)TypeIO.readObject(READ);
        this.conf = (String)TypeIO.readObject(READ);
    }

    public void handleServer(NetConnection con) {
        if (build.block instanceof TurretModeable a){
            a.setMode(build, a.findMode(conf));
            //Send it to other players
            Vars.net.send(new SetTurretModePacket(build, conf), true);
        }
    }
}
