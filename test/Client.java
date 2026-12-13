import org.geysermc.mcprotocollib.network.*;
import org.geysermc.mcprotocollib.network.event.session.*;
import org.geysermc.mcprotocollib.network.packet.Packet;
import org.geysermc.mcprotocollib.network.factory.ClientNetworkSessionFactory;
import org.geysermc.mcprotocollib.protocol.MinecraftProtocol;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.player.ClientboundPlayerPositionPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.ServerboundPlayerLoadedPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.level.*;

class Client {
    public static void main(String[] args) throws Exception {
        var done = new java.util.concurrent.CountDownLatch(1);
        var client = ClientNetworkSessionFactory.factory().setAddress("127.0.0.1", Integer.parseInt(args[0]))
                .setProtocol(new MinecraftProtocol("SpiderTester")).create();
        client.addListener(new SessionAdapter() {
            public void packetReceived(Session session, Packet packet) {
                if (packet instanceof ClientboundPlayerPositionPacket position) {
                    var pos = position.getPosition();
                    session.send(new ServerboundAcceptTeleportationPacket(position.getId(), pos.getX(), pos.getY(), pos.getZ(), 0, 0));
                    session.send(ServerboundPlayerLoadedPacket.INSTANCE);
                    session.send(new ServerboundPlayerInputPacket(true,false,false,false,false,false,false));
                }
            }
            public void disconnected(DisconnectedEvent event) {
                System.err.println(event.getReason());
                if (event.getCause()!=null) event.getCause().printStackTrace();
                done.countDown();
            }
        });
        client.connect(true);
        done.await();
        System.exit(0);
    }
}
