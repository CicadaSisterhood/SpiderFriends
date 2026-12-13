package friends;

import org.bukkit.Input;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

// Geyser converts analogue movement and touch buttons to the same flags.
record Controls(int forward, int left, float yaw, boolean down) {
    static Controls read(Player player) {
        Input keys = player.getCurrentInput();
        return new Controls(Boolean.compare(keys.isForward(), keys.isBackward()),
                Boolean.compare(keys.isLeft(), keys.isRight()), player.getYaw(), player.getPitch() > 45);
    }

    Vector movement(double speed) {
        Vector v = new Vector(left, 0, forward).rotateAroundY(-Math.toRadians(yaw));
        if (v.lengthSquared() > 1) v.normalize();
        return v.multiply(Math.clamp(speed, 0, .4));
    }
}
